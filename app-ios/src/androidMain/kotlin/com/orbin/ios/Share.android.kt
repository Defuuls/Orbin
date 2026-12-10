package com.orbin.ios

internal var lastCopiedClipboardText: String? = null

internal actual fun shareFile(path: String): Boolean = false

internal actual fun shareContent(
    text: String,
    url: String?,
): Boolean = false

internal actual fun copyToClipboard(text: String) {
    lastCopiedClipboardText = text
}
