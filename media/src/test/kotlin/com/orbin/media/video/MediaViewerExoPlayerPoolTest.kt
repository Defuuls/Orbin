package com.orbin.media.video

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.MediaViewerPlayerPool
import org.junit.Test

class MediaViewerExoPlayerPoolTest {
    private class FakePlayer(
        val id: Int,
    ) {
        var boundUrl: String? = null
        var prepared = false
        var playing = false
        var stoppedCount = 0
        var released = false
    }

    private var nextId = 0
    private val created = mutableListOf<FakePlayer>()

    private fun newPool(): MediaViewerPlayerPoolCore<FakePlayer> =
        MediaViewerPlayerPoolCore(
            createPlayer = { FakePlayer(nextId++).also { created.add(it) } },
            bindMedia = { p, url ->
                p.boundUrl = url
                p.prepared = false
            },
            preparePlayer = { p -> p.prepared = true },
            playPlayer = { p -> p.playing = true },
            pausePlayer = { p -> p.playing = false },
            stopPlayer = { p ->
                p.playing = false
                p.stoppedCount++
            },
            releasePlayer = { p ->
                p.playing = false
                p.released = true
            },
        )

    @Test
    fun `never creates more than 3 players and reuses across swipes`() {
        val pool = newPool()
        val urls = (0 until 10).map { "https://example.test/video_$it.mp4" }

        pool.update(current = 0, urls = urls, settled = true)
        assertThat(pool.size).isEqualTo(2)
        assertThat(created).hasSize(2)
        assertThat(pool.playerFor(0)?.playing).isTrue()
        assertThat(pool.playerFor(1)?.playing).isFalse()
        assertThat(pool.playerFor(1)?.prepared).isTrue()

        // Swipe to index 1: slot 2 enters, bringing pool to MAX_PLAYERS (3).
        pool.update(current = 1, urls = urls, settled = true)
        assertThat(pool.size).isEqualTo(MediaViewerPlayerPool.MAX_PLAYERS)
        assertThat(created).hasSize(MediaViewerPlayerPool.MAX_PLAYERS)
        assertThat(pool.playerFor(1)?.playing).isTrue()
        assertThat(pool.playerFor(0)?.playing).isFalse()
        assertThat(pool.playerFor(2)?.playing).isFalse()

        // Swipe through indices 2..6: player from two slots back is reused, no new players created.
        for (current in 2..6) {
            pool.update(current = current, urls = urls, settled = true)
            assertThat(pool.size).isAtMost(MediaViewerPlayerPool.MAX_PLAYERS)
            assertThat(created).hasSize(MediaViewerPlayerPool.MAX_PLAYERS)
            assertThat(pool.activeIndices()).containsExactly(current - 1, current, current + 1)
            assertThat(pool.playerFor(current)?.playing).isTrue()
            assertThat(pool.playerFor(current - 1)?.playing).isFalse()
            assertThat(pool.playerFor(current + 1)?.playing).isFalse()
        }
    }

    @Test
    fun `neighbours only prepare once settled`() {
        val pool = newPool()
        val urls = (0 until 5).map { "https://example.test/video_$it.mp4" }

        pool.update(current = 2, urls = urls, settled = false)
        assertThat(pool.playerFor(2)?.prepared).isTrue()
        assertThat(pool.playerFor(2)?.playing).isTrue()
        assertThat(pool.playerFor(1)?.prepared).isFalse()
        assertThat(pool.playerFor(3)?.prepared).isFalse()

        pool.update(current = 2, urls = urls, settled = true)
        assertThat(pool.playerFor(1)?.prepared).isTrue()
        assertThat(pool.playerFor(3)?.prepared).isTrue()
        assertThat(pool.playerFor(1)?.playing).isFalse()
        assertThat(pool.playerFor(3)?.playing).isFalse()
    }

    @Test
    fun `release cleans up all players and ignores subsequent updates`() {
        val pool = newPool()
        val urls = (0 until 5).map { "https://example.test/video_$it.mp4" }

        pool.update(current = 2, urls = urls, settled = true)
        assertThat(pool.size).isEqualTo(3)

        pool.release()
        assertThat(pool.size).isEqualTo(0)
        assertThat(pool.activeIndices()).isEmpty()
        assertThat(created.all { it.released }).isTrue()

        pool.update(current = 3, urls = urls, settled = true)
        assertThat(pool.size).isEqualTo(0)
        assertThat(created).hasSize(3)
    }
}
