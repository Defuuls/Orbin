package com.orbin.media.share

import android.content.Context
import android.graphics.Bitmap
import com.orbin.platform.AndroidShareSheet
import com.orbin.platform.SharedFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Shares a post card, already drawn to [image], as a PNG through the system share sheet.
 *
 * The file is written to the app's cache under the FileProvider's `shared-media/` path, in a
 * folder of its own, and the receiving app gets read access to that one file only.
 */
suspend fun sharePostImage(
    context: Context,
    image: Bitmap,
    title: String,
    link: String,
) {
    val file = withContext(Dispatchers.IO) { writePostImage(context.cacheDir, image) }
    withContext(Dispatchers.Main) {
        AndroidShareSheet(context).shareFileOrLink(SharedFile(file.path, "image/png", title), link)
    }
}

/** Writes [image] as `post.png` in a new folder under `shared-media/`, clearing old shares first. */
internal fun writePostImage(
    cacheDir: File,
    image: Bitmap,
    nowMillis: Long = System.currentTimeMillis(),
): File {
    val root = File(cacheDir, SHARE_ROOT)
    root
        .listFiles()
        ?.filter { nowMillis - it.lastModified() > SHARE_LIFETIME_MS }
        ?.forEach { it.deleteRecursively() }
    val directory = File(root, UUID.randomUUID().toString()).apply { mkdirs() }
    val file = File(directory, "post.png")
    // A hardware bitmap can't be read back directly; copy it into ordinary memory first.
    val readable =
        if (image.config == Bitmap.Config.HARDWARE) {
            image.copy(Bitmap.Config.ARGB_8888, false)
                ?: throw IOException("Unable to copy hardware bitmap for sharing")
        } else {
            image
        }
    file.outputStream().use { readable.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) }
    return file
}

private const val SHARE_ROOT = "shared-media"

/** Long enough for the receiving app to read the file; older shares are removed on the next one. */
private const val SHARE_LIFETIME_MS = 24L * 60L * 60L * 1000L
private const val PNG_QUALITY = 100
