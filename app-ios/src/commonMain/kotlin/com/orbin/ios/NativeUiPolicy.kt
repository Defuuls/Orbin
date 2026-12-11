package com.orbin.ios

/**
 * What the native reader's player shows for a file: an address the system player may open, the
 * progress of a staged copy, or that the file could not be played.
 *
 * Under strict encrypted DNS the system players may not resolve a host themselves, so the file is
 * first fetched through the app's own client and played from a local copy, exactly as in the
 * Compose reader ([SystemPlayable]).
 */
data class NativePlaybackState(
    /** The address to give AVPlayer or the WebM page, or null while it is not ready. */
    val readyUrl: String?,
    /** 0..1 while a copy is fetched, or [UNKNOWN_PROGRESS] when the site does not say its size. */
    val progress: Float,
    val failed: Boolean,
    /** Which player opens [readyUrl]. */
    val engine: NativeViewerEngine = NativeViewerEngine.SYSTEM_VIDEO,
    /** Why playback failed, for the viewer's message; empty when it did not. */
    val failureReason: String = "",
) {
    companion object {
        const val UNKNOWN_PROGRESS = -1f

        internal fun ready(
            url: String,
            engine: NativeViewerEngine = NativeViewerEngine.SYSTEM_VIDEO,
        ) = NativePlaybackState(url, 1f, failed = false, engine = engine)

        internal val Failed = NativePlaybackState(null, UNKNOWN_PROGRESS, failed = true)

        internal fun failed(reason: String) =
            NativePlaybackState(null, UNKNOWN_PROGRESS, failed = true, failureReason = reason)
    }
}

internal fun StagedPlayback.toNativePlayback(): NativePlaybackState =
    when (this) {
        is StagedPlayback.Loading -> NativePlaybackState(null, fraction ?: NativePlaybackState.UNKNOWN_PROGRESS, false)
        is StagedPlayback.Ready -> NativePlaybackState.ready(fileUrl)
        StagedPlayback.Failed -> NativePlaybackState.Failed
    }

/** What happened to a save the native reader asked for. */
enum class NativeSaveResult {
    /** Queued with the app's downloads, honouring private saved files. */
    SAVED,

    /** "Ask before saving to Photos" is on: confirm with the reader, then save again confirmed. */
    NEEDS_CONFIRMATION,

    /** Not a file the app may save: unknown, not https, or caught by the permanent filter. */
    REFUSED,
}

/** True when the save callback must ask, then call save again with confirmed true. */
internal fun saveResultAsksAgain(result: NativeSaveResult): Boolean = result == NativeSaveResult.NEEDS_CONFIRMATION

/**
 * Whether a save to the Photos library must be confirmed first. Private saves never reach Photos,
 * and neither does a file Photos cannot hold, so neither needs asking; this is the Compose
 * reader's rule.
 */
internal fun nativeSaveNeedsConfirmation(
    askBeforePhotos: Boolean,
    privateSavedFiles: Boolean,
    fileName: String,
    confirmed: Boolean,
): Boolean = !confirmed && askBeforePhotos && !privateSavedFiles && saveTargetOf(fileName) != SaveTarget.FILE
