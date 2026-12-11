package com.orbin.data.repository

import com.orbin.core.model.DownloadMediaContext
import com.orbin.core.model.DownloadOrganization
import com.orbin.core.model.DownloadRecord
import com.orbin.core.model.DownloadStatus
import com.orbin.core.model.PermanentContentFilter
import com.orbin.data.database.dao.DownloadDao
import com.orbin.data.database.entity.DownloadEntity
import com.orbin.domain.repository.DownloadRepository
import com.orbin.network.NetworkConfig
import io.ktor.http.Url
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlin.time.Clock

interface DownloadPlatformQueue {
    suspend fun enqueue(id: Long)

    suspend fun cancelAll() = Unit

    suspend fun privateFileExists(id: Long): Boolean = false

    fun writeTextFile(
        fileName: String,
        content: String,
    ): Boolean

    fun saveFile(
        path: String,
        fileName: String,
        mimeType: String,
    ): Boolean = false

    /**
     * Whether a completed download of [fileName] under [relativeDir] is still on the device.
     * Defaults to true so a missing platform check does not re-fetch a file that is already saved.
     */
    fun downloadedFileExists(
        fileName: String,
        relativeDir: String,
    ): Boolean = true
}

class DownloadRepositoryImpl(
    private val dao: DownloadDao,
    private val queue: DownloadPlatformQueue? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val settings: com.orbin.domain.repository.SettingsRepository? = null,
) : DownloadRepository {
    private var lastId = 0L
    private val idMutex = Mutex()

    private fun nextIdLocked(): Long {
        val now = Clock.System.now().toEpochMilliseconds()
        lastId = maxOf(now, lastId + 1)
        return lastId
    }

    private suspend fun downloadOrganization(): DownloadOrganization {
        val repo = settings ?: return DownloadOrganization.BY_BOARD_THEN_THREAD
        return repo.settings
            .first()
            .androidReader.downloadOrganization
    }

    override fun observeDownloads(): Flow<List<DownloadRecord>> =
        dao.observeAll().map { entities ->
            entities.map { it.toDomain() }
        }

    override suspend fun enqueue(
        url: String,
        fileName: String,
        boardId: String?,
        threadId: Long?,
        threadTitle: String?,
        mediaContext: DownloadMediaContext?,
        privateTarget: Boolean,
    ): Long =
        withContext(ioDispatcher) {
            val uri = runCatching { Url(url) }.getOrNull()
            if (uri?.protocol?.name?.lowercase() !in ALLOWED_SCHEMES) return@withContext SKIPPED_ID
            if (PermanentContentFilter.matchesAny(listOf(fileName, threadTitle))) {
                return@withContext SKIPPED_ID
            }
            val safeName = sanitizeFileName(fileName)
            val relativeDir =
                buildRelativeDir(downloadOrganization(), boardId, threadId, threadTitle)
            enqueueExistingOrNew(url, safeName, relativeDir, mediaContext, privateTarget)
        }

    private suspend fun enqueueExistingOrNew(
        url: String,
        safeName: String,
        relativeDir: String,
        mediaContext: DownloadMediaContext?,
        privateTarget: Boolean,
    ): Long =
        idMutex.withLock {
            val existing =
                dao.findByTarget(url, safeName, relativeDir).filter {
                    it.privateTarget == privateTarget &&
                        it.mediaContextJson == mediaContext?.let { context -> Json.encodeToString(context) }
                }
            val filePresent =
                if (privateTarget) {
                    val completed = existing.firstOrNull { it.status == DownloadStatus.COMPLETED.name }
                    completed != null && queue?.privateFileExists(completed.id) == true
                } else {
                    queue?.downloadedFileExists(safeName, relativeDir) != false
                }
            when (val decision = decideEnqueue(existing, filePresent)) {
                is EnqueueDecision.ReturnExisting -> decision.id
                is EnqueueDecision.Requeue -> {
                    dao.updateStatus(decision.id, DownloadStatus.QUEUED.name)
                    queue?.enqueue(decision.id)
                    decision.id
                }
                is EnqueueDecision.InsertNew -> insertNew(url, safeName, relativeDir, mediaContext, privateTarget)
            }
        }

    private suspend fun insertNew(
        url: String,
        safeName: String,
        relativeDir: String,
        mediaContext: DownloadMediaContext?,
        privateTarget: Boolean,
    ): Long {
        val id = nextIdLocked()
        dao.upsert(
            DownloadEntity(
                id = id,
                url = url,
                fileName = safeName,
                status = DownloadStatus.QUEUED.name,
                createdAtMillis = id,
                relativeDir = relativeDir,
                mediaContextJson = mediaContext?.let { Json.encodeToString(it) },
                privateTarget = privateTarget,
            ),
        )
        queue?.enqueue(id)
        return id
    }

    override suspend fun refreshStatuses() = Unit

    override suspend fun clearHistory() {
        withContext(ioDispatcher) {
            idMutex.withLock {
                queue?.cancelAll()
                dao.clear()
            }
        }
    }

    override suspend fun retry(id: Long): Long =
        withContext(ioDispatcher) {
            idMutex.withLock {
                val entity = dao.getById(id) ?: return@withContext SKIPPED_ID
                val uri = runCatching { Url(entity.url) }.getOrNull()
                if (uri?.protocol?.name?.lowercase() !in ALLOWED_SCHEMES) return@withContext SKIPPED_ID

                dao.updateStatus(id, DownloadStatus.QUEUED.name)
                queue?.enqueue(id)
                id
            }
        }

    override suspend fun writeTextFile(
        fileName: String,
        content: String,
    ): Boolean =
        withContext(ioDispatcher) {
            queue?.writeTextFile(fileName, content) ?: false
        }

    override suspend fun saveFile(
        path: String,
        fileName: String,
        mimeType: String,
    ): Boolean =
        withContext(ioDispatcher) {
            queue?.saveFile(path, fileName, mimeType) ?: false
        }

    override suspend fun recordSaved(
        url: String,
        fileName: String,
        privateFile: Boolean,
    ): Boolean =
        withContext(ioDispatcher) {
            val uri = runCatching { Url(url) }.getOrNull()
            if (uri?.protocol?.name?.lowercase() !in ALLOWED_SCHEMES) return@withContext false
            if (PermanentContentFilter.matches(fileName)) return@withContext false
            val safeName = sanitizeFileName(fileName)
            idMutex.withLock {
                val existing =
                    dao.findByTarget(url, safeName, LIBRARY_DIR).any {
                        it.privateTarget == privateFile && it.status == DownloadStatus.COMPLETED.name
                    }
                if (existing) return@withLock true
                val id = nextIdLocked()
                dao.upsert(
                    DownloadEntity(
                        id = id,
                        url = url,
                        fileName = safeName,
                        status = DownloadStatus.COMPLETED.name,
                        createdAtMillis = id,
                        relativeDir = LIBRARY_DIR,
                        privateTarget = privateFile,
                    ),
                )
                true
            }
        }

    private fun DownloadEntity.toDomain(): DownloadRecord =
        DownloadRecord(
            id = id,
            url = url,
            fileName = fileName,
            status = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.QUEUED),
            createdAtMillis = createdAtMillis,
            downloadedBytes = 0L,
            totalBytes = null,
        )

    private companion object {
        const val SKIPPED_ID = -1L
        const val LIBRARY_DIR = "library/"
        val ALLOWED_SCHEMES = setOf("https")
    }
}

fun downloadRequestHeaders(url: String): Map<String, String> =
    buildMap {
        put("User-Agent", NetworkConfig.DEFAULT_USER_AGENT)
        put("Accept", DOWNLOAD_ACCEPT)
        downloadOriginReferer(url)?.let { put("Referer", it) }
    }

private fun downloadOriginReferer(url: String): String? {
    val uri = runCatching { Url(url) }.getOrNull() ?: return null
    if (!uri.protocol.name.equals("https", ignoreCase = true) || uri.host.isBlank()) return null
    val portSuffix = if (uri.port == HTTPS_PORT || uri.port == DEFAULT_HTTPS_PORT) "" else ":${uri.port}"
    return "https://${uri.host}$portSuffix/"
}

private const val HTTPS_PORT = 443
private const val DEFAULT_HTTPS_PORT = -1
private const val DOWNLOAD_ACCEPT = "image/avif,image/webp,image/*,video/*,audio/*,*/*;q=0.8"
private const val MAX_PATH_SEGMENT_LENGTH = 80
private const val MAX_FILENAME_LENGTH = 200
private val UNSAFE_PATH_CHARS = Regex("""[/\\:*?"<>|]""")

fun sanitizeFileName(raw: String): String {
    val base = raw.substringAfterLast('/').substringAfterLast('\\')
    val cleaned =
        base
            .filterNot { it.isISOControl() }
            .replace(UNSAFE_PATH_CHARS, "_")
            .replace("..", "_")
            .trim(' ', '.')
            .takeLast(MAX_FILENAME_LENGTH)
    return cleaned.ifBlank { "download" }
}

fun sanitizePathSegment(raw: String): String {
    val cleaned =
        raw
            .filterNot { it.isISOControl() }
            .replace(UNSAFE_PATH_CHARS, "_")
            .replace("..", "_")
            .trim(' ', '.')
            .take(MAX_PATH_SEGMENT_LENGTH)
    return cleaned.ifBlank { "misc" }
}

fun buildRelativeDir(
    organization: DownloadOrganization,
    boardId: String?,
    threadId: Long?,
    threadTitle: String?,
): String {
    val boardSegment = boardId?.takeIf { it.isNotBlank() }?.let(::sanitizePathSegment)
    val threadSegment =
        threadId?.let { id ->
            val title = threadTitle?.trim().orEmpty()
            sanitizePathSegment(if (title.isNotBlank()) "$id - $title" else id.toString())
        }
    val segments =
        when (organization) {
            DownloadOrganization.FLAT -> emptyList()
            DownloadOrganization.BY_BOARD -> listOfNotNull(boardSegment)
            DownloadOrganization.BY_BOARD_THEN_THREAD -> listOfNotNull(boardSegment, threadSegment)
            DownloadOrganization.BY_THREAD -> listOfNotNull(threadSegment)
        }
    return if (segments.isEmpty()) "" else segments.joinToString("/", postfix = "/")
}
