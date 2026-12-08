package com.orbin.media.video

import okhttp3.Call

internal class StreamEntry(
    val remoteUrl: String,
    val id: String,
    val extension: String?,
) {
    val coverage = ByteCoverage()
    var watched: Boolean = false
    var awaited: Boolean = false
    var running: Boolean = false
    var background: Boolean = false
    var finished: Boolean = false
    var settled: Boolean = false
    var failureStatus: Int? = null
    var exhaustedPartial: Boolean = false
    var total: Long? = null
    var contentType: String = DEFAULT_MEDIA_TYPE
    var lastUsedMs: Long = 0L
    var known: Boolean = false
    var refetchUsed: Boolean = false
    var couldntPlay: Boolean = false
    var generation: Int = 0
    var digest: String? = null
    val calls: MutableList<Call> = mutableListOf()
    val gaps: MutableSet<Long> = mutableSetOf()

    fun foreground(): Boolean = watched || awaited

    companion object {
        const val DEFAULT_MEDIA_TYPE = "video/webm"
    }
}

internal data class StoredMeta(
    val url: String,
    val length: Long,
    val digest: String,
    val mediaType: String,
    val lastUsedMs: Long,
)
