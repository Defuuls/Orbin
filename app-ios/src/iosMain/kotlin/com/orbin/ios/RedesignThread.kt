package com.orbin.ios

import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.presentation.flags.threadScreenEnabled
import com.orbin.presentation.thread.ThreadEffect
import com.orbin.presentation.thread.ThreadReaderPorts
import com.orbin.presentation.thread.ThreadViewModel
import com.orbin.presentation.thread.ThreadViewerFile
import com.orbin.ui.thread.threadComposeController
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIPasteboard
import platform.UIKit.UIViewController

/** The shared Thread screen is off until its release. Swift reads this before replacing the old screen. */
fun redesignThreadEnabled(): Boolean = threadScreenEnabled()

/**
 * The shared Thread screen, or unused while [redesignThreadEnabled] is false.
 * [onOpenViewer] receives the page index, the post, the file address, and every file in order.
 */
fun redesignThreadController(
    provider: String,
    board: String,
    thread: Long,
    title: String,
    onOpenViewer: (Int, Long, String, List<ThreadViewerFile>) -> Unit,
    onClose: () -> Unit,
): UIViewController {
    val key = ThreadKey(ProviderId(provider), BoardId(board), ThreadId(thread))
    val graph = AppGraph
    val viewModel =
        ThreadViewModel(
            sites = graph.sites,
            key = key,
            title = title,
            ports =
                ThreadReaderPorts(
                    threads = graph.threads,
                    bookmarks = graph.bookmarks,
                    memory = graph.threadMemory,
                    history = graph.history,
                    savedThreads = graph.savedThreads,
                    settings = graph.readerSettings.settings,
                ),
        )
    return threadComposeController(viewModel) { effect -> deliver(effect, onOpenViewer, onClose) }
}

private fun deliver(
    effect: ThreadEffect,
    onOpenViewer: (Int, Long, String, List<ThreadViewerFile>) -> Unit,
    onClose: () -> Unit,
) {
    when (effect) {
        is ThreadEffect.OpenViewer -> onOpenViewer(effect.index, effect.postId, effect.url, effect.files)
        is ThreadEffect.OpenLink -> NativeUiLinks.open(effect.url)
        is ThreadEffect.Share -> shareText(effect.text)
        is ThreadEffect.Copy -> UIPasteboard.generalPasteboard.string = effect.text
        ThreadEffect.Close -> onClose()
    }
}

private fun shareText(text: String) {
    val sheet = UIActivityViewController(activityItems = listOf(text), applicationActivities = null)
    topViewController()?.presentViewController(sheet, animated = true, completion = null)
}
