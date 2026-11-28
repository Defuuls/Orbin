package com.orbin.ios

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.Clip
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.stream.StreamLens
import com.orbin.domain.repository.ClipRepository
import com.orbin.graph.orbinProviders
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PulseIosTest {
    @get:Rule
    val composeRule = createComposeRule()

    private class FakeClips(
        initial: List<Clip> = emptyList(),
    ) : ClipRepository {
        private val items = MutableStateFlow(initial)

        override fun observeClips(): Flow<List<Clip>> = items

        override suspend fun add(clip: Clip): Boolean {
            if (items.value.any { it.url == clip.url }) return false
            items.update { listOf(clip) + it }
            return true
        }

        override suspend fun remove(url: String) {
            items.update { list -> list.filterNot { it.url == url } }
        }

        override suspend fun clear() {
            items.value = emptyList()
        }
    }

    private fun browser(
        scope: CoroutineScope,
        bookmarks: FakeBookmarks = FakeBookmarks(),
        clips: ClipRepository = FakeClips(),
    ): Browser {
        val engine = MockEngine { respond("", HttpStatusCode.NotFound) }
        return Browser(
            providers = orbinProviders(iosHttpClient(engine)),
            bookmarks = bookmarks,
            history = FakeHistory(),
            boardPreferences = FakeBoardPreferences(),
            settings = FakeSettings(),
            scope = scope,
            clipsRepository = clips,
        )
    }

    @Test
    fun clipboardHelperStoresCopiedText() {
        lastCopiedClipboardText = null
        copyToClipboard("https://example.com/pulse")
        assertEquals("https://example.com/pulse", lastCopiedClipboardText)
    }

    @Test
    fun openPulseLensRoutesInStreamAndPrimaryDestinations() =
        runTest {
            val b = browser(backgroundScope)
            openPulseLens(b, StreamLens.Watched)
            assertEquals(Route.PulseLens("watched"), b.backStack.value.last())

            openPulseLens(b, StreamLens.Settings)
            assertEquals(Route.Settings, b.backStack.value.last())

            openPulseLens(b, StreamLens.Home)
            assertEquals(Route.Feed, b.backStack.value.last())
        }

    @Test
    fun pulseWatchedLensShowsWatchedThreadsAndOpensOnTap() =
        runTest {
            val key = ThreadKey(ProviderId("4chan"), BoardId("g"), ThreadId(42L))
            val bookmarks = FakeBookmarks()
            bookmarks.addBookmark(
                Bookmark(
                    key = key,
                    title = "Linux rice",
                    createdAtMillis = 1_000L,
                    isWatched = true,
                    lastSeenReplyCount = 1,
                    latestReplyCount = 3,
                ),
            )
            val b = browser(backgroundScope, bookmarks = bookmarks)
            runCurrent()

            composeRule.setContent {
                MaterialTheme {
                    PulseLensDestination(b, StreamLens.Watched)
                }
            }
            composeRule.onNodeWithText("Linux rice").assertExists()
            composeRule.onNodeWithText("Linux rice").performClick()
            assertEquals(Route.ThreadPage(key), b.backStack.value.last())
        }

    @Test
    fun pulseClipsLensShowsClippedLinksAndCopiesOnTap() =
        runTest {
            lastCopiedClipboardText = null
            val clips =
                FakeClips(
                    listOf(
                        Clip(
                            url = "https://example.com/guide",
                            title = "",
                            source = "/g/ 42",
                            createdAtMillis = 1_000L,
                        ),
                    ),
                )
            val b = browser(backgroundScope, clips = clips)
            runCurrent()

            composeRule.setContent {
                MaterialTheme {
                    PulseLensDestination(b, StreamLens.Clips)
                }
            }
            composeRule.onNodeWithText("https://example.com/guide").assertExists()
            composeRule.onNodeWithText("https://example.com/guide").performClick()
            composeRule.onNodeWithText("Copy").performClick()
            assertEquals("https://example.com/guide", lastCopiedClipboardText)
            composeRule.onNodeWithText("Remove").performClick()
            runCurrent()
            composeRule.onNodeWithText("https://example.com/guide").assertDoesNotExist()
        }
}
