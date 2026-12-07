package com.orbin.ios

import com.orbin.core.model.AppSettings
import com.orbin.core.model.BoardId
import com.orbin.core.model.DownloadStatus
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.data.database.dao.DownloadDao
import com.orbin.data.database.entity.DownloadEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MediaDownloadsTest {
    private val thread = ThreadKey(ProviderId("site"), BoardId("g"), ThreadId(42))

    private class Saved(
        val bytes: ByteArray,
        val fileName: String,
        val folder: String,
        val target: SaveTarget,
    )

    @Test
    fun aSavedFileIsFetchedStoredAndListedAsSaved() =
        runTest {
            val dao = FakeDownloadDao()
            val saved = mutableListOf<Saved>()
            val downloads =
                MediaDownloads(
                    dao = dao,
                    store = { bytes, name, folder, target -> saved += Saved(bytes, name, folder, target) },
                    fetch = { _, onProgress ->
                        onProgress(3, 3)
                        byteArrayOf(1, 2, 3)
                    },
                    scope = backgroundScope,
                    now = { 1_000 },
                    mediaSettings = publicSaves,
                )

            assertTrue(downloads.save(file("cat.gif"), thread, "Cats"))

            val record = downloads.records.first { it.singleOrNull()?.status == DownloadStatus.COMPLETED }.single()
            assertEquals("cat.gif", record.fileName)
            assertEquals("https://i.example/cat.gif", record.url)
            val file = saved.single()
            assertEquals(listOf<Byte>(1, 2, 3), file.bytes.toList())
            assertEquals("g/42 - Cats/", file.folder)
            assertEquals(SaveTarget.PHOTO, file.target)
        }

    @Test
    fun aFailedSaveIsListedAndRetryTriesAgain() =
        runTest {
            var attempts = 0
            val downloads =
                MediaDownloads(
                    dao = FakeDownloadDao(),
                    store = { _, _, _, _ -> },
                    fetch = { _, _ ->
                        attempts++
                        if (attempts == 1) error("offline") else byteArrayOf(0)
                    },
                    scope = backgroundScope,
                    mediaSettings = publicSaves,
                )

            downloads.save(file("clip.webm"), thread, null)
            val failed = downloads.records.first { it.singleOrNull()?.status == DownloadStatus.FAILED }.single()

            downloads.retry(failed.id)
            downloads.records.first { it.singleOrNull()?.status == DownloadStatus.COMPLETED }
            assertEquals(2, attempts)
        }

    @Test
    fun whatThePermanentFilterCatchesOrIsNotHttpsIsNeverSaved() =
        runTest {
            val downloads =
                MediaDownloads(FakeDownloadDao(), { _, _, _, _ -> }, { _, _ -> byteArrayOf() }, backgroundScope)

            assertFalse(downloads.save(file("cp.jpg"), thread, null))
            assertFalse(downloads.save(file("cat.jpg"), thread, "jailbait compilation"))
            assertFalse(downloads.save(file("cat.jpg", url = "http://i.example/cat.jpg"), thread, null))
        }

    @Test
    fun aSaveLeftRunningWhenTheAppClosedIsOfferedForRetry() =
        runTest {
            val dao = FakeDownloadDao()
            dao.upsert(DownloadEntity(-5, "https://i.example/a.jpg", "a.jpg", DownloadStatus.RUNNING.name, 0))

            val downloads = MediaDownloads(dao, { _, _, _, _ -> }, { _, _ -> byteArrayOf() }, backgroundScope)

            downloads.records.first { it.singleOrNull()?.status == DownloadStatus.FAILED }
        }

    @Test
    fun photosTakeStillsGifsAndPlayableVideosAndFilesTakeTheRest() {
        assertEquals(SaveTarget.PHOTO, saveTargetOf("a.JPG"))
        assertEquals(SaveTarget.PHOTO, saveTargetOf("a.gif"))
        assertEquals(SaveTarget.VIDEO, saveTargetOf("a.mp4"))
        assertEquals(SaveTarget.VIDEO, saveTargetOf("a.webm"))
        assertEquals(SaveTarget.VIDEO, saveTargetOf("a.WEBM"))
        assertEquals(SaveTarget.FILE, saveTargetOf("noextension"))
    }

    @Test
    fun aSaveUsesTheBackgroundSessionUnlessStrictEncryptedDnsIsOn() =
        runTest {
            for (strict in listOf(false, true)) {
                var inProcess = 0
                val background = RecordingDurableFetch()
                val downloads =
                    MediaDownloads(
                        dao = FakeDownloadDao(),
                        store = { _, _, _, _ -> },
                        fetch = { _, _ ->
                            inProcess++
                            byteArrayOf(1)
                        },
                        scope = backgroundScope,
                        now = { 1_000 },
                        durableFetch = background,
                        mediaSettings = publicSaves.map { it.copy(strictDohEnabled = strict) },
                    )

                assertTrue(downloads.save(file("clip.mp4"), thread, null))
                downloads.records.first { it.singleOrNull()?.status == DownloadStatus.COMPLETED }

                // The background session resolves names in a system daemon, outside encrypted DNS.
                assertEquals(if (strict) 0 else 1, background.fetches, "strict=$strict")
                assertEquals(if (strict) 1 else 0, inProcess, "strict=$strict")
            }
        }

    @Test
    fun savingTheSameFileTwiceDoesNotFetchItAgain() =
        runTest {
            var fetches = 0
            val dao = FakeDownloadDao()
            val downloads =
                MediaDownloads(
                    dao = dao,
                    store = { _, _, _, _ -> },
                    fetch = { _, _ ->
                        fetches++
                        byteArrayOf(1)
                    },
                    scope = backgroundScope,
                    now = { 1_000 },
                    mediaSettings = publicSaves,
                )
            val clip = file("clip.webm")

            assertTrue(downloads.save(clip, thread, null))
            downloads.records.first { it.singleOrNull()?.status == DownloadStatus.COMPLETED }
            assertTrue(downloads.save(clip, thread, null))
            testScheduler.advanceUntilIdle()

            assertEquals(1, fetches)
            assertEquals(1, dao.all().size)
        }

    @Test
    fun savingAFailedFileAgainFetchesItOnTheSameRow() =
        runTest {
            var fetches = 0
            val dao = FakeDownloadDao()
            val downloads =
                MediaDownloads(
                    dao = dao,
                    store = { _, _, _, _ -> },
                    fetch = { _, _ ->
                        fetches++
                        if (fetches == 1) error("offline") else byteArrayOf(1)
                    },
                    scope = backgroundScope,
                    now = { 1_000 },
                    mediaSettings = publicSaves,
                )
            val clip = file("clip.webm")

            assertTrue(downloads.save(clip, thread, null))
            downloads.records.first { it.singleOrNull()?.status == DownloadStatus.FAILED }
            assertTrue(downloads.save(clip, thread, null))
            downloads.records.first { it.singleOrNull()?.status == DownloadStatus.COMPLETED }

            assertEquals(2, fetches)
            assertEquals(1, dao.all().size)
        }

    @Test
    fun aSaveStaysPrivateUnlessTheReaderTurnedThatOff() =
        runTest {
            val dao = FakeDownloadDao()
            val downloads =
                MediaDownloads(
                    dao = dao,
                    store = { _, _, _, _ -> },
                    fetch = { _, _ -> byteArrayOf(1) },
                    scope = backgroundScope,
                    mediaSettings = flowOf(AppSettings.Default),
                )

            assertTrue(downloads.save(file("cat.gif"), thread, null))
            testScheduler.runCurrent()

            assertTrue(dao.all().single().privateTarget)
        }

    @Test
    fun aRemoteFileNameCannotLeaveItsFolder() {
        assertEquals("passwd.jpg", downloadFileName(file("../etc/passwd.jpg")))
        assertEquals("passwd.jpg", downloadFileName(file("a\\b\\passwd.jpg")))
        assertEquals("_hidden.jpg", downloadFileName(file("..hidden.jpg")))
        assertEquals("a_b.png", downloadFileName(file("a:b.png")))
        assertEquals("picture.png", downloadFileName(file("picture", extension = "png")))
        assertEquals("g/42/", downloadFolder("g", 42, "  "))
        assertEquals("g/42 - a_b/", downloadFolder("g", 42, "a/b"))
    }

    // These tests follow a save to the photo library, the path taken when private saves are off.
    private val publicSaves = flowOf(AppSettings.Default.copy(privateSavedFiles = false))

    private fun file(
        name: String,
        url: String = "https://i.example/$name",
        extension: String = "",
    ) = MediaAttachment(
        id = "1",
        originalFileName = name,
        extension = extension,
        type = MediaType.IMAGE,
        sourceUrl = url,
        thumbnailUrl = url,
    )
}

/** The downloads table in memory. */
private class RecordingDurableFetch : DurableMediaFetch {
    var fetches = 0

    override suspend fun fetch(
        id: Long,
        url: String,
        onProgress: (received: Long, total: Long?) -> Unit,
    ): ByteArray {
        fetches++
        return byteArrayOf(2)
    }

    override suspend fun hasPendingTransfer(
        id: Long,
        url: String,
    ): Boolean = false

    override fun didSave(id: Long) = Unit
}

private class FakeDownloadDao : DownloadDao {
    private val rows = MutableStateFlow<List<DownloadEntity>>(emptyList())

    override fun observeAll(): Flow<List<DownloadEntity>> =
        rows.map { list ->
            list.sortedByDescending {
                it.createdAtMillis
            }
        }

    override suspend fun all(): List<DownloadEntity> = rows.value

    override suspend fun upsert(entry: DownloadEntity) =
        rows.update { list ->
            list.filterNot { it.id == entry.id } +
                entry
        }

    override suspend fun updateStatus(
        id: Long,
        status: String,
    ) = rows.update { list -> list.map { if (it.id == id) it.copy(status = status) else it } }

    override suspend fun clear() = rows.update { emptyList() }

    override suspend fun getById(id: Long): DownloadEntity? = rows.value.firstOrNull { it.id == id }

    override suspend fun findByTarget(
        url: String,
        fileName: String,
        relativeDir: String,
    ): List<DownloadEntity> =
        rows.value
            .filter { it.url == url && it.fileName == fileName && it.relativeDir == relativeDir }
            .sortedByDescending { it.createdAtMillis }

    override suspend fun delete(id: Long) = rows.update { list -> list.filterNot { it.id == id } }
}
