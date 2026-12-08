package com.orbin.ios

import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.thread.ThreadEffect
import com.orbin.presentation.thread.ThreadReaderPorts
import com.orbin.presentation.thread.ThreadViewModel
import com.orbin.ui.thread.threadComposeController
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIPasteboard
import platform.UIKit.UIViewController

/** The shared Thread screen is off until its release. Swift reads this before replacing the old screen. */
fun redesignThreadEnabled(): Boolean = ScreenFlags.THREAD

/**
 * One file for the existing viewer. Owned by this module so Swift does not import presentation types.
 * [postId] and [index] on [ThreadViewerRequest] are plain properties, not callback parameters.
 */
data class IosThreadViewerFile(
    val postId: Long,
    val url: String,
    val video: Boolean,
    val animated: Boolean,
    val spoiler: Boolean,
)

/** The existing viewer, in one argument so Swift is not handed boxed Int or Long callback slots. */
data class ThreadViewerRequest(
    val index: Int,
    val postId: Long,
    val url: String,
    val files: List<IosThreadViewerFile>,
)

/**
 * The shared Thread screen, or unused while [redesignThreadEnabled] is false.
 * [onOpenViewer] receives one [ThreadViewerRequest].
 */
fun redesignThreadController(
    provider: String,
    board: String,
    thread: Long,
    title: String,
    onOpenViewer: (ThreadViewerRequest) -> Unit,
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
    onOpenViewer: (ThreadViewerRequest) -> Unit,
    onClose: () -> Unit,
) {
    when (effect) {
        is ThreadEffect.OpenViewer ->
            onOpenViewer(
                ThreadViewerRequest(
                    index = effect.index,
                    postId = effect.postId,
                    url = effect.url,
                    files =
                        effect.files.map { file ->
                            IosThreadViewerFile(
                                postId = file.postId,
                                url = file.url,
                                video = file.video,
                                animated = file.animated,
                                spoiler = file.spoiler,
                            )
                        },
                ),
            )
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
