package com.orbin.ui.thread

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.orbin.presentation.thread.ThreadViewModel
import com.orbin.ui.archive.ArchiveScreen

/**
 * The thread, or the archived copy when the live thread is gone and an archive can be asked.
 * The archive lookup runs only after the reader taps, inside [ArchiveScreen].
 */
@Composable
fun ThreadWithArchive(
    model: ThreadViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val offer by model.archiveOffer.collectAsState()
    val open = offer
    if (open == null) {
        val state by model.state.collectAsState()
        ThreadScreen(state = state, onIntent = model::onIntent, modifier = modifier)
    } else {
        val archive = remember(open) { model.archiveSession(open) }
        val archiveState by archive.state.collectAsState()
        ArchiveScreen(
            state = archiveState,
            onIntent = archive::onIntent,
            onClose = onClose,
            modifier = modifier,
        )
    }
}
