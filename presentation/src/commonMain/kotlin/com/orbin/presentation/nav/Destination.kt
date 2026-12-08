package com.orbin.presentation.nav

import com.orbin.core.model.BoardId
import com.orbin.core.model.PostId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadKey
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.state.UiError
import com.orbin.presentation.state.toUiError
import com.orbin.provider.api.ProviderException
import kotlinx.serialization.Serializable

/** Where the navigator can be. Each value says which pane it occupies once split layouts exist. */
@Serializable
sealed interface Destination {
    @Serializable
    data object Feed : Destination

    @Serializable
    data class Board(
        val providerId: ProviderId,
        val boardId: BoardId,
    ) : Destination

    @Serializable
    data class Thread(
        val key: ThreadKey,
        val postId: PostId? = null,
    ) : Destination

    @Serializable
    data class Site(
        val providerId: ProviderId,
    ) : Destination

    /** A deep link named a site that is not in the reader's list. Bookmarks stay dormant. */
    @Serializable
    data class Unavailable(
        val providerId: ProviderId,
    ) : Destination

    @Serializable
    data object Unrecognized : Destination
}

/** Which side of a future iPad or foldable layout a [Destination] belongs on. */
enum class Pane { List, Detail }

/** How wide the window is. Compact is one pane; medium and expanded can show two. */
enum class WindowWidth { Compact, Medium, Expanded }

val Destination.pane: Pane
    get() =
        when (this) {
            Destination.Feed, is Destination.Board, is Destination.Site -> Pane.List
            is Destination.Thread, is Destination.Unavailable, Destination.Unrecognized -> Pane.Detail
        }

/** The error a destination shows, or null when the destination is a real screen. */
fun Destination.uiError(): UiError? =
    when (this) {
        is Destination.Unavailable -> ProviderException.UnknownSite(providerId).toUiError()
        Destination.Unrecognized ->
            UiError(
                title = MessageKey.ERROR_UNRECOGNIZED_LINK_TITLE,
                detail = MessageKey.ERROR_UNRECOGNIZED_LINK_DETAIL,
            )
        Destination.Feed, is Destination.Board, is Destination.Thread, is Destination.Site -> null
    }

/** What an expanded window shows at once: the list pane, and the detail pane when there is one. */
data class VisiblePanes(
    val primary: BackStackEntry,
    val detail: BackStackEntry?,
)
