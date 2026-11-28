package com.orbin.data.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.orbin.core.model.Clip

/** A link the reader set aside. The URL is the key, so clipping the same link twice keeps one row. */
@Entity("clips")
data class ClipEntity(
    @PrimaryKey
    val url: String,
    val title: String,
    val source: String,
    val createdAtMillis: Long,
) {
    fun toDomainModel(): Clip = Clip(url = url, title = title, source = source, createdAtMillis = createdAtMillis)
}

fun Clip.toEntity(): ClipEntity =
    ClipEntity(url = url, title = title, source = source, createdAtMillis = createdAtMillis)
