package com.orbin.domain.repository

import com.orbin.core.model.DownloadMediaContext
import com.orbin.core.model.DownloadRecord
import kotlinx.coroutines.flow.Flow

/**
 * Enqueues media downloads and exposes their history. Implemented in :data over the platform
 * download manager, which provides notifications, resume and retry natively.
 */
interface DownloadRepository {
    /** Observe download history, most recent first. */
    fun observeDownloads(): Flow<List<DownloadRecord>>

    /**
     * Enqueue a download of [url] saved as [fileName]. Returns the platform download id.
     *
     * [boardId], [threadId] and [threadTitle] are optional context used to place the file into a
     * subfolder per the user's download-organization setting; omit them (or pass none) for a
     * download with no thread context, which always lands in the flat downloads folder.
     */
    suspend fun enqueue(
        url: String,
        fileName: String,
        boardId: String? = null,
        threadId: Long? = null,
        threadTitle: String? = null,
        mediaContext: DownloadMediaContext? = null,
        privateTarget: Boolean = false,
    ): Long

    /** Mark a recorded download with the latest known [com.orbin.core.model.DownloadStatus]. */
    suspend fun refreshStatuses()

    suspend fun clearHistory()

    /** Retry a failed download by its record id. */
    suspend fun retry(id: Long): Long

    /**
     * Writes [content] as a text file named [fileName] into the user's configured download folder,
     * falling back to Downloads/Orbin when no custom folder is configured. Returns false if the
     * write fails.
     */
    suspend fun writeTextFile(
        fileName: String,
        content: String,
    ): Boolean

    /**
     * Copies the file at [path] into the downloads folder as [fileName] ([mimeType]), as
     * [writeTextFile] does for text. Returns false if the copy fails or the platform has no folder.
     */
    suspend fun saveFile(
        path: String,
        fileName: String,
        mimeType: String,
    ): Boolean = false

    /**
     * Records a file that is already in app Downloads or the system gallery, so the Downloads list
     * shows it. Does not start a transfer. Returns false when the address or the name is refused.
     * A second record of the same completed file is not added.
     */
    suspend fun recordSaved(
        url: String,
        fileName: String,
        privateFile: Boolean = true,
    ): Boolean = false
}
