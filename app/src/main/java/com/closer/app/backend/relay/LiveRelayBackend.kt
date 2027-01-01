package com.closer.app.backend.relay

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.closer.app.backend.Backend
import com.closer.app.backend.BackendLinkState
import com.closer.app.backend.MemberInit
import com.closer.app.backend.PairingException
import com.closer.app.backend.QueuedOfflineException
import com.closer.app.data.CoupleState
import com.closer.app.data.LocationSample
import com.closer.app.data.MemberProfile
import com.closer.app.data.NudgeType
import com.closer.app.data.SettingsStore
import com.closer.app.util.suspendRunCatching
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.Closeable
import java.io.IOException
import java.net.URI
import java.util.Collections
import java.util.LinkedHashMap
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Hardened network relay implementation of [Backend] supporting both public
 * E2E-encrypted ntfy.sh and self-hosted [RelayServer].
 *
 * Delegates topic folding to [NtfyState] and offline queueing to [RelayOutbox],
 * sharing one SSE streaming loop across both transports.
 */
class LiveRelayBackend(
    private val context: Context? = null,
    var explicitBaseUrl: String? = null,
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
) : Backend, Closeable {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val authMutex = Mutex()
    @Volatile private var dynamicBaseUrl: String? = null
    @Volatile private var cachedUid: String? = null
    @Volatile private var cachedToken: String? = null
    @Volatile private var _linkState: BackendLinkState = BackendLinkState.IDLE
    @Volatile private var networkWakeSignal: CompletableDeferred<Unit> = CompletableDeferred()
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val localUpdateSignals = MutableSharedFlow<String>(extraBufferCapacity = 32)
    private val lastMessageTimes = ConcurrentHashMap<String, Long>()
    private val stateMapLock = Any()
    private val ntfyStates = object : LinkedHashMap<String, NtfyState>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, NtfyState>?): Boolean {
            if (size > MAX_CACHED_TOPICS && eldest != null) {
                lastMessageTimes.remove(eldest.key)
                statePrefs?.edit()?.remove(stateKey(eldest.key))?.remove(cursorKey(eldest.key))?.apply()
                return true
            }
            return false
        }
    }

    private val prefs by lazy {
        context?.applicationContext?.getSharedPreferences("closer_relay_auth", Context.MODE_PRIVATE)
    }
    private val statePrefs by lazy {
        context?.applicationContext?.getSharedPreferences("closer_relay_state", Context.MODE_PRIVATE)
    }
    private val outbox by lazy {
        RelayOutbox(
            loadRaw = { statePrefs?.getString(OUTBOX_KEY, null) },
            saveRaw = { raw -> statePrefs?.edit()?.putString(OUTBOX_KEY, raw)?.apply() },
            maxItems = MAX_OUTBOX_ITEMS,
        )
    }

    override val linkState: BackendLinkState get() = _linkState
    override val pendingOutboxCount: Int get() = outbox.pendingCount

    val baseUrl: String
        get() {
            val explicit = explicitBaseUrl
            if (!explicit.isNullOrBlank()) return explicit.trimEnd('/')
            val dyn = dynamicBaseUrl
            if (!dyn.isNullOrBlank()) return dyn.trimEnd('/')
            return SettingsStore.DEFAULT_RELAY_URL.trimEnd('/')
        }

    private val isNtfy: Boolean
        get() = runCatching { URI(baseUrl).host }.getOrNull()
            ?.equals("ntfy.sh", ignoreCase = true) == true

    private val sseClient: OkHttpClient by lazy {
        okHttpClient.newBuilder().readTimeout(0, TimeUnit.SECONDS).build()
    }

    init {
        if (context != null) {
            val settings = SettingsStore(context)
            scope.launch { settings.relayUrl.collect { dynamicBaseUrl = it } }
            registerNetworkCallback(context.applicationContext)
        }
        // Touch lazy outbox once so pendingCount is accurate immediately.
        outbox.pendingCount
    }

    override fun close() {
        val cb = networkCallback
        networkCallback = null
        val ctx = context
        if (cb != null && ctx != null) {
            runCatching {
                val cm = ctx.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(cb)
            }
        }
        scope.cancel()
    }

    private fun registerNetworkCallback(appContext: Context) {
        runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val current = networkWakeSignal
                    if (!current.isCompleted) current.complete(Unit)
                }
            }
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        }
    }

    private fun isDeviceOnline(): Boolean {
        val appContext = context?.applicationContext ?: return true
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching true
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    private suspend fun backoffWait(attempt: Int, retryAfterMs: Long? = null) {
        val baseMs = retryAfterMs ?: run {
            val exp = (BASE_BACKOFF_MS * (1L shl attempt.coerceAtMost(5))).coerceAtMost(MAX_BACKOFF_MS)
            exp + Random.nextLong(0L, (exp / 4L).coerceAtLeast(1L))
        }
        val waitMs = baseMs.coerceIn(BASE_BACKOFF_MS, MAX_RETRY_AFTER_MS)
        val signal = CompletableDeferred<Unit>()
        networkWakeSignal = signal
        withTimeoutOrNull(waitMs) { signal.await() }
    }

    // ---- ntfy helpers ----

    private fun ntfyTopic(code: String): String = RelayCrypto.topicFor(code)
    private fun cursorKey(topic: String): String = "cursor_$topic"
    private fun stateKey(topic: String): String = "state_$topic"
    private fun resumeCursor(topic: String): String = lastMessageTimes[topic]?.let { (it - 1).toString() } ?: "all"

    private fun ntfyEnvelope(code: String, topic: String, payload: JSONObject): JSONObject =
        JSONObject().put("v", 2).put("d", RelayCrypto.encrypt(payload.toString(), code, topic))

    private fun decodeNtfyPayload(raw: String, code: String, topic: String): JSONObject? {
        val outer = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        if (outer.optInt("v", 0) != 2) return null
        val sealed = outer.optString("d").takeIf(String::isNotEmpty) ?: return null
        return RelayCrypto.decrypt(sealed, code, topic)?.let { runCatching { JSONObject(it) }.getOrNull() }
    }

    private fun postNtfy(topic: String, code: String, payload: JSONObject) {
        val body = ntfyEnvelope(code, topic, payload)
        val request = Request.Builder()
            .url("$baseUrl/$topic")
            .post(body.toString().toRequestBody(TEXT_MEDIA_TYPE))
            .build()
        okHttpClient.newCall(request).execute().use { resp ->
            if (resp.code == 429) {
                val retrySec = resp.header("Retry-After")?.toLongOrNull() ?: 15L
                _linkState = BackendLinkState.RATE_LIMITED
                throw RelayRateLimitException((retrySec * 1000L).coerceIn(2_000L, MAX_RETRY_AFTER_MS))
            }
            if (!resp.isSuccessful) throw IOException("Network error: ${resp.code} on $topic")
        }
    }

    private fun pollNtfyMessages(
        topic: String,
        code: String,
        since: String = "all",
        trackLast: Boolean = false,
    ): List<JSONObject> {
        val request = Request.Builder().url("$baseUrl/$topic/json?poll=1&since=$since").get().build()
        val list = mutableListOf<JSONObject>()
        var newest = 0L
        runCatching {
            okHttpClient.newCall(request).execute().use { resp ->
                if (resp.code == 429) {
                    _linkState = BackendLinkState.RATE_LIMITED
                    return emptyList()
                }
                if (!resp.isSuccessful) return emptyList()
                val source = resp.body?.source() ?: return emptyList()
                while (true) {
                    val line = source.readUtf8Line() ?: break
                    val obj = runCatching { JSONObject(line) }.getOrNull() ?: continue
                    if (obj.optString("event") == "message") {
                        val t = obj.optLong("time", 0L)
                        if (t > newest) newest = t
                        decodeNtfyPayload(obj.optString("message"), code, topic)?.let(list::add)
                    }
                }
            }
        }
        if (trackLast && newest > 0L) mergeMessageTime(topic, newest)
        return list
    }

    private fun mergeMessageTime(topic: String, timeSec: Long) {
        lastMessageTimes.merge(topic, timeSec, ::maxOf)
        statePrefs?.edit()?.putLong(cursorKey(topic), timeSec)?.apply()
    }

    private fun stateFor(topic: String, code: String): NtfyState = synchronized(stateMapLock) {
        ntfyStates[topic]?.let { return it }
        val restored = statePrefs?.getString(stateKey(topic), null)
            ?.let { raw -> runCatching { NtfyState.fromJson(code, JSONObject(raw)) }.getOrNull() }
        val state = restored ?: NtfyState(code)
        ntfyStates[topic] = state
        if (!lastMessageTimes.containsKey(topic)) {
            val cursor = statePrefs?.getLong(cursorKey(topic), 0L) ?: 0L
            if (cursor > 0L) lastMessageTimes[topic] = cursor
        }
        return state
    }

    private fun persistState(topic: String, state: NtfyState) {
        statePrefs?.edit()?.putString(stateKey(topic), state.toJson().toString())?.apply()
    }

    private fun evictTopic(topic: String) {
        synchronized(stateMapLock) { ntfyStates.remove(topic) }
        lastMessageTimes.remove(topic)
        statePrefs?.edit()?.remove(stateKey(topic))?.remove(cursorKey(topic))?.apply()
    }

    private fun optimisticApply(topic: String, code: String, body: JSONObject) {
        val state = stateFor(topic, code)
        state.apply(body)
        persistState(topic, state)
        localUpdateSignals.tryEmit(topic)
    }

    // ---- Shared HTTP / outbox ----

    private suspend fun postRelay(path: String, body: JSONObject) {
        val request = Request.Builder()
            .url("$baseUrl$path")
            .header("Authorization", authHeader())
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        okHttpClient.newCall(request).execute().use { resp ->
            if (resp.code == 429) {
                val retrySec = resp.header("Retry-After")?.toLongOrNull() ?: 15L
                _linkState = BackendLinkState.RATE_LIMITED
                throw RelayRateLimitException((retrySec * 1000L).coerceIn(2_000L, MAX_RETRY_AFTER_MS))
            }
            if (!resp.isSuccessful) throw IOException("Relay error ${resp.code} on $path")
        }
    }

    private suspend fun sendWrite(
        coupleId: String,
        kind: String,
        ntfyPayload: JSONObject,
        relayPath: String,
        relayPayload: JSONObject,
        queuedMessage: String,
    ): Unit = withContext(Dispatchers.IO) {
        if (isNtfy) {
            val cleanCode = coupleId.removePrefix("c_")
            val topic = ntfyTopic(cleanCode)
            optimisticApply(topic, cleanCode, ntfyPayload)
            try {
                postNtfy(topic, cleanCode, ntfyPayload)
            } catch (e: IOException) {
                outbox.enqueue(coupleId, kind, ntfyPayload)
                throw QueuedOfflineException(queuedMessage, e)
            }
            return@withContext
        }
        try {
            postRelay(relayPath, relayPayload)
        } catch (e: IOException) {
            outbox.enqueue(coupleId, kind, relayPayload)
            throw e
        }
    }

    override suspend fun flushOutbox(coupleId: String, uid: String) = withContext(Dispatchers.IO) {
        outbox.flush { targetCouple, kind, payload ->
            when {
                isNtfy -> {
                    val code = targetCouple.removePrefix("c_")
                    postNtfy(ntfyTopic(code), code, payload)
                }
                kind == "loc" -> postRelay("/api/couples/$targetCouple/location", payload)
                kind == "sharing" -> postRelay("/api/couples/$targetCouple/sharing", payload)
                kind == "radius" -> postRelay("/api/couples/$targetCouple/radius", payload)
                kind == "profile" -> postRelay("/api/couples/$targetCouple/profile", payload)
                kind == "nudge" -> postRelay("/api/couples/$targetCouple/nudge", payload)
            }
        }
        Unit
    }

    // ---- Auth & pairing ----

    override suspend fun ensureAuth(): String = authMutex.withLock {
        withContext(Dispatchers.IO) {
            cachedUid?.let { uid -> if (isNtfy || cachedToken != null) return@withContext uid }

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

            val auth = try {
                val request = Request.Builder().url("$baseUrl/api/auth").post("{}".toRequestBody(JSON_MEDIA_TYPE)).build()
                okHttpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val j = JSONObject(resp.body?.string() ?: "{}")
                    val u = j.optString("uid")
                    val t = j.optString("token")
                    if (u.isNotEmpty() && t.isNotEmpty()) u to t else null
                }
            } catch (_: IOException) {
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
                me.avatarId?.takeIf(String::isNotBlank)?.let { put("avatarId", it) }
                put("createdAt", System.currentTimeMillis())
            }
            postNtfy(topic, code, body)
            val state = stateFor(topic, code)
            state.apply(body)
            persistState(topic, state)
            return@withContext CoupleState(
                coupleId = coupleId,
                code = code,
                radiusM = 200,
                me = MemberProfile(uid = uid, name = me.name, colorIndex = me.colorIndex, avatarId = me.avatarId),
                partner = null,
            )
        }

        val body = JSONObject().apply {
            put("uid", uid)
            put("name", me.name)
            put("colorIndex", me.colorIndex)
            me.avatarId?.takeIf(String::isNotBlank)?.let { put("avatarId", it) }
        }
        val request = Request.Builder()
            .url("$baseUrl/api/couples")
            .header("Authorization", authHeader())
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        okHttpClient.newCall(request).execute().use { resp ->
            val respStr = resp.body?.string() ?: ""
            if (!resp.isSuccessful) throw PairingException("Failed to create couple: ${resp.code} $respStr")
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

            val creatorUid = createMsg.optString("uid")
            val otherJoiner = messages.firstOrNull {
                it.optString("action") == "join" && it.optString("uid") != creatorUid && it.optString("uid") != uid
            }
            if (otherJoiner != null) throw PairingException("That couple already has two members")

            val coupleId = "c_$cleanCode"
            val joinBody = JSONObject().apply {
                put("action", "join")
                put("coupleId", coupleId)
                put("code", cleanCode)
                put("uid", uid)
                put("name", me.name)
                put("colorIndex", me.colorIndex)
                me.avatarId?.takeIf(String::isNotBlank)?.let { put("avatarId", it) }
            }
            postNtfy(topic, cleanCode, joinBody)

            val state = stateFor(topic, cleanCode)
            messages.forEach(state::apply)
            state.apply(joinBody)
            persistState(topic, state)

            return@withContext CoupleState(
                coupleId = coupleId,
                code = cleanCode,
                radiusM = createMsg.optInt("radiusM", 200),
                me = MemberProfile(uid = uid, name = me.name, colorIndex = me.colorIndex, avatarId = me.avatarId),
                partner = MemberProfile(
                    uid = creatorUid,
                    name = createMsg.optString("name"),
                    colorIndex = createMsg.optInt("colorIndex"),
                    avatarId = createMsg.optString("avatarId").takeIf(String::isNotBlank),
                ),
            )
        }

        val body = JSONObject().apply {
            put("code", cleanCode)
            put("uid", uid)
            put("name", me.name)
            put("colorIndex", me.colorIndex)
            me.avatarId?.takeIf(String::isNotBlank)?.let { put("avatarId", it) }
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

    // ---- Shared SSE streaming ----

    override fun observeCouple(coupleId: String, myUid: String): Flow<CoupleState?> =
        if (isNtfy) {
            channelFlow {
                val cleanCode = coupleId.removePrefix("c_")
                val topic = ntfyTopic(cleanCode)
                val state = stateFor(topic, cleanCode)

                val localJob = launch {
                    localUpdateSignals.collect { changedTopic ->
                        if (changedTopic == topic) state.build(coupleId, myUid)?.let { send(it) }
                    }
                }
                try {
                    _linkState = if (isDeviceOnline()) BackendLinkState.CONNECTING else BackendLinkState.OFFLINE
                    suspendRunCatching {
                        pollNtfyMessages(topic, cleanCode, resumeCursor(topic), trackLast = true).forEach(state::apply)
                        persistState(topic, state)
                    }
                    state.build(coupleId, myUid)?.let { send(it) }
                    if (!currentCoroutineContext().isActive) return@channelFlow

                    streamSse(
                        coupleId = coupleId,
                        myUid = myUid,
                        buildRequest = {
                            Request.Builder()
                                .url("$baseUrl/$topic/sse?since=${resumeCursor(topic)}")
                                .header("Accept", "text/event-stream")
                                .build()
                        },
                        onData = { data ->
                            val ntfyObj = runCatching { JSONObject(data) }.getOrNull() ?: return@streamSse
                            if (ntfyObj.optString("event") != "message") return@streamSse
                            ntfyObj.optLong("time", 0L).takeIf { it > 0L }?.let { mergeMessageTime(topic, it) }
                            val payloadObj = decodeNtfyPayload(ntfyObj.optString("message"), cleanCode, topic) ?: return@streamSse
                            state.apply(payloadObj)
                            persistState(topic, state)
                            state.build(coupleId, myUid)?.let { send(it) }
                        },
                    )
                } finally {
                    localJob.cancel()
                }
            }.flowOn(Dispatchers.IO)
        } else {
            flow {
                _linkState = BackendLinkState.CONNECTING
                suspendRunCatching { fetchCoupleSnapshot(coupleId, myUid) }.getOrNull()?.let { emit(it) }
                if (!currentCoroutineContext().isActive) return@flow

                streamSse(
                    coupleId = coupleId,
                    myUid = myUid,
                    buildRequest = {
                        Request.Builder()
                            .url("$baseUrl/api/couples/$coupleId/stream?uid=$myUid")
                            .header("Authorization", authHeader())
                            .header("Accept", "text/event-stream")
                            .build()
                    },
                    onData = { data ->
                        emit(RelayJson.coupleStateFromJson(JSONObject(data)))
                    },
                )
            }.flowOn(Dispatchers.IO)
        }

    @OptIn(kotlinx.coroutines.InternalCoroutinesApi::class)
    private suspend fun streamSse(
        coupleId: String,
        myUid: String,
        buildRequest: suspend () -> Request,
        onData: suspend (String) -> Unit,
    ) {
        var attempt = 0
        while (currentCoroutineContext().isActive) {
            if (!isDeviceOnline()) {
                _linkState = BackendLinkState.OFFLINE
                backoffWait(attempt++)
                continue
            }
            var activeCall: okhttp3.Call? = null
            var retryAfterMs: Long? = null
            try {
                val call = sseClient.newCall(buildRequest())
                activeCall = call
                var activeResponse: okhttp3.Response? = null
                val cancelHandle = currentCoroutineContext().job.invokeOnCompletion(onCancelling = true) {
                    runCatching { call.cancel() }
                    runCatching { activeResponse?.close() }
                }
                try {
                    call.execute().use { resp ->
                        activeResponse = resp
                        if (resp.code == 429) {
                            val sec = resp.header("Retry-After")?.toLongOrNull() ?: 15L
                            retryAfterMs = (sec * 1000L).coerceIn(2_000L, MAX_RETRY_AFTER_MS)
                            _linkState = BackendLinkState.RATE_LIMITED
                            return@use
                        }
                        if (!resp.isSuccessful) {
                            _linkState = BackendLinkState.RECONNECTING
                            return@use
                        }
                        attempt = 0
                        _linkState = BackendLinkState.CONNECTED
                        scope.launch { suspendRunCatching { flushOutbox(coupleId, myUid) } }
                        val source = resp.body?.source() ?: return@use
                        while (currentCoroutineContext().isActive) {
                            val line = source.readUtf8Line() ?: break
                            if (line.startsWith("data:")) {
                                val data = line.removePrefix("data:").trim()
                                if (data.isNotEmpty()) onData(data)
                            }
                        }
                    }
                } finally {
                    activeResponse = null
                    cancelHandle.dispose()
                }
                if (!currentCoroutineContext().isActive) break
                if (retryAfterMs == null) _linkState = BackendLinkState.RECONNECTING
                backoffWait(attempt++, retryAfterMs)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                if (!currentCoroutineContext().isActive) break
                _linkState = if (isDeviceOnline()) BackendLinkState.RECONNECTING else BackendLinkState.OFFLINE
                backoffWait(attempt++)
            } finally {
                runCatching { activeCall?.cancel() }
            }
        }
    }

    private suspend fun fetchCoupleSnapshot(coupleId: String, myUid: String): CoupleState? {
        val request = Request.Builder()
            .url("$baseUrl/api/couples/$coupleId?uid=$myUid")
            .header("Authorization", authHeader())
            .get()
            .build()
        return okHttpClient.newCall(request).execute().use { resp ->
            if (resp.isSuccessful) resp.body?.string()?.let { RelayJson.coupleStateFromJson(JSONObject(it)) } else null
        }
    }

    // ---- Writes ----

    override suspend fun pushLocation(coupleId: String, uid: String, sample: LocationSample) =
        sendWrite(
            coupleId = coupleId,
            kind = "loc",
            ntfyPayload = RelayJson.locationSampleToJson(sample).put("action", "loc").put("uid", uid).put("updatedAtMs", sample.timestampMs),
            relayPath = "/api/couples/$coupleId/location",
            relayPayload = RelayJson.locationSampleToJson(sample).put("uid", uid),
            queuedMessage = "Location queued — will sync when online",
        )

    override suspend fun setSharing(coupleId: String, uid: String, on: Boolean) {
        val now = System.currentTimeMillis()
        sendWrite(
            coupleId = coupleId,
            kind = "sharing",
            ntfyPayload = JSONObject().put("action", "sharing").put("uid", uid).put("sharingOn", on).put("updatedAtMs", now),
            relayPath = "/api/couples/$coupleId/sharing",
            relayPayload = JSONObject().put("uid", uid).put("sharingOn", on),
            queuedMessage = "Saved — will sync when online",
        )
    }

    override suspend fun setRadius(coupleId: String, radiusM: Int) {
        val now = System.currentTimeMillis()
        sendWrite(
            coupleId = coupleId,
            kind = "radius",
            ntfyPayload = JSONObject().apply {
                put("action", "radius")
                cachedUid?.let { put("uid", it) }
                put("radiusM", radiusM)
                put("updatedAtMs", now)
            },
            relayPath = "/api/couples/$coupleId/radius",
            relayPayload = JSONObject().put("radiusM", radiusM),
            queuedMessage = "Radius saved — will sync when online",
        )
    }

    override suspend fun updateMe(coupleId: String, uid: String, name: String, colorIndex: Int) =
        updateMe(coupleId, uid, name, colorIndex, avatarId = null)

    override suspend fun updateMe(coupleId: String, uid: String, name: String, colorIndex: Int, avatarId: String?) {
        val now = System.currentTimeMillis()
        val relayPayload = JSONObject()
            .put("uid", uid)
            .put("name", name)
            .put("colorIndex", colorIndex)
            .put("avatarId", avatarId ?: "")
        val ntfyPayload = JSONObject(relayPayload.toString())
            .put("action", "profile")
            .put("updatedAtMs", now)
        sendWrite(
            coupleId = coupleId,
            kind = "profile",
            ntfyPayload = ntfyPayload,
            relayPath = "/api/couples/$coupleId/profile",
            relayPayload = relayPayload,
            queuedMessage = "Profile saved — will sync when online",
        )
    }

    override suspend fun nudge(coupleId: String, uid: String) = nudge(coupleId, uid, NudgeType.MISS_YOU)

    override suspend fun nudge(coupleId: String, uid: String, type: NudgeType) {
        val now = System.currentTimeMillis()
        sendWrite(
            coupleId = coupleId,
            kind = "nudge",
            ntfyPayload = JSONObject()
                .put("action", "nudge")
                .put("uid", uid)
                .put("ts", now)
                .put("nudgeAtMs", now)
                .put("nudgeType", type.id),
            relayPath = "/api/couples/$coupleId/nudge",
            relayPayload = JSONObject().put("uid", uid).put("nudgeType", type.id),
            queuedMessage = "Nudge queued — will send when online",
        )
    }

    override suspend fun unpair(coupleId: String, uid: String): Unit = withContext(Dispatchers.IO) {
        if (isNtfy) {
            val cleanCode = coupleId.removePrefix("c_")
            val topic = ntfyTopic(cleanCode)
            suspendRunCatching {
                postNtfy(
                    topic,
                    cleanCode,
                    JSONObject().put("action", "unpair").put("uid", uid).put("updatedAtMs", System.currentTimeMillis()),
                )
            }
            evictTopic(topic)
            return@withContext
        }
        suspendRunCatching { postRelay("/api/couples/$coupleId/unpair", JSONObject().put("uid", uid)) }
        Unit
    }

    override suspend fun deleteUserData(coupleId: String?, uid: String) {
        if (!coupleId.isNullOrBlank()) unpair(coupleId, uid)
        outbox.clear()
        prefs?.edit()?.clear()?.apply()
        cachedUid = null
        cachedToken = null
    }

    companion object {
        private const val OUTBOX_KEY = "pending_outbox"
        private const val MAX_CACHED_TOPICS = 8
        private const val MAX_OUTBOX_ITEMS = 12
        private const val BASE_BACKOFF_MS = 1_000L
        private const val MAX_BACKOFF_MS = 30_000L
        private const val MAX_RETRY_AFTER_MS = 120_000L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val TEXT_MEDIA_TYPE = "text/plain; charset=utf-8".toMediaType()
    }
}
