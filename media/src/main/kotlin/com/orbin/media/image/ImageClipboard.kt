package com.orbin.media.image

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.orbin.core.common.dispatchers.Dispatcher
import com.orbin.core.common.dispatchers.OrbinDispatcher
import com.orbin.network.di.BaseOkHttp
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** Whether the clipboard ended up holding the image itself, or only a link to it. */
enum class ImageCopyResult {
    IMAGE,
    URL,
}

/**
 * Copies a viewed image to the system clipboard, fetching it through the app's own HTTP stack.
 */
@Singleton
class ImageClipboard
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        @BaseOkHttp private val okHttpClient: OkHttpClient,
        @Dispatcher(OrbinDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
    ) {
        private val clearScope = CoroutineScope(SupervisorJob() + ioDispatcher)
        private var clearJob: Job? = null

        /**
         * Puts [imageUrl]'s contents on the clipboard, falling back to the URL as plain text when
         * the file cannot be fetched — a failed copy still leaves the reader something to paste.
         */
        suspend fun copy(imageUrl: String): ImageCopyResult {
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            val imageUri =
                runCatching { cache(imageUrl) }
                    .onFailure { if (it is CancellationException) throw it }
                    .getOrNull()

            val clip =
                if (imageUri != null) {
                    ClipData.newUri(context.contentResolver, "Image", imageUri)
                } else {
                    ClipData.newPlainText("Image URL", imageUrl)
                }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                clip.description.extras =
                    android.os.PersistableBundle().apply {
                        putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
                    }
            }
            clipboard.setPrimaryClip(clip)
            // Clear after a short window so the image URI grant or URL doesn't linger indefinitely.
            // Background clipboard reads are blocked by the OS on API 33+, but clearing
            // removes the grant proactively on all supported API levels (minSdk 31).
            clearJob?.cancel()
            clearJob =
                clearScope.launch {
                    delay(CLIPBOARD_CLEAR_DELAY_MS)
                    clipboard.clearPrimaryClip()
                }
            return if (imageUri != null) ImageCopyResult.IMAGE else ImageCopyResult.URL
        }

        private suspend fun cache(imageUrl: String): Uri =
            withContext(ioDispatcher) {
                okHttpClient
                    .newCall(Request.Builder().url(imageUrl).build())
                    .execute()
                    .use { response ->
                        check(response.isSuccessful) {
                            "Image request failed with HTTP ${response.code}"
                        }
                        val body = response.body

                        val declaredLength = body.contentLength()
                        check(declaredLength <= MAX_IMAGE_BYTES) {
                            "Image exceeds clipboard cache limit"
                        }

                        val extension = extensionFor(response.header("Content-Type"), imageUrl)
                        val directory = File(context.cacheDir, CLIPBOARD_DIRECTORY).apply { mkdirs() }
                        purgeClipboardCache(directory)
                        val file = File(directory, "${imageUrl.sha256()}.$extension")

                        var completed = false
                        try {
                            body.byteStream().use { input ->
                                file.outputStream().use { output ->
                                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                                    var total = 0L
                                    while (true) {
                                        val read = input.read(buffer)
                                        if (read < 0) break
                                        total += read
                                        check(total <= MAX_IMAGE_BYTES) {
                                            "Image exceeds clipboard cache limit"
                                        }
                                        output.write(buffer, 0, read)
                                    }
                                }
                            }
                            completed = true
                        } finally {
                            if (!completed) {
                                file.delete()
                            }
                        }

                        FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file,
                        )
                    }
            }
    }

/**
 * Drops stale clipboard cache files and caps how many remain so a busy session cannot fill the
 * cache directory with multi-megabyte copies.
 */
internal fun purgeClipboardCache(
    directory: File,
    nowMillis: Long = System.currentTimeMillis(),
) {
    val files = directory.listFiles()?.filter { it.isFile } ?: return
    val cutoff = nowMillis - CLIPBOARD_MAX_AGE_MS
    files.filter { it.lastModified() < cutoff }.forEach { it.delete() }
    val remaining =
        directory
            .listFiles()
            ?.filter { it.isFile }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
    remaining.drop(CLIPBOARD_MAX_FILES).forEach { it.delete() }
}

internal fun extensionFor(
    contentType: String?,
    imageUrl: String,
): String =
    when (contentType?.substringBefore(';')?.trim()?.lowercase()) {
        "image/jpeg" -> "jpg"
        "image/png" -> "png"
        "image/gif" -> "gif"
        "image/webp" -> "webp"
        "image/avif" -> "avif"
        else ->
            imageUrl
                .substringBefore('?')
                .substringAfterLast('.', missingDelimiterValue = "img")
                .lowercase()
                .takeIf { it.matches(FILE_EXTENSION) }
                ?: "img"
    }

private fun String.sha256(): String =
    MessageDigest
        .getInstance("SHA-256")
        .digest(toByteArray())
        .joinToString(separator = "") { byte -> "%02x".format(byte) }

private const val CLIPBOARD_DIRECTORY = "clipboard_images"

/** ~8MB hard cap; previously 50MB, which was far above any reasonable clipboard paste target. */
private const val MAX_IMAGE_BYTES = 8L * 1024L * 1024L
private const val CLIPBOARD_MAX_AGE_MS = 24L * 60L * 60L * 1000L
private const val CLIPBOARD_MAX_FILES = 8
private val FILE_EXTENSION = Regex("[a-z0-9]{2,5}")

/** How long image URI stays on the clipboard before being proactively cleared. */
private const val CLIPBOARD_CLEAR_DELAY_MS = 60_000L
