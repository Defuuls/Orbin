package com.orbin.ios

import com.orbin.platform.topViewController
import com.orbin.presentation.feed.FeedTarget
import com.orbin.presentation.feed.FeedViewModel
import com.orbin.presentation.feed.FeedViewModelLease
import com.orbin.presentation.feed.RepositoryFeedReader
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.ui.feed.feedViewController
import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIAlertAction
import platform.UIKit.UIAlertActionStyleCancel
import platform.UIKit.UIAlertActionStyleDefault
import platform.UIKit.UIAlertController
import platform.UIKit.UIAlertControllerStyleAlert
import platform.UIKit.UIViewController

/**
 * False until the shared feed is released. Swift keeps the existing reader while this is false.
 * The name does not start with "new": Objective-C omits a new-family method that returns a boolean.
 */
fun feedScreenEnabled(): Boolean = ScreenFlags.FEED

/**
 * The shared feed, or null while [ScreenFlags.FEED] is off.
 * Swift embeds this controller in the posts tab. The callbacks are the existing thread, player and boards tab.
 */
fun openFeedSession(): FeedViewModelLease? {
    if (!ScreenFlags.FEED) return null
    return FeedViewModelLease { feedModel() }
}

/** One controller and one ViewModel for the posts tab. Later calls only replace the callbacks. */
class IosFeedHost(
    private val lease: FeedViewModelLease,
) {
    private var onOpen: (String, String, String, String) -> Unit = { _, _, _, _ -> }
    private var onPlay: (String, String, String, String) -> Unit = { _, _, _, _ -> }
    private var onChooseBoards: () -> Unit = {}
    private var cached: UIViewController? = null

    fun bind(
        onOpen: (String, String, String, String) -> Unit,
        onPlay: (String, String, String, String) -> Unit,
        onChooseBoards: () -> Unit,
    ) {
        this.onOpen = onOpen
        this.onPlay = onPlay
        this.onChooseBoards = onChooseBoards
    }

    fun controller(
        onOpen: (String, String, String, String) -> Unit,
        onPlay: (String, String, String, String) -> Unit,
        onChooseBoards: () -> Unit,
    ): UIViewController {
        bind(onOpen, onPlay, onChooseBoards)
        cached?.let { return it }
        val created =
            feedViewController(
                lease.model(),
                onOpen = { provider, board, thread, title -> this.onOpen(provider, board, thread, title) },
                onPlay = { provider, board, thread, url -> this.onPlay(provider, board, thread, url) },
                onChooseBoards = { this.onChooseBoards() },
                onShare = { text, url -> shareContent(text, url) },
                onSaveFile = { post, file ->
                    requestImmersiveSave(
                        providerId = post.key.provider.value,
                        boardCode = post.key.board.value,
                        threadId = post.key.thread.value,
                        sourceUrl = file.sourceUrl,
                        confirmed = false,
                    )
                },
            )
        cached = created
        return created
    }

    fun dispose() {
        lease.dispose()
    }
}

fun openIosFeedHost(): IosFeedHost? {
    val lease = openFeedSession() ?: return null
    return IosFeedHost(lease)
}

/**
 * Queues the file. When Photos still needs a yes, asks with the same words as the shared viewer,
 * then saves again confirmed.
 */
private fun requestImmersiveSave(
    providerId: String,
    boardCode: String,
    threadId: Long,
    sourceUrl: String,
    confirmed: Boolean,
) {
    NativeUiMedia.save(providerId, boardCode, threadId, sourceUrl, confirmed) { result ->
        if (saveResultAsksAgain(result) && !confirmed) {
            confirmPhotosSave {
                requestImmersiveSave(providerId, boardCode, threadId, sourceUrl, confirmed = true)
            }
        }
    }
}

/** "Ask before saving to Photos". Download saves; Cancel leaves the file alone. */
private fun confirmPhotosSave(onConfirm: () -> Unit) {
    val alert =
        UIAlertController.alertControllerWithTitle(
            PHOTOS_CONFIRM_TITLE,
            message = null,
            preferredStyle = UIAlertControllerStyleAlert,
        )
    alert.addAction(
        UIAlertAction.actionWithTitle(PHOTOS_CONFIRM_DOWNLOAD, UIAlertActionStyleDefault) { _ -> onConfirm() },
    )
    alert.addAction(UIAlertAction.actionWithTitle(PHOTOS_CONFIRM_CANCEL, UIAlertActionStyleCancel, handler = null))
    topViewController()?.presentViewController(alert, animated = true, completion = null)
}

private fun feedModel(): FeedViewModel {
    val graph = AppGraph
    return FeedViewModel(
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
}

private const val MILLIS_PER_SECOND = 1000.0
private const val PHOTOS_CONFIRM_TITLE = "Ask before saving to Photos"
private const val PHOTOS_CONFIRM_DOWNLOAD = "Download"
private const val PHOTOS_CONFIRM_CANCEL = "Cancel"
