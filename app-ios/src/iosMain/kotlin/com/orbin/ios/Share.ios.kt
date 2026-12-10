package com.orbin.ios

import com.orbin.platform.IosClipboard
import com.orbin.platform.IosShareSheet
import com.orbin.platform.SharedFile

internal actual fun shareFile(path: String): Boolean =
    IosShareSheet().shareFile(
        SharedFile(
            path = path,
            mimeType = mimeTypeForSharedPath(path),
            label = path.substringAfterLast('/'),
        ),
    )

internal actual fun shareContent(
    text: String,
    url: String?,
): Boolean = IosShareSheet().shareText(text, url)

internal actual fun copyToClipboard(text: String) = IosClipboard().copyText(text)
