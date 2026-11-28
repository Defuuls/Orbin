package com.orbin.app.pulse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orbin.core.model.Bookmark
import com.orbin.core.model.Clip
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.SavedThreadSummary
import com.orbin.core.model.stream.ClipExport
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.ClipRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.SavedThreadRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * What the reader keeps, as the Pulse lenses show it. Each list is only collected while its lens
 * is on screen, so the others cost nothing. Clipping a link also lives here, because a thread and
 * the Clips lens share the one store.
 */
@HiltViewModel
class PulseLibraryViewModel
    @Inject
    constructor(
        bookmarks: BookmarkRepository,
        saved: SavedThreadRepository,
        history: HistoryRepository,
        private val clipRepository: ClipRepository,
    ) : ViewModel() {
        val watched: StateFlow<List<Bookmark>> = bookmarks.observeBookmarks().inScope()
        val savedThreads: StateFlow<List<SavedThreadSummary>> = saved.observeSaved().inScope()
        val visited: StateFlow<List<HistoryEntry>> = history.observeHistory().inScope()
        val clips: StateFlow<List<Clip>> = clipRepository.observeClips().inScope()

        /** Clips [url] seen in [source]. A link that is not a well-formed `https` link is ignored. */
        fun clip(
            url: String,
            source: String,
        ) {
            val clip = ClipExport.clipFor(url, source, System.currentTimeMillis()) ?: return
            viewModelScope.launch { clipRepository.add(clip) }
        }

        /** Removes the clip for [url], if stored. */
        fun removeClip(url: String) {
            viewModelScope.launch { clipRepository.remove(url) }
        }

        private fun <T> Flow<List<T>>.inScope(): StateFlow<List<T>> =
            stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
