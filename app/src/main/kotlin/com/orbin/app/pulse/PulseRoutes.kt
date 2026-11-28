package com.orbin.app.pulse

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orbin.app.R
import com.orbin.core.model.shouldLoadSharpPreview
import com.orbin.core.model.stream.ClipExport
import com.orbin.core.model.stream.StreamIds
import com.orbin.core.model.stream.StreamLens
import com.orbin.core.reader.pulse.PULSE_LATEST_WINDOW
import com.orbin.core.reader.pulse.PulseExtraCommand
import com.orbin.core.reader.pulse.PulseFeedBoard
import com.orbin.core.reader.pulse.PulseThreadWords
import com.orbin.core.reader.pulse.clipLines
import com.orbin.core.reader.pulse.feedLines
import com.orbin.core.reader.pulse.historyLines
import com.orbin.core.reader.pulse.markUnread
import com.orbin.core.reader.pulse.savedLines
import com.orbin.core.reader.pulse.threadLines
import com.orbin.core.reader.pulse.unreadPosts
import com.orbin.core.reader.pulse.visiblePostNumbers
import com.orbin.core.reader.pulse.watchedLines
import com.orbin.core.reader.pulse.windowThreadLines
import com.orbin.feature.home.SubscribedFeedUiState
import com.orbin.feature.home.SubscribedFeedViewModel
import com.orbin.feature.thread.ThreadUiState
import com.orbin.feature.thread.ThreadViewModel
import com.orbin.uipulse.PulseClipAction
import com.orbin.uipulse.PulseLineAction
import com.orbin.uipulse.PulseLineUi
import java.util.Locale

/** The subscribed feed as a Pulse stream. Opening a line opens that thread. */
@Composable
internal fun PulseHomeRoute(
    onOpenThread: (provider: String, board: String, thread: Long, title: String) -> Unit,
    onOpenLens: (StreamLens) -> Unit,
    viewModel: SubscribedFeedViewModel = hiltViewModel(),
    watchedViewModel: PulseWatchedViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val needingYou by watchedViewModel.needingYou.collectAsStateWithLifecycle()
    val success = state as? SubscribedFeedUiState.Success
    val lines =
        remember(success, needingYou) {
            success
                ?.let { feed ->
                    feedLines(
                        feed.boards.map { PulseFeedBoard(it.board, it.threads) },
                        feed.loadedAtMillis,
                        needingYou,
                    )
                }.orEmpty()
        }
    val needing = lines.count { it.unread }
    val summary =
        when (val current = state) {
            SubscribedFeedUiState.Loading -> stringResource(R.string.pulse_loading)
            is SubscribedFeedUiState.Error -> current.message
            is SubscribedFeedUiState.Success ->
                if (lines.isEmpty()) {
                    stringResource(R.string.pulse_empty_feed)
                } else if (needing > 0) {
                    pluralStringResource(R.plurals.pulse_summary_threads, lines.size, lines.size) +
                        " · " + stringResource(R.string.pulse_summary_needs_you, needing)
                } else {
                    pluralStringResource(R.plurals.pulse_summary_threads, lines.size, lines.size)
                }
        }
    PulseShell(
        PulseScreen(
            title = stringResource(R.string.pulse_lens_home),
            summary = summary,
            lines = lines,
            selectedLens = StreamLens.Home,
            showBack = false,
            onLineClick = { id -> openThreadLine(id, lines, onOpenThread) },
            onRefresh = viewModel::refresh,
            onBack = {},
            onOpenLens = onOpenLens,
        ),
    )
}

/** One thread as a Pulse stream, opening post first. */
@Composable
internal fun PulseThreadRoute(
    onBack: () -> Unit,
    onOpenLens: (StreamLens) -> Unit,
    onOpenMedia: (Int) -> Unit = {},
    viewModel: ThreadViewModel = hiltViewModel(),
    libraryViewModel: PulseLibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isWatching by viewModel.isWatching.collectAsStateWithLifecycle()
    val isSaved by viewModel.isSaved.collectAsStateWithLifecycle()
    val anonymous = stringResource(R.string.pulse_anonymous)
    val mediaFormat = stringResource(R.string.pulse_media_count)
    val memory by viewModel.readerMemory.collectAsStateWithLifecycle()
    val memoryLoaded by viewModel.initialScrollLoaded.collectAsStateWithLifecycle()
    val preferences by viewModel.readerPreferences.collectAsStateWithLifecycle()
    val isMetered by viewModel.isMetered.collectAsStateWithLifecycle()
    val isDataSaver by viewModel.isDataSaver.collectAsStateWithLifecycle()
    val success = state as? ThreadUiState.Success
    val clipLabel = stringResource(R.string.pulse_clip)
    val viewMediaLabel = stringResource(R.string.pulse_view_media)
    val watchLabel = stringResource(if (isWatching) R.string.pulse_unwatch else R.string.pulse_watch)
    val saveLabel = stringResource(if (isSaved) R.string.pulse_unsave_thread else R.string.pulse_save_thread)
    val clipThreadLabel = stringResource(R.string.pulse_clip_thread)
    val markReadLabel = stringResource(R.string.pulse_mark_all_read)
    val showAllLabel = stringResource(R.string.pulse_show_all_posts)
    val latestLabel = stringResource(R.string.pulse_latest_posts)
    var showAll by rememberSaveable { mutableStateOf(false) }
    val key = success?.thread?.key
    val source = if (key == null) "" else "/${key.board.value}/ ${key.thread.value}"
    val posts =
        remember(success, anonymous, mediaFormat, preferences.sharpPreviews, isMetered, isDataSaver) {
            val words = PulseThreadWords(anonymous) { count -> mediaFormat.format(Locale.getDefault(), count) }
            success
                ?.let {
                    threadLines(
                        thread = it.thread,
                        nowMillis = System.currentTimeMillis(),
                        words = words,
                        sharp = { attachment ->
                            shouldLoadSharpPreview(
                                modeWantsSharp = true,
                                setting = preferences.sharpPreviews,
                                isMetered = isMetered,
                                isDataSaver = isDataSaver,
                                mediaType = attachment.type,
                                sizeBytes = attachment.sizeBytes,
                            )
                        },
                    )
                }.orEmpty()
        }
    val visiblePosts = remember(posts, showAll) { windowThreadLines(posts, showAll) }
    val lines =
        remember(visiblePosts, success, memory.seenPostIds, memoryLoaded) {
            val unread = success?.takeIf { memoryLoaded }?.let { unreadPosts(it.thread, memory.seenPostIds) }
            markUnread(visiblePosts, unread.orEmpty())
        }
    val summary =
        when (val current = state) {
            ThreadUiState.Loading -> stringResource(R.string.pulse_loading)
            is ThreadUiState.Error -> current.message
            ThreadUiState.Blocked -> stringResource(R.string.pulse_blocked)
            is ThreadUiState.Success ->
                if (!showAll && posts.size > PULSE_LATEST_WINDOW) {
                    stringResource(R.string.pulse_summary_latest, lines.size, posts.size)
                } else {
                    pluralStringResource(R.plurals.pulse_summary_posts, lines.size, lines.size)
                }
        }
    val threadUrl = viewModel.threadWebUrl
    val hasMedia = remember(success) { success?.thread?.allPosts?.any { it.attachments.isNotEmpty() } == true }
    val isWindowed = posts.size > PULSE_LATEST_WINDOW
    val extraCommands =
        remember(
            watchLabel,
            saveLabel,
            clipThreadLabel,
            markReadLabel,
            viewMediaLabel,
            showAllLabel,
            latestLabel,
            threadUrl,
            hasMedia,
            isSaved,
            isWindowed,
            showAll,
        ) {
            buildList {
                add(PulseExtraCommand("watch", watchLabel, listOf("bookmark"), viewModel::toggleWatch))
                add(
                    PulseExtraCommand("save", saveLabel, listOf("offline")) {
                        if (isSaved) viewModel.forgetSavedThread() else viewModel.saveThread()
                    },
                )
                if (threadUrl != null) {
                    add(
                        PulseExtraCommand("clip-thread", clipThreadLabel, listOf("clip", "link")) {
                            libraryViewModel.clip(threadUrl, source)
                        },
                    )
                }
                add(PulseExtraCommand("mark-read", markReadLabel, listOf("read", "unread"), viewModel::markAllRead))
                if (hasMedia) {
                    add(PulseExtraCommand("view-media", viewMediaLabel, listOf("media", "gallery")) { onOpenMedia(0) })
                }
                if (isWindowed) {
                    add(
                        PulseExtraCommand(
                            "toggle-window",
                            if (showAll) latestLabel else showAllLabel,
                            listOf("all", "latest"),
                        ) { showAll = !showAll },
                    )
                }
            }
        }
    PulseShell(
        PulseScreen(
            title = stringResource(R.string.pulse_thread),
            summary = summary,
            lines = lines,
            selectedLens = null,
            showBack = true,
            onLineClick = null,
            onRefresh = viewModel::refresh,
            onBack = onBack,
            onOpenLens = onOpenLens,
            onVisibleLines = { ids -> viewModel.markVisible(visiblePostNumbers(ids)) },
            clip = PulseClipAction(label = clipLabel) { url -> libraryViewModel.clip(url, source) },
            mediaSlots = PulseAndroidMediaSlots,
            extraCommands = extraCommands,
        ),
    )
}

/** One of the lenses that list what the reader keeps, as lines of the same stream. */
@Composable
internal fun PulseLensRoute(
    lens: StreamLens,
    onOpenThread: (provider: String, board: String, thread: Long, title: String) -> Unit,
    onOpenLens: (StreamLens) -> Unit,
    onBack: () -> Unit,
    viewModel: PulseLibraryViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val copied = stringResource(R.string.pulse_clips_copied)
    val copyLabel = stringResource(R.string.pulse_copy_link)
    val removeLabel = stringResource(R.string.pulse_remove_clip)

    fun copy(
        label: String,
        text: String,
    ) {
        if (text.isEmpty()) return
        context.copyToClipboard(label, text)
        Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
    }
    val content = lensContent(lens, viewModel, copyLabel, removeLabel, { url -> copy("Orbin link", url) })
    PulseShell(
        PulseScreen(
            title = stringResource(lensTitle(lens)),
            summary = content.summary,
            lines = content.lines,
            selectedLens = lens,
            showBack = true,
            onLineClick = { id ->
                if (lens == StreamLens.Clips) {
                    StreamIds.parseClip(id)?.let { copy("Orbin link", it) }
                } else {
                    openThreadLine(id, content.lines, onOpenThread)
                }
            },
            onRefresh = {},
            onBack = onBack,
            onOpenLens = onOpenLens,
            onCopyClips =
                if (lens == StreamLens.Clips) {
                    { markdown ->
                        val clips = viewModel.clips.value
                        val text = if (markdown) ClipExport.markdown(clips) else ClipExport.plainText(clips)
                        copy("Orbin clips", text)
                    }
                } else {
                    null
                },
        ),
    )
}

private class LensContent(
    val lines: List<PulseLineUi>,
    val summary: String,
)

@Composable
private fun lensContent(
    lens: StreamLens,
    viewModel: PulseLibraryViewModel,
    copyLabel: String,
    removeLabel: String,
    onCopyLink: (String) -> Unit,
): LensContent =
    when (lens) {
        StreamLens.Watched -> {
            val items by viewModel.watched.collectAsStateWithLifecycle()
            val lines = remember(items) { watchedLines(items, System.currentTimeMillis()) }
            threadsContent(lines, R.string.pulse_empty_watched)
        }
        StreamLens.Saved -> {
            val items by viewModel.savedThreads.collectAsStateWithLifecycle()
            val lines = remember(items) { savedLines(items, System.currentTimeMillis()) }
            threadsContent(lines, R.string.pulse_empty_saved)
        }
        StreamLens.Clips -> {
            val items by viewModel.clips.collectAsStateWithLifecycle()
            val lines =
                remember(items, copyLabel, removeLabel) {
                    clipLines(items, System.currentTimeMillis()).map { line ->
                        val url = StreamIds.parseClip(line.id) ?: return@map line
                        line.copy(
                            actions =
                                listOf(
                                    PulseLineAction(copyLabel) { onCopyLink(url) },
                                    PulseLineAction(removeLabel) { viewModel.removeClip(url) },
                                ),
                        )
                    }
                }
            LensContent(
                lines = lines,
                summary =
                    if (lines.isEmpty()) {
                        stringResource(R.string.pulse_empty_clips)
                    } else {
                        pluralStringResource(R.plurals.pulse_summary_clips, lines.size, lines.size)
                    },
            )
        }
        else -> {
            val items by viewModel.visited.collectAsStateWithLifecycle()
            val lines = remember(items) { historyLines(items, System.currentTimeMillis()) }
            threadsContent(lines, R.string.pulse_empty_history)
        }
    }

@Composable
private fun threadsContent(
    lines: List<PulseLineUi>,
    @StringRes empty: Int,
): LensContent =
    LensContent(
        lines = lines,
        summary =
            if (lines.isEmpty()) {
                stringResource(empty)
            } else {
                pluralStringResource(R.plurals.pulse_summary_threads, lines.size, lines.size)
            },
    )

@StringRes
private fun lensTitle(lens: StreamLens): Int =
    when (lens) {
        StreamLens.Watched -> R.string.pulse_lens_watched
        StreamLens.Saved -> R.string.pulse_lens_saved
        StreamLens.Clips -> R.string.pulse_lens_clips
        else -> R.string.pulse_lens_history
    }

private fun openThreadLine(
    id: String,
    lines: List<PulseLineUi>,
    onOpenThread: (String, String, Long, String) -> Unit,
) {
    val ref = StreamIds.parseThread(id) ?: return
    val title = lines.firstOrNull { it.id == id }?.title.orEmpty()
    onOpenThread(ref.provider, ref.board, ref.thread, title)
}
