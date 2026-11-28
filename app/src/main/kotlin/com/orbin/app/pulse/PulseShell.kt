package com.orbin.app.pulse

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.orbin.app.R
import com.orbin.core.model.stream.CommandRanking
import com.orbin.core.model.stream.PaletteCommand
import com.orbin.core.model.stream.PaletteInput
import com.orbin.core.model.stream.StreamLens
import com.orbin.core.reader.pulse.PulseAction
import com.orbin.core.reader.pulse.PulseCommandWords
import com.orbin.core.reader.pulse.PulseExtraCommand
import com.orbin.core.reader.pulse.PulseLenses
import com.orbin.core.reader.pulse.PulseSiteFilter
import com.orbin.core.reader.pulse.pulseCommands
import com.orbin.core.reader.pulse.pulseView
import com.orbin.core.reader.pulse.resolveAction
import com.orbin.uipulse.PulseClipAction
import com.orbin.uipulse.PulseControls
import com.orbin.uipulse.PulseControlsLabels
import com.orbin.uipulse.PulseLensUi
import com.orbin.uipulse.PulseLineUi
import com.orbin.uipulse.PulseMediaSlots
import com.orbin.uipulse.PulseStream
import com.orbin.uipulse.PulseStreamMedia
import com.orbin.uipulse.PulseViewer
import com.orbin.uipulse.streamMedia

/** What a screen hands the shell: its own title and lines, and what its actions do. */
internal class PulseScreen(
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
    /** Shown beside links in post text when set. */
    val clip: PulseClipAction? = null,
    /** Offers the copy commands when set; called with whether the export is Markdown. */
    val onCopyClips: ((markdown: Boolean) -> Unit)? = null,
    /** When set, posts show their attachments inline and tapping opens the fullscreen viewer. */
    val mediaSlots: PulseMediaSlots? = null,
    /** Screen-specific commands added to the command palette. */
    val extraCommands: List<PulseExtraCommand> = emptyList(),
)

/**
 * The stream and its controls for any Pulse screen. The feed and a thread differ only in the
 * lines they supply and in what Back and Refresh do, so the controls live here once.
 */
@Composable
internal fun PulseShell(screen: PulseScreen) {
    var controlsOpen by rememberSaveable { mutableStateOf(false) }
    var command by rememberSaveable { mutableStateOf("") }
    var selectedSite by rememberSaveable { mutableStateOf<String?>(null) }
    var openMediaId by rememberSaveable { mutableStateOf<String?>(null) }
    var revealedMedia by remember { mutableStateOf(emptySet<String>()) }
    val words = pulseWords()
    val mediaLabels = pulseMediaLabels()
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
            controlsLabel = stringResource(R.string.pulse_controls_hold),
            lines = view.lines,
            onLineClick = screen.onLineClick,
            onOpenControls = { controlsOpen = true },
            modifier = Modifier.safeDrawingPadding(),
            unreadLabel = stringResource(R.string.pulse_unread),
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
                title = stringResource(R.string.pulse_controls_title),
                refresh = stringResource(R.string.pulse_refresh),
                back = stringResource(R.string.pulse_back),
                commandHint = stringResource(R.string.pulse_command_hint),
                close = stringResource(R.string.pulse_close),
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
private fun pulseWords(): PulseCommandWords {
    val refresh = stringResource(R.string.pulse_refresh)
    val back = stringResource(R.string.pulse_back)
    val home = stringResource(R.string.pulse_lens_home)
    val watched = stringResource(R.string.pulse_lens_watched)
    val feeds = stringResource(R.string.pulse_lens_feeds)
    val saved = stringResource(R.string.pulse_lens_saved)
    val history = stringResource(R.string.pulse_lens_history)
    val clips = stringResource(R.string.pulse_lens_clips)
    val settings = stringResource(R.string.pulse_lens_settings)
    val copyText = stringResource(R.string.pulse_copy_text)
    val copyMarkdown = stringResource(R.string.pulse_copy_markdown)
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
