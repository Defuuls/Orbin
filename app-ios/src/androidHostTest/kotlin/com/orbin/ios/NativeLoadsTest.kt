package com.orbin.ios

import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.ProviderMetadata
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NativeLoadsTest {
    private val meta = ProviderMetadata(ProviderId("site"), "Site", "https://site.org", engine = EngineKind.FOURCHAN)

    private fun key(thread: Long) = ThreadKey(ProviderId("site"), BoardId("g"), ThreadId(thread))

    @Test
    fun noFailureSaysNothing() {
        assertNull(nativeLoadFailureMessage(emptyList(), anyRows = false))
    }

    @Test
    fun nothingLoadedNamesTheSitesTheReasonAndTheEncryptedDnsHint() {
        val message =
            nativeLoadFailureMessage(
                listOf(
                    NativeSiteFailure("4chan", "The Internet connection appears to be offline.", network = true),
                    NativeSiteFailure("Other", "timeout", network = true),
                ),
                anyRows = false,
            )!!
        assertTrue(message.startsWith("Couldn't load 4chan, Other."))
        assertTrue("encrypted DNS" in message)
        assertTrue(message.endsWith("(The Internet connection appears to be offline.)"))
    }

    @Test
    fun aServerFailureGetsNoDnsHintAndAPartialFailureIsAShortNote() {
        val server = NativeSiteFailure("4chan", "HTTP 503", network = false)
        val message = nativeLoadFailureMessage(listOf(server), anyRows = false)!!
        assertFalse("encrypted DNS" in message)
        assertEquals("Couldn't load 4chan.", nativeLoadFailureMessage(listOf(server), anyRows = true))
    }

    @Test
    fun libraryComesFromBookmarksAndHistoryNotTheFeed() {
        val bookmarks =
            listOf(
                Bookmark(
                    key(1),
                    "Old watched",
                    createdAtMillis = 10,
                    isWatched = true,
                    latestReplyCount = 5,
                    lastSeenReplyCount = 2,
                ),
                Bookmark(key(2), "New saved", createdAtMillis = 20),
                Bookmark(key(3), "New watched", createdAtMillis = 30, isWatched = true),
            )
        val history =
            listOf(
                HistoryEntry(key(4), "Read earlier", lastVisitedMillis = 5),
                HistoryEntry(key(2), "Read now", lastVisitedMillis = 50),
            )
        val sites = mapOf("site" to meta)

        val watched = nativeLibraryRecords(NativeLibraryKind.WATCHED, bookmarks, history, sites, nowMillis = 100)
        assertEquals(listOf("New watched", "Old watched"), watched.map { it.title })
        assertTrue(watched.last().isUnread)
        assertEquals("Site", watched.first().siteLabel)

        val saved = nativeLibraryRecords(NativeLibraryKind.SAVED, bookmarks, history, sites, nowMillis = 100)
        assertEquals(listOf("New watched", "New saved", "Old watched"), saved.map { it.title })
        assertTrue(saved.all { it.isSaved })

        val read = nativeLibraryRecords(NativeLibraryKind.HISTORY, bookmarks, history, sites, nowMillis = 100)
        assertEquals(listOf("Read now", "Read earlier"), read.map { it.title })
        // A history entry that is also bookmarked carries the bookmark's marks.
        assertTrue(read.first().isSaved)
        assertFalse(read.last().isSaved)
    }

    @Test
    fun anUnknownSiteStillListsWithItsIdAndNoLink() {
        val bookmark = Bookmark(ThreadKey(ProviderId("gone"), BoardId("b"), ThreadId(9)), "Orphan", createdAtMillis = 1)
        val record =
            nativeLibraryRecords(
                NativeLibraryKind.SAVED,
                listOf(bookmark),
                emptyList(),
                emptyMap(),
                nowMillis = 2,
            ).single()
        assertEquals("gone", record.siteLabel)
        assertNull(record.webUrl)
    }
}
