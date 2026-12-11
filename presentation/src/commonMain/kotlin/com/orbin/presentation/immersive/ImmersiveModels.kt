package com.orbin.presentation.immersive

import com.orbin.core.model.CardAutoplayMode
import com.orbin.presentation.feed.FeedMedia
import com.orbin.presentation.feed.FeedPost
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * What the immersive pager is showing. The screen is stateless: it draws this and sends
 * [ImmersiveIntent]. Playback describes the contract a player would follow. This screen does
 * not start a decoder.
 */
data class ImmersiveContent(
    val posts: ImmutableList<FeedPost> = persistentListOf(),
    val index: Int = 0,
    val fileIndex: Int = 0,
    val overlayVisible: Boolean = true,
    val paused: Boolean = false,
    val muted: Boolean = true,
    val fast: Boolean = false,
    val revealed: Set<String> = emptySet(),
    val autoAdvance: Boolean = false,
    val reduceMotion: Boolean = false,
    val menuOpen: Boolean = false,
    val repliesOpen: Boolean = false,
    val scale: Float = IMMERSIVE_MIN_SCALE,
    val playback: ImmersivePlayback = ImmersivePlayback(),
    val decode: List<ImmersiveDecode> = emptyList(),
    val storyDwellMs: Long? = null,
) {
    val post: FeedPost? get() = posts.getOrNull(index)

    fun showsMedia(
        postId: String,
        fileId: String,
    ): Boolean = decode.any { it.postId == postId && it.fileId == fileId }
}

/** Muted looping video, or idle. [sourceUrl] is set only while [active] is true. */
data class ImmersivePlayback(
    val active: Boolean = false,
    val fileId: String? = null,
    val sourceUrl: String? = null,
    val muted: Boolean = true,
    val rate: Float = IMMERSIVE_RATE,
    val looping: Boolean = true,
)

/** One image or video still the screen may request. A covered spoiler is never listed. */
data class ImmersiveDecode(
    val postId: String,
    val fileId: String,
    val url: String,
)

sealed interface ImmersiveIntent {
    data object NextThread : ImmersiveIntent

    data object PreviousThread : ImmersiveIntent

    data object NextFile : ImmersiveIntent

    data object PreviousFile : ImmersiveIntent

    data class ShowThread(
        val index: Int,
    ) : ImmersiveIntent

    data class ShowFile(
        val index: Int,
    ) : ImmersiveIntent

    data object AdvanceStory : ImmersiveIntent

    data class ReplacePosts(
        val posts: List<FeedPost>,
    ) : ImmersiveIntent

    data object TogglePause : ImmersiveIntent

    data object HoldFast : ImmersiveIntent

    data object ReleaseFast : ImmersiveIntent

    data object ToggleMute : ImmersiveIntent

    data class Reveal(
        val fileId: String,
    ) : ImmersiveIntent

    data class SetScale(
        val zoom: Float,
    ) : ImmersiveIntent

    data object ZoomIn : ImmersiveIntent

    data object ZoomOut : ImmersiveIntent

    data class SetAutoplay(
        val mode: CardAutoplayMode,
    ) : ImmersiveIntent

    data class SetNetwork(
        val metered: Boolean,
        val dataSaver: Boolean,
    ) : ImmersiveIntent

    data class SetReduceMotion(
        val enabled: Boolean,
    ) : ImmersiveIntent

    data object ToggleAutoAdvance : ImmersiveIntent

    data object OpenPlayer : ImmersiveIntent

    data object ToggleOverlay : ImmersiveIntent

    data object OpenThread : ImmersiveIntent

    data class SetWatched(
        val watched: Boolean,
    ) : ImmersiveIntent

    data class SetSaved(
        val saved: Boolean,
    ) : ImmersiveIntent

    data object Share : ImmersiveIntent

    data object Hide : ImmersiveIntent

    data object SaveFile : ImmersiveIntent

    data object Close : ImmersiveIntent

    data object OpenMenu : ImmersiveIntent

    data object DismissMenu : ImmersiveIntent

    data class SetReplies(
        val open: Boolean,
    ) : ImmersiveIntent
}

sealed interface ImmersiveEffect {
    data class OpenThread(
        val post: FeedPost,
    ) : ImmersiveEffect

    data class Play(
        val post: FeedPost,
        val file: FeedMedia,
    ) : ImmersiveEffect

    data class Watch(
        val post: FeedPost,
        val watched: Boolean,
    ) : ImmersiveEffect

    data class Save(
        val post: FeedPost,
        val saved: Boolean,
    ) : ImmersiveEffect

    data class Share(
        val text: String,
        val url: String?,
    ) : ImmersiveEffect

    data class Hide(
        val post: FeedPost,
    ) : ImmersiveEffect

    /** The host places [file] with SaveToLibrary. A host that ignores this drops the save. */
    data class SaveFile(
        val post: FeedPost,
        val file: FeedMedia,
    ) : ImmersiveEffect

    data object Close : ImmersiveEffect
}

/**
 * Phone column on a wide window, centred, with the reply panel in the end gutter.
 * Below the two-pane size the column is the window and there is no panel.
 */
data class ImmersiveFrame(
    val columnStartDp: Int,
    val columnWidthDp: Int,
    val panelStartDp: Int,
    val panelWidthDp: Int,
) {
    val panel: Boolean get() = panelWidthDp > 0
}
