package com.closer.app.backend.relay

import android.content.Context
import com.closer.app.backend.Backend
import com.closer.app.backend.MemberInit
import com.closer.app.backend.PairingException
import com.closer.app.data.CoupleState
import com.closer.app.data.GeoPoint
import com.closer.app.data.LocationSample
import com.closer.app.data.MemberProfile
import com.closer.app.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Production-ready network relay implementation of [Backend] using OkHttp and SSE.
 * Supports both standalone in-process RelayServer (for tests) and global public HTTPS relay (ntfy.sh).
 */
class LiveRelayBackend(
    private val context: Context? = null,
    var explicitBaseUrl: String? = null,
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS) // Bounded: a stalled relay can no longer hang a sync forever
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
) : Backend {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val authMutex = Mutex()
    @Volatile private var dynamicBaseUrl: String? = null
    @Volatile private var cachedUid: String? = null
    @Volatile private var cachedToken: String? = null

    private val prefs by lazy {
        context?.applicationContext?.getSharedPreferences("closer_relay_auth", Context.MODE_PRIVATE)
    }
    private val statePrefs by lazy {
        context?.applicationContext?.getSharedPreferences("closer_relay_state", Context.MODE_PRIVATE)
    }

    val baseUrl: String
        get() {
            val explicit = explicitBaseUrl
            if (!explicit.isNullOrBlank()) return explicit.trimEnd('/')
            val dyn = dynamicBaseUrl
            if (!dyn.isNullOrBlank()) return dyn.trimEnd('/')
            return SettingsStore.DEFAULT_RELAY_URL.trimEnd('/')
        }

    // Explicit protocol selection: only the public ntfy.sh host speaks the ntfy
    // API; every other base URL (localhost, LAN, self-hosted) uses the Closer
    // RelayServer /api protocol. Previously this was a fragile substring check.
    private val isNtfy: Boolean
        get() = runCatching { URI(baseUrl).host }.getOrNull()
            ?.equals("ntfy.sh", ignoreCase = true) == true

    /** Separate client for SSE streams: infinite read timeout is correct *only* there. */
    private val sseClient: OkHttpClient by lazy {
        okHttpClient.newBuilder().readTimeout(0, TimeUnit.SECONDS).build()
    }

    /** Opaque topic: derived from the code, never the code itself. */
    private fun ntfyTopic(code: String): String = RelayCrypto.topicFor(code)

    /** Seal [payload] so public-relay observers only ever see ciphertext. */
    private fun ntfyEnvelope(code: String, topic: String, payload: JSONObject): JSONObject =
        JSONObject().put("v", 2).put("d", RelayCrypto.encrypt(payload.toString(), code, topic))

    /** Open an ntfy message body. Plaintext/unversioned messages are rejected. */
    private fun decodeNtfyPayload(raw: String, code: String, topic: String): JSONObject? {
        val outer = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        if (outer.optInt("v", 0) != 2) return null
        val sealed = outer.optString("d")
        if (sealed.isEmpty()) return null
        return RelayCrypto.decrypt(sealed, code, topic)
            ?.let { runCatching { JSONObject(it) }.getOrNull() }
    }

    private fun postNtfy(topic: String, code: String, payload: JSONObject) {
        val url = "$baseUrl/$topic"
        val body = ntfyEnvelope(code, topic, payload)
        val request = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(TEXT_MEDIA_TYPE))
            .build()
        okHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Network error: ${resp.code} on $topic")
            }
        }
    }

    /**
     * Fetch (and decode) messages from the topic's cached history.
     *
     * @param since     ntfy cursor: "all" or a unix timestamp in seconds.
     * @param trackLast remember the newest message timestamp seen, so the next
     *                  call can resume from there instead of re-reading history.
     */
    private fun pollNtfyMessages(
        topic: String,
        code: String,
        since: String = "all",
        trackLast: Boolean = false,
    ): List<JSONObject> {
        val url = "$baseUrl/$topic/json?poll=1&since=$since"
        val request = Request.Builder().url(url).get().build()
        val list = mutableListOf<JSONObject>()
        var newest = 0L
        runCatching {
            okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val source = resp.body?.source() ?: return emptyList()
                while (true) {
                    val line = source.readUtf8Line() ?: break
                    val ntfyObj = runCatching { JSONObject(line) }.getOrNull() ?: continue
                    if (ntfyObj.optString("event") == "message") {
                        val t = ntfyObj.optLong("time", 0L)
                        if (t > newest) newest = t
                        decodeNtfyPayload(ntfyObj.optString("message"), code, topic)?.let { list.add(it) }
                    }
                }
            }
        }
        if (trackLast && newest > 0L) mergeMessageTime(topic, newest)
        return list
    }

    /**
     * Cursor semantics are second-granular, so the stored value is kept at
     * (last seen second - 1): messages published in the same second as the
     * cursor are re-delivered, which is harmless because state folding is
     * idempotent — but they are never silently dropped.
     */
    private fun mergeMessageTime(topic: String, timeSec: Long) {
        lastMessageTimes.merge(topic, timeSec, ::maxOf)
        statePrefs?.edit()?.putLong(cursorKey(topic), timeSec)?.apply()
    }

    private fun cursorKey(topic: String): String = "cursor_$topic"
    private fun stateKey(topic: String): String = "state_$topic"

    private fun resumeCursor(topic: String): String =
        lastMessageTimes[topic]?.let { (it - 1).toString() } ?: "all"

    init {
        if (context != null) {
            val settings = SettingsStore(context)
            scope.launch {
                settings.relayUrl.collect { url ->
                    dynamicBaseUrl = url
                }
            }
        }
    }

    /**
     * Rebuildable couple state for one ntfy topic. ntfy is stateless, so state is
     * folded from the message history; keeping the fold result across refreshes
     * lets every subsequent sync fetch only messages since the last one seen.
     */
    private class NtfyState(val code: String) {
        var radius = 200
        var creator: MemberProfile? = null
        var joiner: MemberProfile? = null

        fun apply(j: JSONObject) {
            val u = j.optString("uid")
            when (j.optString("action")) {
                "create" -> {
                    radius = j.optInt("radiusM", radius)
                    val known = creator
                    creator = when {
                        known == null -> MemberProfile(u, j.optString("name"), j.optInt("colorIndex"))
                        known.uid == u -> known.copy(
                            name = j.optString("name", known.name),
                            colorIndex = j.optInt("colorIndex", known.colorIndex),
                        )
                        else -> known
                    }
                }
                "join" -> {
                    if (u.isEmpty() || u == creator?.uid) return
                    val known = joiner
                    joiner = when {
                        known == null -> MemberProfile(u, j.optString("name"), j.optInt("colorIndex"))
                        known.uid == u -> known.copy(
                            name = j.optString("name", known.name),
                            colorIndex = j.optInt("colorIndex", known.colorIndex),
                        )
                        // Two-member cap: ignore a third device's join.
                        else -> known
                    }
                }
                "loc" -> {
                    val sample = RelayJson.locationSampleFromJson(j)
                    when (u) {
                        creator?.uid -> creator = creator?.copy(lastLocation = sample)
                        joiner?.uid -> joiner = joiner?.copy(lastLocation = sample)
                    }
                }
                "sharing" -> {
                    val on = j.optBoolean("sharingOn", true)
                    when (u) {
                        creator?.uid -> creator = creator?.copy(sharingOn = on)
                        joiner?.uid -> joiner = joiner?.copy(sharingOn = on)
                    }
                }
                "radius" -> {
                    radius = j.optInt("radiusM", radius)
                }
                "profile" -> {
                    val name = j.optString("name")
                    val color = j.optInt("colorIndex")
                    when (u) {
                        creator?.uid -> creator = creator?.copy(name = name, colorIndex = color)
                        joiner?.uid -> joiner = joiner?.copy(name = name, colorIndex = color)
                    }
                }
                "nudge" -> {
                    val at = j.optLong("nudgeAtMs", j.optLong("ts", 0L))
                    if (at > 0L) {
                        when (u) {
                            creator?.uid -> creator = creator?.copy(
                                nudgeAtMs = maxOf(creator?.nudgeAtMs ?: 0L, at),
                            )
                            joiner?.uid -> joiner = joiner?.copy(
                                nudgeAtMs = maxOf(joiner?.nudgeAtMs ?: 0L, at),
                            )
                        }
                    }
                }
            }
        }

        fun build(coupleId: String, myUid: String): CoupleState? {
            val creatorNow = creator ?: return null
            val me = if (myUid == creatorNow.uid) creatorNow else (joiner ?: return null)
            val partner = if (myUid == creatorNow.uid) joiner else creatorNow
            return CoupleState(
                coupleId = coupleId,
                code = code,
                radiusM = radius,
                me = me,
                partner = partner
            )
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("radius", radius)
            creator?.let { put("creator", RelayJson.memberToJson(it)) }
            joiner?.let { put("joiner", RelayJson.memberToJson(it)) }
        }

        companion object {
            fun fromJson(code: String, j: JSONObject): NtfyState = NtfyState(code).apply {
                radius = j.optInt("radius", radius)
                if (j.has("creator") && !j.isNull("creator")) {
                    creator = RelayJson.memberFromJson(j.getJSONObject("creator"))
                }
                if (j.has("joiner") && !j.isNull("joiner")) {
                    joiner = RelayJson.memberFromJson(j.getJSONObject("joiner"))
                }
            }
        }
    }

    // topic -> folded state / newest message unix-seconds. Bounded; topics are
    // restored from disk on cold start and re-folded from full history if evicted.
    private val ntfyStates = ConcurrentHashMap<String, NtfyState>()
    private val lastMessageTimes = ConcurrentHashMap<String, Long>()

    private fun stateFor(topic: String, code: String): NtfyState {
        ntfyStates[topic]?.let { return it }
        val restored = statePrefs?.getString(stateKey(topic), null)
            ?.let { raw -> runCatching { NtfyState.fromJson(code, JSONObject(raw)) }.getOrNull() }
        val state = restored ?: NtfyState(code)
        ntfyStates[topic] = state
        if (!lastMessageTimes.containsKey(topic)) {
            val cursor = statePrefs?.getLong(cursorKey(topic), 0L) ?: 0L
            if (cursor > 0L) lastMessageTimes[topic] = cursor
        }
        if (ntfyStates.size > MAX_CACHED_TOPICS) {
            ntfyStates.keys.firstOrNull { it != topic }?.let { evictTopic(it) }
        }
        return state
    }

    private fun persistState(topic: String, state: NtfyState) {
        statePrefs?.edit()?.putString(stateKey(topic), state.toJson().toString())?.apply()
    }

    private fun evictTopic(topic: String) {
        ntfyStates.remove(topic)
        lastMessageTimes.remove(topic)
        statePrefs?.edit()?.remove(stateKey(topic))?.remove(cursorKey(topic))?.apply()
    }

    override suspend fun ensureAuth(): String = authMutex.withLock {
        withContext(Dispatchers.IO) {
            cachedUid?.let { uid ->
                if (isNtfy || cachedToken != null) return@withContext uid
            }

            val uidKey = if (isNtfy) "uid" else "uid@$baseUrl"
            val tokenKey = "token@$baseUrl"
            val existingUid = prefs?.getString(uidKey, null)
            val existingToken = prefs?.getString(tokenKey, null)
            if (!existingUid.isNullOrEmpty() && (isNtfy || !existingToken.isNullOrEmpty())) {
                cachedUid = existingUid
                if (!isNtfy) cachedToken = existingToken
                return@withContext existingUid
            }

            if (isNtfy) {
                val generated = "user-" + UUID.randomUUID().toString().take(12)
                prefs?.edit()?.putString(uidKey, generated)?.apply()
                cachedUid = generated
                return@withContext generated
            }

            // RelayServer auth: the server issues both the uid and a bearer token.
            val auth = try {
                val request = Request.Builder()
                    .url("$baseUrl/api/auth")
                    .post("{}".toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                okHttpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val j = JSONObject(resp.body?.string() ?: "{}")
                    val u = j.optString("uid")
                    val t = j.optString("token")
                    if (u.isNotEmpty() && t.isNotEmpty()) u to t else null
                }
            } catch (_: Exception) {
                null
            } ?: throw IOException("Relay authentication failed at $baseUrl")

            prefs?.edit()?.putString(uidKey, auth.first)?.putString(tokenKey, auth.second)?.apply()
            cachedUid = auth.first
            cachedToken = auth.second
            auth.first
        }
    }

    private suspend fun authHeader(): String {
        ensureAuth()
        val token = cachedToken ?: throw IOException("Missing relay authentication token")
        return "Bearer $token"
    }

    override suspend fun createCouple(me: MemberInit): CoupleState = withContext(Dispatchers.IO) {
        val uid = ensureAuth()

        if (isNtfy) {
            val code = CodeGenerator.generate()
            val coupleId = "c_$code"
            val topic = ntfyTopic(code)
            val body = JSONObject().apply {
                put("action", "create")
                put("coupleId", coupleId)
                put("code", code)
                put("radiusM", 200)
                put("uid", uid)
                put("name", me.name)
                put("colorIndex", me.colorIndex)
                put("createdAt", System.currentTimeMillis())
            }
            postNtfy(topic, code, body)
            return@withContext CoupleState(
                coupleId = coupleId,
                code = code,
                radiusM = 200,
                me = MemberProfile(uid = uid, name = me.name, colorIndex = me.colorIndex),
                partner = null
            )
        }

        val body = JSONObject().apply {
            put("uid", uid)
            put("name", me.name)
            put("colorIndex", me.colorIndex)
        }
        val request = Request.Builder()
            .url("$baseUrl/api/couples")
            .header("Authorization", authHeader())
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        okHttpClient.newCall(request).execute().use { resp ->
            val respStr = resp.body?.string() ?: ""
            if (!resp.isSuccessful) {
                throw PairingException("Failed to create couple: ${resp.code} $respStr")
            }
            RelayJson.coupleStateFromJson(JSONObject(respStr))
        }
    }

    override suspend fun joinCouple(code: String, me: MemberInit): CoupleState = withContext(Dispatchers.IO) {
        val uid = ensureAuth()
        val cleanCode = code.trim().uppercase()

        if (isNtfy) {
            val topic = ntfyTopic(cleanCode)
            var messages = emptyList<JSONObject>()
            for (attempt in 1..6) {
                messages = pollNtfyMessages(topic, cleanCode)
                if (messages.any { it.optString("action") == "create" }) break
                delay(400)
            }
            val createMsg = messages.firstOrNull { it.optString("action") == "create" }
                ?: throw PairingException("No couple found for code $cleanCode")

            val createdAt = createMsg.optLong("createdAt", 0L)
            if (createdAt > 0 && System.currentTimeMillis() - createdAt > 24 * 3600 * 1000L) {
                throw PairingException("This pairing code has expired. Ask your partner to create a new couple.")
            }

            val creatorUid = createMsg.getString("uid")
            val creatorName = createMsg.getString("name")
            val creatorColor = createMsg.getInt("colorIndex")
            val radiusM = createMsg.optInt("radiusM", 200)

            val joinMsgs = messages.filter { it.optString("action") == "join" }
            val otherJoiner = joinMsgs.firstOrNull { it.optString("uid") != creatorUid && it.optString("uid") != uid }
            if (otherJoiner != null) {
                throw PairingException("That couple already has two members")
            }

            val coupleId = "c_$cleanCode"
            val joinBody = JSONObject().apply {
                put("action", "join")
                put("coupleId", coupleId)
                put("code", cleanCode)
                put("uid", uid)
                put("name", me.name)
                put("colorIndex", me.colorIndex)
            }
            postNtfy(topic, cleanCode, joinBody)

            val partnerProfile = MemberProfile(uid = creatorUid, name = creatorName, colorIndex = creatorColor)
            return@withContext CoupleState(
                coupleId = coupleId,
                code = cleanCode,
                radiusM = radiusM,
                me = MemberProfile(uid = uid, name = me.name, colorIndex = me.colorIndex),
                partner = partnerProfile
            )
        }

        val body = JSONObject().apply {
            put("code", cleanCode)
            put("uid", uid)
            put("name", me.name)
            put("colorIndex", me.colorIndex)
        }
        val request = Request.Builder()
            .url("$baseUrl/api/couples/join")
            .header("Authorization", authHeader())
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        okHttpClient.newCall(request).execute().use { resp ->
            val respStr = resp.body?.string() ?: ""
            if (!resp.isSuccessful) {
                val err = runCatching { JSONObject(respStr).optString("error") }.getOrNull()
                throw PairingException(err ?: "Failed to join couple: ${resp.code}")
            }
            RelayJson.coupleStateFromJson(JSONObject(respStr))
        }
    }

    @OptIn(kotlinx.coroutines.InternalCoroutinesApi::class)
    override fun observeCouple(coupleId: String, myUid: String): Flow<CoupleState?> = flow {
        if (isNtfy) {
            val cleanCode = coupleId.removePrefix("c_")
            val topic = ntfyTopic(cleanCode)
            val state = stateFor(topic, cleanCode)

            // First call on this topic folds the whole cached history; later calls
            // only fetch messages newer than the newest one already applied.
            runCatching {
                pollNtfyMessages(topic, cleanCode, resumeCursor(topic), trackLast = true)
                    .forEach { state.apply(it) }
                persistState(topic, state)
            }
            state.build(coupleId, myUid)?.let { emit(it) }

            while (currentCoroutineContext().isActive) {
                var activeCall: okhttp3.Call? = null
                try {
                    val sseSince = resumeCursor(topic)
                    val url = "$baseUrl/$topic/sse?since=$sseSince"
                    val request = Request.Builder()
                        .url(url)
                        .header("Accept", "text/event-stream")
                        .build()
                    val call = sseClient.newCall(request)
                    activeCall = call
                    var activeResponse: okhttp3.Response? = null
                    val cancelHandle = currentCoroutineContext().job.invokeOnCompletion(onCancelling = true) {
                        try { call.cancel() } catch (_: Throwable) {}
                        try { activeResponse?.close() } catch (_: Throwable) {}
                    }

                    try {
                        call.execute().use { resp ->
                            activeResponse = resp
                            if (!resp.isSuccessful) {
                                delay(1000)
                                return@use
                            }
                            val source = resp.body?.source() ?: return@use
                            while (currentCoroutineContext().isActive) {
                                val line = source.readUtf8Line() ?: break
                                if (line.startsWith("data:")) {
                                    val jsonStr = line.removePrefix("data:").trim()
                                    if (jsonStr.isNotEmpty()) {
                                        val ntfyObj = runCatching { JSONObject(jsonStr) }.getOrNull()
                                        if (ntfyObj != null && ntfyObj.optString("event") == "message") {
                                            ntfyObj.optLong("time", 0L).takeIf { it > 0L }?.let { t ->
                                                mergeMessageTime(topic, t)
                                            }
                                            val payloadObj = decodeNtfyPayload(ntfyObj.optString("message"), cleanCode, topic)
                                            if (payloadObj != null) {
                                                state.apply(payloadObj)
                                                persistState(topic, state)
                                                state.build(coupleId, myUid)?.let { emit(it) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } finally {
                        activeResponse = null
                        cancelHandle.dispose()
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    if (!currentCoroutineContext().isActive) break
                    delay(1000)
                } finally {
                    try { activeCall?.cancel() } catch (_: Throwable) {}
                }
            }
            return@flow
        }

        // Step 1: Initial state fetch via REST snapshot (for RelayServer)
        runCatching {
            fetchCoupleSnapshot(coupleId, myUid)
        }.getOrNull()?.let { emit(it) }

        // Step 2: Continuous SSE streaming loop with reconnection
        while (currentCoroutineContext().isActive) {
            var activeCall: okhttp3.Call? = null
            try {
                val url = "$baseUrl/api/couples/$coupleId/stream?uid=$myUid"
                val request = Request.Builder()
                    .url(url)
                    .header("Authorization", authHeader())
                    .header("Accept", "text/event-stream")
                    .build()

                val call = sseClient.newCall(request)
                activeCall = call
                var activeResponse: okhttp3.Response? = null
                val cancelHandle = currentCoroutineContext().job.invokeOnCompletion(onCancelling = true) {
                    try { call.cancel() } catch (_: Throwable) {}
                    try { activeResponse?.close() } catch (_: Throwable) {}
                }

                try {
                    call.execute().use { resp ->
                        activeResponse = resp
                        if (!resp.isSuccessful) {
                            delay(1000)
                            return@use
                        }
                        val source = resp.body?.source() ?: return@use
                        while (currentCoroutineContext().isActive) {
                            val line = source.readUtf8Line() ?: break
                            if (line.startsWith("data:")) {
                                val jsonStr = line.removePrefix("data:").trim()
                                if (jsonStr.isNotEmpty()) {
                                    val state = RelayJson.coupleStateFromJson(JSONObject(jsonStr))
                                    emit(state)
                                }
                            }
                        }
                    }
                } finally {
                    activeResponse = null
                    cancelHandle.dispose()
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (!currentCoroutineContext().isActive) break
                delay(1000)
            } finally {
                try { activeCall?.cancel() } catch (_: Throwable) {}
            }
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun fetchCoupleSnapshot(coupleId: String, myUid: String): CoupleState? {
        val request = Request.Builder()
            .url("$baseUrl/api/couples/$coupleId?uid=$myUid")
            .header("Authorization", authHeader())
            .get()
            .build()
        return okHttpClient.newCall(request).execute().use { resp ->
            if (resp.isSuccessful) {
                val body = resp.body?.string() ?: return null
                RelayJson.coupleStateFromJson(JSONObject(body))
            } else null
        }
    }

    override suspend fun pushLocation(coupleId: String, uid: String, sample: LocationSample) = withContext(Dispatchers.IO) {
        if (isNtfy) {
            val cleanCode = coupleId.removePrefix("c_")
            val topic = ntfyTopic(cleanCode)
            val body = RelayJson.locationSampleToJson(sample).apply {
                put("action", "loc")
                put("uid", uid)
            }
            postNtfy(topic, cleanCode, body)
            return@withContext
        }

        val body = RelayJson.locationSampleToJson(sample).apply {
            put("uid", uid)
        }
        val request = Request.Builder()
            .url("$baseUrl/api/couples/$coupleId/location")
            .header("Authorization", authHeader())
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        okHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Push location failed: ${resp.code}")
            }
        }
    }

    override suspend fun setSharing(coupleId: String, uid: String, on: Boolean) = withContext(Dispatchers.IO) {
        if (isNtfy) {
            val cleanCode = coupleId.removePrefix("c_")
            val topic = ntfyTopic(cleanCode)
            val body = JSONObject().apply {
                put("action", "sharing")
                put("uid", uid)
                put("sharingOn", on)
            }
            postNtfy(topic, cleanCode, body)
            return@withContext
        }

        val body = JSONObject().apply {
            put("uid", uid)
            put("sharingOn", on)
        }
        val request = Request.Builder()
            .url("$baseUrl/api/couples/$coupleId/sharing")
            .header("Authorization", authHeader())
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        okHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Set sharing failed: ${resp.code}")
            }
        }
    }

    override suspend fun setRadius(coupleId: String, radiusM: Int) = withContext(Dispatchers.IO) {
        if (isNtfy) {
            val cleanCode = coupleId.removePrefix("c_")
            val topic = ntfyTopic(cleanCode)
            val body = JSONObject().apply {
                put("action", "radius")
                put("radiusM", radiusM)
            }
            postNtfy(topic, cleanCode, body)
            return@withContext
        }

        val body = JSONObject().apply {
            put("radiusM", radiusM)
        }
        val request = Request.Builder()
            .url("$baseUrl/api/couples/$coupleId/radius")
            .header("Authorization", authHeader())
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        okHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Set radius failed: ${resp.code}")
            }
        }
    }

    override suspend fun updateMe(coupleId: String, uid: String, name: String, colorIndex: Int) = withContext(Dispatchers.IO) {
        if (isNtfy) {
            val cleanCode = coupleId.removePrefix("c_")
            val topic = ntfyTopic(cleanCode)
            val body = JSONObject().apply {
                put("action", "profile")
                put("uid", uid)
                put("name", name)
                put("colorIndex", colorIndex)
            }
            postNtfy(topic, cleanCode, body)
            return@withContext
        }

        val body = JSONObject().apply {
            put("uid", uid)
            put("name", name)
            put("colorIndex", colorIndex)
        }
        val request = Request.Builder()
            .url("$baseUrl/api/couples/$coupleId/profile")
            .header("Authorization", authHeader())
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        okHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Update profile failed: ${resp.code}")
            }
        }
    }

    override suspend fun nudge(coupleId: String, uid: String) = withContext(Dispatchers.IO) {
        if (isNtfy) {
            val cleanCode = coupleId.removePrefix("c_")
            val topic = ntfyTopic(cleanCode)
            val body = JSONObject().apply {
                put("action", "nudge")
                put("uid", uid)
                put("ts", System.currentTimeMillis())
            }
            postNtfy(topic, cleanCode, body)
            return@withContext
        }

        val body = JSONObject().apply { put("uid", uid) }
        val request = Request.Builder()
            .url("$baseUrl/api/couples/$coupleId/nudge")
            .header("Authorization", authHeader())
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        okHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Send nudge failed: ${resp.code}")
            }
        }
    }

    companion object {
        private const val MAX_CACHED_TOPICS = 8
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val TEXT_MEDIA_TYPE = "text/plain; charset=utf-8".toMediaType()
    }
}
