@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.orbin.ios

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileProtectionCompleteUntilFirstUserAuthentication
import platform.Foundation.NSFileProtectionKey
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDomainMask

internal const val PLAYBACK_FAILED_MESSAGE =
    "This video couldn't be loaded. Check your connection, then retry, or save the file to play it."

internal const val CONVERSION_FAILED_MESSAGE =
    "This WebM couldn't be converted for playback on this iOS version. Save the file to play it."

/** Keeps the engine a caller chose when a staged copy reports its own progress or failure. */
internal fun NativePlaybackState.withEngine(engine: NativeViewerEngine): NativePlaybackState =
    if (this.engine == engine) this else copy(engine = engine)

/**
 * Plays a WebM that WebKit on this system cannot decode: a local copy is fetched through the app's
 * client when [url] is remote, converted to MP4 by the bundled converter, and reported as a local
 * MP4 for AVPlayer. Both copies are released when the caller is cancelled.
 */
internal suspend fun holdConvertedPlayback(
    url: String,
    onUpdate: (NativePlaybackState) -> Unit,
) {
    val engine = NativeViewerEngine.CONVERTED_VIDEO
    var staged: String? = null
    var converted: String? = null
    try {
        onUpdate(NativePlaybackState(null, NativePlaybackState.UNKNOWN_PROGRESS, false, engine))
        val localPath =
            if (needsNoNameLookup(url)) {
                NSURL.URLWithString(url)?.takeIf { it.isFileURL() }?.path
            } else {
                val fetch = StagedStreaming.fetch ?: error("No media fetch")
                StagedStreaming.gate.withPermit {
                    val bytes =
                        fetch(url) { received, total ->
                            val fraction = total?.takeIf { it > 0 }?.let { (received.toFloat() / it).coerceIn(0f, 1f) }
                            val progress = fraction ?: NativePlaybackState.UNKNOWN_PROGRESS
                            onUpdate(NativePlaybackState(null, progress, false, engine))
                        }
                    check(bytes.isNotEmpty()) { "Empty media" }
                    stageFetchedMedia(bytes, stagedMediaName(url.substringBefore('?').substringAfterLast('/')))
                        .also { staged = it }
                }
            }
        val source = localPath?.let { ownedLocalCopy(it) } ?: error("No local copy")
        if (source != localPath) staged = source
        onUpdate(NativePlaybackState(null, NativePlaybackState.UNKNOWN_PROGRESS, false, engine))
        converted = convertWebMForPhotos(source)
        onUpdate(NativePlaybackState.ready(savedMediaFileUrl(converted), engine))
        awaitCancellation()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (
        @Suppress("TooGenericExceptionCaught") _: Exception,
    ) {
        onUpdate(NativePlaybackState.failed(CONVERSION_FAILED_MESSAGE).withEngine(engine))
    } finally {
        withContext(NonCancellable) {
            converted?.let { releaseConvertedOutput(it) }
            staged?.let { releaseSavedMedia(it) }
        }
    }
}

/**
 * [path] when it is inside the staged export folder the WebM document loader accepts; otherwise a
 * copy of it staged there, but only when it is a file inside the app's own container.
 */
private suspend fun ownedLocalCopy(path: String): String? {
    if (isStagedExportPath(path)) return path
    val home = NSHomeDirectory()
    if (!path.startsWith("$home/") || !NSFileManager.defaultManager.fileExistsAtPath(path)) return null
    return stageIntoExport(path)
}

private fun isStagedExportPath(path: String): Boolean {
    val marker = "/Orbin/MediaExport/"
    val index = path.indexOf(marker)
    if (index < 0) return false
    val parts = path.substring(index + marker.length).split('/')
    return parts.size == 2 && parts[0].length == UUID_LENGTH && parts[1].isNotBlank()
}

private suspend fun stageIntoExport(source: String): String =
    withContext(Dispatchers.Default) {
        val manager = NSFileManager.defaultManager
        val support = manager.URLForDirectory(NSApplicationSupportDirectory, NSUserDomainMask, null, true, null)
        val directory = checkNotNull(support?.path) + "/Orbin/MediaExport/${NSUUID().UUIDString}"
        val destination = "$directory/${stagedMediaName(source.substringAfterLast('/'))}"
        val protection =
            mapOf<Any?, Any?>(NSFileProtectionKey to NSFileProtectionCompleteUntilFirstUserAuthentication)
        check(manager.createDirectoryAtPath(directory, true, protection, null)) { "Could not stage media" }
        var published = false
        try {
            check(manager.copyItemAtPath(source, toPath = destination, error = null)) { "Could not copy media" }
            manager.setAttributes(protection, destination, null)
            published = true
            destination
        } finally {
            if (!published) manager.removeItemAtPath(directory, null)
        }
    }

private fun releaseConvertedOutput(path: String) {
    if (path.endsWith("/converted.mp4") && path.contains("/Orbin/MediaExport/")) {
        NSFileManager.defaultManager.removeItemAtPath(path.substringBeforeLast('/'), error = null)
    }
}

private const val UUID_LENGTH = 36
