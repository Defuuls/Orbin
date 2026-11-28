package com.orbin.ios

internal var lastCopiedClipboardText: String? = null

@Suppress("EmptyFunctionBlock")
internal actual fun shareFile(path: String) {}

@Suppress("EmptyFunctionBlock")
internal actual fun shareContent(
    text: String,
    url: String?,
) {}

internal actual fun copyToClipboard(text: String) {
    lastCopiedClipboardText = text
}
