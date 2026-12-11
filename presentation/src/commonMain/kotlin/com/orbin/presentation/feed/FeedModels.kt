package com.orbin.presentation.feed

import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadKey
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** Which feed this screen is showing. Home is followed boards, not starred-only boards. */
sealed interface FeedTarget {
    data object Home : FeedTarget

    data object Starred : FeedTarget

    data object All : FeedTarget

    data class Board(
        val providerId: ProviderId,
        val boardId: BoardId,
    ) : FeedTarget
}

/**
 * Storage key for this surface. Home, Starred and All are their own surfaces.
 * A board is `provider/board`. A missing key falls back to the global catalog mode.
 */
fun FeedTarget.surfaceKey(): String =
    when (this) {
        FeedTarget.Home -> "home"
        FeedTarget.Starred -> "starred"
        FeedTarget.All -> "all"
        is FeedTarget.Board -> "${providerId.value}/${boardId.value}"
    }

/** Compact is the list. Card sizes live in one object in `:ui` until that layout's spec arrives. */
enum class FeedLayout {
    Compact,
    Grid,
    Card,
}

/** Recent is last activity. Replies and media are the other two feed sorts. */
enum class FeedSortChoice {
    Recent,
    Replies,
    Media,
}

enum class FeedAge {
    Now,
    Minutes,
    Hours,
    Days,
}

enum class FeedMediaKind {
    Still,
    Gif,
    Video,
}

/** The file a row shows. A spoiler still carries its URL; the screen must not request it until revealed. */
data class FeedMedia(
    val id: String,
    val fileName: String,
    val extension: String,
    val kind: FeedMediaKind,
    val spoiler: Boolean,
    val width: Int,
    val height: Int,
    val thumbnailUrl: String,
    val sourceUrl: String,
    val description: String,
    val durationMs: Long? = null,
)

data class FeedPost(
    val key: ThreadKey,
    val title: String,
    val board: String,
    val replies: Int,
    val images: Int,
    val age: FeedAge,
    val ageCount: Int,
    val media: FeedMedia?,
    val saved: Boolean,
    val watched: Boolean,
    val unread: Int,
    /** Every non-audio file, in attachment order. Empty when the catalog row only filled [media]. */
    val files: ImmutableList<FeedMedia> = persistentListOf(),
    /** Opening-post text. A text-only immersive page draws this. */
    val body: String = "",
    /** Short reply previews from the catalog. The full thread opens on its own screen. */
    val previews: ImmutableList<String> = persistentListOf(),
) {
    val id: String = "${key.provider.value}/${key.board.value}/${key.thread.value}"
}

/** Files the immersive pager can swipe. A row that only set [FeedPost.media] still has that one file. */
fun FeedPost.immersiveFiles(): List<FeedMedia> = if (files.isNotEmpty()) files else listOfNotNull(media)

/** Heading is an id the screen maps to a resource, except a board code which is data. */
sealed interface FeedHeading {
    data object Home : FeedHeading

    data object Starred : FeedHeading

    data object All : FeedHeading

    data class Board(
        val code: String,
    ) : FeedHeading
}

data class FeedContent(
    val heading: FeedHeading,
    val posts: ImmutableList<FeedPost> = persistentListOf(),
    val layout: FeedLayout = FeedLayout.Compact,
    val sort: FeedSortChoice = FeedSortChoice.Recent,
    val target: FeedTarget = FeedTarget.Home,
    val newCount: Int = 0,
    val hiddenCount: Int = 0,
    val showingHidden: Boolean = false,
    val hideRead: Boolean = false,
    val revealed: Set<String> = emptySet(),
    val menuPost: FeedPost? = null,
    val scrollToken: Int = 0,
    val focusId: String? = null,
    val focusToken: Int = 0,
    val scopes: Boolean = true,
    val layoutSheet: Boolean = false,
)

sealed interface FeedIntent {
    data object Refresh : FeedIntent

    data class RetrySite(
        val siteId: ProviderId,
    ) : FeedIntent

    data class OpenPost(
        val id: String,
    ) : FeedIntent

    data class PlayPost(
        val id: String,
    ) : FeedIntent

    data class RevealMedia(
        val id: String,
    ) : FeedIntent

    data class HidePost(
        val id: String,
    ) : FeedIntent

    data class UnhidePost(
        val id: String,
    ) : FeedIntent

    data class SetLayout(
        val layout: FeedLayout,
    ) : FeedIntent

    data class SetSort(
        val sort: FeedSortChoice,
    ) : FeedIntent

    data class SetTarget(
        val target: FeedTarget,
    ) : FeedIntent

    data class SetWatched(
        val id: String,
        val watched: Boolean,
    ) : FeedIntent

    data class SetSaved(
        val id: String,
        val saved: Boolean,
    ) : FeedIntent

    /**
     * Moves the keyboard selection and scrolls that row into view. [openBeside] opens the row
     * when a two-pane host passes it. The feed leaves it false. The catalog opens beside on
     * its own screen.
     */
    data class MoveSelection(
        val forward: Boolean,
        val openBeside: Boolean,
    ) : FeedIntent

    data object ScrollToTop : FeedIntent

    data object ShowNew : FeedIntent

    data object ChooseBoards : FeedIntent

    data class SetHideRead(
        val hide: Boolean,
    ) : FeedIntent

    data object ToggleHidden : FeedIntent

    data class OpenMenu(
        val id: String,
    ) : FeedIntent

    data object DismissMenu : FeedIntent

    data object OpenLayout : FeedIntent

    data object DismissLayout : FeedIntent

    /**
     * Asks for the immersive pager. The feed does not change layout: [CatalogMode] has no
     * immersive value, and [com.orbin.presentation.flags.ScreenFlags.IMMERSIVE] stays off,
     * so the host keeps the current feed until that flag is turned on.
     */
    data object OpenImmersive : FeedIntent
}

sealed interface FeedEffect {
    data class Open(
        val post: FeedPost,
    ) : FeedEffect

    data class Play(
        val post: FeedPost,
    ) : FeedEffect

    data object ChooseBoards : FeedEffect

    data object Immersive : FeedEffect
}
