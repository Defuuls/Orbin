package com.orbin.presentation.search

import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.state.UiError

/** Results, the saved list, or history. Matches the search sheet's tab strip. */
enum class SearchTab {
    RESULTS,
    SAVED,
    HISTORY,
}

/** A saved query the reader can run again. */
data class SavedQuery(
    val id: Long,
    val text: String,
)

/** Followed-board catalog search, or the 4chan website search. */
enum class SearchScopeChoice {
    FOLLOWED,
    WEB,
}

/** What the results region is showing. The field and chips stay up in every phase. */
enum class SearchResultsPhase {
    IDLE,
    NO_BOARDS,
    NO_MATCHES,
    HITS,
    FAILED,
    WEB_BLOCKED,
}

enum class SearchChipKind {
    SCOPE_FOLLOWED,
    SCOPE_WEB,
    SOURCE_ALL,
    SOURCE,
    RECENT,
}

data class SearchChip(
    val id: String,
    val kind: SearchChipKind,
    val label: String,
    val selected: Boolean,
)

/** One hit the screen can open. [thumbnailUrl] is null when the hit has no image to request. */
data class SearchHit(
    val id: String,
    val providerId: String,
    val providerLabel: String,
    val board: String,
    val thread: Long,
    val post: Long,
    val title: String,
    val snippet: String,
    val thumbnailUrl: String?,
    val time: String = "",
    val replies: Int? = null,
    val files: Int? = null,
    val freshCount: Int? = null,
    /** A poster's spoiler. The row draws the cover and does not request the image. */
    val covered: Boolean = false,
    val video: Boolean = false,
)

/** Everything the search screen draws, aside from the in-flight flag and per-site failures. */
data class SearchContent(
    val query: String = "",
    val tab: SearchTab = SearchTab.RESULTS,
    val saved: List<SavedQuery> = emptyList(),
    val scope: SearchScopeChoice = SearchScopeChoice.FOLLOWED,
    val webOffered: Boolean = false,
    val webBlocked: Boolean = true,
    val chips: List<SearchChip> = emptyList(),
    /** Hits before the source chip is applied. */
    val matches: List<SearchHit> = emptyList(),
    /** Hits the screen lists, after the selected source chip. */
    val rows: List<SearchHit> = emptyList(),
    val phase: SearchResultsPhase = SearchResultsPhase.IDLE,
    val failure: UiError? = null,
    val recentQueries: List<String> = emptyList(),
    val selectedSource: String? = null,
    val notice: MessageKey = MessageKey.SEARCH_IDLE_TITLE,
)

sealed interface SearchIntent {
    data class QueryChanged(
        val text: String,
    ) : SearchIntent

    data object Submit : SearchIntent

    data object ClearQuery : SearchIntent

    data class ScopeSelected(
        val scope: SearchScopeChoice,
    ) : SearchIntent

    data class ChipSelected(
        val sourceId: String?,
    ) : SearchIntent

    data class HitOpened(
        val id: String,
    ) : SearchIntent

    data object Retry : SearchIntent

    data class RecentSelected(
        val text: String,
    ) : SearchIntent

    data class TabSelected(
        val tab: SearchTab,
    ) : SearchIntent

    data class SavedSelected(
        val id: Long,
    ) : SearchIntent
}

/** The host's web-search browser. The view model closes it; it never builds the view. */
fun interface SearchWebBrowser {
    fun close()
}

object SearchChipIds {
    const val FOLLOWED = "scope:followed"
    const val WEB = "scope:web"
    const val ALL = "source:all"
}
