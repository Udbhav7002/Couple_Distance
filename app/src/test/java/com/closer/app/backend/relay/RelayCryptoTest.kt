package com.closer.app.backend.relay

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies the end-to-end payload sealing used on the public ntfy relay:
 * partners who share the pairing code can read everything, and nobody else
 * (wrong code, tampered ciphertext) can read anything.
 */
class RelayCryptoTest {

    private val code = "ABC234"
    private val topic = "closer_v1_$code"
    private val payload = JSONObject().apply {
        put("action", "loc")
        put("uid", "user-1234567890")
        put("lat", 12.9716)
        put("lng", 77.5946)
        put("batteryPct", 87)
    }.toString()

    @Test
    fun `round trip with the same code restores the payload`() {
        val sealed = RelayCrypto.encrypt(payload, code, topic)
        assertNotEquals(payload, sealed)
        assertTrue(sealed.isNotEmpty())
        assertEquals(payload, RelayCrypto.decrypt(sealed, code, topic))
    }

    @Test
    fun `wrong code cannot decrypt`() {
        val sealed = RelayCrypto.encrypt(payload, code, topic)
        assertNull(RelayCrypto.decrypt(sealed, "XYZ987", topic))
    }

    @Test
    fun `wrong topic salt cannot decrypt`() {
        val sealed = RelayCrypto.encrypt(payload, code, topic)
        assertNull(RelayCrypto.decrypt(sealed, code, "closer_v1_OTHER"))
    }

    @Test
    fun `tampered ciphertext is rejected not corrupted`() {
        val sealed = RelayCrypto.encrypt(payload, code, topic)
        val bytes = java.util.Base64.getDecoder().decode(sealed)
        bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 0x01).toByte()
        val tampered = java.util.Base64.getEncoder().encodeToString(bytes)
        assertNull(RelayCrypto.decrypt(tampered, code, topic))
    }

    @Test
    fun `garbage input decrypts to null instead of throwing`() {
        assertNull(RelayCrypto.decrypt("not base64 at all !!!", code, topic))
        assertNull(RelayCrypto.decrypt("", code, topic))
    }

    @Test
    fun `each message uses a fresh IV so identical payloads look different`() {
        val a = RelayCrypto.encrypt(payload, code, topic)
        val b = RelayCrypto.encrypt(payload, code, topic)
        assertNotEquals(a, b)
        assertEquals(payload, RelayCrypto.decrypt(a, code, topic))
        assertEquals(payload, RelayCrypto.decrypt(b, code, topic))
    }

    @Test
    fun `code is case and whitespace insensitive`() {
        val sealed = RelayCrypto.encrypt(payload, "abc234", topic)
        assertEquals(payload, RelayCrypto.decrypt(sealed, "  ABC234 ", topic))
    }

    @Test
    fun `location coordinates are never visible in the sealed payload`() {
        val sealed = RelayCrypto.encrypt(payload, code, topic)
        assertNotEquals(true, sealed.contains("12.9716"))
        assertNotEquals(true, sealed.contains("user-1234567890"))
    }
}
