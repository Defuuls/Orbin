package com.orbin.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSDate
import platform.Foundation.NSThread
import platform.Foundation.NSURL
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIPasteboard
import platform.UIKit.UIPasteboardOptionExpirationDate
import platform.UIKit.UIPasteboardOptionLocalOnly
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowLevelNormal
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_sync

/** iOS's share sheet, presented from whatever is on top of the reader's window. */
class IosShareSheet : ShareSheet {
    override fun shareText(
        text: String,
        url: String?,
    ): Boolean {
        val items = textShareItems(text, url)
        if (items.isEmpty()) return false
        return presentActivitySheet(items)
    }

    override fun shareFile(file: SharedFile): Boolean = presentActivitySheet(fileShareItems(file.path))

    override fun shareText(
        text: String,
        url: String?,
        anchor: ShareAnchor,
    ): Boolean {
        val items = textShareItems(text, url)
        if (items.isEmpty()) return false
        return presentActivitySheet(items, anchor = anchor)
    }

    override fun shareFile(
        file: SharedFile,
        anchor: ShareAnchor,
    ): Boolean = presentActivitySheet(fileShareItems(file.path), anchor = anchor)
}

/** iOS's clipboard. Copied text stays on this device (no Universal Clipboard) and clears after a minute. */
class IosClipboard : Clipboard {
    override fun copyText(text: String) {
        if (text.isBlank()) return
        UIPasteboard.generalPasteboard.setItems(clipboardItems(text), options = clipboardOptions())
    }
}

/**
 * Presents the system activity sheet for [items] from [topViewController], anchored so it also works
 * as an iPad popover. [onFinished] runs when the sheet closes, however it closed.
 *
 * @return false when there is nothing to present from.
 */
fun presentActivitySheet(
    items: List<Any>,
    onFinished: (() -> Unit)? = null,
    anchor: ShareAnchor? = null,
): Boolean =
    onMainThread {
        val presenter = topViewController() ?: return@onMainThread false
        val sheet = UIActivityViewController(activityItems = items, applicationActivities = null)
        if (onFinished != null) sheet.completionWithItemsHandler = { _, _, _, _ -> onFinished() }
        if (anchor == null) sheet.anchorToMiddleOf(presenter) else sheet.anchorTo(presenter, anchor)
        presenter.presentViewController(sheet, animated = true, completion = null)
        true
    }

/**
 * UIKit presents the sheet on the main queue. A caller that is already there runs [block] directly;
 * any other caller waits for the main queue and gets [block]'s result.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun onMainThread(block: () -> Boolean): Boolean {
    if (NSThread.isMainThread) return block()
    var result = false
    dispatch_sync(dispatch_get_main_queue()) {
        result = block()
    }
    return result
}

/**
 * Anchors [this] sheet to the middle of [presenter]'s view, with no arrow. iPhone ignores it; on iPad
 * a sheet with no anchor crashes when presented as a popover. The rect is 1×1 so it is a real anchor.
 */
@OptIn(ExperimentalForeignApi::class)
fun UIViewController.anchorToMiddleOf(presenter: UIViewController) {
    val popover = popoverPresentationController ?: return
    val host = presenter.view ?: return
    popover.sourceView = host
    popover.sourceRect = host.bounds.useContents { CGRectMake(size.width / 2.0, size.height / 2.0, 1.0, 1.0) }
    popover.permittedArrowDirections = 0uL
}

/** Anchors the popover to the share control. A missing anchor uses [anchorToMiddleOf]. */
@OptIn(ExperimentalForeignApi::class)
fun UIActivityViewController.anchorTo(
    presenter: UIViewController,
    anchor: ShareAnchor,
) {
    val popover = popoverPresentationController ?: return
    popover.sourceView = presenter.view
    popover.sourceRect = CGRectMake(anchor.left, anchor.top, anchor.width, anchor.height)
    popover.permittedArrowDirections = 0uL
}

/** The controller on top of the app's window, which is where a sheet has to be presented from. */
fun topViewController(): UIViewController? {
    val scenes = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
    val orderedScenes = scenes.sortedByDescending { it.activationState == UISceneActivationStateForegroundActive }
    val windows =
        orderedScenes
            .flatMap { scene -> scene.windows.filterIsInstance<UIWindow>() }
            .filter { it.windowLevel == UIWindowLevelNormal }
    val window = windows.firstOrNull { it.keyWindow } ?: windows.firstOrNull()
    var top = window?.rootViewController
    while (top?.presentedViewController != null) top = top.presentedViewController
    return top
}

/** What the share sheet is handed for a file: its file URL. */
internal fun fileShareItems(path: String): List<Any> = listOf(NSURL.fileURLWithPath(path))

/** The text first, then the trimmed http or https link. Blank text and any other link are left out. */
internal fun textShareItems(
    text: String,
    url: String?,
): List<Any> =
    listOfNotNull(
        text.takeIf { it.isNotBlank() },
        normalizedShareLink(url)?.let { link -> NSURL.URLWithString(link) ?: link },
    )

internal fun clipboardItems(text: String): List<Map<Any?, Any>> = listOf(mapOf("public.utf8-plain-text" to text))

/** Copied text stays on this device (no Universal Clipboard) and is cleared after a minute. */
internal fun clipboardOptions(): Map<Any?, Any> =
    mapOf(
        UIPasteboardOptionLocalOnly to true,
        UIPasteboardOptionExpirationDate to NSDate.dateWithTimeIntervalSinceNow(CLIPBOARD_EXPIRATION_SECONDS),
    )

internal const val CLIPBOARD_EXPIRATION_SECONDS = 60.0
