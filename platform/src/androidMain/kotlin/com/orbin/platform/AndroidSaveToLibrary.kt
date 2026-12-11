package com.orbin.platform

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Android's half of [SaveToLibrary]. Private copies land in the app's own Downloads directory,
 * which other apps cannot read. Photos and videos go to the system gallery only after consent.
 */
class AndroidLibraryStore(
    context: Context,
) : LibraryStore {
    private val context = context.applicationContext

    override suspend fun copyPrivate(
        sourcePath: String,
        fileName: String,
    ): String? =
        withContext(Dispatchers.IO) {
            copyIntoDownloads(sourcePath, fileName)
        }

    override suspend fun exportToPhotos(
        sourcePath: String,
        fileName: String,
        mimeType: String?,
        consent: PhotosConsent,
    ): StoreExport {
        blockedPhotosExport(libraryMediaKind(fileName), consent)?.let { return it }
        return withContext(Dispatchers.IO) {
            publishToGallery(sourcePath, fileName, mimeType)
        }
    }

    private fun copyIntoDownloads(
        sourcePath: String,
        fileName: String,
    ): String? {
        val source = File(sourcePath)
        if (!source.isFile) return null
        val root = appDownloadsDir(context)
        if (!root.isDirectory && !root.mkdirs()) return null
        val name = libraryCopyName(libraryFileName(fileName), root.list()?.toSet().orEmpty())
        val dest = File(root, name)
        if (!staysInside(root, dest)) return null
        return writeCopy(source, dest)
    }

    private fun publishToGallery(
        sourcePath: String,
        fileName: String,
        mimeType: String?,
    ): StoreExport {
        val source = File(sourcePath)
        if (!source.isFile) return StoreExport.Failed
        return writeGallery(source, fileName, mimeType)
    }

    private fun writeGallery(
        source: File,
        fileName: String,
        mimeType: String?,
    ): StoreExport {
        val kind = libraryMediaKind(fileName)
        val resolver = context.contentResolver
        var target: android.net.Uri? = null
        val result =
            try {
                val inserted = resolver.insert(galleryCollection(kind), galleryValues(fileName, mimeType, kind))
                target = inserted
                galleryOutcome(resolver, inserted, source)
            } catch (_: IOException) {
                StoreExport.Failed
            } catch (_: SecurityException) {
                StoreExport.Failed
            } catch (_: IllegalArgumentException) {
                StoreExport.Failed
            }
        if (result !is StoreExport.Saved) target?.let { resolver.delete(it, null, null) }
        return result
    }
}

internal fun appDownloadsDir(context: Context): File {
    val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
    return File(base, DOWNLOADS_FOLDER)
}

private fun galleryValues(
    fileName: String,
    mimeType: String?,
    kind: LibraryMediaKind,
) = ContentValues().apply {
    put(MediaStore.MediaColumns.DISPLAY_NAME, libraryFileName(fileName))
    put(MediaStore.MediaColumns.MIME_TYPE, galleryMime(mimeType, kind))
    put(MediaStore.MediaColumns.RELATIVE_PATH, galleryRelativePath(kind))
    put(MediaStore.MediaColumns.IS_PENDING, 1)
}

private fun galleryOutcome(
    resolver: android.content.ContentResolver,
    inserted: android.net.Uri?,
    source: File,
): StoreExport {
    if (inserted == null) return StoreExport.Failed
    val wrote =
        resolver.openOutputStream(inserted)?.use { output ->
            source.inputStream().use { it.copyTo(output) }
        } != null
    if (!wrote) return StoreExport.Failed
    val ready = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
    resolver.update(inserted, ready, null, null)
    return StoreExport.Saved(inserted.toString())
}

private fun writeCopy(
    source: File,
    dest: File,
): String? =
    try {
        source.inputStream().use { input -> dest.outputStream().use { input.copyTo(it) } }
        dest.absolutePath
    } catch (_: IOException) {
        dest.delete()
        null
    }

private fun staysInside(
    root: File,
    dest: File,
): Boolean {
    val rootPath = root.canonicalPath
    val destPath = dest.canonicalFile.parentFile?.canonicalPath ?: return false
    return destPath == rootPath
}

private fun galleryCollection(kind: LibraryMediaKind) =
    if (kind == LibraryMediaKind.Video) {
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    } else {
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    }

private fun galleryRelativePath(kind: LibraryMediaKind): String {
    val top = if (kind == LibraryMediaKind.Video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
    return "$top/$DOWNLOADS_FOLDER"
}

private fun galleryMime(
    mimeType: String?,
    kind: LibraryMediaKind,
): String {
    val given = mimeType?.takeIf { it.isNotBlank() && it != OCTET_STREAM }
    if (given != null) return given
    return if (kind == LibraryMediaKind.Video) VIDEO_MP4 else IMAGE_JPEG
}

private const val DOWNLOADS_FOLDER = "Orbin"
private const val OCTET_STREAM = "application/octet-stream"
private const val VIDEO_MP4 = "video/mp4"
private const val IMAGE_JPEG = "image/jpeg"
