package com.orbin.presentation.thread

import com.orbin.core.model.AppSettings
import com.orbin.core.model.Bookmark
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadMemory
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.SavedThreadRepository
import com.orbin.domain.repository.ThreadMemoryRepository
import com.orbin.domain.repository.ThreadRepository
import com.orbin.presentation.archive.ArchiveAccess
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.state.UiError
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Repositories the Thread screen reads. Hosts build this from the shared graph. */
class ThreadReaderPorts(
    val threads: ThreadRepository,
    val bookmarks: BookmarkRepository,
    val memory: ThreadMemoryRepository,
    val history: HistoryRepository,
    val savedThreads: SavedThreadRepository,
    val settings: Flow<AppSettings> = flowOf(AppSettings.Default),
    val boards: BoardPreferencesRepository? = null,
    val savePage: (suspend (Thread) -> Boolean)? = null,
)

/** What a host needs to construct [ThreadViewModel]. */
class ThreadHostBindings(
    val sites: ProviderRegistry,
    val ports: ThreadReaderPorts,
    val archives: ArchiveAccess? = null,
)

/** One loaded thread, already projected for the screen. */
data class ThreadContent(
    val title: String,
    val board: String,
    val posts: List<ThreadPost>,
    val newCount: Int,
    val highlightId: Long?,
    val search: String,
    val textSelect: Boolean,
    val saved: Boolean,
    val watched: Boolean,
    val fromSavedCopy: Boolean,
    val refreshError: UiError?,
    val effect: ThreadEffect?,
    val notice: String? = null,
    val pane: ThreadPane = ThreadPane.Posts,
    val files: List<ThreadFileTile> = emptyList(),
    val fileFilter: ThreadFileKindFilter = ThreadFileKindFilter.All,
    val playback: ThreadPlayback = ThreadPlayback(),
    val replyFilter: ThreadReplyFilter = ThreadReplyFilter.All,
    val preview: ThreadPost? = null,
    val jumpAtStart: Boolean = false,
    val volumeKeys: Boolean = false,
    val autoCollapse: Boolean = false,
    val canSavePage: Boolean = false,
    val canAutoCollapse: Boolean = false,
)

/** A post row: opening post or reply, in reading order. */
data class ThreadPost(
    val id: Long,
    val opening: Boolean,
    val author: String,
    val time: String,
    val depth: Int,
    val originalPoster: Boolean,
    val fresh: Boolean,
    val parentId: Long? = null,
    val collapsed: Boolean,
    val hiddenChildren: Int,
    val body: List<ThreadRun>,
    val plain: String,
    val media: List<ThreadMedia>,
    val actions: List<ThreadAction>,
    val backlinks: List<Long> = emptyList(),
)

/** A piece of a post body. */
sealed interface ThreadRun {
    data class Words(
        val text: String,
        val style: ThreadStyle,
    ) : ThreadRun

    data class Quote(
        val postId: Long,
        val label: String,
        val reachable: Boolean,
    ) : ThreadRun

    data class Web(
        val url: String,
        val label: String,
    ) : ThreadRun

    data object Break : ThreadRun
}

enum class ThreadStyle { Plain, Green, Spoiler, Strong }

/** A file on a post. [viewerIndex] is its page in the existing viewer. */
data class ThreadMedia(
    val viewerIndex: Int,
    val width: Int,
    val height: Int,
    val kind: ThreadMediaKind,
    val spoiler: Boolean,
    val revealed: Boolean,
    val description: String,
    val url: String,
)

enum class ThreadMediaKind { Still, Gif, Video }

/** Posts is the reply list. Files is every file in the thread, in viewer order. */
enum class ThreadPane { Posts, Files }

/** Which files the Files layout lists. All keeps every kind. */
enum class ThreadFileKindFilter { All, Still, Gif, Video }

/** Which replies the posts list keeps. The opening post always stays. */
enum class ThreadReplyFilter { All, OriginalPoster, Fresh }

/** Playback for this thread's board, already resolved from the saved scope. */
data class ThreadPlayback(
    val autoplay: Boolean = true,
    val startMuted: Boolean = true,
    val loop: Boolean = true,
)

/** One file in the Files layout. [viewerIndex] matches [ThreadMedia.viewerIndex]. */
data class ThreadFileTile(
    val postId: Long,
    val viewerIndex: Int,
    val width: Int,
    val height: Int,
    val kind: ThreadMediaKind,
    val spoiler: Boolean,
    val revealed: Boolean,
    val description: String,
    val url: String,
)

/** A covered spoiler never plays. Only an https video is eligible for the inline player. */
fun ThreadMedia.playsInline(): Boolean =
    kind == ThreadMediaKind.Video && url.startsWith("https://") && (!spoiler || revealed)

fun ThreadFileKindFilter.matches(kind: ThreadMediaKind): Boolean =
    when (this) {
        ThreadFileKindFilter.All -> true
        ThreadFileKindFilter.Still -> kind == ThreadMediaKind.Still
        ThreadFileKindFilter.Gif -> kind == ThreadMediaKind.Gif
        ThreadFileKindFilter.Video -> kind == ThreadMediaKind.Video
    }

/** One file for the existing viewer, in thread order. */
data class ThreadViewerFile(
    val postId: Long,
    val url: String,
    val video: Boolean,
    val animated: Boolean,
    val spoiler: Boolean,
    val audio: Boolean = false,
    val key: String = "",
    /** The file's thumbnail, the viewer's still for a video. Empty when the site has none. */
    val thumbnail: String = "",
)

/** An action a row can run from a swipe, a button, or an accessibility action. */
enum class ThreadAction {
    Watch,
    Save,
    Hide,
    Collapse,
    Share,
    OpenMedia,
    CopyLink,
    CopyText,
    OpenBrowser,
}

/** Something the host does outside the screen: the existing viewer, the browser, share, or copy. */
sealed interface ThreadEffect {
    data class OpenViewer(
        val index: Int,
        val postId: Long,
        val url: String,
        val files: List<ThreadViewerFile> = emptyList(),
        val filter: ThreadFileKindFilter = ThreadFileKindFilter.All,
    ) : ThreadEffect

    data class OpenLink(
        val url: String,
    ) : ThreadEffect

    data class Share(
        val text: String,
    ) : ThreadEffect

    data class Copy(
        val text: String,
    ) : ThreadEffect

    data object Close : ThreadEffect
}

/** What the reader can do on the Thread screen. */
sealed interface ThreadIntent {
    data object Retry : ThreadIntent

    data object Refresh : ThreadIntent

    data class SetCollapsed(
        val postId: Long,
        val collapsed: Boolean,
    ) : ThreadIntent

    data class Drag(
        val postId: Long,
        val offsetDp: Float,
    ) : ThreadIntent

    data class Run(
        val postId: Long,
        val action: ThreadAction,
    ) : ThreadIntent

    data object JumpNext : ThreadIntent

    data object JumpPrevious : ThreadIntent

    /** Moves the keyboard selection to the next or previous visible post and scrolls to it. */
    data class SelectAdjacent(
        val forward: Boolean,
    ) : ThreadIntent

    data class JumpTo(
        val postId: Long,
    ) : ThreadIntent

    data class OpenMedia(
        val postId: Long,
        val viewerIndex: Int,
    ) : ThreadIntent

    data class RevealMedia(
        val postId: Long,
        val viewerIndex: Int,
    ) : ThreadIntent

    data class RevealText(
        val postId: Long,
    ) : ThreadIntent

    data class OpenLink(
        val url: String,
    ) : ThreadIntent

    data class Search(
        val query: String,
    ) : ThreadIntent

    data object ToggleTextSelect : ThreadIntent

    data object ConsumeEffect : ThreadIntent

    data class MarkSeen(
        val postId: Long,
    ) : ThreadIntent

    data class SaveAnchor(
        val postId: Long,
    ) : ThreadIntent

    data object Close : ThreadIntent

    data class SetPane(
        val pane: ThreadPane,
    ) : ThreadIntent

    data class SetFileFilter(
        val filter: ThreadFileKindFilter,
    ) : ThreadIntent

    /** The thread is on screen. Starts live refresh while this screen is shown. */
    data object Shown : ThreadIntent

    /** The thread left the screen. Stops live refresh. */
    data object Hidden : ThreadIntent

    /** Opens a quote preview when that setting is on, and jumps when it is off. */
    data class Preview(
        val postId: Long,
    ) : ThreadIntent

    data object ClosePreview : ThreadIntent

    data class SetReplyFilter(
        val filter: ThreadReplyFilter,
    ) : ThreadIntent

    /** Unfolds the path to [postId] and collapses every other branch. */
    data class AnchorBranch(
        val postId: Long,
    ) : ThreadIntent

    data object SavePage : ThreadIntent

    data class SetAutoCollapse(
        val enabled: Boolean,
    ) : ThreadIntent
}

/** Working copy the reducer updates. Not a screen state. */
internal data class ThreadHold(
    val key: ThreadKey,
    val requestedTitle: String,
    val thread: Thread? = null,
    val fromSaved: Boolean = false,
    val memory: ThreadMemory,
    val bookmark: Bookmark? = null,
    val settings: AppSettings = AppSettings.Default,
    val loading: Boolean = true,
    val failed: UiError? = null,
    val refreshError: UiError? = null,
    val revealedMedia: Set<String> = emptySet(),
    val revealedText: Set<Long> = emptySet(),
    val search: String = "",
    val textSelect: Boolean = false,
    val highlight: Long? = null,
    val effect: ThreadEffect? = null,
    val anchorRestored: Boolean = false,
    val webUrl: String? = null,
    val visitBaseline: Set<Long> = emptySet(),
    val notice: MessageKey? = null,
    val pane: ThreadPane = ThreadPane.Posts,
    val fileFilter: ThreadFileKindFilter = ThreadFileKindFilter.All,
    val replyFilter: ThreadReplyFilter = ThreadReplyFilter.All,
    val previewStack: List<Long> = emptyList(),
    val autoCollapse: Boolean = false,
    val canSavePage: Boolean = false,
    val canAutoCollapse: Boolean = false,
)

internal sealed interface ThreadWork {
    data object None : ThreadWork

    data object Reload : ThreadWork

    data class WriteMemory(
        val value: ThreadMemory,
    ) : ThreadWork

    data class WriteBookmark(
        val remove: Boolean,
        val bookmark: Bookmark?,
    ) : ThreadWork

    data object SavePage : ThreadWork

    data class SetAutoCollapse(
        val enabled: Boolean,
    ) : ThreadWork
}

internal data class ThreadStep(
    val hold: ThreadHold,
    val work: ThreadWork = ThreadWork.None,
)
