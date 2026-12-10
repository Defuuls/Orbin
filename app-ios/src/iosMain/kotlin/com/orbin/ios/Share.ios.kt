package com.orbin.ios

import com.orbin.platform.IosClipboard
import com.orbin.platform.IosShareSheet
import com.orbin.platform.SharedFile

internal actual fun shareFile(path: String) {
    IosShareSheet().shareFile(SharedFile(path, mimeType = "", label = path.substringAfterLast('/')))
}

internal actual fun shareContent(
    text: String,
    url: String?,
) {
    IosShareSheet().shareText(text, url)
}

internal actual fun copyToClipboard(text: String) = IosClipboard().copyText(text)
