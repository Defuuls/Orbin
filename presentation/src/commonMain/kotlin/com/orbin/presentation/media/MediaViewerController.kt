package com.orbin.presentation.media

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Viewer state for one route. Reveal stays for the life of this controller, including while the
 * chrome is hidden. The host keeps the controller for as long as the viewer route stays up.
 */
class MediaViewerController(
    files: List<ViewerFile>,
    initialIndex: Int = 0,
    initialRevealed: Set<String> = emptySet(),
    initialLoads: Map<String, PageLoad> = emptyMap(),
    private val revealedSession: RevealedMediaSession = RevealedMediaSession(),
) {
    var files: List<ViewerFile> = files
        private set

    private val _state =
        MutableStateFlow(
            ViewerState(
                index = safeIndex(initialIndex, files.size),
                revealed = initialRevealed + revealedSession.keys.value,
                loads = initialLoads,
            ),
        )
    val state: StateFlow<ViewerState> = _state.asStateFlow()

    fun onIntent(intent: ViewerIntent) {
        _state.value = reduceViewer(_state.value, intent, files)
        if (intent is ViewerIntent.Reveal) revealedSession.reveal(intent.key)
    }

    /** Pulls keys the thread uncovered while this viewer is open. */
    fun adoptRevealed(incoming: Set<String>) {
        if (incoming.isEmpty()) return
        _state.update { current ->
            val extra = incoming - current.revealed
            if (extra.isEmpty()) current else current.copy(revealed = current.revealed + extra)
        }
    }

    /** Keeps reveal and chrome when a late load replaces an empty list. The first list adopts [start]. */
    fun replaceFiles(
        next: List<ViewerFile>,
        start: Int,
    ) {
        val wasEmpty = files.isEmpty()
        files = next
        _state.update { current ->
            val index =
                when {
                    next.isEmpty() -> 0
                    wasEmpty -> safeIndex(start, next.size)
                    else -> safeIndex(current.index, next.size)
                }
            current.copy(index = index)
        }
    }
}

private fun safeIndex(
    index: Int,
    count: Int,
): Int = if (count <= 0) 0 else index.coerceIn(0, count - 1)
