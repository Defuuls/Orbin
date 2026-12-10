package com.orbin.platform

/**
 * The link both platforms hand to the share sheet.
 *
 * Padding is removed first. Only http and https links with a host are kept, using this same rule
 * on Android and iOS. `mailto:`, `tel:`, `ftp:` and a link with no host are left out.
 */
internal fun normalizedShareLink(url: String?): String? {
    val trimmed = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return trimmed.takeIf { it.isHttpOrHttpsLink() }
}

/** True when [this] is an http or https URL with a non-empty host and no whitespace. */
internal fun String.isHttpOrHttpsLink(): Boolean {
    if (isEmpty() || any { it.isWhitespace() }) return false
    val host =
        HTTP_OR_HTTPS
            .find(this)
            ?.groupValues
            ?.getOrNull(1)
            .orEmpty()
    return host.isNotEmpty()
}

private val HTTP_OR_HTTPS = Regex("""(?i)^https?://([^/?#\s]+)""")
