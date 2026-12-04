package com.orbin.media.share

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.orbin.core.model.mediaMimeType
import com.orbin.media.video.VideoServer
import com.orbin.network.di.BaseOkHttp
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URI
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** What the share sheet was given: the media file itself, or only its link when no file was had. */
enum class MediaShareContent {
    FILE,
    LINK,
}

/**
 * Shares the media on screen as a file through the system share sheet.
 *
 * The file comes from a local `file:` source, from the clip already cached by [VideoServer], or is
 * fetched through the app's own HTTP stack (the same DoH and request policy as everything else).
 * It is staged under the FileProvider's `shared-media/` path so the receiving app gets read access
 * to that one file. When no file can be had, the link is shared instead so Share always opens the
 * share sheet.
 */
@Singleton
class MediaFileShare
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        @BaseOkHttp private val okHttpClient: OkHttpClient,
        private val videoServer: VideoServer,
    ) {
        suspend fun share(
            sourceUrl: String,
            fileName: String,
        ): MediaShareContent {
            val staged =
                runCatching { stage(sourceUrl, fileName) }
                    .onFailure { if (it is CancellationException) throw it }
                    .getOrNull()
            return withContext(Dispatchers.Main) {
                if (staged != null) {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", staged)
                    val send =
                        Intent(Intent.ACTION_SEND).apply {
                            type = shareMimeType(staged.name)
                            putExtra(Intent.EXTRA_STREAM, uri)
                            clipData = ClipData.newRawUri(staged.name, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                    if (context.openChooser(send)) {
                        MediaShareContent.FILE
                    } else {
                        context.shareLinkText(sourceUrl)
                        MediaShareContent.LINK
                    }
                } else {
                    val send =
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, sourceUrl)
                        }
                    context.openChooser(send)
                    MediaShareContent.LINK
                }
            }
        }

        private suspend fun stage(
            sourceUrl: String,
            fileName: String,
        ): File =
            withContext(Dispatchers.IO) {
                val root = File(context.cacheDir, SHARE_ROOT)
                purgeOldShares(root)
                val directory = File(root, UUID.randomUUID().toString()).apply { mkdirs() }
                val name = shareFileName(fileName, sourceUrl)
                val target = File(directory, name)
                val local = localSourceFile(sourceUrl) ?: videoServer.cachedFile(sourceUrl)
                if (local != null && local.isFile) {
                    local.copyTo(target, overwrite = true)
                } else if (sourceUrl.startsWith("https://") || sourceUrl.startsWith("http://")) {
                    download(sourceUrl, target)
                } else {
                    throw IOException("No shareable source")
                }
                target
            }

        private fun localSourceFile(sourceUrl: String): File? =
            if (sourceUrl.startsWith("file:")) {
                runCatching { File(URI(sourceUrl)) }.getOrNull()?.takeIf { it.isFile }
            } else {
                null
            }

        private fun download(
            sourceUrl: String,
            target: File,
        ) {
            okHttpClient.newCall(Request.Builder().url(sourceUrl).build()).execute().use { response ->
                check(response.isSuccessful) { "Media request failed with HTTP ${response.code}" }
                writeOrDelete(target) { output ->
                    response.body.byteStream().use { input -> copyBounded(input, output) }
                }
            }
        }

        private companion object {
            const val SHARE_ROOT = "shared-media"

            /** Shares are removed on the next one once the receiving app has had time to read them. */
            const val SHARE_LIFETIME_MS = 24L * 60L * 60L * 1000L

            fun purgeOldShares(root: File) {
                val cutoff = System.currentTimeMillis() - SHARE_LIFETIME_MS
                root.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.deleteRecursively() }
            }
        }
    }

/** Opens the system share sheet; false when no activity can show it. */
private fun Context.openChooser(send: Intent): Boolean =
    try {
        startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

private fun Context.shareLinkText(url: String) {
    val send =
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
    openChooser(send)
}

/**
 * A safe file name for the share sheet: the attachment's own name when it is usable, otherwise the
 * last path segment of its URL. Path separators and control characters are dropped.
 */
internal fun shareFileName(
    fileName: String,
    sourceUrl: String,
): String {
    val candidate =
        fileName.trim().takeIf { it.isNotBlank() && it.contains('.') }
            ?: sourceUrl.substringBefore('?').substringBefore('#').substringAfterLast('/')
    val cleaned =
        candidate
            .filter { it.isLetterOrDigit() || it in ALLOWED_NAME_CHARS }
            .trim('.', ' ')
    return cleaned.ifBlank { "media" }.takeLast(MAX_NAME_LENGTH)
}

/** The MIME type for a shared file, from its extension; anything unknown is offered as any type. */
internal fun shareMimeType(name: String): String =
    mediaMimeType(name.substringAfterLast('.', "")).takeUnless { it == "application/octet-stream" } ?: "*/*"

private const val MAX_SHARE_BYTES = 200L * 1024L * 1024L
private const val ALLOWED_NAME_CHARS = "._- ()"
private const val MAX_NAME_LENGTH = 120

/** Writes [target] through [write], deleting it unless the write completes. */
private fun writeOrDelete(
    target: File,
    write: (OutputStream) -> Unit,
) {
    var completed = false
    try {
        target.outputStream().use(write)
        completed = true
    } finally {
        if (!completed) target.delete()
    }
}

/** Copies [input] to [output], refusing anything above [MAX_SHARE_BYTES]. */
private fun copyBounded(
    input: InputStream,
    output: OutputStream,
) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var total = 0L
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        total += read
        check(total <= MAX_SHARE_BYTES) { "Media exceeds share limit" }
        output.write(buffer, 0, read)
    }
}
