package com.closer.app.data

import java.net.URI

/**
 * Parses and formats clickable pairing deep links (`closer://pair?code=XXXXXXXX`
 * or `closer://pair/XXXXXXXX`) so partners can pair with one tap.
 */
object DeepLinkParser {
    const val SCHEME = "closer"
    const val HOST = "pair"
    const val CODE_LENGTH = 8

    fun sanitizeCode(raw: String?): String =
        raw.orEmpty()
            .uppercase()
            .filter { ch -> ch in 'A'..'Z' || ch in '0'..'9' }
            .take(CODE_LENGTH)

    fun extractCodeFromUriString(uriString: String?): String? {
        if (uriString.isNullOrBlank()) return null
        val uri = runCatching { URI(uriString.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals(SCHEME, ignoreCase = true)) return null
        if (!uri.host.equals(HOST, ignoreCase = true)) return null

        val queryCode = uri.rawQuery
            ?.split('&')
            ?.firstOrNull { it.startsWith("code=", ignoreCase = true) }
            ?.substringAfter('=')
            ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
        val pathCode = uri.path?.trim('/')?.takeIf { it.isNotEmpty() }
        val candidate = sanitizeCode(queryCode ?: pathCode)
        return candidate.takeIf { it.length == CODE_LENGTH }
    }

    /**
     * Extracts an 8-character pairing code from a plain code, a spaced/dashed
     * code, a `closer://pair` link, or a full shared invite message.
     */
    fun extractCodeFromText(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()

        // 1. Embedded closer://pair link inside a chat message.
        val uriMatch = URI_IN_TEXT_REGEX.find(trimmed)
        if (uriMatch != null) {
            extractCodeFromUriString(uriMatch.value)?.let { return it }
            sanitizeCode(uriMatch.groupValues[1]).takeIf { it.length == CODE_LENGTH }?.let { return it }
        }

        // 2. Explicit "code: ABCD 1234" label from our share template.
        val labeledMatch = LABELED_CODE_REGEX.find(trimmed)
        if (labeledMatch != null) {
            sanitizeCode(labeledMatch.groupValues[1]).takeIf { it.length == CODE_LENGTH }?.let { return it }
        }

        // 3. Plain pasted code with optional spaces or hyphens (e.g. "abcd 1234").
        if (PLAIN_CODE_REGEX.matches(trimmed)) {
            sanitizeCode(trimmed).takeIf { it.length == CODE_LENGTH }?.let { return it }
        }

        // 4. Fallback inside longer prose: accept a standalone 8-char token only if it has a digit
        // so normal words like "Come closer" are never mistaken for a code.
        return TOKEN_IN_PROSE_REGEX.findAll(trimmed)
            .map { sanitizeCode(it.groupValues[1]) }
            .firstOrNull { it.length == CODE_LENGTH && it.any(Char::isDigit) }
    }

    fun buildInviteUri(code: String): String {
        val clean = sanitizeCode(code)
        return "$SCHEME://$HOST?code=$clean"
    }

    private val URI_IN_TEXT_REGEX = Regex("closer://pair(?:\\?code=|/)([A-Za-z0-9%+-]+)", RegexOption.IGNORE_CASE)
    private val LABELED_CODE_REGEX = Regex("\\bcode\\b[:\\s-]+([A-Za-z0-9]{4}[\\s-]?[A-Za-z0-9]{4})(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
    private val PLAIN_CODE_REGEX = Regex("^[A-Za-z0-9\\s-]{8,11}$")
    private val TOKEN_IN_PROSE_REGEX = Regex("(?<![A-Za-z0-9])([A-Za-z0-9]{4}[\\s-]?[A-Za-z0-9]{4})(?![A-Za-z0-9])")
}
