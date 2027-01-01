package com.closer.app.backend.relay

import com.closer.app.data.CoupleState
import com.closer.app.data.GeoPoint
import com.closer.app.data.LocationSample
import com.closer.app.data.MemberProfile
import com.closer.app.data.NudgeType
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore

/**
 * Lightweight, robust, standalone HTTP + SSE Relay Server.
 * Supports pairing two devices over the network and real-time state broadcast.
 *
 * Every couple endpoint requires a bearer token issued by POST /api/auth; the
 * caller's uid comes from that token, never from the request body. Request
 * bodies, header lines, and concurrent connections are bounded.
 */
class RelayServer(
    val requestedPort: Int = 8765,
    private val codeExpiryMs: Long = CODE_EXPIRY_MS,
) : Closeable {

    private var serverSocket: ServerSocket? = null
    @Volatile private var running = false
    private val executor = Executors.newCachedThreadPool()
    private val connectionSlots = Semaphore(MAX_CONNECTIONS)
    private val secureRandom = SecureRandom()
    private var acceptThread: Thread? = null

    // token -> uid, issued by /api/auth
    private val tokens = ConcurrentHashMap<String, String>()

    val localPort: Int
        get() = serverSocket?.localPort ?: requestedPort

    val baseUrl: String
        get() = "http://127.0.0.1:$localPort"

    // In-memory state
    private val couplesById = ConcurrentHashMap<String, ServerCouple>()
    private val coupleIdByCode = ConcurrentHashMap<String, String>()

    data class ServerMember(
        val uid: String,
        var name: String,
        var colorIndex: Int,
        var sharingOn: Boolean = true,
        var lastLocation: LocationSample? = null,
        var batteryPct: Int? = null,
        var isCharging: Boolean? = null,
        var nudgeAtMs: Long? = null,
        var avatarId: String? = null,
        var lastNudgeType: NudgeType? = null,
    )

    data class ServerCouple(
        val coupleId: String,
        val code: String,
        var radiusM: Int = 200,
        val creatorUid: String,
        val createdAtMs: Long = System.currentTimeMillis(),
        val members: MutableMap<String, ServerMember> = ConcurrentHashMap(),
        val listeners: MutableList<StreamListener> = CopyOnWriteArrayList(),
    )

    data class StreamListener(
        val uid: String,
        val output: OutputStream,
        val socket: Socket,
    )

    @Synchronized
    fun start() {
        if (running) return
        val ss = ServerSocket(requestedPort)
        serverSocket = ss
        running = true

        acceptThread = Thread({
            while (running && !ss.isClosed) {
                try {
                    val clientSocket = ss.accept()
                    if (!connectionSlots.tryAcquire()) {
                        try { clientSocket.close() } catch (_: Exception) {}
                        continue
                    }
                    clientSocket.tcpNoDelay = true
                    executor.execute {
                        try { handleConnection(clientSocket) } finally { connectionSlots.release() }
                    }
                } catch (_: SocketException) {
                    if (!running) break
                } catch (_: Exception) {
                }
            }
        }, "RelayServer-Accept").apply {
            isDaemon = true
            start()
        }
    }

    @Synchronized
    fun stop() {
        if (!running) return
        running = false
        try {
            serverSocket?.close()
        } catch (_: Exception) {}

        for (couple in couplesById.values) {
            for (listener in couple.listeners) {
                try {
                    listener.socket.close()
                } catch (_: Exception) {}
            }
            couple.listeners.clear()
        }

        executor.shutdownNow()
        tokens.clear()
        acceptThread?.interrupt()
        serverSocket = null
    }

    override fun close() = stop()

    private fun authenticate(headers: Map<String, String>): String? {
        val raw = headers["authorization"] ?: return null
        if (!raw.startsWith("Bearer ", ignoreCase = true)) return null
        val token = raw.substring("Bearer ".length).trim()
        if (token.isEmpty()) return null
        return tokens[token]
    }

    private fun newToken(): String {
        val bytes = ByteArray(32).also { secureRandom.nextBytes(it) }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun handleConnection(socket: Socket) {
        var keepConnectionOpen = false
        var outputStream: BufferedOutputStream? = null
        try {
            socket.soTimeout = REQUEST_TIMEOUT_MS
            val input = BufferedInputStream(socket.getInputStream())
            val output = BufferedOutputStream(socket.getOutputStream())
            outputStream = output

            val requestLine = readLineFromStream(input) ?: run {
                socket.close()
                return
            }

            val headerLines = mutableListOf<String>()
            while (true) {
                val line = readLineFromStream(input) ?: break
                if (line.isEmpty()) break
                if (headerLines.size >= MAX_HEADERS) throw IOException("Too many headers")
                headerLines.add(line)
            }

            val headers = mutableMapOf<String, String>()
            for (h in headerLines) {
                val idx = h.indexOf(':')
                if (idx > 0) {
                    headers[h.substring(0, idx).trim().lowercase()] = h.substring(idx + 1).trim()
                }
            }

            val contentLength = headers["content-length"]?.toLongOrNull() ?: 0L
            if (contentLength < 0 || contentLength > MAX_BODY_BYTES) {
                sendResponse(output, 413, "Payload Too Large", body = """{"error":"Request body too large"}""")
                return
            }
            val bodyBytes = if (contentLength > 0L) {
                val buf = ByteArray(contentLength.toInt())
                var readTotal = 0
                while (readTotal < buf.size) {
                    val count = input.read(buf, readTotal, buf.size - readTotal)
                    if (count == -1) break
                    readTotal += count
                }
                if (readTotal < buf.size) buf.copyOf(readTotal) else buf
            } else ByteArray(0)
            val bodyString = String(bodyBytes, Charsets.UTF_8)

            val parts = requestLine.split(" ")
            if (parts.size < 2) {
                socket.close()
                return
            }

            val method = parts[0].uppercase()
            val uriParts = parts[1].split("?", limit = 2)
            val path = uriParts[0]
            val authUid = authenticate(headers)

            if (method == "OPTIONS") {
                sendResponse(output, 200, "OK", body = "")
                return
            }

            // Route handling
            when {
                // Health
                path == "/api/health" && method == "GET" -> {
                    sendResponse(output, 200, "OK", body = """{"status":"ok"}""")
                }

                // Auth
                (path == "/api/auth" && (method == "POST" || method == "GET")) -> {
                    val uid = "user-" + UUID.randomUUID().toString().take(12)
                    val token = newToken()
                    tokens[token] = uid
                    sendResponse(output, 200, "OK", body = JSONObject().put("uid", uid).put("token", token).toString())
                }

                // Create couple
                path == "/api/couples" && method == "POST" -> {
                    val uid = authUid
                    if (uid == null) {
                        sendResponse(output, 401, "Unauthorized", body = """{"error":"Unauthorized"}""")
                        return
                    }
                    val bodyJson = try {
                        if (bodyString.isNotBlank()) JSONObject(bodyString) else JSONObject()
                    } catch (_: JSONException) {
                        sendResponse(output, 400, "Bad Request", body = """{"error":"Invalid JSON"}""")
                        return
                    }
                    val name = bodyJson.optString("name", "User")
                    val colorIndex = bodyJson.optInt("colorIndex", 0)
                    val avatarId = if (bodyJson.isNull("avatarId")) null else bodyJson.optString("avatarId").takeIf(String::isNotBlank)

                    val coupleId = "cpl-" + UUID.randomUUID().toString().take(12)
                    var code = CodeGenerator.generate().trim().uppercase()
                    while (coupleIdByCode.containsKey(code)) {
                        code = CodeGenerator.generate().trim().uppercase()
                    }

                    val member = ServerMember(uid = uid, name = name, colorIndex = colorIndex, avatarId = avatarId)
                    val couple = ServerCouple(
                        coupleId = coupleId,
                        code = code,
                        radiusM = 200,
                        creatorUid = uid,
                    )
                    couple.members[uid] = member
                    couplesById[coupleId] = couple
                    coupleIdByCode[code] = coupleId

                    val resp = toCoupleStateJson(couple, uid)
                    sendResponse(output, 201, "Created", body = resp.toString())
                }

                // Join couple
                path == "/api/couples/join" && method == "POST" -> {
                    val uid = authUid
                    if (uid == null) {
                        sendResponse(output, 401, "Unauthorized", body = """{"error":"Unauthorized"}""")
                        return
                    }
                    val bodyJson = try {
                        JSONObject(bodyString)
                    } catch (_: JSONException) {
                        sendResponse(output, 400, "Bad Request", body = """{"error":"Invalid JSON"}""")
                        return
                    }
                    val code = bodyJson.optString("code").trim().uppercase()
                    if (code.isEmpty()) {
                        sendResponse(output, 400, "Bad Request", body = """{"error":"Code not found. Please check and try again."}""")
                        return
                    }
                    val name = bodyJson.optString("name", "Partner")
                    val colorIndex = bodyJson.optInt("colorIndex", 5)
                    val avatarId = if (bodyJson.isNull("avatarId")) null else bodyJson.optString("avatarId").takeIf(String::isNotBlank)

                    val coupleId = coupleIdByCode[code]
                    if (coupleId == null) {
                        sendResponse(output, 404, "Not Found", body = """{"error":"Code not found. Please check and try again."}""")
                        return
                    }

                    val couple = couplesById[coupleId]
                    if (couple == null) {
                        sendResponse(output, 404, "Not Found", body = """{"error":"Couple not found."}""")
                        return
                    }

                    synchronized(couple) {
                        val isExistingMember = couple.members.containsKey(uid)
                        // Same 24 h code expiry as the ntfy and Firebase backends (only for new joins).
                        if (!isExistingMember && System.currentTimeMillis() - couple.createdAtMs > codeExpiryMs) {
                            sendResponse(output, 400, "Bad Request", body = """{"error":"This pairing code has expired. Ask your partner to create a new couple."}""")
                            return
                        }
                        if (!isExistingMember && couple.members.size >= 2) {
                            sendResponse(output, 400, "Bad Request", body = """{"error":"This couple already has two members."}""")
                            return
                        }
                        val existing = couple.members[uid]
                        if (existing != null) {
                            existing.name = name
                            existing.colorIndex = colorIndex
                            if (avatarId != null || bodyJson.has("avatarId")) existing.avatarId = avatarId
                        } else {
                            couple.members[uid] = ServerMember(uid = uid, name = name, colorIndex = colorIndex, avatarId = avatarId)
                        }
                    }

                    broadcastUpdate(couple)
                    val resp = toCoupleStateJson(couple, uid)
                    sendResponse(output, 200, "OK", body = resp.toString())
                }

                // Stream couple events (SSE)
                path.matches(Regex("""^/api/couples/[^/]+/stream$""")) && method == "GET" -> {
                    val uid = authUid
                    if (uid == null) {
                        sendResponse(output, 401, "Unauthorized", body = """{"error":"Unauthorized"}""")
                        return
                    }
                    val coupleId = path.substringAfter("/api/couples/").substringBefore("/stream")
                    val couple = couplesById[coupleId]
                    if (couple == null) {
                        sendResponse(output, 404, "Not Found", body = """{"error":"Couple not found"}""")
                        return
                    }
                    if (!couple.members.containsKey(uid)) {
                        sendResponse(output, 403, "Forbidden", body = """{"error":"Not a member of this couple"}""")
                        return
                    }

                    // SSE connection response headers
                    val header = buildString {
                        append("HTTP/1.1 200 OK\r\n")
                        append("Content-Type: text/event-stream; charset=utf-8\r\n")
                        append("Cache-Control: no-cache\r\n")
                        append("Connection: keep-alive\r\n")
                        append("Access-Control-Allow-Origin: *\r\n")
                        append("\r\n")
                    }
                    output.write(header.toByteArray(Charsets.UTF_8))
                    output.flush()

                    val listener = StreamListener(uid = uid, output = output, socket = socket)
                    synchronized(couple) {
                        couple.listeners.add(listener)
                        // Lock order: couple -> listener.output (matches broadcastUpdate).
                        synchronized(listener.output) {
                            val initialJson = toCoupleStateJson(couple, uid)
                                ?: return@synchronized
                            val initPayload = "data: $initialJson\n\n".toByteArray(Charsets.UTF_8)
                            listener.output.write(initPayload)
                            listener.output.flush()
                        }
                    }
                    keepConnectionOpen = true
                    socket.soTimeout = 0 // streams are long-lived; no idle read timeout

                    try {
                        val buf = ByteArray(64)
                        while (running && !socket.isClosed) {
                            val r = input.read(buf)
                            if (r == -1) break
                        }
                    } catch (_: Exception) {
                    } finally {
                        couple.listeners.remove(listener)
                        try { socket.close() } catch (_: Exception) {}
                    }
                }

                // Get single couple state snapshot
                path.matches(Regex("""^/api/couples/[^/]+$""")) && method == "GET" -> {
                    val uid = authUid
                    if (uid == null) {
                        sendResponse(output, 401, "Unauthorized", body = """{"error":"Unauthorized"}""")
                        return
                    }
                    val coupleId = path.substringAfter("/api/couples/")
                    val couple = couplesById[coupleId]
                    if (couple == null) {
                        sendResponse(output, 404, "Not Found", body = """{"error":"Couple not found"}""")
                        return
                    }
                    if (!couple.members.containsKey(uid)) {
                        sendResponse(output, 403, "Forbidden", body = """{"error":"Not a member of this couple"}""")
                        return
                    }
                    val resp = toCoupleStateJson(couple, uid)
                    sendResponse(output, 200, "OK", body = resp.toString())
                }

                // Push location
                path.matches(Regex("""^/api/couples/[^/]+/location$""")) && method == "POST" -> {
                    val uid = authUid
                    if (uid == null) {
                        sendResponse(output, 401, "Unauthorized", body = """{"error":"Unauthorized"}""")
                        return
                    }
                    val coupleId = path.substringAfter("/api/couples/").substringBefore("/location")
                    val couple = couplesById[coupleId]
                    if (couple == null) {
                        sendResponse(output, 404, "Not Found", body = """{"error":"Couple not found"}""")
                        return
                    }
                    val bodyJson = try {
                        JSONObject(bodyString)
                    } catch (_: JSONException) {
                        sendResponse(output, 400, "Bad Request", body = """{"error":"Invalid JSON"}""")
                        return
                    }
                    val sample = try {
                        RelayJson.locationSampleFromJson(bodyJson)
                    } catch (_: Exception) {
                        sendResponse(output, 400, "Bad Request", body = """{"error":"Invalid JSON"}""")
                        return
                    }
                    if (!couple.members.containsKey(uid)) {
                        sendResponse(output, 403, "Forbidden", body = """{"error":"Not a member of this couple"}""")
                        return
                    }

                    synchronized(couple) {
                        val member = couple.members[uid]
                        if (member != null) {
                            val prevTs = member.lastLocation?.timestampMs ?: 0L
                            if (sample.timestampMs >= prevTs) {
                                member.lastLocation = sample
                                if (sample.batteryPct != null) {
                                    member.batteryPct = sample.batteryPct
                                } else if (bodyJson.has("batteryPct") && !bodyJson.isNull("batteryPct")) {
                                    member.batteryPct = bodyJson.optInt("batteryPct")
                                } else if (bodyJson.has("battery") && !bodyJson.isNull("battery")) {
                                    member.batteryPct = bodyJson.optInt("battery")
                                }
                                if (sample.isCharging != null) {
                                    member.isCharging = sample.isCharging
                                } else if (bodyJson.has("isCharging") && !bodyJson.isNull("isCharging")) {
                                    member.isCharging = bodyJson.optBoolean("isCharging")
                                }
                            }
                        }
                    }
                    broadcastUpdate(couple)
                    sendResponse(output, 200, "OK", body = """{"status":"ok"}""")
                }

                // Set sharing
                path.matches(Regex("""^/api/couples/[^/]+/sharing$""")) && method == "POST" -> {
                    val uid = authUid
                    if (uid == null) {
                        sendResponse(output, 401, "Unauthorized", body = """{"error":"Unauthorized"}""")
                        return
                    }
                    val coupleId = path.substringAfter("/api/couples/").substringBefore("/sharing")
                    val couple = couplesById[coupleId]
                    if (couple == null) {
                        sendResponse(output, 404, "Not Found", body = """{"error":"Couple not found"}""")
                        return
                    }
                    val bodyJson = try {
                        JSONObject(bodyString)
                    } catch (_: JSONException) {
                        sendResponse(output, 400, "Bad Request", body = """{"error":"Invalid JSON"}""")
                        return
                    }
                    if (!couple.members.containsKey(uid)) {
                        sendResponse(output, 403, "Forbidden", body = """{"error":"Not a member of this couple"}""")
                        return
                    }
                    val on = bodyJson.optBoolean("sharingOn", true)

                    synchronized(couple) {
                        couple.members[uid]?.sharingOn = on
                    }
                    broadcastUpdate(couple)
                    sendResponse(output, 200, "OK", body = """{"status":"ok"}""")
                }

                // Set radius
                path.matches(Regex("""^/api/couples/[^/]+/radius$""")) && method == "POST" -> {
                    val uid = authUid
                    if (uid == null) {
                        sendResponse(output, 401, "Unauthorized", body = """{"error":"Unauthorized"}""")
                        return
                    }
                    val coupleId = path.substringAfter("/api/couples/").substringBefore("/radius")
                    val couple = couplesById[coupleId]
                    if (couple == null) {
                        sendResponse(output, 404, "Not Found", body = """{"error":"Couple not found"}""")
                        return
                    }
                    val bodyJson = try {
                        JSONObject(bodyString)
                    } catch (_: JSONException) {
                        sendResponse(output, 400, "Bad Request", body = """{"error":"Invalid JSON"}""")
                        return
                    }
                    if (!couple.members.containsKey(uid)) {
                        sendResponse(output, 403, "Forbidden", body = """{"error":"Not a member of this couple"}""")
                        return
                    }
                    val radiusM = bodyJson.optInt("radiusM", 200)

                    synchronized(couple) {
                        couple.radiusM = radiusM
                    }
                    broadcastUpdate(couple)
                    sendResponse(output, 200, "OK", body = """{"status":"ok"}""")
                }

                // Update profile
                path.matches(Regex("""^/api/couples/[^/]+/profile$""")) && method == "POST" -> {
                    val uid = authUid
                    if (uid == null) {
                        sendResponse(output, 401, "Unauthorized", body = """{"error":"Unauthorized"}""")
                        return
                    }
                    val coupleId = path.substringAfter("/api/couples/").substringBefore("/profile")
                    val couple = couplesById[coupleId]
                    if (couple == null) {
                        sendResponse(output, 404, "Not Found", body = """{"error":"Couple not found"}""")
                        return
                    }
                    val bodyJson = try {
                        JSONObject(bodyString)
                    } catch (_: JSONException) {
                        sendResponse(output, 400, "Bad Request", body = """{"error":"Invalid JSON"}""")
                        return
                    }
                    if (!couple.members.containsKey(uid)) {
                        sendResponse(output, 403, "Forbidden", body = """{"error":"Not a member of this couple"}""")
                        return
                    }
                    val name = bodyJson.optString("name", "User")
                    val colorIndex = bodyJson.optInt("colorIndex", 0)
                    val hasAvatar = bodyJson.has("avatarId")
                    val avatarId = if (bodyJson.isNull("avatarId")) null else bodyJson.optString("avatarId").takeIf(String::isNotBlank)

                    synchronized(couple) {
                        couple.members[uid]?.let {
                            it.name = name
                            it.colorIndex = colorIndex
                            if (hasAvatar) it.avatarId = avatarId
                        }
                    }
                    broadcastUpdate(couple)
                    sendResponse(output, 200, "OK", body = """{"status":"ok"}""")
                }

                // Send a nudge (timestamp only; same private member channel)
                path.matches(Regex("""^/api/couples/[^/]+/nudge$""")) && method == "POST" -> {
                    val uid = authUid
                    if (uid == null) {
                        sendResponse(output, 401, "Unauthorized", body = """{"error":"Unauthorized"}""")
                        return
                    }
                    val coupleId = path.substringAfter("/api/couples/").substringBefore("/nudge")
                    val couple = couplesById[coupleId]
                    if (couple == null) {
                        sendResponse(output, 404, "Not Found", body = """{"error":"Couple not found"}""")
                        return
                    }
                    if (!couple.members.containsKey(uid)) {
                        sendResponse(output, 403, "Forbidden", body = """{"error":"Not a member of this couple"}""")
                        return
                    }
                    val bodyJson = runCatching {
                        if (bodyString.isNotBlank()) JSONObject(bodyString) else JSONObject()
                    }.getOrDefault(JSONObject())
                    val nudgeType = NudgeType.fromId(bodyJson.optString("nudgeType").takeIf(String::isNotBlank))
                    val now = System.currentTimeMillis()
                    synchronized(couple) {
                        couple.members[uid]?.let {
                            it.nudgeAtMs = now
                            if (nudgeType != null) it.lastNudgeType = nudgeType
                        }
                    }
                    broadcastUpdate(couple)
                    sendResponse(output, 200, "OK", body = """{"status":"ok"}""")
                }

                // Unpair / leave couple
                path.matches(Regex("""^/api/couples/[^/]+/unpair$""")) && method == "POST" -> {
                    val uid = authUid
                    if (uid == null) {
                        sendResponse(output, 401, "Unauthorized", body = """{"error":"Unauthorized"}""")
                        return
                    }
                    val coupleId = path.substringAfter("/api/couples/").substringBefore("/unpair")
                    val couple = couplesById[coupleId]
                    if (couple == null) {
                        sendResponse(output, 404, "Not Found", body = """{"error":"Couple not found"}""")
                        return
                    }
                    if (!couple.members.containsKey(uid)) {
                        sendResponse(output, 403, "Forbidden", body = """{"error":"Not a member of this couple"}""")
                        return
                    }
                    val removedListeners = mutableListOf<StreamListener>()
                    val nowEmpty: Boolean
                    synchronized(couple) {
                        couple.members.remove(uid)
                        removedListeners.addAll(couple.listeners.filter { it.uid == uid })
                        couple.listeners.removeAll(removedListeners.toSet())
                        nowEmpty = couple.members.isEmpty()
                        if (nowEmpty) {
                            couplesById.remove(coupleId)
                            coupleIdByCode.remove(couple.code)
                        }
                    }
                    for (l in removedListeners) {
                        try { l.socket.close() } catch (_: Exception) {}
                    }
                    if (!nowEmpty) broadcastUpdate(couple)
                    sendResponse(output, 200, "OK", body = """{"status":"ok"}""")
                }

                else -> {
                    sendResponse(output, 404, "Not Found", body = """{"error":"Not found"}""")
                }
            }
        } catch (_: JSONException) {
            try {
                outputStream?.let { sendResponse(it, 400, "Bad Request", body = """{"error":"Invalid JSON"}""") }
            } catch (_: Exception) {}
        } catch (_: Exception) {
        } finally {
            if (!keepConnectionOpen) {
                try { socket.close() } catch (_: Exception) {}
            }
        }
    }

    private fun broadcastUpdate(couple: ServerCouple) {
        val deadListeners = mutableListOf<StreamListener>()
        for (listener in couple.listeners) {
            try {
                val json = toCoupleStateJson(couple, listener.uid)
                if (json == null) {
                    deadListeners.add(listener)
                    continue
                }
                val payload = "data: $json\n\n".toByteArray(Charsets.UTF_8)
                synchronized(listener.output) {
                    listener.output.write(payload)
                    listener.output.flush()
                }
            } catch (_: Exception) {
                deadListeners.add(listener)
            }
        }
        for (d in deadListeners) {
            couple.listeners.remove(d)
            try { d.socket.close() } catch (_: Exception) {}
        }
    }

    private fun toCoupleStateJson(couple: ServerCouple, callerUid: String): JSONObject? {
        val members = couple.members.values.toList()
        val meMember = couple.members[callerUid] ?: return null
        val partnerMember = members.firstOrNull { it.uid != meMember.uid }

        return JSONObject().apply {
            put("coupleId", couple.coupleId)
            put("code", couple.code)
            put("radiusM", couple.radiusM)
            put("me", memberToJson(meMember))
            if (partnerMember != null) {
                put("partner", memberToJson(partnerMember))
            } else {
                put("partner", JSONObject.NULL)
            }
        }
    }

    private fun memberToJson(m: ServerMember): JSONObject = JSONObject().apply {
        put("uid", m.uid)
        put("name", m.name)
        put("colorIndex", m.colorIndex)
        put("sharingOn", m.sharingOn)
        m.nudgeAtMs?.let { put("nudgeAtMs", it) }
        m.avatarId?.takeIf(String::isNotBlank)?.let { put("avatarId", it) }
        m.lastNudgeType?.let { put("nudgeType", it.id) }
        val batt = m.batteryPct ?: m.lastLocation?.batteryPct
        if (batt != null) {
            put("batteryPct", batt)
            put("battery", batt)
        }
        val chg = m.isCharging ?: m.lastLocation?.isCharging
        if (chg != null) put("isCharging", chg)
        val loc = m.lastLocation
        if (loc != null) {
            put("lastLocation", RelayJson.locationSampleToJson(loc))
        } else {
            put("lastLocation", JSONObject.NULL)
        }
    }

    private fun sendResponse(
        output: OutputStream,
        statusCode: Int,
        statusText: String,
        contentType: String = "application/json; charset=utf-8",
        body: String = "",
    ) {
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 $statusCode $statusText\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("Connection: close\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: *\r\n")
            append("\r\n")
        }
        output.write(header.toByteArray(Charsets.UTF_8))
        if (bodyBytes.isNotEmpty()) {
            output.write(bodyBytes)
        }
        output.flush()
    }

    private fun readLineFromStream(input: InputStream): String? {
        val baos = ByteArrayOutputStream()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) {
                if (baos.size() == 0) return null
                break
            }
            if (b == '\n'.code) {
                val bytes = baos.toByteArray()
                val len = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, Charsets.UTF_8)
            }
            baos.write(b)
            if (baos.size() > MAX_HEADER_BYTES) throw IOException("Header line too long")
            prev = b
        }
        if (baos.size() > MAX_HEADER_BYTES) throw IOException("Header line too long")
        return String(baos.toByteArray(), Charsets.UTF_8)
    }

    companion object {
        /** Pairing invites are valid for 24 hours. */
        const val CODE_EXPIRY_MS = 24L * 60 * 60 * 1000
        private const val MAX_HEADER_BYTES = 8 * 1024
        private const val MAX_HEADERS = 100
        private const val MAX_BODY_BYTES = 64L * 1024
        private const val REQUEST_TIMEOUT_MS = 15_000
        private const val MAX_CONNECTIONS = 128

        @JvmStatic
        fun main(args: Array<String>) {
            val port = args.firstOrNull()?.toIntOrNull() ?: 8765
            val server = RelayServer(port)
            server.start()
            println("RelayServer listening on port ${server.localPort} (baseUrl=${server.baseUrl})...")
            Runtime.getRuntime().addShutdownHook(Thread {
                println("Stopping RelayServer...")
                server.stop()
            })
        }
    }
}
