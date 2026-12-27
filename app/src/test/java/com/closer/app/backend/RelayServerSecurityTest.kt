package com.closer.app.backend

import com.closer.app.backend.relay.LiveRelayBackend
import com.closer.app.backend.relay.RelayServer
import com.closer.app.data.GeoPoint
import com.closer.app.data.LocationSample
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Socket
import java.util.concurrent.TimeUnit

/**
 * Verifies RelayServer's authentication, uid binding, request limits, and the
 * invite-only 24h code expiry.
 */
class RelayServerSecurityTest {

    private lateinit var server: RelayServer
    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        server = RelayServer(requestedPort = 0)
        server.start()
        client = OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build()
    }

    @After
    fun tearDown() {
        server.stop()
    }

    private data class TestAuth(val uid: String, val token: String)

    private fun auth(): TestAuth {
        val req = Request.Builder()
            .url("${server.baseUrl}/api/auth")
            .post("{}".toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            assertEquals(200, resp.code)
            val j = JSONObject(resp.body!!.string())
            return TestAuth(j.getString("uid"), j.getString("token"))
        }
    }

    private fun request(
        method: String,
        path: String,
        token: String? = null,
        body: String? = null,
    ): Pair<Int, String> {
        val builder = Request.Builder().url("${server.baseUrl}$path")
        if (token != null) builder.header("Authorization", "Bearer $token")
        when (method) {
            "GET" -> builder.get()
            "POST" -> builder.post((body ?: "{}").toRequestBody("application/json".toMediaType()))
            else -> builder.method(method, null)
        }
        client.newCall(builder.build()).execute().use { resp ->
            return resp.code to (resp.body?.string() ?: "")
        }
    }

    @Test
    fun `couple endpoints reject unauthenticated callers`() {
        val endpoints = listOf(
            "POST" to "/api/couples",
            "POST" to "/api/couples/join",
            "GET" to "/api/couples/cpl-x",
            "GET" to "/api/couples/cpl-x/stream",
            "POST" to "/api/couples/cpl-x/location",
            "POST" to "/api/couples/cpl-x/sharing",
            "POST" to "/api/couples/cpl-x/radius",
            "POST" to "/api/couples/cpl-x/profile",
            "POST" to "/api/couples/cpl-x/nudge",
        )
        for ((method, path) in endpoints) {
            val (code, body) = request(method, path)
            assertEquals("$method $path must require auth", 401, code)
            assertTrue(body.contains("Unauthorized"))
        }
        // Health and auth stay public.
        assertEquals(200, request("GET", "/api/health").first)
        val (authCode, authBody) = request("POST", "/api/auth")
        assertEquals(200, authCode)
        val j = JSONObject(authBody)
        assertTrue(j.getString("uid").isNotEmpty())
        assertTrue(j.getString("token").length >= 32)
    }

    @Test
    fun `uid is taken from the token and non-members are forbidden`() {
        val alice = auth()
        val (createCode, createBody) = request(
            "POST",
            "/api/couples",
            token = alice.token,
            body = JSONObject().put("uid", "victim-uid").put("name", "Alice").put("colorIndex", 0).toString(),
        )
        assertEquals(201, createCode)
        val created = JSONObject(createBody)
        assertEquals("Body uid must be ignored", alice.uid, created.getJSONObject("me").getString("uid"))
        val coupleId = created.getString("coupleId")
        val pairingCode = created.getString("code")
        assertEquals(8, pairingCode.length)

        // Eve is authenticated but not a member of Alice's couple.
        val eve = auth()
        assertNotEqualsUid(alice.uid, eve.uid)
        val locationBody = JSONObject().apply {
            put("uid", alice.uid) // attempt to spoof Alice's uid in the body
            put("lat", 1.0)
            put("lng", 2.0)
            put("accuracyM", 5.0)
            put("timestampMs", 123L)
        }.toString()
        assertEquals(403, request("GET", "/api/couples/$coupleId", eve.token).first)
        assertEquals(403, request("GET", "/api/couples/$coupleId/stream", eve.token).first)
        assertEquals(403, request("POST", "/api/couples/$coupleId/location", eve.token, locationBody).first)
        assertEquals(403, request("POST", "/api/couples/$coupleId/radius", eve.token, """{"radiusM":500}""").first)
        assertEquals(403, request("POST", "/api/couples/$coupleId/sharing", eve.token, """{"sharingOn":false}""").first)
        assertEquals(403, request("POST", "/api/couples/$coupleId/profile", eve.token, """{"name":"Evil"}""").first)
        assertEquals(403, request("POST", "/api/couples/$coupleId/nudge", eve.token, "{}").first)

        // Alice's own location was not modified by Eve's spoofed push.
        val (snapCode, snapBody) = request("GET", "/api/couples/$coupleId", alice.token)
        assertEquals(200, snapCode)
        assertTrue(JSONObject(snapBody).getJSONObject("me").isNull("lastLocation"))

        // Bob joins, and the two-member cap rejects a third member.
        val bob = auth()
        val (joinCode, joinBody) = request(
            "POST",
            "/api/couples/join",
            token = bob.token,
            body = JSONObject().put("uid", eve.uid).put("code", pairingCode).put("name", "Bob").put("colorIndex", 1).toString(),
        )
        assertEquals(200, joinCode)
        assertEquals(bob.uid, JSONObject(joinBody).getJSONObject("me").getString("uid"))

        val eveJoin = request(
            "POST",
            "/api/couples/join",
            token = eve.token,
            body = JSONObject().put("code", pairingCode).put("name", "Eve").toString(),
        )
        assertEquals(400, eveJoin.first)
        assertTrue(eveJoin.second.contains("two members"))
    }

    @Test
    fun `oversized bodies and header lines are bounded`() {
        val alice = auth()
        val hugeBody = """{"name":"""" + "a".repeat((70 * 1024)) + """","colorIndex":0}"""
        val (bodyCode, bodyText) = request("POST", "/api/couples", alice.token, hugeBody)
        assertEquals(413, bodyCode)
        assertTrue(bodyText.contains("too large", ignoreCase = true))

        // Oversized header line: connection is closed without allocation blow-up.
        val socket = Socket("127.0.0.1", server.localPort)
        try {
            socket.soTimeout = 3000
            val writer = OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8)
            writer.write("GET /api/health HTTP/1.1\r\nHost: 127.0.0.1\r\nX-Big: " + "a".repeat(20 * 1024) + "\r\n\r\n")
            writer.flush()
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            // Either a clean close or an abrupt reset is an acceptable rejection;
            // an HTTP 200 echo of the oversized request is not.
            try {
                val response = reader.readLine()
                if (response != null) {
                    assertFalse("Oversized header must not be accepted", response.contains("200"))
                }
            } catch (_: java.io.IOException) {
                // Connection reset because the server dropped the oversized request.
            }
        } finally {
            socket.close()
        }

        // Claimed huge Content-Length is rejected before reading the body.
        val socket2 = Socket("127.0.0.1", server.localPort)
        try {
            socket2.soTimeout = 3000
            val writer = OutputStreamWriter(socket2.getOutputStream(), Charsets.UTF_8)
            writer.write("POST /api/couples HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Length: 99999999\r\n\r\n")
            writer.flush()
            val reader = BufferedReader(InputStreamReader(socket2.getInputStream(), Charsets.UTF_8))
            val statusLine = reader.readLine()
            assertNotNull(statusLine)
            assertTrue("Expected 413, got: $statusLine", statusLine.contains("413"))
        } finally {
            socket2.close()
        }

        // Server still healthy afterwards.
        assertEquals(200, request("GET", "/api/health").first)
    }

    @Test
    fun `expired invite rejects joins but existing member endpoints keep working`() = runBlocking {
        val expiring = RelayServer(requestedPort = 0, codeExpiryMs = -1L)
        expiring.start()
        try {
            val creator = LiveRelayBackend(explicitBaseUrl = expiring.baseUrl)
            val created = creator.createCouple(MemberInit(name = "Dev", colorIndex = 0))
            assertEquals(8, created.code.length)

            val joiner = LiveRelayBackend(explicitBaseUrl = expiring.baseUrl)
            try {
                joiner.joinCouple(created.code, MemberInit(name = "Nandhini", colorIndex = 1))
                fail("Expired invite code must be rejected")
            } catch (e: PairingException) {
                assertTrue("Unexpected message: ${e.message}", e.message?.contains("expired") == true)
            }

            // The invite expiring must not break an existing member's own sync.
            val sample = LocationSample(GeoPoint(12.97, 77.59), 4f, 1000L)
            creator.pushLocation(created.coupleId, created.me.uid, sample)
            val state = creator.observeCouple(created.coupleId, created.me.uid).first()
            assertEquals(1000L, state?.me?.lastLocation?.timestampMs)
        } finally {
            expiring.stop()
        }
    }

    private fun assertNotEqualsUid(a: String, b: String) {
        assertTrue("Expected distinct uids, both were $a", a != b)
    }
}
