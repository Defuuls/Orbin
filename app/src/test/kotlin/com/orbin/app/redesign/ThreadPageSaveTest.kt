package com.orbin.app.redesign

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.BoardId
import com.orbin.core.model.Post
import com.orbin.core.model.PostComment
import com.orbin.core.model.PostId
import com.orbin.core.model.PostNode
import com.orbin.core.model.PosterInfo
import com.orbin.core.model.ProviderId
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.testing.repository.FakeDownloadRepository
import com.orbin.data.deletedarchive.ArchiveTransport
import com.orbin.data.deletedarchive.DeletedThreadArchiveLookup
import com.orbin.data.deletedarchive.ShippedDeletedThreadArchiveRegistry
import com.orbin.domain.repository.DownloadRepository
import com.orbin.domain.repository.ThreadArchive
import com.orbin.domain.repository.ThreadArchiveRepository
import com.orbin.presentation.archive.ArchiveLookup
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.io.path.createTempFile

class ThreadPageSaveTest {
    @Test
    fun anOffArchiveDoesNotContactTheNetwork() =
        runTest {
            var calls = 0
            val result = archiveLookup(enabled = emptySet()) { calls += 1 }.lookup("adv", 1L)
            assertTrue(result is OrbinResult.Failure)
            assertTrue((result as OrbinResult.Failure).error is DataError.Disabled)
            assertEquals(0, calls)
        }

    @Test
    fun anEnabledArchiveAsksItsTransport() =
        runTest {
            var calls = 0
            val result = archiveLookup(enabled = setOf("4plebs")) { calls += 1 }.lookup("adv", 1L)
            assertTrue(result is OrbinResult.Failure)
            assertEquals(1, calls)
        }

    @Test
    fun savePageCopiesTheArchiveAndRemovesTheTemporaryFile() =
        runTest {
            val downloads = RememberingDownloads(ok = true)
            val saved = saveThreadPage(Pages(ok = true), downloads, thread())
            assertTrue(saved)
            assertEquals("thread.zip", downloads.fileName)
            assertFalse(java.io.File(downloads.path.orEmpty()).exists())
        }

    @Test
    fun savePageFailsWhenTheArchiveCannotBeWritten() =
        runTest {
            val saved = saveThreadPage(Pages(ok = false), RememberingDownloads(ok = true), thread())
            assertFalse(saved)
        }
}

private fun archiveLookup(
    enabled: Set<String>,
    onCall: () -> Unit,
): ArchiveLookup {
    val transport =
        ArchiveTransport {
            onCall()
            OrbinResult.Failure(DataError.Offline())
        }
    return ArchiveLookup { board, number ->
        DeletedThreadArchiveLookup(ShippedDeletedThreadArchiveRegistry(transport, enabled)).lookup(board, number)
    }
}

private class Pages(
    private val ok: Boolean,
) : ThreadArchiveRepository {
    override suspend fun archive(
        thread: Thread,
        directory: String?,
        onProgress: (Int, Int) -> Unit,
    ): ThreadArchive {
        if (!ok) error("disk full")
        val path = createTempFile("orbin-page").toString()
        return ThreadArchive(path, "thread.zip", savedMedia = 0, totalMedia = 0)
    }
}

private class RememberingDownloads(
    private val ok: Boolean,
) : DownloadRepository by FakeDownloadRepository() {
    var fileName: String? = null
    var path: String? = null

    override suspend fun saveFile(
        path: String,
        fileName: String,
        mimeType: String,
    ): Boolean {
        this.path = path
        this.fileName = fileName
        return ok
    }
}

private fun thread(): Thread {
    val key = ThreadKey(ProviderId("p"), BoardId("g"), ThreadId(1))
    return Thread(
        key = key,
        originalPost =
            Post(
                id = PostId(1),
                board = BoardId("g"),
                threadId = ThreadId(1),
                isOriginalPost = true,
                comment = PostComment(raw = "op", nodes = persistentListOf(PostNode.Text("op"))),
                poster = PosterInfo(name = "op"),
            ),
    )
}
