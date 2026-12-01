package com.orbin.ios

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSDate
import platform.Foundation.NSURL
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIPasteboard
import platform.UIKit.UIPasteboardOptionExpirationDate
import platform.UIKit.UIPasteboardOptionLocalOnly
import platform.UIKit.popoverPresentationController

internal actual fun shareFile(path: String) = present(listOf(NSURL.fileURLWithPath(path)))

internal actual fun shareContent(
    text: String,
    url: String?,
) = present(listOfNotNull(text, url?.let { NSURL.URLWithString(it) }))

internal actual fun copyToClipboard(text: String) {
    UIPasteboard.generalPasteboard.setItems(
        listOf(mapOf("public.utf8-plain-text" to text)),
        options =
            mapOf(
                UIPasteboardOptionLocalOnly to true,
                UIPasteboardOptionExpirationDate to NSDate.dateWithTimeIntervalSinceNow(CLIPBOARD_EXPIRATION_SECONDS),
            ),
    )
}

private const val CLIPBOARD_EXPIRATION_SECONDS = 60.0

@OptIn(ExperimentalForeignApi::class)
private fun present(items: List<Any>) {
    val presenter = topViewController() ?: return
    val sheet = UIActivityViewController(activityItems = items, applicationActivities = null)
    sheet.popoverPresentationController?.let { popover ->
        popover.sourceView = presenter.view
        popover.sourceRect =
            presenter.view.bounds.useContents { CGRectMake(size.width / 2, size.height / 2, 0.0, 0.0) }
        popover.permittedArrowDirections = 0uL
    }
    presenter.presentViewController(sheet, animated = true, completion = null)
}
