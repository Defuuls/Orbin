package com.orbin.ui.spike

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SpikeStateTest {
    private class CountingSource(
        override val label: String,
    ) : SpikeSource {
        var catalogs = 0
        var posts = 0

        override suspend fun catalog(): ImmutableList<SpikeThread> {
            catalogs++
            return persistentListOf()
        }

        override suspend fun posts(threadId: Long): ImmutableList<SpikePost> {
            posts++
            return persistentListOf()
        }
    }

    private val live = CountingSource("live")
    private val fixtures = CountingSource("fixtures")

    @Test
    fun opensOnTheFeedOfTheLiveBoard() {
        val state = SpikeState(live, fixtures)

        assertEquals(SpikeScreen.Feed, state.current)
        assertSame(live, state.source)
        assertTrue(state.hasLive)
        assertFalse(state.canGoBack)
    }

    @Test
    fun withoutALiveBoardItReadsTheFixturesAndCannotSwitch() {
        val state = SpikeState(null, fixtures)
        state.useLive(true)

        assertSame(fixtures, state.source)
        assertFalse(state.hasLive)
    }

    @Test
    fun backPopsOneScreenAndReportsTheRoot() {
        val state = SpikeState(live, fixtures)
        state.open(SpikeScreen.Thread(1, "t"))
        state.open(SpikeScreen.Viewer(persistentListOf(), 0))

        assertTrue(state.back())
        assertEquals(SpikeScreen.Thread(1, "t"), state.current)
        assertTrue(state.back())
        assertFalse(state.back())
        assertEquals(SpikeScreen.Feed, state.current)
    }

    @Test
    fun openingTheCurrentScreenAgainDoesNotStackIt() {
        val state = SpikeState(live, fixtures)
        state.open(SpikeScreen.Menu)
        state.open(SpikeScreen.Menu)

        assertTrue(state.back())
        assertFalse(state.canGoBack)
    }

    @Test
    fun switchingSourceStartsAgainFromTheFeed() {
        val state = SpikeState(live, fixtures)
        state.open(SpikeScreen.Menu)
        state.useLive(false)

        assertSame(fixtures, state.source)
        assertEquals(SpikeScreen.Feed, state.current)
        assertFalse(state.canGoBack)
    }

    @Test
    fun eachSourceIsFetchedOnceAndKeptApart() =
        runTest {
            val state = SpikeState(live, fixtures)
            state.catalog()
            state.catalog()
            state.posts(1)
            state.posts(1)
            state.posts(2)
            state.useLive(false)
            state.catalog()

            assertEquals(1, live.catalogs)
            assertEquals(2, live.posts)
            assertEquals(1, fixtures.catalogs)
        }

    @Test
    fun listsCropVeryTallAndWideFilesButKeepOrdinaryOnes() {
        fun media(
            width: Int,
            height: Int,
        ) = SpikeMedia("m", "t", "u", isVideo = false, width = width, height = height, isSpoiler = false)

        assertEquals(0.6f, media(600, 3000).listRatio)
        assertEquals(1.9f, media(3000, 600).listRatio)
        assertEquals(1f, media(800, 800).listRatio)
        assertEquals(1f, media(0, 0).listRatio)
        assertEquals(0.2f, media(600, 3000).aspectRatio)
    }

    @Test
    fun theLiveBoardIsOnlyChosenWhenItsSiteIsRegistered() {
        assertNull(spikeLiveSource(emptyList()))
    }

    @Test
    fun fixturesCoverTheLayoutsTheScreensMustHandle() =
        runTest {
            val source = FixtureSpikeSource(threadCount = 40, postsPerThread = 30)
            val catalog = source.catalog()
            val media = catalog.mapNotNull { it.media }

            assertEquals(40, catalog.size)
            assertTrue(catalog.any { it.media == null }, "a text-only thread")
            assertTrue(media.any { it.isVideo } && media.any { !it.isVideo })
            assertTrue(media.any { it.isSpoiler })
            assertTrue(media.any { it.width == 0 && it.aspectRatio == 1f }, "unknown size falls back to square")
            assertEquals(catalog.size, catalog.map { it.id }.toSet().size)

            val posts = source.posts(7)
            assertEquals(30, posts.size)
            assertTrue(posts.first().isOriginal)
            assertEquals(posts.size, posts.map { it.id }.toSet().size)
        }
}
