package com.orbin.data.repository

import com.orbin.core.model.Clip
import com.orbin.data.database.dao.ClipDao
import com.orbin.data.database.entity.toEntity
import com.orbin.domain.repository.ClipRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class RoomClipRepository(
    private val dao: ClipDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ClipRepository {
    override fun observeClips(): Flow<List<Clip>> = dao.observeAll().map { rows -> rows.map { it.toDomainModel() } }

    override suspend fun add(clip: Clip): Boolean =
        withContext(ioDispatcher) {
            val added = dao.insertIfAbsent(clip.toEntity()) != NOT_ADDED
            if (added) dao.trimTo(MAX_CLIPS)
            added
        }

    override suspend fun remove(url: String) = withContext(ioDispatcher) { dao.delete(url) }

    override suspend fun clear() = withContext(ioDispatcher) { dao.clear() }

    private companion object {
        const val NOT_ADDED = -1L
        const val MAX_CLIPS = 500
    }
}
