package com.orbin.platform

/**
 * The link both platforms hand to the share sheet.
 *
 * Padding is removed first, so a valid link surrounded by whitespace is the same link on Android
 * and iOS. Anything that is not an absolute URL is dropped: iOS's URL parser rejects the padded
 * form outright, and Android used to keep an invalid string as text.
 */
internal fun normalizedShareLink(url: String?): String? {
    val trimmed = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return trimmed.takeIf(::isAbsoluteShareLink)
}

/** True when [value] is an absolute URL both platforms can hand to the system sheet. */
internal fun isAbsoluteShareLink(value: String): Boolean {
    val separator = value.indexOf(SCHEME_SEPARATOR)
    if (separator <= 0) return false
    val scheme = value.substring(0, separator)
    val rest = value.substring(separator + SCHEME_SEPARATOR.length)
    if (rest.isEmpty() || !scheme.isShareScheme()) return false
    return value.none { it.isWhitespace() || it in ILLEGAL_SHARE_LINK_CHARACTERS }
}

private fun String.isShareScheme(): Boolean =
    first().isLetter() && all { it.isLetterOrDigit() || it == '+' || it == '-' || it == '.' }

/** Characters `NSURL.URLWithString` rejects. A link that contains one is not offered. */
private const val SCHEME_SEPARATOR = "://"
private const val ILLEGAL_SHARE_LINK_CHARACTERS = "<>\"{}|\\^`"
