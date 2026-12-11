@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.thread

import com.orbin.core.model.AppSettings
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.core.model.PlaybackPreferences
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.PlaybackSettings
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.runOnMain
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ThreadFilesModelTest {
    @Test
    fun theThreadFlagStaysOff() {
        assertFalse(ScreenFlags.THREAD)
    }

    @Test
    fun filesFollowViewerOrderAndTheBoardPlaybackAndARevealStaysOnThatFile() =
        runOnMain {
            val settings =
                AppSettings.Default.copy(
                    playbackPreferences =
                        PlaybackPreferences().withSettings(
                            PlaybackScope("p", "g"),
                            PlaybackSettings(autoplay = false, startMuted = false, loopVideos = false),
                        ),
                )
            val model = model(thread = threadWithFiles(), settings = MutableStateFlow(settings))
            advanceUntilIdle()
            val ready = model.ready()
            assertEquals(ThreadPane.Posts, ready.pane)
            assertEquals(
                listOf(ThreadMediaKind.Still, ThreadMediaKind.Gif, ThreadMediaKind.Video),
                ready.files.map { it.kind },
            )
            assertEquals(listOf(0, 1, 2), ready.files.map { it.viewerIndex })
            assertTrue(ready.files[1].spoiler)
            assertFalse(ready.files[1].revealed)
            assertTrue(ready.files[2].asMedia().playsInline())
            assertFalse(
                ready.files[2]
                    .asMedia()
                    .copy(spoiler = true, revealed = false)
                    .playsInline(),
            )
            assertEquals(ThreadPlayback(autoplay = false, startMuted = false, loop = false), ready.playback)
            model.onIntent(ThreadIntent.SetPane(ThreadPane.Files))
            model.onIntent(ThreadIntent.SetFileFilter(ThreadFileKindFilter.Video))
            assertEquals(ThreadPane.Files, model.ready().pane)
            assertEquals(ThreadFileKindFilter.Video, model.ready().fileFilter)
            assertEquals(3, model.ready().files.size)
            assertTrue(ThreadFileKindFilter.Video.matches(ThreadMediaKind.Video))
            assertFalse(ThreadFileKindFilter.Video.matches(ThreadMediaKind.Still))
            model.onIntent(ThreadIntent.RevealMedia(1, 1))
            assertTrue(model.ready().files[1].revealed)
            assertFalse(model.ready().files[0].revealed)
            assertFalse(model.ready().files[2].revealed)
        }

    private fun threadWithFiles() =
        sample().copy(
            originalPost =
                sample().originalPost.copy(
                    attachments =
                        persistentListOf(
                            file("still", MediaType.IMAGE, "https://example.test/still.jpg", spoiler = false),
                            file("gif", MediaType.ANIMATED_IMAGE, "https://example.test/loop.gif", spoiler = true),
                            file("clip", MediaType.VIDEO, "https://example.test/clip.webm", spoiler = false),
                        ),
                ),
        )

    private fun ThreadFileTile.asMedia() =
        ThreadMedia(
            viewerIndex = viewerIndex,
            width = width,
            height = height,
            kind = kind,
            spoiler = spoiler,
            revealed = revealed,
            description = description,
            url = url,
        )

    private fun file(
        id: String,
        type: MediaType,
        url: String,
        spoiler: Boolean,
    ) = MediaAttachment(
        id = id,
        originalFileName = id,
        extension = id,
        type = type,
        sourceUrl = url,
        thumbnailUrl = url,
        width = 80,
        height = 80,
        isSpoiler = spoiler,
    )
}
