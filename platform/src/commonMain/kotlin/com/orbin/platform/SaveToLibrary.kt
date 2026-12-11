package com.orbin.platform

/**
 * A file already on disk. [path] is the staged copy. [sourceUrl] is the https address it came from.
 * Fetching stays with the caller.
 */
data class LibraryFile(
    val path: String,
    val fileName: String,
    val mimeType: String?,
    val sourceUrl: String,
)

/** The reader confirmed a copy into the system Photos or Gallery library. Absent means do not export. */
data class PhotosConsent(
    val granted: Boolean,
)

/** Where the bytes go. Photos is never implied by a missing flag. */
enum class LibraryDestination {
    PrivateDownloads,
    Photos,
}

/** One row for the Downloads list. [privateFile] is an app-scoped copy, not a Photos export. */
data class ListedDownload(
    val fileName: String,
    val sourceUrl: String,
    val path: String,
    val mimeType: String?,
    val privateFile: Boolean,
)

/** Told about a finished save so the Downloads list can show it. Returning false is a failed save. */
fun interface DownloadsList {
    suspend fun register(entry: ListedDownload): Boolean
}

/** What happened to one save. [NeedsConsent] means nothing was written. */
sealed interface SaveResult {
    data class Private(
        val path: String,
        val fileName: String,
    ) : SaveResult

    data class Photos(
        val fileName: String,
    ) : SaveResult

    /** The file was not local yet, so the caller's download queue owns it and lists it. */
    data object Queued : SaveResult

    data object NeedsConsent : SaveResult

    data class Failed(
        val reason: SaveFailure,
    ) : SaveResult
}

enum class SaveFailure {
    Refused,
    Missing,
    Storage,
    PhotosDenied,
    List,
}

/** The platform half of a copy. A null or [StoreExport.Denied] result writes nothing the caller can see. */
interface LibraryStore {
    /** Copies into the app's Downloads storage. Returns the new path, or null when the copy fails. */
    suspend fun copyPrivate(
        sourcePath: String,
        fileName: String,
    ): String?

    /**
     * Copies into the system Photos or Gallery library.
     * Returns [StoreExport.Denied] without writing when [consent] is not granted.
     */
    suspend fun exportToPhotos(
        sourcePath: String,
        fileName: String,
        mimeType: String?,
        consent: PhotosConsent,
    ): StoreExport
}

sealed interface StoreExport {
    data object Denied : StoreExport

    data object Failed : StoreExport

    data class Saved(
        val reference: String,
    ) : StoreExport
}

/**
 * Places a staged file. Private app Downloads is the path [LibraryDestination.PrivateDownloads]
 * always takes, and it never touches Photos. A Photos or Gallery copy runs only for a file that
 * library can hold and only when [consent] is granted. Either way a successful place is registered
 * on [downloads] so the Downloads list shows it.
 *
 * [permit] is the caller's last refusal, used for the permanent content filter. A refused file is
 * not copied.
 */
class SaveToLibrary(
    private val store: LibraryStore,
    private val downloads: DownloadsList,
    private val permit: (LibraryFile) -> Boolean,
) {
    suspend fun save(
        file: LibraryFile,
        destination: LibraryDestination,
        consent: PhotosConsent,
    ): SaveResult {
        if (file.fileName.isBlank() || file.path.isBlank()) return SaveResult.Failed(SaveFailure.Missing)
        if (librarySource(file.sourceUrl) != LibrarySource.Accepted || !permit(file)) {
            return SaveResult.Failed(SaveFailure.Refused)
        }
        return when (destination) {
            LibraryDestination.PrivateDownloads -> savePrivate(file)
            LibraryDestination.Photos -> savePhotos(file, consent)
        }
    }

    private suspend fun savePrivate(file: LibraryFile): SaveResult {
        val copied = store.copyPrivate(file.path, file.fileName) ?: return SaveResult.Failed(SaveFailure.Storage)
        return finish(file, copied, privateFile = true, photos = false)
    }

    private suspend fun savePhotos(
        file: LibraryFile,
        consent: PhotosConsent,
    ): SaveResult {
        val kind = libraryMediaKind(file.fileName)
        if (kind == LibraryMediaKind.Other) return savePrivate(file)
        if (!consent.granted) return SaveResult.NeedsConsent
        return when (val exported = store.exportToPhotos(file.path, file.fileName, file.mimeType, consent)) {
            StoreExport.Denied -> SaveResult.Failed(SaveFailure.PhotosDenied)
            StoreExport.Failed -> SaveResult.Failed(SaveFailure.Storage)
            is StoreExport.Saved -> finish(file, exported.reference, privateFile = false, photos = true)
        }
    }

    private suspend fun finish(
        file: LibraryFile,
        reference: String,
        privateFile: Boolean,
        photos: Boolean,
    ): SaveResult {
        // A Photos reference is a content URI or the staged cache path, not the name to show.
        val storedName =
            if (photos) {
                libraryFileName(file.fileName)
            } else {
                reference
                    .substringAfterLast('/')
                    .substringAfterLast('\\')
                    .ifBlank { libraryFileName(file.fileName) }
            }
        val listed =
            downloads.register(
                ListedDownload(
                    fileName = storedName,
                    sourceUrl = file.sourceUrl,
                    path = reference,
                    mimeType = file.mimeType,
                    privateFile = privateFile,
                ),
            )
        if (!listed) return SaveResult.Failed(SaveFailure.List)
        return if (photos) SaveResult.Photos(storedName) else SaveResult.Private(reference, storedName)
    }
}
