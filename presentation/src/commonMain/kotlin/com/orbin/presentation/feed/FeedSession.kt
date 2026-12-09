package com.orbin.presentation.feed

import com.orbin.core.model.FeedSort

internal data class FeedSession(
    val sort: FeedSortChoice = FeedSortChoice.Recent,
    val hidden: Set<String> = emptySet(),
    val revealed: Set<String> = emptySet(),
    val showHidden: Boolean = false,
    val hideRead: Boolean = false,
    val menuId: String? = null,
    val scrollToken: Int = 0,
    val focusId: String? = null,
    val focusToken: Int = 0,
    val refreshing: Boolean = false,
    val watched: Map<String, Boolean> = emptyMap(),
    val saved: Map<String, Boolean> = emptyMap(),
    val layoutSheet: Boolean = false,
)

internal fun FeedSession.reduce(
    intent: FeedIntent,
    posts: List<FeedPost>,
): FeedSession =
    when (intent) {
        FeedIntent.Refresh, is FeedIntent.RetrySite, is FeedIntent.PlayPost,
        is FeedIntent.SetTarget, FeedIntent.ChooseBoards,
        -> this
        is FeedIntent.OpenPost -> copy(focusId = intent.id)
        is FeedIntent.MoveSelection -> moveFocus(posts, intent.forward)
        is FeedIntent.SetLayout -> copy(layoutSheet = false)
        is FeedIntent.SetSort -> copy(sort = intent.sort, menuId = null)
        FeedIntent.OpenLayout -> copy(layoutSheet = true, menuId = null)
        FeedIntent.DismissLayout -> copy(layoutSheet = false)
        FeedIntent.OpenImmersive -> copy(layoutSheet = false)
        is FeedIntent.RevealMedia -> copy(revealed = revealed + intent.id)
        is FeedIntent.HidePost -> copy(hidden = hidden + intent.id, menuId = null)
        is FeedIntent.UnhidePost -> copy(hidden = hidden - intent.id)
        is FeedIntent.SetWatched -> copy(watched = watched + (intent.id to intent.watched), menuId = null)
        is FeedIntent.SetSaved -> copy(saved = saved + (intent.id to intent.saved), menuId = null)
        FeedIntent.ScrollToTop -> copy(scrollToken = scrollToken + 1)
        FeedIntent.ShowNew ->
            copy(
                focusId = posts.firstOrNull { it.unread > 0 }?.id,
                focusToken = focusToken + 1,
            )
        is FeedIntent.SetHideRead -> copy(hideRead = intent.hide)
        FeedIntent.ToggleHidden -> copy(showHidden = !showHidden)
        is FeedIntent.OpenMenu -> copy(menuId = intent.id)
        FeedIntent.DismissMenu -> copy(menuId = null)
    }

private fun FeedSession.moveFocus(
    posts: List<FeedPost>,
    forward: Boolean,
): FeedSession {
    if (posts.isEmpty()) return this
    val index = posts.indexOfFirst { it.id == focusId }
    val next =
        when {
            index < 0 && forward -> 0
            index < 0 -> posts.lastIndex
            forward -> (index + 1).coerceAtMost(posts.lastIndex)
            else -> (index - 1).coerceAtLeast(0)
        }
    val id = posts[next].id
    if (id == focusId) return this
    return copy(focusId = id, focusToken = focusToken + 1)
}

internal fun FeedSortChoice.toFeedSort(): FeedSort =
    when (this) {
        FeedSortChoice.Recent -> FeedSort.ACTIVITY
        FeedSortChoice.Replies -> FeedSort.REPLIES
        FeedSortChoice.Media -> FeedSort.IMAGES
    }
