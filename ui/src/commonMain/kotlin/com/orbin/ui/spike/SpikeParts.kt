package com.orbin.ui.spike

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import coil3.ImageLoader
import coil3.compose.AsyncImage
import com.orbin.ui.design.Orbin
import com.orbin.ui.design.OrbinSpace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A fetch's progress. */
internal sealed interface Load<out T> {
    data object Loading : Load<Nothing>

    data class Loaded<T>(
        val value: T,
    ) : Load<T>

    data class Failed(
        val message: String,
    ) : Load<Nothing>
}

/** Runs [load] once per [key]; a failure is shown, never thrown into composition. */
@Composable
internal fun <T> rememberLoad(
    key: Any,
    load: suspend () -> T,
): State<Load<T>> =
    produceState<Load<T>>(Load.Loading, key) {
        value =
            try {
                Load.Loaded(load())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (
                @Suppress("TooGenericExceptionCaught") failure: Exception,
            ) {
                Load.Failed(failure.message ?: failure::class.simpleName ?: "Unknown error")
            }
    }

/**
 * Records frame intervals into [record] while [scrolling]. Idle screens draw no frames, so only
 * the frames a reader would see move are counted, and each scroll starts a fresh interval.
 */
@Composable
internal fun RecordFrames(
    record: FrameRecord,
    scrolling: Boolean,
) {
    LaunchedEffect(record, scrolling) {
        if (!scrolling) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) record.add(now - last)
                last = now
            }
        }
    }
}

/** Reads memory off the main thread, so the read never shows up as a dropped frame. */
internal suspend fun readMemory(): Long = withContext(Dispatchers.Default) { currentMemoryBytes() }

@Composable
internal fun SpikeText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    muted: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
    color: Color = Color.Unspecified,
) {
    val colors = Orbin.colors
    val resolved =
        when {
            color.isSpecified -> color
            muted -> colors.inkMuted
            else -> colors.ink
        }
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = resolved),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A text button sized to a full touch target. */
@Composable
internal fun SpikeButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            modifier
                .heightIn(min = OrbinSpace.touch)
                .clickable(onClick = onClick)
                .padding(horizontal = OrbinSpace.gap),
        contentAlignment = Alignment.CenterStart,
    ) {
        SpikeText(label, Orbin.type.rowTitle, color = Orbin.colors.accent)
    }
}

@Composable
internal fun SpikeTopBar(
    title: String,
    backLabel: String,
    onBack: () -> Unit,
    onMenu: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth().background(Orbin.colors.surface),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpikeButton(backLabel, onClick = onBack)
        SpikeText(
            text = title,
            style = Orbin.type.title,
            modifier = Modifier.weight(1f).padding(horizontal = OrbinSpace.gap),
            maxLines = 1,
        )
        if (onMenu != null) SpikeButton("Menu", onClick = onMenu)
    }
}

/**
 * A file's image through the host's loader. A poster's own spoiler stays hidden until tapped;
 * nothing else is covered.
 */
@Composable
internal fun SpikeImage(
    media: SpikeMedia,
    loader: ImageLoader,
    contentScale: ContentScale,
    modifier: Modifier = Modifier,
    full: Boolean = false,
) {
    var revealed by rememberSaveable(media.id) { mutableStateOf(!media.isSpoiler) }
    Box(modifier = modifier.background(Orbin.colors.surfaceRaised)) {
        if (revealed) {
            AsyncImage(
                model = if (full && !media.isVideo) media.url else media.thumbnailUrl,
                contentDescription = null,
                imageLoader = loader,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize().clickable { revealed = true },
                contentAlignment = Alignment.Center,
            ) {
                SpikeText("Spoiler. Tap to show.", Orbin.type.label, muted = true)
            }
        }
        if (media.isVideo && revealed) {
            SpikeText(
                text = "Video",
                style = Orbin.type.label,
                maxLines = 1,
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(OrbinSpace.tight)
                        .background(Orbin.colors.scrim)
                        .padding(horizontal = OrbinSpace.tight),
            )
        }
    }
}
