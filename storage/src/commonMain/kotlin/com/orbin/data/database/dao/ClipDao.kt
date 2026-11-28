package com.orbin.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.orbin.data.database.entity.ClipEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ClipDao {
    @Query("SELECT * FROM clips ORDER BY createdAtMillis DESC, url ASC")
    fun observeAll(): Flow<List<ClipEntity>>

    /** Keeps the first clip of a link; returns the new row id, or -1 when it was already clipped. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(entity: ClipEntity): Long

    @Query("DELETE FROM clips WHERE url = :url")
    suspend fun delete(url: String)

    @Query(
        "DELETE FROM clips WHERE url NOT IN " +
            "(SELECT url FROM clips ORDER BY createdAtMillis DESC, url ASC LIMIT :limit)",
    )
    suspend fun trimTo(limit: Int)

    @Query("DELETE FROM clips")
    suspend fun clear()
}
