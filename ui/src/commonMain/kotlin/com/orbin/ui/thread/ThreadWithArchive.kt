package com.orbin.ui.thread

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import com.orbin.presentation.archive.ArchiveIntent
import com.orbin.presentation.archive.ArchiveState
import com.orbin.presentation.archive.ArchiveViewModel
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.thread.ThreadContent
import com.orbin.presentation.thread.ThreadEffect
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadViewModel
import com.orbin.ui.archive.ArchiveFollowUp
import com.orbin.ui.archive.ArchiveScreen
import com.orbin.ui.chrome.OrbinTopBar
import com.orbin.ui.chrome.backAction

/**
 * The thread stays on screen until an archived copy exists.
 * A deleted thread keeps its title and back above the not-found sentence, with the lookup under it.
 * Loading and archive failures stay on that same layout.
 */
@Composable
fun ThreadWithArchive(
    model: ThreadViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    threadTabsBar: (@Composable () -> Unit)? = null,
    initialPostId: Long? = null,
    onInitialPostConsumed: () -> Unit = {},
    mediaScrollIndex: Int? = null,
    onMediaScrollConsumed: () -> Unit = {},
) {
    val threadState by model.state.collectAsState()
    val offer by model.archiveOffer.collectAsState()
    val owner = remember(model) { model.archiveStoreOwner() }
    val factory = remember(offer) { offer?.let { model.archiveFactory(it) } }
    val session =
        factory?.let { remembered ->
            ViewModelProvider.create(owner, remembered).get(ArchiveViewModel::class)
        }
    if (session == null) {
        ThreadScreen(
            state = threadState,
            onIntent = model::onIntent,
            modifier = modifier,
            threadTabsBar = threadTabsBar,
            initialPostId = initialPostId,
            onInitialPostConsumed = onInitialPostConsumed,
            mediaScrollIndex = mediaScrollIndex,
            onMediaScrollConsumed = onMediaScrollConsumed,
        )
        return
    }
    val archiveState by session.state.collectAsState()
    val dismiss = {
        model.onIntent(ThreadIntent.Close)
        val delivered = (model.state.value as? ScreenState.Content)?.data?.effect == ThreadEffect.Close
        if (!delivered) onClose()
    }
    if (archiveState is ArchiveState.Copy) {
        ArchiveScreen(
            state = archiveState,
            onIntent = session::onIntent,
            onClose = dismiss,
            modifier = modifier,
        )
    } else {
        ThreadNotFoundWithArchive(
            title = model.threadTitle,
            threadState = threadState,
            archiveState = archiveState,
            onThread = { intent ->
                if (intent == ThreadIntent.Close) dismiss() else model.onIntent(intent)
            },
            onArchive = session::onIntent,
            modifier = modifier,
            threadTabsBar = threadTabsBar,
            initialPostId = initialPostId,
            onInitialPostConsumed = onInitialPostConsumed,
            mediaScrollIndex = mediaScrollIndex,
            onMediaScrollConsumed = onMediaScrollConsumed,
        )
    }
}

/** The thread's not-found screen, with its title and back, and the archive follow-up under it. */
@Composable
internal fun ThreadNotFoundWithArchive(
    title: String,
    threadState: ScreenState<ThreadContent>,
    archiveState: ArchiveState,
    onThread: (ThreadIntent) -> Unit,
    onArchive: (ArchiveIntent) -> Unit,
    modifier: Modifier = Modifier,
    threadTabsBar: (@Composable () -> Unit)? = null,
    initialPostId: Long? = null,
    onInitialPostConsumed: () -> Unit = {},
    mediaScrollIndex: Int? = null,
    onMediaScrollConsumed: () -> Unit = {},
) {
    Column(modifier.fillMaxSize()) {
        OrbinTopBar(title = title, back = backAction { onThread(ThreadIntent.Close) })
        ThreadScreen(
            state = threadState,
            onIntent = onThread,
            modifier = Modifier.weight(1f),
            belowFailure = { ArchiveFollowUp(archiveState, onArchive) },
            threadTabsBar = threadTabsBar,
            initialPostId = initialPostId,
            onInitialPostConsumed = onInitialPostConsumed,
            mediaScrollIndex = mediaScrollIndex,
            onMediaScrollConsumed = onMediaScrollConsumed,
        )
    }
}
