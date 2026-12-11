package com.orbin.platform

/**
 * The system share sheet. Each call shows it at once, so call it on the main thread, after any
 * download or copy has finished: files arrive already staged, and staging stays with the caller.
 */
interface ShareSheet {
    /**
     * Offers [text], and [url] as a link after it when there is one. The link is trimmed first.
     * Only http and https links with a host are kept, on both platforms. Android sends the text
     * and the link together as plain text.
     *
     * @return false when there is nothing to offer, or when nothing on the device can show the sheet.
     */
    fun shareText(
        text: String,
        url: String? = null,
    ): Boolean

    /**
     * Offers the staged file at [file]. The receiving app may read that one file and nothing else.
     *
     * @return false when nothing on the device can receive it.
     */
    fun shareFile(file: SharedFile): Boolean

    /** [shareText] anchored to [anchor]. The default ignores the rect. */
    fun shareText(
        text: String,
        url: String?,
        anchor: ShareAnchor,
    ): Boolean = shareText(text, url)

    /** [shareFile] anchored to [anchor]. The default ignores the rect. */
    fun shareFile(
        file: SharedFile,
        anchor: ShareAnchor,
    ): Boolean = shareFile(file)
}

/**
 * A file already written where the share sheet may hand it out: on Android, under the app's
 * `shared-media/` FileProvider path. [mimeType] and [label] are what Android shows the receiver;
 * iOS reads both from the file itself. [mimeType] is null when the caller does not know one.
 */
data class SharedFile(
    val path: String,
    val mimeType: String?,
    val label: String,
)

/**
 * Where the share control sits, in the presenter's coordinates. On iPad the popover uses this
 * rect. Android's chooser has no popover, so it ignores the rect. A missing anchor uses the
 * middle of the presenter.
 */
data class ShareAnchor(
    val left: Double,
    val top: Double,
    val width: Double,
    val height: Double,
)

/** The system clipboard, for text the reader copied. */
interface Clipboard {
    /**
     * Puts [text] on the clipboard, private to this device: Android marks it sensitive, so the system
     * does not preview it, and iOS keeps it off Universal Clipboard and clears it after a minute.
     * Blank text is ignored.
     */
    fun copyText(text: String)
}
