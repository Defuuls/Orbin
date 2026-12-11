package com.orbin.ios

import com.orbin.domain.link.LinkPolicy

/**
 * The address Help may open in the in-app browser, or null when it must not.
 * Strict DNS blocks it: a web view resolves names with the device's DNS.
 * Anything that is not an https URL [LinkPolicy] accepts is dropped.
 */
internal fun helpBrowserTarget(
    url: String,
    allowsSystemNetworkFeatures: Boolean,
): String? {
    if (!allowsSystemNetworkFeatures) return null
    return LinkPolicy.sanitize(url)
}
