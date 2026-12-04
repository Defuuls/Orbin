package com.orbin.media.video

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.orbin.uinext.tokens.OrbinRadius
import com.orbin.uinext.tokens.OrbinType
import java.util.Locale

// The viewer's overlay controls, scrub bubble, skip labels and passive progress line, drawn over
// [VideoPlayer].

@Composable
internal fun VideoFullscreenEffect(
    activity: Activity?,
    fullscreen: Boolean,
    onFullscreenChange: (Boolean) -> Unit,
) {
    val currentOnFullscreenChange by rememberUpdatedState(onFullscreenChange)
    LaunchedEffect(fullscreen) { currentOnFullscreenChange(fullscreen) }
    LaunchedEffect(activity, fullscreen) { activity?.applyVideoFullscreen(fullscreen) }
    DisposableEffect(activity) {
        onDispose {
            currentOnFullscreenChange(false)
            activity?.applyVideoFullscreen(fullscreen = false)
        }
    }
}

/**
 * Material 3 Expressive bottom transport bar: full-width bottom scrim,
 * play/pause, elapsed time, seek slider, duration, mute/unmute button, and overflow actions.
 */
@Suppress("LongMethod", "LongParameterList")
@Composable
internal fun VideoControls(
    isPlaying: Boolean,
    loading: Boolean,
    muted: Boolean,
    positionMs: Long,
    durationMs: Long,
    bufferedProgress: Float,
    onPlayPause: () -> Unit,
    onMuteToggle: () -> Unit,
    onSeek: (Float) -> Unit,
    onScrubbingChange: (Boolean) -> Unit,
    looping: Boolean = false,
    onLoopToggle: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val seekable = durationMs > 0L
    val clampedPositionMs = if (seekable) positionMs.coerceIn(0L, durationMs) else 0L
    val progress = if (seekable) (clampedPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    var scrubbing by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableFloatStateOf(progress) }
    val displayProgress = if (scrubbing) scrubProgress else progress
    val displayPositionMs = if (scrubbing && seekable) (scrubProgress * durationMs).toLong() else clampedPositionMs

    Box(modifier) {
        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(MediaBottomScrim)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                    ).padding(start = 8.dp, end = 8.dp, top = 28.dp, bottom = 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onPlayPause) {
                    if (loading && !isPlaying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                        )
                    }
                }
                Text(
                    text = formatTimeMs(displayPositionMs),
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                )
                @Suppress("DEPRECATION")
                Slider(
                    value = displayProgress,
                    onValueChange = { next ->
                        if (!scrubbing) {
                            scrubbing = true
                            onScrubbingChange(true)
                        }
                        scrubProgress = next.coerceIn(0f, 1f)
                    },
                    onValueChangeFinished = {
                        if (seekable) {
                            onSeek(scrubProgress.coerceIn(0f, 1f))
                        }
                        scrubbing = false
                        onScrubbingChange(false)
                    },
                    enabled = seekable,
                    modifier = Modifier.weight(1f),
                    colors =
                        SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor =
                                Color.White.copy(
                                    alpha = if (bufferedProgress > progress) 0.4f else 0.24f,
                                ),
                        ),
                )
                Text(
                    text = formatTimeMs(durationMs.coerceAtLeast(0L)),
                    color = Color.White.copy(alpha = 0.78f),
                    style = MaterialTheme.typography.labelMedium,
                )
                IconButton(onClick = onMuteToggle) {
                    Icon(
                        imageVector =
                            if (muted) {
                                Icons.AutoMirrored.Filled.VolumeOff
                            } else {
                                Icons.AutoMirrored.Filled.VolumeUp
                            },
                        contentDescription = if (muted) "Unmute" else "Mute",
                        tint = Color.White,
                    )
                }
                var menuOpen by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Playback options",
                            tint = Color.White,
                        )
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Restart") },
                            leadingIcon = { Icon(Icons.Filled.Replay, contentDescription = null) },
                            enabled = seekable,
                            onClick = {
                                menuOpen = false
                                onSeek(0f)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Rewind 5s") },
                            leadingIcon = { Icon(Icons.Filled.Replay5, contentDescription = null) },
                            enabled = seekable,
                            onClick = {
                                menuOpen = false
                                val target =
                                    ((clampedPositionMs - STEP_MS).coerceAtLeast(0L).toFloat() / durationMs.toFloat())
                                        .coerceIn(0f, 1f)
                                onSeek(target)
                            },
                        )
                        if (onLoopToggle != null) {
                            DropdownMenuItem(
                                text = { Text(if (looping) "Loop: On" else "Loop: Off") },
                                leadingIcon = { Icon(Icons.Filled.Repeat, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    onLoopToggle()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Forward 5s") },
                            leadingIcon = { Icon(Icons.Filled.Forward5, contentDescription = null) },
                            enabled = seekable,
                            onClick = {
                                menuOpen = false
                                val nextMs = (clampedPositionMs + STEP_MS).coerceAtMost(durationMs)
                                val target = (nextMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                onSeek(target)
                            },
                        )
                    }
                }
            }
        }
    }
}

/** "+5s" / "−5s" on the side that was double tapped, over whatever the video is showing. */
@Composable
internal fun SkipLabel(
    seconds: Int,
    modifier: Modifier = Modifier,
) {
    Text(
        text = if (seconds > 0) "+${seconds}s" else "\u2212${-seconds}s",
        color = Color.White,
        style = OrbinType.body,
        modifier =
            modifier
                .clip(RoundedCornerShape(OrbinRadius.pill))
                .background(Color.Black.copy(alpha = SKIP_LABEL_FILL_ALPHA))
                .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

private fun formatTimeMs(ms: Long): String {
    val totalSeconds = (ms / MILLIS_PER_SECOND).coerceAtLeast(0L)
    val minutes = totalSeconds / SECONDS_PER_MINUTE
    val seconds = totalSeconds % SECONDS_PER_MINUTE
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

private const val STEP_MS = 5_000L

private val MediaBottomScrim =
    Brush.verticalGradient(
        listOf(
            Color.Transparent,
            Color.Black.copy(alpha = 0.45f),
            Color.Black.copy(alpha = 0.82f),
        ),
    )
