@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.orbin.ios

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileProtectionCompleteUntilFirstUserAuthentication
import platform.Foundation.NSFileProtectionKey
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.writeToFile
import platform.WebKit.WKWebView

/**
 * WebKit needs a file-backed document to read an owned WebM; access is one staged UUID folder.
 * Returns false, loading nothing, for a `file:` address outside that folder: the caller shows its
 * error and Retry instead of the app going down on an unowned local file.
 */
internal fun WKWebView.loadWebMDocument(
    html: String,
    mediaUrl: String,
    delegate: WebMPageDelegate,
): Boolean {
    val media = NSURL.URLWithString(mediaUrl)
    if (media?.scheme != "file") {
        loadHTMLString(html, baseURL = null)
        return true
    }
    val manager = NSFileManager.defaultManager
    val supportPath = manager.URLForDirectory(NSApplicationSupportDirectory, NSUserDomainMask, null, true, null)?.path
    val path = media.path
    val root = supportPath?.let { "$it/Orbin/MediaExport/" }
    val parts = if (root != null && path != null) path.removePrefix(root).split('/') else emptyList()
    val validStaged =
        root != null &&
            path != null &&
            path.startsWith(root) &&
            media.host.isNullOrEmpty() &&
            parts.size == 2 &&
            parts[0].length == UUID_TEXT_LENGTH &&
            parts[0].all { it.isDigit() || it.lowercaseChar() in 'a'..'f' || it == '-' } &&
            parts[1].isNotBlank() &&
            parts[1] != "." &&
            parts[1] != ".." &&
            '\\' !in path
    if (!validStaged) return false
    val directory = path.orEmpty().substringBeforeLast('/')
    val documentPath = "$directory/orbin-player-${NSUUID().UUIDString}.html"
    val bytes = html.encodeToByteArray()
    val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
    if (bytes.isEmpty() || !data.writeToFile(documentPath, atomically = true)) {
        loadHTMLString("", baseURL = null)
        return false
    }
    manager.setAttributes(
        mapOf<Any?, Any?>(NSFileProtectionKey to NSFileProtectionCompleteUntilFirstUserAuthentication),
        documentPath,
        null,
    )
    val document = NSURL.fileURLWithPath(documentPath)
    delegate.localDocumentUrl = document.absoluteString
    loadFileURL(document, allowingReadAccessToURL = NSURL.fileURLWithPath(directory, true))
    return true
}

internal fun WebMPageDelegate.releaseLocalDocument() {
    localDocumentUrl
        ?.let {
            NSURL
                .URLWithString(
                    it,
                )?.path
        }?.let { NSFileManager.defaultManager.removeItemAtPath(it, null) }
    localDocumentUrl = null
}

private const val UUID_TEXT_LENGTH = 36
