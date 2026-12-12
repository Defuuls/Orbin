package com.orbin.ios

import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.data.deletedarchive.DeletedThreadArchiveLookup
import com.orbin.data.deletedarchive.KtorArchiveTransport
import com.orbin.data.deletedarchive.ShippedDeletedThreadArchiveRegistry
import com.orbin.data.deletedarchive.archiveHttpClient
import com.orbin.platform.IosClipboard
import com.orbin.platform.IosShareSheet
import com.orbin.presentation.archive.ArchiveAccess
import com.orbin.presentation.archive.ArchiveLookup
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.media.RevealedMedia
import com.orbin.presentation.thread.ThreadEffect
import com.orbin.presentation.thread.ThreadFileKindFilter
import com.orbin.presentation.thread.ThreadReaderPorts
import com.orbin.presentation.thread.ThreadViewModel
import com.orbin.ui.thread.threadComposeController
import io.ktor.client.engine.darwin.Darwin
import kotlinx.coroutines.flow.first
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
    initialPostId: Long = 0,
    mediaScrollIndex: Int = NO_MEDIA_SCROLL,
): UIViewController {
    val key = ThreadKey(ProviderId(provider), BoardId(board), ThreadId(thread))
    val viewModel = threadViewModel(key, title)
    return threadComposeController(
        viewModel,
        onEffect = { effect -> deliver(effect, onOpenViewer, onClose) },
        initialPostId = initialPostId.takeIf { it > 0 },
        mediaScrollIndex = mediaScrollIndex.takeIf { it >= 0 },
    )
}

private const val NO_MEDIA_SCROLL = -1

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
                boards = graph.boardPreferencesRepository,
                savePage = { page -> graph.pages.save(page) != null },
            ),
        archives = threadArchives(),
        revealedSession = RevealedMedia.shared,
    )
}

private val archiveTransport by lazy { KtorArchiveTransport(archiveHttpClient(Darwin.create())) }

private fun threadArchives(): ArchiveAccess =
    ArchiveAccess(
        hostName = "4plebs",
        lookup =
            ArchiveLookup { board, number ->
                val on =
                    AppGraph.settings.settings
                        .first()
                        .threadReading.deletedThreadArchive
                val enabled = if (on) setOf("4plebs") else emptySet()
                DeletedThreadArchiveLookup(ShippedDeletedThreadArchiveRegistry(archiveTransport, enabled))
                    .lookup(board, number)
            },
    )

internal fun deliver(
    effect: ThreadEffect,
    onOpenViewer: (ThreadViewerRequest) -> Unit,
    onClose: () -> Unit,
) {
    when (effect) {
        is ThreadEffect.OpenViewer -> onOpenViewer(viewerRequest(effect))
        is ThreadEffect.OpenLink -> NativeUiLinks.open(effect.url)
        is ThreadEffect.Share -> IosShareSheet().shareText(effect.text)
        is ThreadEffect.Copy -> IosClipboard().copyText(effect.text)
        ThreadEffect.Close -> onClose()
    }
}

internal fun viewerRequest(effect: ThreadEffect.OpenViewer): ThreadViewerRequest {
    val filtered =
        effect.files.mapIndexedNotNull { index, file ->
            val kept =
                when (effect.filter) {
                    ThreadFileKindFilter.All -> true
                    ThreadFileKindFilter.Still -> !file.video && !file.animated
                    ThreadFileKindFilter.Gif -> file.animated
                    ThreadFileKindFilter.Video -> file.video
                }
            if (kept) index to file else null
        }
    val showing = if (effect.filter == ThreadFileKindFilter.All) effect.files else filtered.map { it.second }
    val start =
        if (effect.filter == ThreadFileKindFilter.All) {
            effect.index
        } else {
            val local = filtered.indexOfFirst { it.first == effect.index }
            if (local < 0) 0 else local
        }
    return ThreadViewerRequest(
        index = start,
        postId = effect.postId,
        url = effect.url,
        files =
            showing.map { file ->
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
    )
}
