package com.orbin.domain.repository

import com.orbin.core.model.Clip
import kotlinx.coroutines.flow.Flow

/** The links the reader has set aside, newest first. */
interface ClipRepository {
    fun observeClips(): Flow<List<Clip>>

    /** Keeps [clip] unless its link is already clipped; returns whether it was newly added. */
    suspend fun add(clip: Clip): Boolean

    suspend fun remove(url: String)

    suspend fun clear()
}
