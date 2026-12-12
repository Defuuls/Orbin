package com.orbin.playback.android

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.test.utils.ExoPlayerTestRunner
import androidx.media3.test.utils.FakeMediaSource
import androidx.media3.test.utils.FakeTimeline
import androidx.media3.test.utils.TestExoPlayerBuilder

/**
 * Media3's fake media with the given tracks (one video track by default). The fake never fails a
 * load, so it ignores the load error policy; the real-source tests check that one.
 */
fun fakeMedia(vararg formats: Format = arrayOf(ExoPlayerTestRunner.VIDEO_FORMAT)): MediaSource.Factory =
    object : MediaSource.Factory {
        override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider): MediaSource.Factory = this

        override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy): MediaSource.Factory = this

        override fun getSupportedTypes(): IntArray = intArrayOf(C.CONTENT_TYPE_OTHER)

        override fun createMediaSource(mediaItem: MediaItem): MediaSource =
            FakeMediaSource(
                FakeTimeline(
                    FakeTimeline.TimelineWindowDefinition
                        .Builder()
                        .setMediaItem(mediaItem)
                        .build(),
                ),
                *formats,
            )
    }

/** Players with fake renderers and a fake clock that advances by itself, so playback runs instantly. */
fun testPlayers(
    context: Context,
    onBuilt: (requestsAudioFocus: Boolean, player: androidx.media3.exoplayer.ExoPlayer) -> Unit = { _, _ -> },
): ExoPlayerFactory =
    ExoPlayerFactory { requestsAudioFocus, mediaSourceFactory ->
        TestExoPlayerBuilder(
            context,
        ).setMediaSourceFactory(mediaSourceFactory).build().also { onBuilt(requestsAudioFocus, it) }
    }
