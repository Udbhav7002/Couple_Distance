package com.closer.app.backend.relay

import java.security.SecureRandom

object CodeGenerator {
    const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

    /**
     * 8 characters from a 31-symbol alphabet (~40 bits). Short enough to share
     * by text, long enough that offline guessing of the sealed ntfy payloads
     * is not practical.
     */
    const val DEFAULT_LENGTH = 8

    private val random = SecureRandom()

    fun generate(length: Int = DEFAULT_LENGTH): String {
        val chars = CharArray(length)
        for (i in 0 until length) {
            chars[i] = ALPHABET[random.nextInt(ALPHABET.length)]
        }
        return String(chars)
    }
}
