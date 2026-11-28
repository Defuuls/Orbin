package com.orbin.core.reader.pulse

import com.orbin.core.model.stream.CommandRanking
import com.orbin.core.model.stream.PaletteCommand
import com.orbin.core.model.stream.PaletteInput
import com.orbin.core.model.stream.StreamFilter
import com.orbin.core.model.stream.StreamIds
import com.orbin.core.model.stream.StreamLens
import com.orbin.uipulse.PulseCommandUi
import com.orbin.uipulse.PulseLineUi

/**
 * The lenses Pulse offers on Android today. Home, Feeds and Settings open their existing screens;
 * the rest are lines in the stream itself.
 */
val PulseLenses: List<StreamLens> =
    listOf(
        StreamLens.Home,
        StreamLens.Watched,
        StreamLens.Feeds,
        StreamLens.Saved,
        StreamLens.History,
        StreamLens.Clips,
        StreamLens.Settings,
    )

const val COMMAND_REFRESH = "refresh"
const val COMMAND_BACK = "back"
const val COMMAND_COPY_TEXT = "copy-text"
const val COMMAND_COPY_MARKDOWN = "copy-markdown"

/** What a command or a lens button does. */
sealed interface PulseAction {
    data object Refresh : PulseAction

    data object Back : PulseAction

    /** Put the clips on the clipboard, as plain text or as a Markdown list. */
    data class CopyClips(
        val markdown: Boolean,
    ) : PulseAction

    data class OpenLens(
        val lens: StreamLens,
    ) : PulseAction
}

/** The words the command list shows, supplied by the host so this file needs no resources. */
class PulseCommandWords(
    val refresh: String,
    val back: String,
    val lensLabel: (StreamLens) -> String,
    val copyText: String = "",
    val copyMarkdown: String = "",
)

/** An additional command supplied by a specific screen (such as Watch or Save in a thread). */
class PulseExtraCommand(
    val id: String,
    val label: String,
    val keywords: List<String> = emptyList(),
    val onRun: () -> Unit,
)

const val PULSE_LATEST_WINDOW = 100

/** Returns all [lines] when [showAll] or within [window], else the latest [window] lines. */
fun windowThreadLines(
    lines: List<PulseLineUi>,
    showAll: Boolean,
    window: Int = PULSE_LATEST_WINDOW,
): List<PulseLineUi> = if (showAll || lines.size <= window) lines else lines.takeLast(window)

/** Pure site-cycling and filtering over thread lines in the stream. */
object PulseSiteFilter {
    fun sitesIn(lines: List<PulseLineUi>): List<String> =
        lines.mapNotNull { StreamIds.parseThread(it.id)?.provider }.distinct()

    fun filter(
        lines: List<PulseLineUi>,
        site: String?,
    ): List<PulseLineUi> = if (site == null) lines else lines.filter { StreamIds.parseThread(it.id)?.provider == site }

    fun nextSite(
        sites: List<String>,
        current: String?,
    ): String? {
        if (sites.size <= 1) return null
        val index = if (current == null) -1 else sites.indexOf(current)
        return if (index + 1 >= sites.size) null else sites[index + 1]
    }

    fun label(site: String?): String =
        when (site) {
            null -> "All"
            "fourchan" -> "4chan"
            "bbwchan" -> "BBWChan"
            else -> site
        }

    fun commands(
        sites: List<String>,
        onSelect: (String?) -> Unit,
    ): List<PulseExtraCommand> {
        if (sites.size <= 1) return emptyList()
        return listOf(PulseExtraCommand("site:all", label(null), listOf("site", "all")) { onSelect(null) }) +
            sites.map { site ->
                PulseExtraCommand("site:$site", label(site), listOf("site", site)) { onSelect(site) }
            }
    }
}

/** What the stream shows for what is typed in the controls. */
data class PulseView(
    val lines: List<PulseLineUi>,
    val suggestions: List<PulseCommandUi>,
)

fun pulseCommands(
    showBack: Boolean,
    words: PulseCommandWords,
    canExport: Boolean = false,
): List<PaletteCommand> =
    buildList {
        add(PaletteCommand(COMMAND_REFRESH, words.refresh, listOf("reload", "update")))
        if (showBack) add(PaletteCommand(COMMAND_BACK, words.back, listOf("return")))
        if (canExport) {
            add(PaletteCommand(COMMAND_COPY_TEXT, words.copyText, listOf("export", "clipboard")))
            add(PaletteCommand(COMMAND_COPY_MARKDOWN, words.copyMarkdown, listOf("export", "md")))
        }
        PulseLenses.forEach { add(PaletteCommand(it.id, words.lensLabel(it))) }
    }

/** `null` for an id that is not an action here, so an unknown value is ignored rather than guessed at. */
fun resolveAction(
    id: String?,
    showBack: Boolean,
    canExport: Boolean = false,
): PulseAction? =
    when {
        id == COMMAND_REFRESH -> PulseAction.Refresh
        id == COMMAND_BACK -> PulseAction.Back.takeIf { showBack }
        id == COMMAND_COPY_TEXT -> PulseAction.CopyClips(markdown = false).takeIf { canExport }
        id == COMMAND_COPY_MARKDOWN -> PulseAction.CopyClips(markdown = true).takeIf { canExport }
        else -> StreamLens.fromId(id)?.takeIf { it in PulseLenses }?.let { PulseAction.OpenLens(it) }
    }

/**
 * `/` starts a command search and leaves the stream alone; anything else filters the stream and
 * shows no suggestions.
 */
fun pulseView(
    lines: List<PulseLineUi>,
    command: String,
    commands: List<PaletteCommand>,
): PulseView =
    when (val input = CommandRanking.parseInput(command)) {
        is PaletteInput.Command ->
            PulseView(
                lines = lines,
                suggestions = CommandRanking.rank(commands, input.query).map { PulseCommandUi(it.id, it.label) },
            )
        is PaletteInput.Filter ->
            PulseView(
                lines = StreamFilter.apply(lines, input.query) { "${it.title} ${it.sub}" },
                suggestions = emptyList(),
            )
    }

/** What pressing the keyboard's action key does: run the best suggestion, or nothing. */
fun submitAction(
    command: String,
    commands: List<PaletteCommand>,
    showBack: Boolean,
    canExport: Boolean = false,
): PulseAction? {
    val input = CommandRanking.parseInput(command) as? PaletteInput.Command ?: return null
    return CommandRanking.rank(commands, input.query).firstNotNullOfOrNull { resolveAction(it.id, showBack, canExport) }
}
