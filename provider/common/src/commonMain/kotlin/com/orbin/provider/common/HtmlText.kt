package com.orbin.provider.common

import com.orbin.provider.api.MAX_CODE_POINT
import com.orbin.provider.api.SURROGATE_CODE_UNITS
import com.orbin.provider.api.UriParts
import com.orbin.provider.api.codePointToString

/** Text-level HTML helpers every engine shares: entity decoding and the one rule for which links are safe. */
object HtmlText {
    /**
     * Decodes the HTML entities imageboard engines emit, in any free-text field (comment body,
     * subject, poster name, board title and description). Named entities are the small set engines
     * use; numeric ones decode to visible characters, tab and line breaks only, and other control
     * characters and surrogates decode to nothing. Anything unrecognised stays literal.
     */
    fun decodeEntities(input: String): String {
        if ('&' !in input) return input
        return buildString(input.length) {
            var i = 0
            while (i < input.length) {
                val c = input[i]
                if (c == '&') {
                    val end = minOf(input.length - 1, i + MAX_ENTITY_LENGTH)
                    var semi = i + 1
                    while (semi <= end && input[semi] != ';') semi++
                    if (semi <= end && input[semi] == ';') {
                        val entity = input.substring(i + 1, semi)
                        val decoded = NAMED_ENTITIES[entity] ?: decodeNumeric(entity)
                        if (decoded != null) {
                            append(decoded)
                            i = semi + 1
                            continue
                        }
                    }
                }
                append(c)
                i++
            }
        }
    }

    /**
     * [raw] if it is a link the reader may follow, else null. Allowed: an absolute `http`/`https`
     * URL, a path on the same site (`/…`, not the protocol-relative `//…`), and a same-page anchor
     * (`#…`). Everything else is refused: other schemes, relative paths such as `./x` or `?page=2`
     * whose target depends on where the post is shown, and anything with whitespace or control
     * characters.
     */
    fun safeLinkHref(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        val invalid =
            trimmed.isEmpty() ||
                trimmed.any { it.isISOControl() || it.isWhitespace() } ||
                UNSAFE_LINK_SCHEMES.any { trimmed.startsWith(it, ignoreCase = true) }
        return when {
            invalid -> null
            trimmed.startsWith("#") -> trimmed
            trimmed.startsWith("/") && !trimmed.startsWith("//") -> trimmed
            UriParts.parse(trimmed)?.scheme?.lowercase() in SAFE_LINK_SCHEMES -> trimmed
            else -> null
        }
    }

    private fun decodeNumeric(entity: String): String? {
        if (!entity.startsWith("#")) return null
        val code =
            if (entity.startsWith("#x") || entity.startsWith("#X")) {
                entity.drop(HEX_PREFIX_LENGTH).toIntOrNull(RADIX_HEX)
            } else {
                entity.drop(1).toIntOrNull()
            } ?: return null
        if (!code.isAllowedEntityCodePoint()) return ""
        return codePointToString(code)
    }

    private fun Int.isAllowedEntityCodePoint(): Boolean {
        val isAllowedControl = this == CHARACTER_TAB || this == CHARACTER_LINE_FEED || this == CHARACTER_CARRIAGE_RETURN
        val isVisibleScalar = this in MIN_VISIBLE_CODE_POINT..MAX_CODE_POINT && this !in SURROGATE_CODE_UNITS
        return isAllowedControl || isVisibleScalar
    }

    private val NAMED_ENTITIES =
        mapOf(
            "amp" to "&",
            "lt" to "<",
            "gt" to ">",
            "quot" to "\"",
            "apos" to "'",
            "nbsp" to " ",
            "#039" to "'",
            "#39" to "'",
        )

    private val SAFE_LINK_SCHEMES = setOf("http", "https")

    // Refused even before parsing, so an engine's odd spacing or casing cannot slip one through.
    private val UNSAFE_LINK_SCHEMES =
        listOf("javascript:", "data:", "vbscript:", "file:", "about:", "blob:", "jar:", "intent:")

    private const val MAX_ENTITY_LENGTH = 10
    private const val HEX_PREFIX_LENGTH = 2
    private const val RADIX_HEX = 16
    private const val CHARACTER_TAB = 0x09
    private const val CHARACTER_LINE_FEED = 0x0A
    private const val CHARACTER_CARRIAGE_RETURN = 0x0D
    private const val MIN_VISIBLE_CODE_POINT = 0x20
}
