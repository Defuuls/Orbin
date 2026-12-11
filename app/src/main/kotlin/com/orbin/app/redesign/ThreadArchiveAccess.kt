package com.orbin.app.redesign

import com.orbin.core.model.Thread
import com.orbin.data.deletedarchive.DeletedThreadArchiveLookup
import com.orbin.data.deletedarchive.KtorArchiveTransport
import com.orbin.data.deletedarchive.ShippedDeletedThreadArchiveRegistry
import com.orbin.data.deletedarchive.archiveHttpClient
import com.orbin.domain.repository.DownloadRepository
import com.orbin.domain.repository.ThreadArchiveRepository
import com.orbin.network.archive.forDeletedThreadArchives
import com.orbin.presentation.archive.ArchiveAccess
import com.orbin.presentation.archive.ArchiveLookup
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.OkHttpClient

private const val ZIP_MIME = "application/zip"

/**
 * The shipped archive, contacted only when [enabled] is non-empty.
 * The client is the shared one with its cookie jar removed.
 */
internal fun threadArchiveAccess(
    client: OkHttpClient,
    enabled: suspend () -> Set<String>,
): ArchiveAccess {
    val stripped = client.forDeletedThreadArchives()
    val transport = KtorArchiveTransport(archiveHttpClient(OkHttp.create { preconfigured = stripped }))
    return ArchiveAccess(
        hostName = "4plebs",
        lookup =
            ArchiveLookup { board, number ->
                DeletedThreadArchiveLookup(ShippedDeletedThreadArchiveRegistry(transport, enabled()))
                    .lookup(board, number)
            },
    )
}

/** Writes the thread page into Downloads. A failed archive or copy is false, and the temp file is removed. */
internal suspend fun saveThreadPage(
    archive: ThreadArchiveRepository,
    downloads: DownloadRepository,
    thread: Thread,
): Boolean {
    val saved = runCatching { archive.archive(thread) }.getOrNull() ?: return false
    val wrote = downloads.saveFile(saved.path, saved.fileName, ZIP_MIME)
    runCatching { java.io.File(saved.path).delete() }
    return wrote
}
