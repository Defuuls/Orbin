package com.orbin.media.video

internal enum class HearingFocus {
    Held,
    Transient,
    Lost,
}

/** What playback should do when the audio route or focus changes. The device performs the route change. */
internal object HearingPolicy {
    fun pausesWhenOutputRemoved(playingUnmuted: Boolean): Boolean = playingUnmuted

    fun keepsPlaying(
        focus: HearingFocus,
        userPaused: Boolean,
        readerWantedPlayback: Boolean,
        pageActive: Boolean,
        failed: Boolean,
    ): Boolean {
        val blocked = userPaused || failed || !pageActive
        if (blocked || !readerWantedPlayback) return false
        return focus == HearingFocus.Held
    }

    fun mutedLeavesOtherAudioAlone(muted: Boolean): Boolean = muted
}
