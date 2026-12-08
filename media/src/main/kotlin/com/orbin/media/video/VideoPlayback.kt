package com.orbin.media.video

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.ui.geometry.Offset
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import com.orbin.media.di.VideoMediaDataSource
import com.orbin.media.hasHttpStatus
import com.orbin.network.interceptor.RetryAfter
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

// [VideoPlayer]'s plumbing: its data source, fullscreen window, and the pure rules it plays by.

internal fun Context.videoMediaDataSourceFactory(): DataSource.Factory =
    EntryPointAccessors.fromApplication(this, VideoPlayerEntryPoint::class.java).videoDataSourceFactory()

/** Unwraps the hosting [Activity] from a (possibly wrapped) composition [Context], if any. */
internal tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

/** Hides the system bars for fullscreen playback, or brings them back. */
internal fun Activity.applyVideoFullscreen(fullscreen: Boolean) {
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    if (fullscreen) {
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
    }
}

/**
 * Where a double tap lands: [SKIP_SECONDS] from [currentMs], never before the start and, once the
 * duration is known, never past the end. An unknown duration (still loading, or a live stream)
 * only clamps at zero.
 */
internal fun seekTargetMs(
    currentMs: Long,
    durationMs: Long,
    forward: Boolean,
): Long {
    val step = SKIP_SECONDS * MILLIS_PER_SECOND
    val target = currentMs.coerceAtLeast(0L) + if (forward) step else -step
    return if (durationMs > 0L) target.coerceIn(0L, durationMs) else target.coerceAtLeast(0L)
}

/** Clips up to [LOOP_UNDER_MS] loop like GIFs; longer videos play once. Unknown length loops. */
internal fun shouldLoop(durationMs: Long): Boolean = durationMs <= LOOP_UNDER_MS

internal fun repeatModeFor(loopEnabled: Boolean): Int =
    if (loopEnabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF

internal fun Long.progressIn(durationMs: Long): Float =
    if (durationMs > 0L) {
        (toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

internal const val VIDEO_RATE_LIMITED_MESSAGE = "Video rate limited. Try again later."

/** Spec sentence, plus the remaining cooldown when the reader is still waiting. */
internal fun rateLimitedReaderMessage(cooldownSeconds: Long): String =
    if (cooldownSeconds > 0L) {
        "$VIDEO_RATE_LIMITED_MESSAGE\nRetry in ${cooldownSeconds}s"
    } else {
        VIDEO_RATE_LIMITED_MESSAGE
    }

internal fun PlaybackException.mediaLoadMessage(): String =
    if (hasHttpStatus(RetryAfter.HTTP_TOO_MANY_REQUESTS)) {
        VIDEO_RATE_LIMITED_MESSAGE
    } else {
        "Video unavailable"
    }

@EntryPoint
@InstallIn(SingletonComponent::class)
private interface VideoPlayerEntryPoint {
    @VideoMediaDataSource
    fun videoDataSourceFactory(): DataSource.Factory
}

/**
 * Whether a failed video offers a Retry button. Always, except while a rate-limit cooldown is
 * already going to reload it by itself.
 */
internal fun showsManualRetry(
    isRateLimited: Boolean,
    autoRetryPending: Boolean,
): Boolean = !(isRateLimited && autoRetryPending)

/**
 * Whether a video asks Android for audio focus. Only an unmuted video does: a muted one plays
 * alongside other apps' audio without pausing or ducking it. Once focus is held, ExoPlayer applies
 * the system's focus changes itself (pause on loss, duck or pause on a transient loss).
 */
internal fun handlesAudioFocus(muted: Boolean): Boolean = !muted

/** Keeps a zoomed video's pan within the overflow the zoom created, so it cannot be dragged away. */
internal fun clampVideoPan(
    offset: Offset,
    scale: Float,
    width: Float,
    height: Float,
): Offset {
    val maxX = (width * (scale - 1f) / 2f).coerceAtLeast(0f)
    val maxY = (height * (scale - 1f) / 2f).coerceAtLeast(0f)
    return Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
}
