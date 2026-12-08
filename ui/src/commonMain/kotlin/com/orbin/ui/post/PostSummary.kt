package com.orbin.ui.post

import androidx.compose.runtime.Immutable
import com.orbin.ui.media.MediaVisual

@Immutable
data class PostSummary(
    val title: String,
    val board: String,
    val replies: Int,
    val time: String,
    val media: MediaVisual? = null,
    val saved: Boolean = false,
    val watched: Boolean = false,
)

@Immutable
data class ReplySummary(
    val author: String,
    val body: String,
    val time: String,
    val depth: Int,
    val originalPoster: Boolean,
    val fresh: Boolean,
)
