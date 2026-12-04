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

/** Typed outcome of loading a WebM page in WKWebView so local files never crash. */
internal enum class LocalWebMDocumentResult {
    LOADED,
    REFUSED_UNOWNED,
    EMPTY_HTML,
    WRITE_FAILED,
}

private data class ResolvedWebMSource(
    val path: String?,
    val url: String?,
    val failure: LocalWebMDocumentResult?,
)

/** WebKit needs a file-backed document to read an owned WebM; access is one staged UUID folder. */
internal fun WKWebView.loadWebMDocument(
    html: String,
    mediaUrl: String,
    delegate: WebMPageDelegate,
): LocalWebMDocumentResult {
    val media = NSURL.URLWithString(mediaUrl)
    if (media?.scheme != "file") {
        loadHTMLString(html, baseURL = null)
        return LocalWebMDocumentResult.LOADED
    }
    val manager = NSFileManager.defaultManager
    val resolved = resolveStagedWebMSource(manager, media, mediaUrl)
    if (resolved.failure != null || resolved.path == null || resolved.url == null) {
        return resolved.failure ?: LocalWebMDocumentResult.REFUSED_UNOWNED
    }
    val directory = resolved.path.substringBeforeLast('/')
    val documentPath = "$directory/orbin-player-${NSUUID().UUIDString}.html"
    val finalHtml =
        if (resolved.url == mediaUrl) {
            html
        } else {
            html.replace(mediaUrl.escapeHtmlAttribute(), resolved.url.escapeHtmlAttribute())
        }
    return writeAndLoadWebMHtml(manager, documentPath, directory, finalHtml, delegate)
}

private fun WKWebView.writeAndLoadWebMHtml(
    manager: NSFileManager,
    documentPath: String,
    directory: String,
    html: String,
    delegate: WebMPageDelegate,
): LocalWebMDocumentResult {
    val bytes = html.encodeToByteArray()
    if (bytes.isEmpty()) {
        loadHTMLString("", baseURL = null)
        return LocalWebMDocumentResult.EMPTY_HTML
    }
    val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
    if (!data.writeToFile(documentPath, atomically = true)) {
        loadHTMLString("", baseURL = null)
        return LocalWebMDocumentResult.WRITE_FAILED
    }
    val protection =
        mapOf<Any?, Any?>(NSFileProtectionKey to NSFileProtectionCompleteUntilFirstUserAuthentication)
    manager.setAttributes(protection, documentPath, null)
    val document = NSURL.fileURLWithPath(documentPath)
    delegate.localDocumentUrl = document.absoluteString
    loadFileURL(document, allowingReadAccessToURL = NSURL.fileURLWithPath(directory, true))
    return LocalWebMDocumentResult.LOADED
}

private fun resolveStagedWebMSource(
    manager: NSFileManager,
    media: NSURL,
    mediaUrl: String,
): ResolvedWebMSource {
    val supportPath = manager.URLForDirectory(NSApplicationSupportDirectory, NSUserDomainMask, null, true, null)?.path
    val path = media.path
    val exportRoot = supportPath?.let { "$it/Orbin/MediaExport/" }
    val managedRoot = supportPath?.let { "$it/Orbin/ManagedMedia/" }
    return when {
        isValidStagedPath(media, path, exportRoot) -> ResolvedWebMSource(path, mediaUrl, null)
        isValidManagedPath(manager, media, path, managedRoot) && exportRoot != null && path != null ->
            stageManagedWebM(manager, path, exportRoot, mediaUrl)
        else -> ResolvedWebMSource(null, null, LocalWebMDocumentResult.REFUSED_UNOWNED)
    }
}

private fun isValidStagedPath(
    media: NSURL,
    path: String?,
    exportRoot: String?,
): Boolean {
    if (exportRoot == null || path == null) return false
    if (!path.startsWith(exportRoot) || !media.host.isNullOrEmpty()) return false
    val parts = path.removePrefix(exportRoot).split('/')
    if (parts.size != 2) return false
    val validFolder =
        parts[0].length == UUID_TEXT_LENGTH &&
            parts[0].all { it.isDigit() || it.lowercaseChar() in 'a'..'f' || it == '-' }
    val validFile = parts[1].isNotBlank() && parts[1] != "." && parts[1] != ".."
    return validFolder && validFile && '\\' !in path
}

private fun isValidManagedPath(
    manager: NSFileManager,
    media: NSURL,
    path: String?,
    managedRoot: String?,
): Boolean =
    managedRoot != null &&
        path != null &&
        path.startsWith(managedRoot) &&
        media.host.isNullOrEmpty() &&
        ".." !in path &&
        '\\' !in path &&
        manager.fileExistsAtPath(path)

private fun stageManagedWebM(
    manager: NSFileManager,
    sourcePath: String,
    exportRoot: String,
    fallbackUrl: String,
): ResolvedWebMSource {
    val stagedDir = "$exportRoot${NSUUID().UUIDString}"
    val dest = "$stagedDir/${stagedMediaName(sourcePath.substringAfterLast('/'))}"
    val protection =
        mapOf<Any?, Any?>(NSFileProtectionKey to NSFileProtectionCompleteUntilFirstUserAuthentication)
    if (!manager.createDirectoryAtPath(stagedDir, true, protection, null) ||
        !manager.copyItemAtPath(sourcePath, dest, null)
    ) {
        manager.removeItemAtPath(stagedDir, null)
        return ResolvedWebMSource(null, null, LocalWebMDocumentResult.WRITE_FAILED)
    }
    manager.setAttributes(protection, dest, null)
    return ResolvedWebMSource(dest, NSURL.fileURLWithPath(dest).absoluteString ?: fallbackUrl, null)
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
