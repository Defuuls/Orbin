@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.media

import com.orbin.domain.media.viewerFiles
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.runOnMain
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.model
import com.orbin.presentation.thread.ready
import com.orbin.presentation.thread.sample
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RevealedMediaSyncTest {
    @Test
    fun theViewerAndTheThreadKeepTheSameReveal() =
        runOnMain {
            assertFalse(ScreenFlags.MEDIA_VIEWER)
            val session = RevealedMediaSession()
            val thread = sample(spoiler = true)
            val key = thread.viewerFiles().single().key
            val model = model(thread = thread, revealed = session)
            advanceUntilIdle()
            assertTrue(
                model
                    .ready()
                    .posts
                    .first()
                    .media
                    .single()
                    .spoiler,
            )
            assertFalse(
                model
                    .ready()
                    .posts
                    .first()
                    .media
                    .single()
                    .revealed,
            )

            val viewer =
                MediaViewerController(
                    files = listOf(page(key)),
                    revealedSession = session,
                )
            viewer.onIntent(ViewerIntent.Reveal(key))
            advanceUntilIdle()
            assertTrue(key in session.keys.value)
            assertFalse(page(key).spoilerCovered(viewer.state.value.revealed))
            assertTrue(
                model
                    .ready()
                    .posts
                    .first()
                    .media
                    .single()
                    .revealed,
            )

            val returning =
                MediaViewerController(
                    files = listOf(page(key)),
                    revealedSession = session,
                )
            assertFalse(page(key).spoilerCovered(returning.state.value.revealed))

            model.onIntent(ThreadIntent.RevealMedia(1, 0))
            assertEquals(setOf(key), session.keys.value)
        }
}

private fun page(key: String) =
    ViewerFile(
        key = key,
        name = "file.jpg",
        url = "https://example.test/file.jpg",
        still = "https://example.test/file.jpg",
        width = 80,
        height = 80,
        sizeBytes = 10,
        kind = ViewerKind.Image,
        spoiler = true,
    )
