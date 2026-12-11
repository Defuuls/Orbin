package com.orbin.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileProtectionCompleteUntilFirstUserAuthentication
import platform.Foundation.NSFileProtectionKey
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import platform.Photos.PHAccessLevelAddOnly
import platform.Photos.PHAssetCreationRequest
import platform.Photos.PHAssetResourceCreationOptions
import platform.Photos.PHAssetResourceTypePhoto
import platform.Photos.PHAssetResourceTypeVideo
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHPhotoLibrary
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

/**
 * iOS's half of [SaveToLibrary]. Private copies land in the app's Documents Downloads folder.
 * Photos is asked for add-only access and only after [PhotosConsent.granted] is set.
 * WebM is not converted here.
 */
@OptIn(ExperimentalForeignApi::class)
class IosLibraryStore : LibraryStore {
    override suspend fun copyPrivate(
        sourcePath: String,
        fileName: String,
    ): String? = withContext(Dispatchers.IO) { copyIntoDownloads(sourcePath, fileName) }

    @Suppress("UNUSED_PARAMETER")
    override suspend fun exportToPhotos(
        sourcePath: String,
        fileName: String,
        mimeType: String?,
        consent: PhotosConsent,
    ): StoreExport {
        blockedPhotosExport(libraryMediaKind(fileName), consent)?.let { return it }
        if (!NSFileManager.defaultManager.fileExistsAtPath(sourcePath)) return StoreExport.Failed
        if (!photosAccess()) return StoreExport.Denied
        val saved = addToPhotos(sourcePath, libraryFileName(fileName), libraryMediaKind(fileName))
        return if (saved) StoreExport.Saved(sourcePath) else StoreExport.Failed
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun copyIntoDownloads(
    sourcePath: String,
    fileName: String,
): String? {
    val manager = NSFileManager.defaultManager
    if (!manager.fileExistsAtPath(sourcePath)) return null
    val folder = downloadsFolder() ?: return null
    val names =
        manager
            .contentsOfDirectoryAtPath(folder, null)
            ?.mapNotNull { it as? String }
            ?.toSet()
            .orEmpty()
    val name = libraryCopyName(libraryFileName(fileName), names)
    val destination = "$folder/$name"
    val copied = destination.startsWith("$folder/") && manager.copyItemAtPath(sourcePath, destination, null)
    if (!copied) return null
    NSURL.fileURLWithPath(destination).setResourceValue(true, NSURLIsExcludedFromBackupKey, null)
    manager.setAttributes(fileProtection(), destination, null)
    return destination
}

@OptIn(ExperimentalForeignApi::class)
private fun downloadsFolder(): String? {
    val manager = NSFileManager.defaultManager
    val documents =
        manager.URLForDirectory(
            directory = NSDocumentDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = true,
            error = null,
        )
    val root = documents?.path ?: return null
    val folder = "$root/Orbin/Downloads"
    val url = NSURL.fileURLWithPath(folder, isDirectory = true)
    val created = manager.createDirectoryAtURL(url, true, fileProtection(), null)
    if (!created && !manager.fileExistsAtPath(folder)) return null
    url.setResourceValue(true, NSURLIsExcludedFromBackupKey, null)
    return folder
}

private fun fileProtection(): Map<Any?, Any?> =
    mapOf(NSFileProtectionKey to NSFileProtectionCompleteUntilFirstUserAuthentication)

private suspend fun photosAccess(): Boolean =
    suspendCoroutine { continuation ->
        PHPhotoLibrary.requestAuthorizationForAccessLevel(PHAccessLevelAddOnly) { status ->
            val allowed = status == PHAuthorizationStatusAuthorized || status == PHAuthorizationStatusLimited
            continuation.resume(allowed)
        }
    }

@OptIn(ExperimentalForeignApi::class)
private suspend fun addToPhotos(
    path: String,
    fileName: String,
    kind: LibraryMediaKind,
): Boolean =
    suspendCoroutine { continuation ->
        PHPhotoLibrary.sharedPhotoLibrary().performChanges(
            {
                val options = PHAssetResourceCreationOptions().apply { originalFilename = fileName }
                val type = if (kind == LibraryMediaKind.Video) PHAssetResourceTypeVideo else PHAssetResourceTypePhoto
                PHAssetCreationRequest.creationRequestForAsset().addResourceWithType(
                    type,
                    fileURL = NSURL.fileURLWithPath(path),
                    options = options,
                )
            },
            completionHandler = { success, _ -> continuation.resume(success) },
        )
    }
