package com.orbin.ios

import com.orbin.presentation.feed.FeedTarget
import com.orbin.presentation.feed.FeedViewModel
import com.orbin.presentation.feed.RepositoryFeedReader
import com.orbin.presentation.flags.DestinationFlags
import com.orbin.ui.feed.feedViewController
import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIViewController

/** False until the shared feed is released. Swift keeps the existing reader while this is false. */
fun newFeedScreenEnabled(): Boolean = DestinationFlags.FEED

/**
 * The shared feed, or null while [DestinationFlags.FEED] is off.
 * Swift embeds this controller in the posts tab. The callbacks are the existing thread, player and boards tab.
 */
fun newFeedController(
    onOpen: (String, String, String, String) -> Unit,
    onPlay: (String, String, String, String) -> Unit,
    onChooseBoards: () -> Unit,
): UIViewController? {
    if (!DestinationFlags.FEED) return null
    val graph = AppGraph
    val model =
        FeedViewModel(
            sites = graph.providerRegistry,
            reader =
                RepositoryFeedReader(
                    preferences = graph.boardPreferences,
                    bookmarkRepository = graph.bookmarks,
                    savedThreads = graph.savedThreads,
                    settingsRepository = graph.settingsStore,
                    historyRepository = graph.history,
                ),
            initialTarget = FeedTarget.Home,
            now = { (NSDate().timeIntervalSince1970 * MILLIS_PER_SECOND).toLong() },
        )
    return feedViewController(model, onOpen, onPlay, onChooseBoards)
}

private const val MILLIS_PER_SECOND = 1000.0
