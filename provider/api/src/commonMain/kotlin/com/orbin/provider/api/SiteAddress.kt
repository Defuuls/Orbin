package com.orbin.provider.api

import com.orbin.core.model.ProviderId

/**
 * The address of a site the reader adds, checked and reduced to its root: `https://` plus a public
 * DNS name in ASCII form. Whatever the reader pastes (a thread link, mixed case, a trailing slash,
 * an internationalised name) becomes the same address, so a site can be added only once.
 *
 * Refused, because the app must only ever contact public websites over HTTPS:
 * - any scheme but `https` (an address without one is taken as `https://`);
 * - a user name or password, or a port other than 443;
 * - IP addresses, and names that only exist on a local network: single-label names, `localhost`,
 *   `.local`, `.localhost`, `.internal`, `.lan`, `.home.arpa`; and `.onion`, which needs Tor.
 *
 * This checks what the reader typed. A public name whose DNS answer is a private address is not
 * caught here.
 */
class SiteAddress private constructor(
    /** Lowercase ASCII host, e.g. `example.org` or `xn--bcher-kva.example`. */
    val host: String,
) {
    /** The site root, e.g. `https://example.org`, with no trailing slash. */
    val url: String get() = "https://$host"

    /** The id of a site the reader added: `site:` and the host. Never clashes with a built-in id. */
    val providerId: ProviderId get() = ProviderId(USER_SITE_PREFIX + host)

    override fun equals(other: Any?): Boolean = other is SiteAddress && other.host == host

    override fun hashCode(): Int = host.hashCode()

    override fun toString(): String = url

    /** Why an address was refused, for a message the reader can act on. */
    enum class Problem {
        EMPTY,
        NOT_HTTPS,
        HAS_CREDENTIALS,
        HAS_PORT,
        IP_ADDRESS,
        LOCAL_NAME,
        ONION,
        INVALID_NAME,
    }

    sealed interface Parsed {
        data class Valid(
            val address: SiteAddress,
        ) : Parsed

        data class Invalid(
            val problem: Problem,
        ) : Parsed
    }

    companion object {
        const val USER_SITE_PREFIX = "site:"

        /** Checks [input] as typed or pasted by the reader. */
        @Suppress("ReturnCount")
        fun parse(input: String): Parsed {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) return invalid(Problem.EMPTY)
            if (trimmed.any { it.isWhitespace() || it.isISOControl() }) return invalid(Problem.INVALID_NAME)

            val schemeEnd = trimmed.indexOf("://")
            val schemeless =
                if (schemeEnd >= 0) {
                    if (!trimmed
                            .substring(
                                0,
                                schemeEnd,
                            ).equals("https", ignoreCase = true)
                    ) {
                        return invalid(Problem.NOT_HTTPS)
                    }
                    trimmed.substring(schemeEnd + SCHEME_SEPARATOR.length)
                } else {
                    // "mailto:x" or "javascript:x" have a scheme without "//"; a bare host never has a colon before a slash.
                    val colon = trimmed.indexOf(':')
                    val slash = trimmed.indexOf('/').let { if (it < 0) trimmed.length else it }
                    if (colon in 0 until slash && trimmed.substring(colon + 1, slash).toIntOrNull() == null) {
                        return invalid(Problem.NOT_HTTPS)
                    }
                    trimmed
                }

            val authority = schemeless.substringBefore('/').substringBefore('?').substringBefore('#')
            if ('@' in authority) return invalid(Problem.HAS_CREDENTIALS)
            if (authority.startsWith('[')) return invalid(Problem.IP_ADDRESS)
            val host = authority.substringBefore(':')
            val port = authority.substringAfter(':', missingDelimiterValue = "")
            if (port.isNotEmpty() && port != HTTPS_PORT) return invalid(Problem.HAS_PORT)
            if (authority.endsWith(':')) return invalid(Problem.HAS_PORT)

            val ascii = asciiHost(host) ?: return invalid(Problem.INVALID_NAME)
            return when {
                ascii.isIpLike() -> invalid(Problem.IP_ADDRESS)
                ascii.endsWith(".onion") -> invalid(Problem.ONION)
                ascii.isLocalName() -> invalid(Problem.LOCAL_NAME)
                else -> Parsed.Valid(SiteAddress(ascii))
            }
        }

        /** The address for a provider id made by [providerId], or null if [id] is not a reader-added site. */
        fun fromProviderId(id: ProviderId): SiteAddress? =
            id.value
                .takeIf { it.startsWith(USER_SITE_PREFIX) }
                ?.let { (parse(it.removePrefix(USER_SITE_PREFIX)) as? Parsed.Valid)?.address }

        private fun invalid(problem: Problem) = Parsed.Invalid(problem)

        /** Lowercase ASCII form of [host], or null if it is not a valid DNS name. */
        private fun asciiHost(host: String): String? {
            val name = host.lowercase().removeSuffix(".")
            if (name.isEmpty() || name.length > MAX_HOST_LENGTH) return null
            val labels = name.split('.').map { Punycode.toAsciiLabel(it) ?: return null }
            val valid =
                labels.all { label ->
                    label.length in 1..MAX_LABEL_LENGTH &&
                        label.all { it in 'a'..'z' || it in '0'..'9' || it == '-' } &&
                        !label.startsWith('-') &&
                        !label.endsWith('-')
                }
            return labels.joinToString(".").takeIf { valid && it.length <= MAX_HOST_LENGTH }
        }

        /**
         * An IPv4 address in any form a resolver accepts (`10.0.0.1`, `0x7f.1`, `2130706433`):
         * every label numeric. A real DNS name always ends in a label with a letter.
         */
        private fun String.isIpLike(): Boolean =
            split('.').all { label ->
                label.all { it.isDigit() } ||
                    (label.startsWith("0x") && label.drop(2).all { it.isHexDigit() })
            }

        private fun Char.isHexDigit(): Boolean = this in '0'..'9' || this in 'a'..'f'

        private fun String.isLocalName(): Boolean =
            '.' !in this || this == "localhost" || LOCAL_SUFFIXES.any { endsWith(it) }

        private val LOCAL_SUFFIXES = listOf(".localhost", ".local", ".internal", ".lan", ".home.arpa", ".localdomain")
        private const val SCHEME_SEPARATOR = "://"
        private const val HTTPS_PORT = "443"
        private const val MAX_HOST_LENGTH = 253
        private const val MAX_LABEL_LENGTH = 63
    }
}
