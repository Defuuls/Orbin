package com.orbin.ios

import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.platform.IosClipboard
import com.orbin.platform.IosShareSheet
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.media.RevealedMedia
import com.orbin.presentation.thread.ThreadEffect
import com.orbin.presentation.thread.ThreadReaderPorts
import com.orbin.presentation.thread.ThreadViewModel
import com.orbin.ui.thread.threadComposeController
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
    val audio: Boolean = false,
    val key: String = "",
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
 * Inline video on iOS stays a thumbnail that opens this viewer until the shared player can be embedded.
 * Android already supplies that player. This signature stays as it is.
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
    val viewModel = threadViewModel(key, title)
    return threadComposeController(viewModel) { effect -> deliver(effect, onOpenViewer, onClose) }
}

/** One thread's model. The catalog pane keeps it in the route's [com.orbin.presentation.nav.OpenThreadStore]. */
internal fun catalogThreadViewModel(
    key: ThreadKey,
    title: String,
): ThreadViewModel = threadViewModel(key, title)

private fun threadViewModel(
    key: ThreadKey,
    title: String,
): ThreadViewModel {
    val graph = AppGraph
    return ThreadViewModel(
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
        archives = null,
        revealedSession = RevealedMedia.shared,
    )
}

internal fun deliver(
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
                                audio = file.audio,
                                key = file.key,
                            )
                        },
                ),
            )
        is ThreadEffect.OpenLink -> NativeUiLinks.open(effect.url)
        is ThreadEffect.Share -> IosShareSheet().shareText(effect.text)
        is ThreadEffect.Copy -> IosClipboard().copyText(effect.text)
        ThreadEffect.Close -> onClose()
    }
}
