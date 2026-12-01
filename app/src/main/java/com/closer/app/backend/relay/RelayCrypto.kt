package com.closer.app.backend.relay

import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * End-to-end payload encryption for the public ntfy relay.
 *
 * The ntfy topic name (`closer_v1_<CODE>`) is the only "address" — anyone who
 * learns the 6-character pairing code can read every message on it, and ntfy.sh
 * caches messages for hours. To keep location data opaque to the relay and to
 * eavesdroppers, every payload is sealed with AES-GCM using a key derived from
 * the pairing code itself (PBKDF2-HMAC-SHA256, per-topic salt). Partners already
 * exchange the code out-of-band, so both sides can derive the same key, while a
 * topic observer only ever sees base64 ciphertext.
 */
object RelayCrypto {

    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 60_000
    private const val KEY_BITS = 256

    private val keyCache = ConcurrentHashMap<String, SecretKey>()
    private val random = SecureRandom()

    /** Deterministic AES key for a (code, topic) pair, derived once and cached. */
    fun keyFor(code: String, topic: String): SecretKey = keyCache.getOrPut("${code.trim().uppercase()}|$topic") {
        val spec = PBEKeySpec(
            code.trim().uppercase().toCharArray(),
            topic.toByteArray(Charsets.UTF_8),
            PBKDF2_ITERATIONS,
            KEY_BITS,
        )
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    /** Seal [plain] -> base64(IV || ciphertext). Fresh random IV per message. */
    fun encrypt(plain: String, code: String, topic: String): String {
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, keyFor(code, topic), GCMParameterSpec(TAG_BITS, iv))
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.size + ct.size).put(iv).put(ct).array())
    }

    /** Open a value produced by [encrypt]; null when the key is wrong or data was tampered with. */
    fun decrypt(encoded: String, code: String, topic: String): String? = try {
        val data = Base64.getDecoder().decode(encoded)
        if (data.size <= IV_BYTES) null
        else {
            val iv = data.copyOfRange(0, IV_BYTES)
            val ct = data.copyOfRange(IV_BYTES, data.size)
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, keyFor(code, topic), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }
    } catch (_: Exception) {
        null
    }
}
