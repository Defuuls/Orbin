package com.orbin.feature.thread

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.orbin.core.model.SwipeAction
import com.orbin.core.model.ThreadReadingSettings
import com.orbin.platform.AndroidClipboard
import com.orbin.platform.AndroidShareSheet
import com.orbin.uinext.screens.LocalQuoteClickInterceptor
import com.orbin.uinext.screens.LocalThreadReadingController
import com.orbin.uinext.screens.LocalThreadReadingStyle
import com.orbin.uinext.screens.LocalThreadRowDecorator
import com.orbin.uinext.screens.Post
import com.orbin.uinext.screens.ThreadReadingController
import com.orbin.uinext.screens.ThreadReadingStyle
import com.orbin.uinext.screens.ThreadRowDecorator
import com.orbin.uisync.input.VolumeKeyNavigation
import kotlinx.coroutines.awaitCancellation

/**
 * Applies the Android thread reading settings around a loaded thread: the new-reply highlight,
 * the OP badge on the original poster's replies, coloured indents, quote previews, the reply swipe
 * and volume-key navigation. The shared thread screen reads them through composition locals, so
 * it keeps drawing exactly as before wherever no host provides them.
 */
@Composable
internal fun ThreadReadingHost(
    state: ThreadUiState.Success,
    viewModel: ThreadViewModel,
    onOpenMedia: (Int) -> Unit,
    content: @Composable () -> Unit,
) {
    val settings by viewModel.readerPreferences.collectAsStateWithLifecycle()
    val reading = settings.threadReading
    val controller = remember(state.thread.key) { ThreadReadingController() }
    val context = LocalContext.current
    val presentation = state.presentation
    val openingId =
        remember(presentation) {
            presentation.rows
                .firstOrNull()
                ?.row
                ?.id
        }
    val currentOpenMedia by rememberUpdatedState(onOpenMedia)
    val swipe = remember(settings.swipeSettings) { ReplySwipe.from(settings.swipeSettings) }

    fun run(
        action: SwipeAction,
        post: Post,
    ) {
        when (action) {
            SwipeAction.COLLAPSE -> viewModel.toggleFold(post.branchPath)
            SwipeAction.HIDE -> post.id.toLongOrNull()?.let(viewModel::toggleHiddenPost)
            SwipeAction.COPY_TEXT -> context.copyToClipboard(post.body)
            SwipeAction.COPY_LINK -> postWebUrl(viewModel.threadWebUrl, post.id)?.let(context::copyToClipboard)
            SwipeAction.SHARE -> context.sharePost(postWebUrl(viewModel.threadWebUrl, post.id) ?: post.body)
            SwipeAction.OPEN_MEDIA -> presentation.firstMediaIndex(post.id)?.let(currentOpenMedia)
            SwipeAction.FILTER_POSTER_ID -> post.posterId?.let(viewModel::toggleHiddenPoster)
            else -> Unit
        }
    }

    val decorator =
        remember(swipe, openingId, presentation) {
            object : ThreadRowDecorator {
                @Composable
                override fun Decorate(
                    post: Post,
                    content: @Composable () -> Unit,
                ) {
                    val swipeable = post.id != openingId && post.hiddenReason == null && !post.preview
                    if (swipeable) {
                        ReplySwipeRow(swipe, { action -> run(action, post) }, content)
                    } else {
                        content()
                    }
                }
            }
        }
    val quotePreview: ((String) -> Boolean)? =
        if (reading.quotePreviews) {
            { id ->
                (id in presentation.rowsById).also { known -> if (known) controller.preview(id) }
            }
        } else {
            null
        }

    if (reading.volumeKeyNavigation) {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(controller, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                val unregister = VolumeKeyNavigation.register(controller::step)
                try {
                    awaitCancellation()
                } finally {
                    unregister()
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalThreadReadingStyle provides reading.toStyle(),
        LocalThreadReadingController provides controller,
        LocalThreadRowDecorator provides decorator,
        LocalQuoteClickInterceptor provides quotePreview,
    ) {
        content()
    }
}

internal fun ThreadReadingSettings.toStyle(): ThreadReadingStyle =
    ThreadReadingStyle(
        newReplyDot = highlightNewReplies,
        newReplyBackground = highlightNewReplies && newReplyBackground,
        markOpReplies = markOpReplies,
        indentColors = if (colorfulIndents) ThreadReadingStyle.ColorfulIndents else emptyList(),
    )

/**
 * Volume keys step between posts while [enabled] and the activity is resumed.
 * The activity already forwards those keys here. [onStep] returns false at either end
 * so the key changes the volume instead.
 */
@Composable
fun ThreadVolumeKeySteps(
    enabled: Boolean,
    onStep: (Boolean) -> Boolean,
) {
    if (!enabled) return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val step by rememberUpdatedState(onStep)
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val unregister = VolumeKeyNavigation.register { direction -> step(direction > 0) }
            try {
                awaitCancellation()
            } finally {
                unregister()
            }
        }
    }
}

private fun Context.copyToClipboard(text: String) = AndroidClipboard(this).copyText(text)

private fun Context.sharePost(text: String) {
    if (text.isBlank()) return
    AndroidShareSheet(this).shareText(text)
}
