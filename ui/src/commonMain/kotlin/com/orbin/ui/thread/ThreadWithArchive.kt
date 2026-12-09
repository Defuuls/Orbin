package com.orbin.ui.thread

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.orbin.presentation.archive.ArchiveState
import com.orbin.presentation.thread.ThreadViewModel
import com.orbin.ui.archive.ArchiveFollowUp
import com.orbin.ui.archive.ArchiveScreen

/**
 * The thread stays on screen until an archived copy exists.
 * A deleted thread can offer a lookup under its own not-found sentence. Loading and archive
 * failures stay on that same layout. [ThreadViewModel.archiveSession] owns the archive model.
 */
@Composable
fun ThreadWithArchive(
    model: ThreadViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val threadState by model.state.collectAsState()
    val offer by model.archiveOffer.collectAsState()
    val session = offer?.let { model.archiveSession(it) }
    if (session == null) {
        ThreadScreen(state = threadState, onIntent = model::onIntent, modifier = modifier)
        return
    }
    val archiveState by session.state.collectAsState()
    if (archiveState is ArchiveState.Copy) {
        ArchiveScreen(
            state = archiveState,
            onIntent = session::onIntent,
            onClose = onClose,
            modifier = modifier,
        )
    } else {
        ThreadScreen(
            state = threadState,
            onIntent = model::onIntent,
            modifier = modifier,
            belowFailure = { ArchiveFollowUp(archiveState, session::onIntent) },
        )
    }
}
