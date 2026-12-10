package com.orbin.platform

/**
 * The link both platforms hand to the share sheet.
 *
 * Padding is removed first. Only http and https links with a host are kept, using this same rule
 * on Android and iOS. A username, a broken bracket, a host that is not an IPv6 literal, and
 * `mailto:`, `tel:` or `ftp:` are left out.
 */
internal fun normalizedShareLink(url: String?): String? {
    val trimmed = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return trimmed.takeIf { it.isHttpOrHttpsLink() }
}

/** True when [this] is an http or https URL with a real host and no whitespace or illegal characters. */
internal fun String.isHttpOrHttpsLink(): Boolean = httpShareHost() != null

private fun String.httpShareHost(): String? {
    val scheme = substringBefore(':', missingDelimiterValue = "")
    val http = scheme.equals("http", ignoreCase = true) || scheme.equals("https", ignoreCase = true)
    val charactersOk = isNotEmpty() && none { it.isWhitespace() || it in ILLEGAL_SHARE_LINK_CHARACTERS }
    val rest = if (http && scheme.length < length) substring(scheme.length) else ""
    val authority =
        rest
            .takeIf { charactersOk && it.startsWith(SCHEME_MARK) }
            ?.removePrefix(SCHEME_MARK)
            ?.substringBefore('/')
            ?.substringBefore('?')
            ?.substringBefore('#')
            .orEmpty()
    val host = if (authority.isNotEmpty() && '@' !in authority) authority.shareHost() else null
    return host
}

private fun String.shareHost(): String? = if (startsWith("[")) ipv6Host() else plainHost()

private fun String.plainHost(): String? {
    val host = substringBefore(':')
    val port = substringAfter(':', "")
    val hostOk = host.isNotEmpty() && '[' !in host && ']' !in host
    return host.takeIf { hostOk && port.all(Char::isDigit) }
}

private fun String.ipv6Host(): String? {
    val end = indexOf(']')
    if (end < 1) return null
    val after = substring(end + 1)
    val port = after.removePrefix(":")
    val portOk = after.isEmpty() || (after.startsWith(":") && port.isNotEmpty() && port.all(Char::isDigit))
    val body = substring(1, end)
    return substring(0, end + 1).takeIf { portOk && body.isIpv6Literal() }
}

private fun String.isIpv6Literal(): Boolean {
    if (isEmpty() || any { it !in HEX_DIGITS && it != ':' }) return false
    val pieces = split("::")
    if (pieces.size > 2) return false
    val groups = pieces.flatMap { piece -> if (piece.isEmpty()) emptyList() else piece.split(':') }
    val groupsOk = groups.all { group -> group.isNotEmpty() && group.length <= IPV6_GROUP_LENGTH }
    val compressed = pieces.size == 2
    val countOk = if (compressed) groups.size < IPV6_GROUP_COUNT else groups.size == IPV6_GROUP_COUNT
    return groupsOk && countOk
}

private const val SCHEME_MARK = "://"
private const val ILLEGAL_SHARE_LINK_CHARACTERS = "<>\"{}|\\^`"
private const val HEX_DIGITS = "0123456789abcdefABCDEF"
private const val IPV6_GROUP_LENGTH = 4
private const val IPV6_GROUP_COUNT = 8
