package com.orbin.app.navigation

import com.orbin.core.model.AppSettings
import com.orbin.core.model.mediaMimeType
import com.orbin.domain.repository.DownloadRepository
import com.orbin.platform.DownloadsList
import com.orbin.platform.LibraryDestination
import com.orbin.platform.LibraryFile
import com.orbin.platform.LibraryMediaKind
import com.orbin.platform.LibrarySource
import com.orbin.platform.ListedDownload
import com.orbin.platform.PhotosConsent
import com.orbin.platform.SaveFailure
import com.orbin.platform.SaveResult
import com.orbin.platform.SaveToLibrary
import com.orbin.platform.libraryMediaKind
import com.orbin.platform.librarySource
import com.orbin.presentation.feed.FeedMedia
import com.orbin.presentation.media.LibrarySaveChoice
import com.orbin.presentation.media.ViewerFile
import com.orbin.presentation.media.librarySaveChoice
import kotlinx.coroutines.CancellationException

/**
 * Saves the file on screen. Private app Downloads is the default. A photo or video is copied to
 * the system gallery only after the reader confirms. When the file is not on disk yet, a private
 * save is handed to the download queue so it still shows up in Downloads.
 */
class DisplayedFileSaver(
    private val library: SaveToLibrary,
    private val stage: suspend (url: String, fileName: String) -> String?,
    private val enqueue: suspend (url: String, fileName: String, privateTarget: Boolean) -> Long,
) {
    suspend fun save(request: DisplayedSave): SaveResult {
        val choice =
            librarySaveChoice(
                fileName = request.fileName,
                sourceAccepted = librarySource(request.sourceUrl) == LibrarySource.Accepted,
                photoOrVideo = libraryMediaKind(request.fileName) != LibraryMediaKind.Other,
                privateSavedFiles = request.privateSavedFiles,
                askBeforePhotos = request.askBeforePhotos,
                permitted = true,
                consented = request.consented,
            )
        return when (choice) {
            LibrarySaveChoice.Refused -> SaveResult.Failed(SaveFailure.Refused)
            is LibrarySaveChoice.Ask -> SaveResult.NeedsConsent
            LibrarySaveChoice.Private ->
                place(request, LibraryDestination.PrivateDownloads, PhotosConsent(granted = false))
            LibrarySaveChoice.Photos ->
                place(request, LibraryDestination.Photos, PhotosConsent(granted = true))
        }
    }

    private suspend fun place(
        request: DisplayedSave,
        destination: LibraryDestination,
        consent: PhotosConsent,
    ): SaveResult {
        val staged =
            try {
                stage(request.sourceUrl, request.fileName)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        if (staged == null) return queuePrivate(request, destination)
        return library.save(
            LibraryFile(
                path = staged,
                fileName = request.fileName,
                mimeType = mediaMimeType(request.fileName.substringAfterLast('.', "")),
                sourceUrl = request.sourceUrl,
            ),
            destination,
            consent,
        )
    }

    private suspend fun queuePrivate(
        request: DisplayedSave,
        destination: LibraryDestination,
    ): SaveResult {
        if (destination != LibraryDestination.PrivateDownloads) return SaveResult.Failed(SaveFailure.Missing)
        val id =
            try {
                enqueue(request.sourceUrl, request.fileName, true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                return SaveResult.Failed(SaveFailure.Storage)
            }
        return if (id < 0L) SaveResult.Failed(SaveFailure.Storage) else SaveResult.Queued
    }
}

/** Writes a finished [SaveToLibrary] place into the Downloads list. */
class RepositoryDownloadsList(
    private val downloads: DownloadRepository,
) : DownloadsList {
    override suspend fun register(entry: ListedDownload): Boolean =
        downloads.recordSaved(entry.sourceUrl, entry.fileName, entry.privateFile)
}

data class DisplayedSave(
    val fileName: String,
    val sourceUrl: String,
    val privateSavedFiles: Boolean,
    val askBeforePhotos: Boolean,
    val consented: Boolean,
)

internal fun ViewerFile.toDisplayedSave(
    settings: AppSettings,
    consented: Boolean,
) = DisplayedSave(
    fileName = name,
    sourceUrl = url,
    privateSavedFiles = settings.privateSavedFiles,
    askBeforePhotos = settings.askBeforePhotos,
    consented = consented,
)

internal fun FeedMedia.toDisplayedSave(
    settings: AppSettings,
    consented: Boolean,
): DisplayedSave {
    val extension = extension.trim().removePrefix(".")
    val name =
        fileName.ifBlank {
            if (extension.isBlank()) id else "$id.$extension"
        }
    return DisplayedSave(
        fileName = name,
        sourceUrl = sourceUrl,
        privateSavedFiles = settings.privateSavedFiles,
        askBeforePhotos = settings.askBeforePhotos,
        consented = consented,
    )
}
