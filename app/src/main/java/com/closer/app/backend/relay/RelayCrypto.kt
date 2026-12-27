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
 * The pairing code is a secret shared out-of-band between the two partners. It
 * is never placed in a URL:
 *  - the ntfy topic is an opaque PBKDF2-HMAC-SHA256 derivation of the code
 *    ([topicFor]), so the relay/observer cannot read the code or trivially
 *    derive the key from the topic;
 *  - every payload is sealed with AES-256-GCM under a key derived from the
 *    code with PBKDF2-HMAC-SHA256 and a fresh random IV per message.
 *
 * Residual risk: the pairing code is human-shareable and therefore has limited
 * entropy (~40 bits for 8 characters from a 31-symbol alphabet). An adversary
 * who records a topic can attempt an offline brute-force of the code; the
 * PBKDF2 work factor makes that expensive but not impossible. Payloads are
 * opaque to the relay for anyone who does not know the code.
 */
object RelayCrypto {

    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 120_000
    private const val TOPIC_ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val TOPIC_PREFIX = "closer_v2_"
    private const val TOPIC_BYTES = 16
    private const val TOPIC_SALT = "closer-topic-v2"
    private const val HEX = "0123456789abcdef"

    private val keyCache = ConcurrentHashMap<String, SecretKey>()
    private val topicCache = ConcurrentHashMap<String, String>()
    private val random = SecureRandom()

    private fun normalizeCode(code: String): String = code.trim().uppercase()

    /**
     * Opaque ntfy topic for [code]. ntfy only ever sees this PBKDF2 output,
     * never the pairing code itself.
     */
    fun topicFor(code: String): String {
        val normalized = normalizeCode(code)
        return topicCache.getOrPut(normalized) {
            val spec = PBEKeySpec(
                normalized.toCharArray(),
                TOPIC_SALT.toByteArray(Charsets.UTF_8),
                TOPIC_ITERATIONS,
                TOPIC_BYTES * 8,
            )
            val derived = try {
                SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            } finally {
                spec.clearPassword()
            }
            TOPIC_PREFIX + derived.toHex()
        }
    }

    /** Deterministic AES key for a (code, topic) pair, derived once and cached. */
    fun keyFor(code: String, topic: String): SecretKey =
        keyCache.getOrPut("${normalizeCode(code)}|$topic") {
            val spec = PBEKeySpec(
                normalizeCode(code).toCharArray(),
                topic.toByteArray(Charsets.UTF_8),
                PBKDF2_ITERATIONS,
                KEY_BITS,
            )
            try {
                SecretKeySpec(
                    SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded,
                    "AES",
                )
            } finally {
                spec.clearPassword()
            }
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

    private fun ByteArray.toHex(): String = buildString(size * 2) {
        for (b in this@toHex) {
            val v = b.toInt() and 0xFF
            append(HEX[v ushr 4])
            append(HEX[v and 0x0F])
        }
    }
}
