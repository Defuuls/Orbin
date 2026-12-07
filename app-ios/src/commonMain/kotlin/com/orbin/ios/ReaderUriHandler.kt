package com.orbin.ios

import com.orbin.domain.link.LinkPolicy

/** Opens a validated external URL in the platform's default browser. */
internal fun interface UriOpener {
    fun openUri(uri: String)
}

/**
 * Every link in the iOS app opens through this one handler: comment links, file sources, "Open in
 * browser" and Settings links. A link that passes [LinkPolicy] goes to [external], the system's
 * own handler, which opens the default browser; an unsafe link opens nothing. Under strict
 * encrypted DNS nothing opens at all ([allowsSystemNetworkFeatures], read at tap time), since the
 * browser resolves names with the device's DNS.
 */
internal class ReaderUriHandler(
    private val external: UriOpener,
    private val allowsSystemNetworkFeatures: () -> Boolean = { true },
) : UriOpener {
    override fun openUri(uri: String) {
        if (!allowsSystemNetworkFeatures()) return
        LinkPolicy.sanitize(uri)?.let(external::openUri)
    }
}

/**
 * Runs [clear] until it has completed once, then never again. [isDone] and [markDone] are a stored
 * flag; it is set only after [clear] returns, so a launch that is ended or fails part way retries
 * on the next one.
 */
internal suspend fun retireOnce(
    isDone: () -> Boolean,
    markDone: () -> Unit,
    clear: suspend () -> Unit,
) {
    if (isDone()) return
    clear()
    markDone()
}
