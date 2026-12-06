package com.orbin.ios

import com.orbin.core.model.MediaAttachment

/** WebKit plays WebM on iOS 17.4 and later. Older iOS versions open the file externally. */
internal expect val supportsWebM: Boolean

internal val MediaAttachment.isWebM: Boolean
    get() = isPlayable && extension.lowercase().removePrefix(".") == "webm"

/**
 * Whether the viewer can play this file itself. The system player (AVFoundation) handles MP4,
 * QuickTime and the common audio formats, but not WebM, which much of 4chan's video is; those
 * still open in the browser.
 */
internal val MediaAttachment.playsInApp: Boolean
    get() = isPlayable && extension.lowercase().removePrefix(".") in NATIVE_PLAYER_EXTENSIONS

private val NATIVE_PLAYER_EXTENSIONS = setOf("mp4", "m4v", "mov", "mp3", "m4a", "aac", "wav")
