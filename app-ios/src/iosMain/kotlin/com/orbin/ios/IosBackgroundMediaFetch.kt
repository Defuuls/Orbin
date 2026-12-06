package com.orbin.ios

import com.orbin.data.util.readBoundedBytes
import com.orbin.network.ktor.MAX_BUFFERED_MEDIA_BYTES
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.IOException
import okio.Path.Companion.toPath
import okio.SYSTEM
import okio.buffer
import okio.use
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileProtectionCompleteUntilFirstUserAuthentication
import platform.Foundation.NSFileProtectionKey
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSLock
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionDownloadDelegateProtocol
import platform.Foundation.NSURLSessionDownloadTask
import platform.Foundation.NSURLSessionTask
import platform.Foundation.NSUserDomainMask
import platform.Foundation.getBytes
import platform.Foundation.setValue
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private const val HTTP_SUCCESS_MIN = 200
private const val HTTP_SUCCESS_MAX = 299
private const val PROGRESS_THROTTLE_MS = 100L
private const val BACKGROUND_DOWNLOAD_SESSION = "io.github.defuuls.orbin.media-downloads"

/**
 * Device-managed downloads for iOS. Background URLSession keeps transfers moving while Orbin is
 * suspended, and each finished response is moved into Application Support before the temporary
 * URLSession file expires. The database record ID reconnects the result after process recreation.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal object IosBackgroundMediaFetch : DurableMediaFetch {
    private val stateLock = NSLock()
    private val continuations = mutableMapOf<String, CancellableContinuation<ByteArray>>()
    private val progressCallbacks = mutableMapOf<String, (Long, Long?) -> Unit>()
    private val lastProgressMarks = mutableMapOf<String, TimeMark>()
    private val backgroundEventsCompletions = mutableListOf<() -> Unit>()
    private val backgroundDownloadsDirectory: NSURL by lazy {
        val manager = NSFileManager.defaultManager
        val support =
            checkNotNull(
                manager.URLForDirectory(
                    directory = NSApplicationSupportDirectory,
                    inDomain = NSUserDomainMask,
                    appropriateForURL = null,
                    create = true,
                    error = null,
                ),
            ) { "No Application Support directory" }
        support.setResourceValue(value = true, forKey = NSURLIsExcludedFromBackupKey, error = null)
        val directory = checkNotNull(support.URLByAppendingPathComponent("background-downloads", isDirectory = true))
        manager.createDirectoryAtURL(
            directory,
            withIntermediateDirectories = true,
            attributes = mapOf(NSFileProtectionKey to NSFileProtectionCompleteUntilFirstUserAuthentication),
            error = null,
        )
        directory
    }

    private inline fun <T> withStateLock(block: () -> T): T {
        stateLock.lock()
        return try {
            block()
        } finally {
            stateLock.unlock()
        }
    }

    private val session: NSURLSession by lazy {
        val configuration =
            NSURLSessionConfiguration.backgroundSessionConfigurationWithIdentifier(
                BACKGROUND_DOWNLOAD_SESSION,
            )
        configuration.setURLCache(null)
        configuration.setRequestCachePolicy(NSURLRequestReloadIgnoringLocalCacheData)
        configuration.setSessionSendsLaunchEvents(true)
        configuration.setDiscretionary(false)
        configuration.setAllowsCellularAccess(true)
        NSURLSession.sessionWithConfiguration(
            configuration = configuration,
            delegate = SessionDelegate(),
            delegateQueue = NSOperationQueue().apply { maxConcurrentOperationCount = 1 },
        )
    }

    override suspend fun fetch(
        id: Long,
        url: String,
        onProgress: (received: Long, total: Long?) -> Unit,
    ): ByteArray {
        val key = id.toString()
        val destination = downloadedFile(key)
        if (NSFileManager.defaultManager.fileExistsAtPath(checkNotNull(destination.path))) {
            return withContext(Dispatchers.IO) { readBytes(destination) }
        }
        require(url.startsWith("https://", ignoreCase = true)) { "Invalid download URL" }
        val source = NSURL.URLWithString(url) ?: error("Invalid download URL")
        return suspendCancellableCoroutine { continuation ->
            val duplicate =
                withStateLock {
                    if (continuations.containsKey(key)) {
                        true
                    } else {
                        continuations[key] = continuation
                        progressCallbacks[key] = onProgress
                        false
                    }
                }
            if (duplicate) {
                continuation.resumeWith(Result.failure(IllegalStateException("Download already in flight")))
                return@suspendCancellableCoroutine
            }
            continuation.invokeOnCancellation {
                // Leave the URLSession task running. It can complete in the background and be
                // recovered from its durable file when the app opens again.
                withStateLock {
                    continuations.remove(key)
                    progressCallbacks.remove(key)
                    lastProgressMarks.remove(key)
                }
            }
            session.getAllTasksWithCompletionHandler { tasks ->
                if (!continuation.isActive) return@getAllTasksWithCompletionHandler
                // The background task may finish between the first file check and this callback.
                if (NSFileManager.defaultManager.fileExistsAtPath(checkNotNull(destination.path))) {
                    AppGraph.scope.launch(Dispatchers.IO) {
                        finish(key, runCatching { readBytes(destination) })
                    }
                    return@getAllTasksWithCompletionHandler
                }
                val existing =
                    (tasks ?: emptyList<Any>())
                        .asSequence()
                        .mapNotNull { it as? NSURLSessionDownloadTask }
                        .firstOrNull { it.taskDescription == key }
                if (existing != null) {
                    existing.resume()
                } else {
                    val request = NSMutableURLRequest(uRL = source)
                    request.setValue(ORBIN_USER_AGENT, forHTTPHeaderField = "User-Agent")
                    val task = session.downloadTaskWithRequest(request)
                    task.taskDescription = key
                    task.resume()
                }
            }
        }
    }

    override suspend fun hasPendingTransfer(
        id: Long,
        url: String,
    ): Boolean {
        val key = id.toString()
        if (NSFileManager.defaultManager.fileExistsAtPath(checkNotNull(downloadedFile(key).path))) return true
        return suspendCancellableCoroutine { continuation ->
            session.getAllTasksWithCompletionHandler { tasks ->
                val found =
                    (tasks ?: emptyList<Any>())
                        .asSequence()
                        .mapNotNull { it as? NSURLSessionDownloadTask }
                        .any { it.taskDescription == key }
                if (continuation.isActive) continuation.resume(found)
            }
        }
    }

    override fun didSave(id: Long) {
        NSFileManager.defaultManager.removeItemAtURL(downloadedFile(id.toString()), error = null)
    }

    internal fun onProgress(
        downloadTask: NSURLSessionDownloadTask,
        totalBytesWritten: Long,
        totalBytesExpectedToWrite: Long,
    ) {
        val key = downloadTask.taskDescription ?: return
        if (totalBytesWritten > MAX_BUFFERED_MEDIA_BYTES || totalBytesExpectedToWrite > MAX_BUFFERED_MEDIA_BYTES) {
            downloadTask.cancel()
            NSFileManager.defaultManager.removeItemAtURL(downloadedFile(key), error = null)
            finish(key, Result.failure(IllegalArgumentException("Downloaded media exceeds the size limit")))
            return
        }
        val now = TimeSource.Monotonic.markNow()
        val callback =
            withStateLock {
                val cb = progressCallbacks[key] ?: return@withStateLock null
                val completed = totalBytesExpectedToWrite > 0L && totalBytesWritten >= totalBytesExpectedToWrite
                val last = lastProgressMarks[key]
                if (!completed && last != null && last.elapsedNow() < PROGRESS_THROTTLE_MS.milliseconds) {
                    null
                } else {
                    lastProgressMarks[key] = now
                    cb
                }
            }
        callback?.invoke(totalBytesWritten, totalBytesExpectedToWrite.takeIf { it >= 0L })
    }

    internal fun onDownloaded(
        downloadTask: NSURLSessionDownloadTask,
        temporaryUrl: NSURL,
    ) {
        val key = downloadTask.taskDescription ?: return
        val statusCode = (downloadTask.response as? NSHTTPURLResponse)?.statusCode?.toInt()
        if (statusCode == null || statusCode !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
            finish(key, Result.failure(IllegalStateException("HTTP ${statusCode ?: "unknown"}")))
            return
        }
        val destination = downloadedFile(key)
        val manager = NSFileManager.defaultManager
        val size =
            runCatching {
                FileSystem.SYSTEM.metadata(checkNotNull(temporaryUrl.path).toPath()).size
            }.getOrNull()
        if (size == null || size > MAX_BUFFERED_MEDIA_BYTES) {
            manager.removeItemAtURL(temporaryUrl, error = null)
            manager.removeItemAtURL(destination, error = null)
            finish(key, Result.failure(IllegalArgumentException("Downloaded media exceeds the size limit")))
            return
        }
        manager.removeItemAtURL(destination, error = null)
        val moved = manager.moveItemAtURL(srcURL = temporaryUrl, toURL = destination, error = null)
        if (!moved) {
            finish(key, Result.failure(IllegalStateException("Could not preserve the completed download")))
        } else {
            destination.path?.let { path ->
                manager.setAttributes(
                    attributes = mapOf(NSFileProtectionKey to NSFileProtectionCompleteUntilFirstUserAuthentication),
                    ofItemAtPath = path,
                    error = null,
                )
            }
            if (!withStateLock { continuations.containsKey(key) }) return
            AppGraph.scope.launch(Dispatchers.IO) {
                finish(key, runCatching { readBytes(destination) })
            }
        }
    }

    internal fun onTaskCompleted(
        task: NSURLSessionTask,
        error: NSError?,
    ) {
        if (error == null) return
        val key = task.taskDescription ?: return
        finish(key, Result.failure(IllegalStateException(error.localizedDescription)))
    }

    internal fun onSessionEventsFinished() {
        val completions =
            withStateLock {
                backgroundEventsCompletions.toList().also { backgroundEventsCompletions.clear() }
            }
        if (completions.isNotEmpty()) {
            NSOperationQueue.mainQueue.addOperationWithBlock {
                completions.forEach { it() }
            }
        }
    }

    fun handleBackgroundEvents(completionHandler: () -> Unit) {
        withStateLock {
            backgroundEventsCompletions += completionHandler
        }
        session
    }

    private fun finish(
        key: String,
        result: Result<ByteArray>,
    ) {
        val continuation =
            withStateLock {
                progressCallbacks.remove(key)
                lastProgressMarks.remove(key)
                continuations.remove(key)
            } ?: return
        result.fold({ continuation.resume(it) }, { continuation.resumeWithException(it) })
    }

    private fun downloadedFile(key: String): NSURL =
        checkNotNull(backgroundDownloadsDirectory.URLByAppendingPathComponent("$key.download"))

    private fun readBytes(url: NSURL): ByteArray {
        val path = checkNotNull(url.path) { "Could not read completed download" }.toPath()
        try {
            return FileSystem.SYSTEM
                .source(path)
                .buffer()
                .use { it.readBoundedBytes(MAX_BUFFERED_MEDIA_BYTES) }
        } catch (failure: IOException) {
            // Never keep an unreadable/oversized durable file as an automatic retry source.
            NSFileManager.defaultManager.removeItemAtURL(url, error = null)
            throw failure
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toDownloadedMediaBytes(): ByteArray {
    val bytes = ByteArray(checkedMediaByteCount(length))
    if (bytes.isNotEmpty()) {
        bytes.usePinned { getBytes(it.addressOf(0), bytes.size.toULong()) }
    }
    return bytes
}

/** Called by the Swift app delegate before the system delivers background URLSession events. */
@Suppress("unused")
fun handleBackgroundMediaDownloadEvents(
    identifier: String,
    completionHandler: () -> Unit,
) {
    if (identifier == BACKGROUND_DOWNLOAD_SESSION) {
        IosBackgroundMediaFetch.handleBackgroundEvents(completionHandler)
    } else {
        completionHandler()
    }
}

private class SessionDelegate :
    platform.darwin.NSObject(),
    NSURLSessionDownloadDelegateProtocol {
    override fun URLSession(
        session: NSURLSession,
        downloadTask: NSURLSessionDownloadTask,
        didWriteData: Long,
        totalBytesWritten: Long,
        totalBytesExpectedToWrite: Long,
    ) {
        IosBackgroundMediaFetch.onProgress(downloadTask, totalBytesWritten, totalBytesExpectedToWrite)
    }

    override fun URLSession(
        session: NSURLSession,
        downloadTask: NSURLSessionDownloadTask,
        didFinishDownloadingToURL: NSURL,
    ) {
        IosBackgroundMediaFetch.onDownloaded(downloadTask, didFinishDownloadingToURL)
    }

    override fun URLSession(
        session: NSURLSession,
        task: NSURLSessionTask,
        didCompleteWithError: NSError?,
    ) {
        IosBackgroundMediaFetch.onTaskCompleted(task, didCompleteWithError)
    }

    override fun URLSessionDidFinishEventsForBackgroundURLSession(session: NSURLSession) {
        IosBackgroundMediaFetch.onSessionEventsFinished()
    }
}
