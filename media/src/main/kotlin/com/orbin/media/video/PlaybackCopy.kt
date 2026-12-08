package com.orbin.media.video

internal const val COULDNT_PLAY = "Couldn't play"
internal const val VIDEO_UNAVAILABLE = "Video unavailable"

internal enum class PlaybackPhase {
    Idle,
    Waiting,
    Opening,
    Buffering,
    Playing,
    Paused,
    Ended,
    Suspended,
    CouldntPlay,
    Unavailable,
}
