package com.orbin.media.share

import android.content.Context
import com.orbin.core.model.mediaMimeType
import com.orbin.media.video.VideoServer
import com.orbin.network.di.BaseOkHttp
import com.orbin.platform.AndroidShareSheet
import com.orbin.platform.ShareAnchor
import com.orbin.platform.ShareSheet
import com.orbin.platform.SharedFile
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
        /**
         * Stages [sourceUrl] the same way a share does, and returns the local path.
         * Null when the file cannot be fetched. The caller places that path with SaveToLibrary.
         */
        suspend fun stageForLibrary(
            sourceUrl: String,
            fileName: String,
        ): String? =
            runCatching { stage(sourceUrl, fileName).absolutePath }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()

        suspend fun share(
            sourceUrl: String,
            fileName: String,
            anchor: ShareAnchor? = null,
        ): MediaShareContent {
            val staged =
                runCatching { stage(sourceUrl, fileName) }
                    .onFailure { if (it is CancellationException) throw it }
                    .getOrNull()
            // The sheet is shown on the main thread once staging is done; staging is what can be cancelled.
            return withContext(Dispatchers.Main) {
                val sharedFile = staged?.let { SharedFile(it.path, shareMimeType(it.name), it.name) }
                if (AndroidShareSheet(context).shareFileOrLink(sharedFile, sourceUrl, anchor)) {
                    MediaShareContent.FILE
                } else {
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

/**
 * Shares [file] when the sheet accepts it. Otherwise shares [link] and returns false, so a path
 * the FileProvider will not hand out still offers the address.
 */
internal fun ShareSheet.shareFileOrLink(
    file: SharedFile?,
    link: String,
    anchor: ShareAnchor? = null,
): Boolean {
    val shared =
        when {
            file == null -> false
            anchor == null -> shareFile(file)
            else -> shareFile(file, anchor)
        }
    if (shared) return true
    if (anchor == null) shareText(link) else shareText(link, null, anchor)
    return false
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
