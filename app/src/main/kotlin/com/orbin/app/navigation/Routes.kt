package com.orbin.app.navigation

import kotlinx.serialization.Serializable

/**
 * Type-safe navigation routes (Navigation Compose 2.8). Each destination is a `@Serializable`
 * type; arguments are real fields, so navigation is checked at compile time and ViewModels read
 * their arguments via `SavedStateHandle.toRoute<…>()`.
 */
sealed interface Route {
    /** The subscribed feed: every board you follow, merged and ordered by activity. */
    @Serializable
    data object NextFeed : Route

    /** A Pulse lens listed in the stream itself (Watched, Saved, History or Clips), by its lens id. */
    @Serializable
    data class PulseLens(
        val lens: String,
    ) : Route

    @Serializable
    data object BoardGallery : Route

    @Serializable
    data object Search : Route

    /** One board's media as a wall, opened from that board's catalog. */
    @Serializable
    data class BoardMedia(
        val board: String,
        /** Old restored routes may omit this; new board walls always pin their owning source. */
        val provider: String = "",
    ) : Route

    @Serializable
    data class Board(
        val provider: String,
        val board: String,
        val title: String,
    ) : Route

    @Serializable
    data class Thread(
        val provider: String,
        val board: String,
        val thread: Long,
        val title: String,
    ) : Route

    @Serializable
    data class Gallery(
        val provider: String,
        val board: String,
        val thread: Long,
        val startIndex: Int = 0,
        /**
         * Which file to open at, when the caller knows the attachment but not its index in the
         * thread. A board's media wall is such a caller: it holds a catalog's files, not the
         * thread's full ordering, so it cannot supply a meaningful [startIndex].
         */
        val attachmentId: String? = null,
    ) : Route

    /** A thread gallery scope without changing the persisted identity of the original Gallery. */
    @Serializable
    data class FilteredMedia(
        val provider: String,
        val board: String,
        val thread: Long,
        val startIndex: Int = 0,
        val mediaFilter: String = "ALL",
    ) : Route

    /** Catalog/feed selection needs extra identity without changing Gallery's persisted destination ID. */
    @Serializable
    data class SelectedMedia(
        val provider: String,
        val board: String,
        val thread: Long,
        val attachmentId: String,
        val thumbnailUrl: String? = null,
        val startIndex: Int = 0,
    ) : Route

    /** An already known original can open immediately without changing older gallery destination IDs. */
    @Serializable
    data class SeededMedia(
        val provider: String,
        val board: String,
        val thread: Long,
        val attachmentId: String,
        /** Complete file, qualified by its source/thread and validated again by the viewer. */
        val encodedMediaSeed: String,
        val thumbnailUrl: String? = null,
        val startIndex: Int = 0,
    ) : Route

    /** Keeps Gallery's saved destination identity unchanged when chat opens a thread's videos. */
    @Serializable
    data class ThreadVideos(
        val provider: String,
        val board: String,
        val thread: Long,
        /** Required so the gallery ViewModel always receives this value in its saved arguments. */
        val videosOnly: Boolean,
    ) : Route

    /** Threads saved from every site. */
    @Serializable
    data object Saved : Route

    @Serializable
    data object History : Route

    /** Saved threads with background reply tracking enabled: the third tab. */
    @Serializable
    data object Watched : Route

    /** Files downloaded from threads. */
    @Serializable
    data object Downloads : Route

    /** One settings destination, not eight. */
    @Serializable
    data object Settings : Route

    @Serializable
    data object Onboarding : Route
}
