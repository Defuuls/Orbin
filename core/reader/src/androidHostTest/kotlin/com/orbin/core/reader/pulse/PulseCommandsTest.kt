package com.orbin.core.reader.pulse

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.stream.StreamLens
import com.orbin.uipulse.PulseLineUi
import org.junit.Test

class PulseCommandsTest {
    private val words =
        PulseCommandWords("Refresh", "Back", { it.label }, copyText = "Copy as text", copyMarkdown = "Copy as Markdown")
    private val lines =
        listOf(
            PulseLineUi(id = "t:a|g|1", age = "1h", title = "Seed saving", sub = "/g/ · Garden", trailing = "7"),
            PulseLineUi(id = "t:a|g|2", age = "2h", title = "Night service", sub = "/trn/ · Trains", trailing = "1"),
        )

    @Test
    fun commandsListRefreshBackOnlyWhenThereIsSomewhereToGoBackToAndEveryLens() {
        assertThat(pulseCommands(showBack = false, words).map { it.id })
            .containsExactly("refresh", "home", "watched", "feeds", "saved", "history", "clips", "settings")
            .inOrder()
        assertThat(pulseCommands(showBack = true, words).map { it.id })
            .containsExactly("refresh", "back", "home", "watched", "feeds", "saved", "history", "clips", "settings")
            .inOrder()
    }

    @Test
    fun anIdResolvesToItsActionAndAnythingElseToNothing() {
        assertThat(resolveAction("refresh", showBack = false)).isEqualTo(PulseAction.Refresh)
        assertThat(resolveAction("back", showBack = true)).isEqualTo(PulseAction.Back)
        assertThat(resolveAction("back", showBack = false)).isNull()
        assertThat(resolveAction("settings", showBack = false))
            .isEqualTo(PulseAction.OpenLens(StreamLens.Settings))
        assertThat(resolveAction("clips", showBack = false)).isEqualTo(PulseAction.OpenLens(StreamLens.Clips))
        assertThat(resolveAction("history", showBack = false)).isEqualTo(PulseAction.OpenLens(StreamLens.History))
        assertThat(resolveAction("feeds", showBack = false)).isEqualTo(PulseAction.OpenLens(StreamLens.Feeds))
        assertThat(resolveAction("nonsense", showBack = false)).isNull()
        assertThat(resolveAction(null, showBack = false)).isNull()
        assertThat(resolveAction("", showBack = true)).isNull()
    }

    @Test
    fun plainTextFiltersTheStreamAndShowsNoSuggestions() {
        val view = pulseView(lines, "night", pulseCommands(false, words))
        assertThat(view.lines.map { it.id }).containsExactly("t:a|g|2")
        assertThat(view.suggestions).isEmpty()
    }

    @Test
    fun aBlankInputShowsTheWholeStream() {
        assertThat(pulseView(lines, "", pulseCommands(false, words)).lines).isEqualTo(lines)
        assertThat(pulseView(lines, "   ", pulseCommands(false, words)).lines).isEqualTo(lines)
    }

    @Test
    fun aFilterAlsoMatchesTheDetailLine() {
        assertThat(pulseView(lines, "trains", pulseCommands(false, words)).lines.map { it.id })
            .containsExactly("t:a|g|2")
    }

    @Test
    fun aSlashSearchesCommandsAndLeavesTheStreamAlone() {
        val view = pulseView(lines, "/set", pulseCommands(false, words))
        assertThat(view.lines).isEqualTo(lines)
        assertThat(view.suggestions.map { it.id }).containsExactly("settings")
    }

    @Test
    fun aBareSlashSuggestsEveryCommand() {
        assertThat(pulseView(lines, "/", pulseCommands(true, words)).suggestions).hasSize(8)
    }

    @Test
    fun aSlashWithNoMatchSuggestsNothing() {
        assertThat(pulseView(lines, "/zzzz", pulseCommands(false, words)).suggestions).isEmpty()
    }

    @Test
    fun submittingRunsTheBestSuggestionOnlyForACommand() {
        val commands = pulseCommands(false, words)
        assertThat(submitAction("/ref", commands, showBack = false)).isEqualTo(PulseAction.Refresh)
        assertThat(submitAction("/sav", commands, showBack = false))
            .isEqualTo(PulseAction.OpenLens(StreamLens.Saved))
        assertThat(submitAction("/zzzz", commands, showBack = false)).isNull()
        assertThat(submitAction("night", commands, showBack = false)).isNull()
        assertThat(submitAction("", commands, showBack = false)).isNull()
    }

    @Test
    fun submittingNeverRunsBackWhereThereIsNoBack() {
        val commands = pulseCommands(true, words)
        assertThat(submitAction("/back", commands, showBack = false)).isNull()
        assertThat(submitAction("/back", commands, showBack = true)).isEqualTo(PulseAction.Back)
    }

    @Test
    fun theCopyCommandsExistOnlyWhereClipsCanBeExported() {
        assertThat(pulseCommands(false, words).map { it.id }).containsNoneOf("copy-text", "copy-markdown")
        assertThat(pulseCommands(false, words, canExport = true).map { it.id })
            .containsAtLeast("copy-text", "copy-markdown")
        assertThat(resolveAction("copy-text", showBack = false, canExport = true))
            .isEqualTo(PulseAction.CopyClips(markdown = false))
        assertThat(resolveAction("copy-markdown", showBack = false, canExport = true))
            .isEqualTo(PulseAction.CopyClips(markdown = true))
        assertThat(resolveAction("copy-text", showBack = false)).isNull()
        assertThat(resolveAction("copy-markdown", showBack = false, canExport = false)).isNull()
    }

    @Test
    fun submittingACopyCommandRunsItOnlyWhereItIsOffered() {
        val commands = pulseCommands(false, words, canExport = true)
        assertThat(submitAction("/markdown", commands, showBack = false, canExport = true))
            .isEqualTo(PulseAction.CopyClips(markdown = true))
        assertThat(submitAction("/markdown", commands, showBack = false, canExport = false)).isNull()
    }

    @Test
    fun longThreadsWindowToTheLatestPostsUnlessShowAllIsEnabled() {
        val many = (1..5).map { PulseLineUi(id = "p:$it", age = "1m", title = "Post $it", sub = "") }
        assertThat(windowThreadLines(many, showAll = false, window = 3).map { it.id })
            .containsExactly("p:3", "p:4", "p:5")
            .inOrder()
        assertThat(windowThreadLines(many, showAll = true, window = 3)).hasSize(5)
        assertThat(windowThreadLines(many, showAll = false, window = 10)).hasSize(5)
    }

    @Test
    fun siteFilterCyclesAndFiltersByProvider() {
        val mixed =
            listOf(
                PulseLineUi(id = "t:fourchan|g|1", age = "1m", title = "4chan thread", sub = "/g/"),
                PulseLineUi(id = "t:bbwchan|tech|2", age = "2m", title = "BBWChan thread", sub = "/tech/"),
            )
        val sites = PulseSiteFilter.sitesIn(mixed)
        assertThat(sites).containsExactly("fourchan", "bbwchan").inOrder()
        assertThat(PulseSiteFilter.label(null)).isEqualTo("All")
        assertThat(PulseSiteFilter.label("fourchan")).isEqualTo("4chan")
        assertThat(PulseSiteFilter.label("bbwchan")).isEqualTo("BBWChan")
        assertThat(PulseSiteFilter.nextSite(sites, null)).isEqualTo("fourchan")
        assertThat(PulseSiteFilter.nextSite(sites, "fourchan")).isEqualTo("bbwchan")
        assertThat(PulseSiteFilter.nextSite(sites, "bbwchan")).isNull()
        assertThat(PulseSiteFilter.filter(mixed, "bbwchan").map { it.id }).containsExactly("t:bbwchan|tech|2")
    }
}
