package com.orbin.ios

import com.orbin.core.model.AppSettings
import com.orbin.core.model.DownloadMediaContext
import com.orbin.core.model.DownloadRecord
import com.orbin.core.model.DownloadStatus
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.PRIVATE_SAVED_FILES_BY_DEFAULT
import com.orbin.core.model.PermanentContentFilter
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.allowsSystemNetworkFeatures
import com.orbin.core.model.downloadContext
import com.orbin.core.model.libraryRecord
import com.orbin.data.database.dao.DownloadDao
import com.orbin.data.database.entity.DownloadEntity
import com.orbin.data.repository.EnqueueDecision
import com.orbin.data.repository.decideEnqueue
import com.orbin.domain.repository.ManagedMediaFiles
import com.orbin.domain.repository.MediaLibraryRepository
import com.orbin.network.ktor.MAX_BUFFERED_MEDIA_BYTES
import com.orbin.network.ktor.readBoundedBytes
import io.ktor.client.HttpClient
import io.ktor.client.plugins.onDownload
import io.ktor.client.request.prepareGet
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.time.Clock

/** Where a saved file lands on the device. */
enum class SaveTarget {
    /** The Photos library, as a photo (still or animated). */
    PHOTO,

    /** The Photos library, as a video. */
    VIDEO,

    /** The app's folder in the Files app: everything Photos does not take, WebM above all. */
    FILE,
}

/**
 * The platform half of saving. iOS puts photos and videos in the Photos library and the rest in
 * the app's folder in Files ([folder] is the subfolder there); it throws when it cannot.
 */
fun interface MediaStore {
    suspend fun save(
        bytes: ByteArray,
        fileName: String,
        folder: String,
        target: SaveTarget,
    )

    suspend fun saveOwned(
        bytes: ByteArray,
        storageKey: String,
    ): Boolean = false

    suspend fun ownedFileExists(storageKey: String): Boolean = false
}

/** Fetches [url]'s body, reporting bytes received and the total when known; throws on failure. */
typealias MediaFetch = suspend (url: String, onProgress: (received: Long, total: Long?) -> Unit) -> ByteArray

/**
 * iOS background-session adapter. A transfer task survives app suspension, and completed files
 * remain in Application Support until the Photos/Files save succeeds.
 */
interface DurableMediaFetch {
    suspend fun fetch(
        id: Long,
        url: String,
        onProgress: (received: Long, total: Long?) -> Unit,
    ): ByteArray

    suspend fun hasPendingTransfer(
        id: Long,
        url: String,
    ): Boolean

    fun didSave(id: Long)
}

/**
 * Saving files from threads, and the list the Downloads tab shows: the iOS counterpart of Android's
 * `DownloadRepositoryImpl`, over the same `downloads` table in the shared database.
 *
 * Android hands a file to the system download manager; iOS uses a device-managed background
 * URLSession and hands the completed file to [store]. The rules are Android's: https only, nothing
 * the permanent filter catches is saved, and a remote file name can never leave its folder.
 */
class MediaDownloads(
    private val dao: DownloadDao,
    private val store: MediaStore,
    private val fetch: MediaFetch,
    private val scope: CoroutineScope,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val durableFetch: DurableMediaFetch? = null,
    private val fileExists: (fileName: String, folder: String) -> Boolean = { _, _ -> true },
    val mediaLibrary: MediaLibraryRepository? = null,
    val managedMediaFiles: ManagedMediaFiles? = null,
    private val mediaSettings: Flow<AppSettings>? = null,
    val resolveSavedBoard: suspend (
        providerId: String,
        boardId: String,
    ) -> com.orbin.core.model.Board? = { _, _ -> null },
) {
    // Bytes so far of the saves in flight, by record id.
    private val progress = MutableStateFlow<Map<Long, Pair<Long, Long?>>>(emptyMap())
    private val enqueueMutex = Mutex()

    /** Every save, most recent first, with live progress for the ones still running. */
    val records: StateFlow<List<DownloadRecord>> =
        combine(dao.observeAll(), progress) { entities, live -> entities.map { it.toRecord(live[it.id]) } }
            .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private var lastId = 0L
    private val transferGate = Semaphore(MAX_CONCURRENT_TRANSFERS)

    init {
        // Reattach to background URLSession tasks, or consume a file that completed while the
        // app was suspended. Only records without a surviving transfer need a manual retry.
        scope.launch {
            val reattach = mutableListOf<DownloadEntity>()
            enqueueMutex.withLock {
                dao.all().filter { it.status in UNFINISHED }.forEach { entry ->
                    if (durableFetch?.hasPendingTransfer(entry.id, entry.url) == true) {
                        dao.updateStatus(entry.id, DownloadStatus.RUNNING.name)
                        reattach += entry
                    } else {
                        dao.updateStatus(entry.id, DownloadStatus.FAILED.name)
                    }
                }
            }
            reattach.forEach { entry ->
                scope.launch {
                    transfer(entry.id, entry.url, entry.fileName, entry.relativeDir)
                }
            }
        }
    }

    /**
     * Saves [file] from the thread [thread] (titled [threadTitle]). Returns false, saving nothing,
     * when the file may not be saved: not https, or caught by the permanent filter.
     */
    fun save(
        file: MediaAttachment,
        thread: ThreadKey,
        threadTitle: String?,
        privateTarget: Boolean? = null,
        postId: Long? = null,
    ): Boolean {
        val url = safeExternalLink(file.sourceUrl) ?: return false
        val name = downloadFileName(file)
        if (PermanentContentFilter.matchesAny(listOf(name, file.originalFileName, threadTitle))) return false
        val folder = downloadFolder(thread.board.value, thread.thread.value, threadTitle)
        val mediaContextJson = Json.encodeToString(file.downloadContext(thread, postId))
        scope.launch {
            // Resolve persisted policy before enqueueing any transfer or public-storage side effect.
            val savePrivately =
                privateTarget ?: mediaSettings?.first()?.privateSavedFiles ?: PRIVATE_SAVED_FILES_BY_DEFAULT
            val job =
                enqueueMutex.withLock {
                    val existing =
                        dao.findByTarget(url, name, folder).filter {
                            it.privateTarget == savePrivately && it.mediaContextJson == mediaContextJson
                        }
                    val present =
                        if (savePrivately) {
                            val completed = existing.firstOrNull { it.status == DownloadStatus.COMPLETED.name }
                            completed != null && store.ownedFileExists("download-${completed.id}")
                        } else {
                            fileExists(name, folder)
                        }
                    when (val decision = decideEnqueue(existing, present)) {
                        is EnqueueDecision.ReturnExisting -> null
                        is EnqueueDecision.Requeue -> {
                            dao.updateStatus(decision.id, DownloadStatus.RUNNING.name)
                            TransferJob(decision.id, url, name, folder)
                        }
                        EnqueueDecision.InsertNew -> {
                            val id = nextId()
                            dao.upsert(
                                DownloadEntity(
                                    id = id,
                                    url = url,
                                    fileName = name,
                                    status = DownloadStatus.RUNNING.name,
                                    createdAtMillis = now(),
                                    relativeDir = folder,
                                    mediaContextJson = mediaContextJson,
                                    privateTarget = savePrivately,
                                ),
                            )
                            TransferJob(id, url, name, folder)
                        }
                    }
                }
            if (job != null) transfer(job.id, job.url, job.name, job.folder)
        }
        return true
    }

    /** Tries a failed save again, into the folder it was first meant for. */
    fun retry(id: Long) {
        scope.launch {
            val entry =
                enqueueMutex.withLock {
                    val found = dao.getById(id) ?: return@withLock null
                    if (found.status == DownloadStatus.RUNNING.name ||
                        found.status == DownloadStatus.COMPLETED.name
                    ) {
                        return@withLock null
                    }
                    val safeUrl = safeExternalLink(found.url)
                    if (safeUrl == null) {
                        dao.updateStatus(id, DownloadStatus.FAILED.name)
                        return@withLock null
                    }
                    dao.updateStatus(id, DownloadStatus.RUNNING.name)
                    found.copy(url = safeUrl)
                } ?: return@launch
            transfer(id, entry.url, entry.fileName, entry.relativeDir)
        }
    }

    /** Forgets the list. The saved files stay where they were saved. */
    fun clear() {
        scope.launch {
            enqueueMutex.withLock { dao.clear() }
        }
    }

    private suspend fun transfer(
        id: Long,
        url: String,
        name: String,
        folder: String,
    ) {
        val saved =
            runCatching {
                transferGate.withPermit {
                    val onProgress: (Long, Long?) -> Unit = { received, total ->
                        progress.update { it + (id to (received to total)) }
                    }
                    // A background transfer runs in a system daemon, which resolves names with the
                    // device's DNS. Under strict encrypted DNS the save stays in this process.
                    val durable = durableFetch?.takeIf { systemTransfersAllowed() }
                    val bytes = durable?.fetch(id, url, onProgress) ?: fetch(url, onProgress)
                    val entry = checkNotNull(dao.getById(id)) { "Download was removed" }
                    val context =
                        entry.mediaContextJson?.let {
                            runCatching { Json.decodeFromString<DownloadMediaContext>(it) }.getOrNull()
                        }
                    var owned = false
                    if (context != null && mediaLibrary != null) {
                        val record = context.libraryRecord(id, url, name, bytes.size.toLong(), now())
                        check(store.saveOwned(bytes, record.storageKey)) { "Could not store the private original" }
                        mediaLibrary.put(record)
                        owned = true
                    }
                    if (entry.privateTarget) {
                        check(owned) { "Private media storage is not available" }
                    } else {
                        store.save(bytes, name, folder, saveTargetOf(name))
                    }
                    durableFetch?.didSave(id)
                }
            }.onFailure { if (it is CancellationException) throw it }
        progress.update { it - id }
        dao.updateStatus(id, if (saved.isSuccess) DownloadStatus.COMPLETED.name else DownloadStatus.FAILED.name)
    }

    /** Without settings (tests, previews) nothing has asked for strict mode. */
    private suspend fun systemTransfersAllowed(): Boolean = mediaSettings?.first()?.allowsSystemNetworkFeatures ?: true

    // Negative, like Android's direct transfers, and never repeated even within a millisecond.
    private fun nextId(): Long {
        lastId = minOf(-now(), lastId - 1)
        return lastId
    }
}

/** Fetching through the app's own client, so a save sends the same headers as the app's reads. */
fun ktorMediaFetch(client: HttpClient): MediaFetch =
    { url, onProgress ->
        client.prepareGet(url) { onDownload { received, total -> onProgress(received, total) } }.execute { response ->
            check(response.status.isSuccess()) { "HTTP ${response.status.value}" }
            response.readBoundedBytes(MAX_BUFFERED_MEDIA_BYTES)
        }
    }

/** WebM is converted for Photos; the owned original is always retained in its source format. */
internal fun saveTargetOf(fileName: String): SaveTarget =
    when (fileName.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg", "png", "gif", "heic" -> SaveTarget.PHOTO
        "mp4", "m4v", "mov", "webm" -> SaveTarget.VIDEO
        else -> SaveTarget.FILE
    }

/**
 * A safe basename for [file]: its uploaded name (with its extension), never a path, a traversal or
 * a control character. The same cleanup as Android's `sanitizeFileName`.
 */
internal fun downloadFileName(file: MediaAttachment): String {
    val uploaded = file.originalFileName.ifBlank { file.id }
    val withExtension =
        if (file.extension.isNotBlank() &&
            !uploaded.contains('.')
        ) {
            "$uploaded.${file.extension.trimStart('.')}"
        } else {
            uploaded
        }
    val cleaned =
        withExtension
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .filterNot { it.isISOControl() }
            .replace(UNSAFE_PATH_CHARS, "_")
            .replace("..", "_")
            .trim(' ', '.')
            .takeLast(MAX_FILE_NAME_LENGTH)
    return cleaned.ifBlank { "download" }
}

/** "g/123 - Title/": the board, then the thread, as Android organises its downloads by default. */
internal fun downloadFolder(
    board: String,
    thread: Long,
    threadTitle: String?,
): String {
    val title = threadTitle?.trim().orEmpty()
    return pathSegment(board) + "/" + pathSegment(if (title.isNotBlank()) "$thread - $title" else "$thread") + "/"
}

private fun pathSegment(raw: String): String =
    raw
        .filterNot { it.isISOControl() }
        .replace(UNSAFE_PATH_CHARS, "_")
        .replace("..", "_")
        .trim(' ', '.')
        .take(MAX_PATH_SEGMENT_LENGTH)
        .ifBlank { "misc" }

private fun DownloadEntity.toRecord(live: Pair<Long, Long?>?): DownloadRecord =
    DownloadRecord(
        id = id,
        url = url,
        fileName = fileName,
        status = DownloadStatus.entries.firstOrNull { it.name == status } ?: DownloadStatus.FAILED,
        createdAtMillis = createdAtMillis,
        downloadedBytes = live?.first ?: 0L,
        totalBytes = live?.second,
    )

private data class TransferJob(
    val id: Long,
    val url: String,
    val name: String,
    val folder: String,
)

private val UNFINISHED = setOf(DownloadStatus.QUEUED.name, DownloadStatus.RUNNING.name)
private val UNSAFE_PATH_CHARS = Regex("""[/\\:*?"<>|]""")
private const val MAX_CONCURRENT_TRANSFERS = 1
private const val MAX_FILE_NAME_LENGTH = 200
private const val MAX_PATH_SEGMENT_LENGTH = 80
