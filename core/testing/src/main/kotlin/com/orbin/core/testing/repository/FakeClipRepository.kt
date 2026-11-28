package com.orbin.core.testing.repository

import com.orbin.core.model.Clip
import com.orbin.domain.repository.ClipRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** In-memory [ClipRepository] for ViewModel tests: one clip per link, newest first. */
class FakeClipRepository(
    initial: List<Clip> = emptyList(),
) : ClipRepository {
    private val state = MutableStateFlow(initial.associateBy { it.url })

    override fun observeClips(): Flow<List<Clip>> =
        state.map { clips -> clips.values.sortedByDescending { it.createdAtMillis } }

    override suspend fun add(clip: Clip): Boolean {
        if (clip.url in state.value) return false
        state.value = state.value + (clip.url to clip)
        return true
    }

    override suspend fun remove(url: String) {
        state.value = state.value - url
    }

    override suspend fun clear() {
        state.value = emptyMap()
    }
}
