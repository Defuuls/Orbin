package com.orbin.ios

import com.orbin.core.model.BoardId
import com.orbin.core.model.Post
import com.orbin.core.model.PostId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.domain.repository.ThreadArchive
import com.orbin.domain.repository.ThreadArchiveRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class ThreadPagesTest {
    private val key = ThreadKey(ProviderId("4chan"), BoardId("g"), ThreadId(1))
    private val thread = Thread(key, Post(PostId(1), key.board, key.thread, isOriginalPost = true))

    @Test
    fun aSavedPageGoesToTheFolderAndThenTheShareSheet() =
        runTest {
            val shared = mutableListOf<String>()
            val pages =
                ThreadPages(
                    archive =
                        FakeArchive {
                            _,
                            folder,
                            ->
                            ThreadArchive("$folder/orbin-g-1.zip", "orbin-g-1.zip", 0, 0)
                        },
                    folder = "/docs/Orbin/Threads",
                    onSaved = { _, saved -> shared += saved.path },
                )
            pages.save(thread)
            assertEquals(listOf("/docs/Orbin/Threads/orbin-g-1.zip"), shared)
            assertFalse(pages.saving.value)
        }

    @Test
    fun aRejectedFileSharesTheThreadUrl() {
        val files = mutableListOf<String>()
        val links = mutableListOf<String>()
        shareSavedPage(
            "/docs/Orbin/Threads/orbin-g-1.zip",
            "https://example.test/g/thread/1",
            shareFile = {
                files += it
                false
            },
            shareLink = {
                links += it
                true
            },
        )
        assertEquals(listOf("/docs/Orbin/Threads/orbin-g-1.zip"), files)
        assertEquals(listOf("https://example.test/g/thread/1"), links)
    }

    @Test
    fun aRejectedFileWithNoUrlSharesNothing() {
        val links = mutableListOf<String>()
        shareSavedPage(
            "/docs/Orbin/Threads/orbin-g-1.zip",
            null,
            shareFile = { false },
            shareLink = {
                links += it
                true
            },
        )
        assertEquals(emptyList(), links)
    }

    @Test
    fun aPaddedHttpsLinkIsSharedTrimmed() {
        val links = mutableListOf<String>()
        shareSavedPage(
            "/docs/Orbin/Threads/orbin-g-1.zip",
            "  https://example.test/g/thread/1\n",
            shareFile = { false },
            shareLink = {
                links += it
                true
            },
        )
        assertEquals(listOf("https://example.test/g/thread/1"), links)
    }

    @Test
    fun aLinkTheShareRuleRejectsIsNotOffered() {
        val links = mutableListOf<String>()
        val shareLink: (String) -> Boolean = {
            links += it
            true
        }
        listOf(
            "https://user@host/x",
            "https://exa<mple.test/a",
            "mailto:a@b.test",
            "ftp://example.test/a",
            "https://",
        ).forEach { url ->
            shareSavedPage("/docs/Orbin/Threads/orbin-g-1.zip", url, { false }, shareLink)
        }
        assertEquals(emptyList(), links)
    }

    @Test
    fun aLocalPathIsNeverPassedToTheShare() {
        val links = mutableListOf<String>()
        val shareLink: (String) -> Boolean = {
            links += it
            true
        }
        shareSavedPage("/docs/Orbin/Threads/orbin-g-1.zip", "/docs/Orbin/Threads/orbin-g-1.zip", { false }, shareLink)
        shareSavedPage(
            "/docs/Orbin/Threads/orbin-g-1.zip",
            "file:///docs/Orbin/Threads/orbin-g-1.zip",
            { false },
            shareLink,
        )
        assertEquals(emptyList(), links)
    }

    @Test
    fun aFailedSaveSharesNothingAndCanBeTriedAgain() =
        runTest {
            val pages =
                ThreadPages(FakeArchive { _, _ -> error("disk full") }, "/docs", onSaved = { _, _ -> error("shared") })
            assertNull(pages.save(thread))
            assertFalse(pages.saving.value)
        }

    private class FakeArchive(
        val result: (Thread, String?) -> ThreadArchive,
    ) : ThreadArchiveRepository {
        override suspend fun archive(
            thread: Thread,
            directory: String?,
            onProgress: (done: Int, total: Int) -> Unit,
        ): ThreadArchive = result(thread, directory)
    }
}
