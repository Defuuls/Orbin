package com.orbin.app.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.orbin.media.video.VideoPlayer
import com.orbin.media.video.prepareVideoPlaybackHandoff
import com.orbin.presentation.thread.ThreadEffect
import com.orbin.ui.thread.InlineVideoRequest
import com.orbin.ui.thread.InlineVideoSurface

/**
 * The redesigned thread plays inline video with the player the rest of the app already uses.
 * Nothing here builds a new player.
 */
internal object InstalledInlinePlayer : InlineVideoSurface {
    @Composable
    override fun Frame(request: InlineVideoRequest) {
        VideoPlayer(
            url = request.url,
            modifier = Modifier.fillMaxSize(),
            autoPlay = request.playing,
            muted = request.muted,
            active = true,
            loop = request.loop,
            feedMode = true,
            onPlayIntentChange = request.onPlaying,
            onMuteIntentChange = request.onMuted,
        )
    }
}

/** The player [OrbinThreadPage] and the catalog pane install. */
internal val threadInlinePlayer: InlineVideoSurface = InstalledInlinePlayer

/**
 * The url to hand from the inline player to the existing viewer, or null when this open is not
 * an https video. The handoff keeps the playhead when the reader opens that video full screen.
 */
internal fun inlinePlaybackHandoff(effect: ThreadEffect): String? {
    val open = effect as? ThreadEffect.OpenViewer ?: return null
    val file = open.files.getOrNull(open.index) ?: return null
    if (!file.video || !open.url.startsWith("https://")) return null
    return open.url
}

internal fun handOffInlinePlayback(effect: ThreadEffect) {
    inlinePlaybackHandoff(effect)?.let { prepareVideoPlaybackHandoff(it) }
}
