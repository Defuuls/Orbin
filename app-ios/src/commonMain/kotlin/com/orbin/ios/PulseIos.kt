package com.orbin.ios

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.shouldLoadSharpPreview
import com.orbin.core.model.stream.ClipExport
import com.orbin.core.model.stream.CommandRanking
import com.orbin.core.model.stream.PaletteCommand
import com.orbin.core.model.stream.PaletteInput
import com.orbin.core.model.stream.StreamIds
import com.orbin.core.model.stream.StreamLens
import com.orbin.core.reader.pulse.PULSE_LATEST_WINDOW
import com.orbin.core.reader.pulse.PulseAction
import com.orbin.core.reader.pulse.PulseCommandWords
import com.orbin.core.reader.pulse.PulseExtraCommand
import com.orbin.core.reader.pulse.PulseFeedBoard
import com.orbin.core.reader.pulse.PulseLenses
import com.orbin.core.reader.pulse.PulseSiteFilter
import com.orbin.core.reader.pulse.PulseThreadWords
import com.orbin.core.reader.pulse.clipLines
import com.orbin.core.reader.pulse.feedLines
import com.orbin.core.reader.pulse.historyLines
import com.orbin.core.reader.pulse.markUnread
import com.orbin.core.reader.pulse.pulseCommands
import com.orbin.core.reader.pulse.pulseView
import com.orbin.core.reader.pulse.resolveAction
import com.orbin.core.reader.pulse.savedLines
import com.orbin.core.reader.pulse.threadLines
import com.orbin.core.reader.pulse.unreadPosts
import com.orbin.core.reader.pulse.visiblePostNumbers
import com.orbin.core.reader.pulse.watchedLines
import com.orbin.core.reader.pulse.windowThreadLines
import com.orbin.ios.resources.Res
import com.orbin.ios.resources.pulse_anonymous
import com.orbin.ios.resources.pulse_back
import com.orbin.ios.resources.pulse_clip
import com.orbin.ios.resources.pulse_clip_thread
import com.orbin.ios.resources.pulse_close
import com.orbin.ios.resources.pulse_command_hint
import com.orbin.ios.resources.pulse_controls_hold
import com.orbin.ios.resources.pulse_controls_title
import com.orbin.ios.resources.pulse_copy_link
import com.orbin.ios.resources.pulse_copy_markdown
import com.orbin.ios.resources.pulse_copy_text
import com.orbin.ios.resources.pulse_empty_clips
import com.orbin.ios.resources.pulse_empty_feed
import com.orbin.ios.resources.pulse_empty_history
import com.orbin.ios.resources.pulse_empty_saved
import com.orbin.ios.resources.pulse_empty_watched
import com.orbin.ios.resources.pulse_latest_posts
import com.orbin.ios.resources.pulse_lens_clips
import com.orbin.ios.resources.pulse_lens_feeds
import com.orbin.ios.resources.pulse_lens_history
import com.orbin.ios.resources.pulse_lens_home
import com.orbin.ios.resources.pulse_lens_saved
import com.orbin.ios.resources.pulse_lens_settings
import com.orbin.ios.resources.pulse_lens_watched
import com.orbin.ios.resources.pulse_loading
import com.orbin.ios.resources.pulse_mark_all_read
import com.orbin.ios.resources.pulse_media_count
import com.orbin.ios.resources.pulse_media_covered
import com.orbin.ios.resources.pulse_media_image
import com.orbin.ios.resources.pulse_media_more
import com.orbin.ios.resources.pulse_media_no_preview
import com.orbin.ios.resources.pulse_media_video
import com.orbin.ios.resources.pulse_refresh
import com.orbin.ios.resources.pulse_remove_clip
import com.orbin.ios.resources.pulse_show_all_posts
import com.orbin.ios.resources.pulse_summary_clips
import com.orbin.ios.resources.pulse_summary_latest
import com.orbin.ios.resources.pulse_summary_needs_you
import com.orbin.ios.resources.pulse_summary_posts
import com.orbin.ios.resources.pulse_summary_threads
import com.orbin.ios.resources.pulse_thread
import com.orbin.ios.resources.pulse_unread
import com.orbin.ios.resources.pulse_unwatch
import com.orbin.ios.resources.pulse_watch
import com.orbin.uinext.components.NextDestination
import com.orbin.uipulse.PulseClipAction
import com.orbin.uipulse.PulseControls
import com.orbin.uipulse.PulseControlsLabels
import com.orbin.uipulse.PulseLensUi
import com.orbin.uipulse.PulseLineAction
import com.orbin.uipulse.PulseLineUi
import com.orbin.uipulse.PulseMediaLabels
import com.orbin.uipulse.PulseMediaSlots
import com.orbin.uipulse.PulseStream
import com.orbin.uipulse.PulseStreamMedia
import com.orbin.uipulse.PulseViewer
import com.orbin.uipulse.streamMedia
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

private class PulseIosScreen(
    val title: String,
    val summary: String,
    val lines: List<PulseLineUi>,
    val selectedLens: StreamLens?,
    val showBack: Boolean,
    val onLineClick: ((String) -> Unit)?,
    val onRefresh: () -> Unit,
    val onBack: () -> Unit,
    val onOpenLens: (StreamLens) -> Unit,
    val onVisibleLines: (List<String>) -> Unit = {},
    val clip: PulseClipAction? = null,
    val onCopyClips: ((markdown: Boolean) -> Unit)? = null,
    val mediaSlots: PulseMediaSlots? = null,
    val extraCommands: List<PulseExtraCommand> = emptyList(),
)

internal val PulseIosStreamLenses: Set<StreamLens> =
    setOf(StreamLens.Watched, StreamLens.Saved, StreamLens.History, StreamLens.Clips)

internal fun openPulseLens(
    browser: Browser,
    lens: StreamLens,
) {
    when (lens) {
        StreamLens.Home -> browser.openPrimaryDestination(NextDestination.FEED)
        StreamLens.Feeds -> browser.openPrimaryDestination(NextDestination.BOARDS)
        StreamLens.Settings -> browser.openPrimaryDestination(NextDestination.SETTINGS)
        StreamLens.Watched,
        StreamLens.Saved,
        StreamLens.History,
        StreamLens.Clips,
        -> browser.open(Route.PulseLens(lens.id))
    }
}

@Composable
internal fun PulseHomeDestination(browser: Browser) {
    val feed by browser.feed.collectAsState()
    val boards by browser.boards.collectAsState()
    val bookmarks by browser.savedThreads.collectAsState(emptyList())
    val readyFeed = (feed as? Load.Ready)?.value
    val directory =
        remember(boards) {
            (boards as? Load.Ready)?.value.orEmpty().associateBy { it.provider to it.board.id }
        }
    val lines =
        remember(readyFeed, directory, bookmarks) {
            readyFeed
                ?.let { items ->
                    val grouped =
                        items
                            .groupBy { it.provider to it.thread.key.board }
                            .map { (key, group) ->
                                val board = directory[key]?.board ?: Board(id = key.second, title = "", isNsfw = false)
                                PulseFeedBoard(board, group.map { it.thread })
                            }
                    feedLines(grouped, Clock.System.now().toEpochMilliseconds(), bookmarks)
                }.orEmpty()
        }
    val needing = lines.count { it.unread }
    val summary =
        when (val current = feed) {
            Load.Loading -> stringResource(Res.string.pulse_loading)
            is Load.Failed -> current.message
            is Load.Ready ->
                if (lines.isEmpty()) {
                    stringResource(Res.string.pulse_empty_feed)
                } else if (needing > 0) {
                    pluralStringResource(Res.plurals.pulse_summary_threads, lines.size, lines.size) +
                        " · " + stringResource(Res.string.pulse_summary_needs_you, needing)
                } else {
                    pluralStringResource(Res.plurals.pulse_summary_threads, lines.size, lines.size)
                }
        }
    PulseIosShell(
        PulseIosScreen(
            title = stringResource(Res.string.pulse_lens_home),
            summary = summary,
            lines = lines,
            selectedLens = StreamLens.Home,
            showBack = false,
            onLineClick = { id -> openPulseThreadLine(id, browser) },
            onRefresh = browser::retry,
            onBack = {},
            onOpenLens = { lens -> openPulseLens(browser, lens) },
        ),
    )
}

@Composable
internal fun PulseThreadDestination(browser: Browser) {
    val threadState by browser.thread.collectAsState()
    val settings by browser.settings.current.collectAsState()
    val isMetered by browser.networkMonitor.isMetered.collectAsState(true)
    val isDataSaver by browser.networkMonitor.isDataSaver.collectAsState(false)
    val anonymous = stringResource(Res.string.pulse_anonymous)
    val mediaTemplate = stringResource(Res.string.pulse_media_count)
    val clipLabel = stringResource(Res.string.pulse_clip)
    val watchLabel = stringResource(Res.string.pulse_watch)
    val unwatchLabel = stringResource(Res.string.pulse_unwatch)
    val clipThreadLabel = stringResource(Res.string.pulse_clip_thread)
    val markReadLabel = stringResource(Res.string.pulse_mark_all_read)
    val showAllLabel = stringResource(Res.string.pulse_show_all_posts)
    val latestLabel = stringResource(Res.string.pulse_latest_posts)
    var showAll by rememberSaveable { mutableStateOf(false) }
    val loaded = (threadState as? Load.Ready)?.value
    val key = loaded?.key
    val isWatching by
        remember(key) {
            if (key == null) kotlinx.coroutines.flow.flowOf(false) else browser.watched(key)
        }.collectAsState(false)
    val memoryList by browser.threadMemory.observeCurrent().collectAsState(emptyList())
    val seenPostIds =
        remember(memoryList, loaded) {
            loaded?.let { current -> memoryList.firstOrNull { it.key == current.key }?.seenPostIds }.orEmpty()
        }
    val source = if (key == null) "" else "/${key.board.value}/ ${key.thread.value}"
    val posts =
        remember(loaded, anonymous, mediaTemplate, settings.sharpPreviews, isMetered, isDataSaver) {
            val words = PulseThreadWords(anonymous) { count -> mediaTemplate.replace("%1\$d", count.toString()) }
            loaded
                ?.let { current ->
                    threadLines(
                        thread = current,
                        nowMillis = Clock.System.now().toEpochMilliseconds(),
                        words = words,
                        sharp = { attachment ->
                            shouldLoadSharpPreview(
                                modeWantsSharp = true,
                                setting = settings.sharpPreviews,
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
        remember(visiblePosts, loaded, seenPostIds) {
            val unread = loaded?.let { unreadPosts(it, seenPostIds) }.orEmpty()
            markUnread(visiblePosts, unread)
        }
    val summary =
        when (val current = threadState) {
            Load.Loading -> stringResource(Res.string.pulse_loading)
            is Load.Failed -> current.message
            is Load.Ready ->
                if (!showAll && posts.size > PULSE_LATEST_WINDOW) {
                    stringResource(Res.string.pulse_summary_latest, lines.size, posts.size)
                } else {
                    pluralStringResource(Res.plurals.pulse_summary_posts, lines.size, lines.size)
                }
        }
    val threadUrl = key?.let { browser.threadWebUrl(it) }
    val isWindowed = posts.size > PULSE_LATEST_WINDOW
    val extraCommands =
        remember(
            loaded,
            isWatching,
            watchLabel,
            unwatchLabel,
            clipThreadLabel,
            markReadLabel,
            showAllLabel,
            latestLabel,
            threadUrl,
            isWindowed,
            showAll,
        ) {
            buildList {
                if (loaded != null) {
                    add(
                        PulseExtraCommand(
                            "watch",
                            if (isWatching) unwatchLabel else watchLabel,
                            listOf("bookmark"),
                        ) { browser.toggleWatch(loaded) },
                    )
                }
                if (threadUrl != null) {
                    add(
                        PulseExtraCommand("clip-thread", clipThreadLabel, listOf("clip", "link")) {
                            browser.clipUrl(threadUrl, source)
                        },
                    )
                }
                if (loaded != null) {
                    add(
                        PulseExtraCommand("mark-read", markReadLabel, listOf("read", "unread")) {
                            val allIds = loaded.allPosts.mapTo(HashSet()) { it.id.value }
                            browser.markThreadPostsSeen(loaded.key, allIds)
                            browser.markThreadRead(loaded.key)
                        },
                    )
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
    PulseIosShell(
        PulseIosScreen(
            title = stringResource(Res.string.pulse_thread),
            summary = summary,
            lines = lines,
            selectedLens = null,
            showBack = true,
            onLineClick = null,
            onRefresh = browser::retry,
            onBack = browser::back,
            onOpenLens = { lens -> openPulseLens(browser, lens) },
            onVisibleLines = { ids ->
                if (key != null) {
                    val numbers = visiblePostNumbers(ids).mapNotNull { it.toLongOrNull() }.toSet()
                    browser.markThreadPostsSeen(key, numbers)
                }
            },
            clip = PulseClipAction(label = clipLabel) { url -> browser.clipUrl(url, source) },
            mediaSlots = PulseIosMediaSlots,
            extraCommands = extraCommands,
        ),
    )
}

@Composable
internal fun PulseLensDestination(
    browser: Browser,
    lens: StreamLens,
) {
    val clips by browser.clips.collectAsState(emptyList())
    val content = pulseLensContent(lens, browser)
    PulseIosShell(
        PulseIosScreen(
            title = stringResource(pulseLensTitle(lens)),
            summary = content.summary,
            lines = content.lines,
            selectedLens = lens,
            showBack = true,
            onLineClick = { id ->
                if (lens == StreamLens.Clips) {
                    StreamIds.parseClip(id)?.let(::copyToClipboard)
                } else {
                    openPulseThreadLine(id, browser)
                }
            },
            onRefresh = {},
            onBack = browser::back,
            onOpenLens = { next -> openPulseLens(browser, next) },
            onCopyClips =
                if (lens == StreamLens.Clips) {
                    { markdown ->
                        val text = if (markdown) ClipExport.markdown(clips) else ClipExport.plainText(clips)
                        if (text.isNotEmpty()) copyToClipboard(text)
                    }
                } else {
                    null
                },
        ),
    )
}

private class PulseLensContent(
    val lines: List<PulseLineUi>,
    val summary: String,
)

@Composable
private fun pulseLensContent(
    lens: StreamLens,
    browser: Browser,
): PulseLensContent =
    when (lens) {
        StreamLens.Watched -> {
            val items by browser.savedThreads.collectAsState(emptyList())
            val lines = remember(items) { watchedLines(items, Clock.System.now().toEpochMilliseconds()) }
            pulseThreadsContent(lines, Res.string.pulse_empty_watched)
        }
        StreamLens.Saved -> {
            val items by browser.savedCopies.collectAsState(emptyList())
            val lines = remember(items) { savedLines(items, Clock.System.now().toEpochMilliseconds()) }
            pulseThreadsContent(lines, Res.string.pulse_empty_saved)
        }
        StreamLens.Clips -> {
            val items by browser.clips.collectAsState(emptyList())
            val copyLabel = stringResource(Res.string.pulse_copy_link)
            val removeLabel = stringResource(Res.string.pulse_remove_clip)
            val lines =
                remember(items, copyLabel, removeLabel) {
                    clipLines(items, Clock.System.now().toEpochMilliseconds()).map { line ->
                        val url = StreamIds.parseClip(line.id) ?: return@map line
                        line.copy(
                            actions =
                                listOf(
                                    PulseLineAction(copyLabel) { copyToClipboard(url) },
                                    PulseLineAction(removeLabel) { browser.removeClip(url) },
                                ),
                        )
                    }
                }
            PulseLensContent(
                lines = lines,
                summary =
                    if (lines.isEmpty()) {
                        stringResource(Res.string.pulse_empty_clips)
                    } else {
                        pluralStringResource(Res.plurals.pulse_summary_clips, lines.size, lines.size)
                    },
            )
        }
        else -> {
            val items by browser.readingHistory.collectAsState(emptyList())
            val lines = remember(items) { historyLines(items, Clock.System.now().toEpochMilliseconds()) }
            pulseThreadsContent(lines, Res.string.pulse_empty_history)
        }
    }

@Composable
private fun pulseThreadsContent(
    lines: List<PulseLineUi>,
    empty: StringResource,
): PulseLensContent =
    PulseLensContent(
        lines = lines,
        summary =
            if (lines.isEmpty()) {
                stringResource(empty)
            } else {
                pluralStringResource(Res.plurals.pulse_summary_threads, lines.size, lines.size)
            },
    )

private fun pulseLensTitle(lens: StreamLens): StringResource =
    when (lens) {
        StreamLens.Watched -> Res.string.pulse_lens_watched
        StreamLens.Saved -> Res.string.pulse_lens_saved
        StreamLens.Clips -> Res.string.pulse_lens_clips
        else -> Res.string.pulse_lens_history
    }

private fun openPulseThreadLine(
    id: String,
    browser: Browser,
) {
    val ref = StreamIds.parseThread(id) ?: return
    browser.openThread(ThreadKey(ProviderId(ref.provider), BoardId(ref.board), ThreadId(ref.thread)))
}

@Composable
private fun PulseIosShell(screen: PulseIosScreen) {
    var controlsOpen by rememberSaveable { mutableStateOf(false) }
    var command by rememberSaveable { mutableStateOf("") }
    var selectedSite by rememberSaveable { mutableStateOf<String?>(null) }
    var openMediaId by rememberSaveable { mutableStateOf<String?>(null) }
    var revealedMedia by remember { mutableStateOf(emptySet<String>()) }
    val words = pulseIosWords()
    val mediaLabels = pulseIosMediaLabels()
    val canExport = screen.onCopyClips != null
    val sites = remember(screen.lines) { PulseSiteFilter.sitesIn(screen.lines) }
    val activeSite = selectedSite?.takeIf { it in sites }
    val siteCommands = remember(sites) { PulseSiteFilter.commands(sites) { selectedSite = it } }
    val allExtraCommands = remember(screen.extraCommands, siteCommands) { screen.extraCommands + siteCommands }
    val commands =
        remember(screen.showBack, words, canExport, allExtraCommands) {
            pulseCommands(screen.showBack, words, canExport) +
                allExtraCommands.map { PaletteCommand(it.id, it.label, it.keywords) }
        }
    val siteFilteredLines = remember(screen.lines, activeSite) { PulseSiteFilter.filter(screen.lines, activeSite) }
    val view = pulseView(siteFilteredLines, command, commands)
    val mediaItems = remember(view.lines) { streamMedia(view.lines) }
    val streamMedia =
        screen.mediaSlots?.let { slots ->
            PulseStreamMedia(
                slots = slots,
                labels = mediaLabels,
                revealed = revealedMedia,
                onReveal = { revealedMedia = revealedMedia + it },
                onOpen = { openMediaId = it },
            )
        }

    fun close() {
        controlsOpen = false
        if (command.startsWith("/")) command = ""
    }

    fun perform(action: PulseAction?) {
        if (action is PulseAction.OpenLens || action is PulseAction.Back) command = ""
        close()
        when (action) {
            PulseAction.Refresh -> screen.onRefresh()
            PulseAction.Back -> screen.onBack()
            is PulseAction.CopyClips -> screen.onCopyClips?.invoke(action.markdown)
            is PulseAction.OpenLens -> if (action.lens != screen.selectedLens) screen.onOpenLens(action.lens)
            null -> Unit
        }
    }

    fun runById(id: String?) {
        val action = resolveAction(id, screen.showBack, canExport)
        if (action != null) {
            perform(action)
        } else {
            val extra = allExtraCommands.firstOrNull { it.id == id } ?: return
            close()
            extra.onRun()
        }
    }

    fun submit() {
        val input = CommandRanking.parseInput(command) as? PaletteInput.Command
        if (input == null) {
            close()
            return
        }
        val best = CommandRanking.rank(commands, input.query).firstOrNull()?.id
        runById(best)
    }

    val activeFilter = command.trim().takeIf { it.isNotEmpty() && !it.startsWith("/") }
    val summary = if (activeFilter == null) screen.summary else "${screen.summary} · \"$activeFilter\""

    Surface(modifier = Modifier.fillMaxSize()) {
        PulseStream(
            lensName = screen.title,
            summary = summary,
            controlsLabel = stringResource(Res.string.pulse_controls_hold),
            lines = view.lines,
            onLineClick = screen.onLineClick,
            onOpenControls = { controlsOpen = true },
            modifier = Modifier.safeDrawingPadding(),
            unreadLabel = stringResource(Res.string.pulse_unread),
            onVisibleLines = screen.onVisibleLines,
            clip = screen.clip,
            media = streamMedia,
            siteLabel = PulseSiteFilter.label(activeSite).takeIf { sites.size > 1 },
            onCycleSite = { selectedSite = PulseSiteFilter.nextSite(sites, activeSite) }.takeIf { sites.size > 1 },
        )
    }
    screen.mediaSlots?.let { slots ->
        PulseViewer(
            items = mediaItems,
            openId = openMediaId,
            slots = slots,
            labels = mediaLabels,
            revealed = revealedMedia,
            onReveal = { revealedMedia = revealedMedia + it },
            onClose = { openMediaId = null },
        )
    }
    PulseControls(
        visible = controlsOpen,
        labels =
            PulseControlsLabels(
                title = stringResource(Res.string.pulse_controls_title),
                refresh = stringResource(Res.string.pulse_refresh),
                back = stringResource(Res.string.pulse_back),
                commandHint = stringResource(Res.string.pulse_command_hint),
                close = stringResource(Res.string.pulse_close),
            ),
        lenses =
            PulseLenses.map {
                PulseLensUi(id = it.id, label = words.lensLabel(it), selected = it == screen.selectedLens)
            },
        showBack = screen.showBack,
        command = command,
        suggestions = view.suggestions,
        onCommandChange = { command = it },
        onRunCommand = ::runById,
        onSubmit = ::submit,
        onLens = ::runById,
        onRefresh = { perform(PulseAction.Refresh) },
        onBack = { perform(PulseAction.Back) },
        onDismiss = ::close,
    )
}

@Composable
private fun pulseIosWords(): PulseCommandWords {
    val refresh = stringResource(Res.string.pulse_refresh)
    val back = stringResource(Res.string.pulse_back)
    val home = stringResource(Res.string.pulse_lens_home)
    val watched = stringResource(Res.string.pulse_lens_watched)
    val feeds = stringResource(Res.string.pulse_lens_feeds)
    val saved = stringResource(Res.string.pulse_lens_saved)
    val history = stringResource(Res.string.pulse_lens_history)
    val clips = stringResource(Res.string.pulse_lens_clips)
    val settings = stringResource(Res.string.pulse_lens_settings)
    val copyText = stringResource(Res.string.pulse_copy_text)
    val copyMarkdown = stringResource(Res.string.pulse_copy_markdown)
    return remember(refresh, back, home, watched, feeds, saved, history, clips, settings, copyText, copyMarkdown) {
        PulseCommandWords(
            refresh = refresh,
            back = back,
            lensLabel = { lens ->
                when (lens) {
                    StreamLens.Home -> home
                    StreamLens.Watched -> watched
                    StreamLens.Feeds -> feeds
                    StreamLens.Saved -> saved
                    StreamLens.History -> history
                    StreamLens.Clips -> clips
                    StreamLens.Settings -> settings
                }
            },
            copyText = copyText,
            copyMarkdown = copyMarkdown,
        )
    }
}

private val PulseIosMediaSlots =
    PulseMediaSlots(
        preview = { media, modifier ->
            AsyncImage(
                model = media.previewUrl,
                contentDescription = null,
                modifier = modifier,
                contentScale = ContentScale.Crop,
            )
        },
        full = { media, active, modifier -> PulseIosFullMedia(media, active, modifier) },
    )

@Composable
private fun PulseIosFullMedia(
    media: com.orbin.uipulse.PulseMediaUi,
    active: Boolean,
    modifier: Modifier,
) {
    val still = media.previewUrl.takeIf { it.isNotBlank() }
    val source = safeExternalLink(media.sourceUrl)
    val ext =
        source
            ?.substringBefore('?')
            ?.substringBefore('#')
            ?.substringAfterLast('.', "")
            ?.lowercase()
            .orEmpty()
    when {
        media.video && active && source != null && ext in PULSE_IOS_NATIVE_VIDEO_EXTS ->
            NativePlayer(
                url = source,
                active = active,
                loop = true,
                modifier = modifier,
                autoPlay = true,
            )
        media.video && active && source != null && ext == "webm" && supportsWebM ->
            NativeWebMPlayer(
                url = source,
                modifier = modifier,
                active = active,
                autoPlay = true,
            )
        else ->
            AsyncImage(
                model = if (media.video) still else media.sourceUrl,
                contentDescription = null,
                modifier = modifier,
                contentScale = ContentScale.Fit,
            )
    }
}

private val PULSE_IOS_NATIVE_VIDEO_EXTS = setOf("mp4", "m4v", "mov", "mp3", "m4a", "aac", "wav")

@Composable
private fun pulseIosMediaLabels(): PulseMediaLabels {
    val image = stringResource(Res.string.pulse_media_image)
    val video = stringResource(Res.string.pulse_media_video)
    val covered = stringResource(Res.string.pulse_media_covered)
    val noPreview = stringResource(Res.string.pulse_media_no_preview)
    val close = stringResource(Res.string.pulse_close)
    val moreOne = pluralStringResource(Res.plurals.pulse_media_more, 1, 1)
    val moreMany = pluralStringResource(Res.plurals.pulse_media_more, 2, 2)
    return remember(image, video, covered, noPreview, close, moreOne, moreMany) {
        PulseMediaLabels(
            image = image,
            video = video,
            covered = covered,
            noPreview = noPreview,
            close = close,
            more = { count -> if (count == 1) moreOne else moreMany.replace("2", count.toString()) },
        )
    }
}
