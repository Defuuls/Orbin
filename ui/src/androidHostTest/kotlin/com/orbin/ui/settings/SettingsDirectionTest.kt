package com.orbin.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.orbin.core.model.AppSettings
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.settings.EngineOption
import com.orbin.presentation.settings.LinkDestination
import com.orbin.presentation.settings.SettingPlatform
import com.orbin.presentation.settings.SettingRow
import com.orbin.presentation.settings.SettingValue
import com.orbin.presentation.settings.SettingsCopy
import com.orbin.presentation.settings.SettingsPage
import com.orbin.presentation.settings.SettingsSection
import com.orbin.presentation.settings.SettingsSnapshot
import com.orbin.presentation.settings.SiteRow
import com.orbin.presentation.settings.TrailingKind
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.state.StateTags
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import com.orbin.ui.tokens.OrbinMetrics
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-mdpi")
class SettingsDirectionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun aHostRowSitsOnTheStartEdgeInLtr() = assertHostOnTheStartEdge(LayoutDirection.Ltr)

    @Test
    fun aHostRowSitsOnTheStartEdgeInRtl() = assertHostOnTheStartEdge(LayoutDirection.Rtl)

    @Test
    fun aLinkRowIsAtLeast52DpAndTheChevronSitsOnTheEnd() {
        showLink(LayoutDirection.Ltr, LinkDestination.IN_APP)
        composeRule.onNodeWithTag(SETTINGS_LINK + "-history").assertHeightIsAtLeast(52.dp)
        assertMarkOnTheEnd(LayoutDirection.Ltr, "history", SETTINGS_LINK_CHEVRON)
    }

    @Test
    fun theChevronSitsOnTheEndInRtl() {
        assertTrue(OrbinIcons.Back.autoMirror)
        showLink(LayoutDirection.Rtl, LinkDestination.IN_APP)
        assertMarkOnTheEnd(LayoutDirection.Rtl, "history", SETTINGS_LINK_CHEVRON)
    }

    @Test
    fun theExternalMarkSitsOnTheEndAndDoesNotMirror() {
        assertFalse(OrbinIcons.OpenExternal.autoMirror)
        showLink(LayoutDirection.Rtl, LinkDestination.EXTERNAL)
        assertMarkOnTheEnd(LayoutDirection.Rtl, "help", SETTINGS_LINK_EXTERNAL)
    }

    @Test
    fun aFormattedSizeAndATimeReadLeftToRightInRtl() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Box(Modifier.width(390.dp)) {
                        Column {
                            valueRow(
                                "clearImageCache",
                                SettingsCopy.CLEAR_IMAGES,
                                SettingValue.Action("300 MB", TrailingKind.MACHINE),
                                "Clear image cache",
                            )
                            valueRow(
                                "nightStart",
                                SettingsCopy.NIGHT_START,
                                SettingValue.Choice(
                                    selected = 0,
                                    options = listOf("22:00"),
                                    trailing = TrailingKind.MACHINE,
                                ),
                                "Night starts",
                            )
                        }
                    }
                }
            }
        }
        assertIsolated("clearImageCache", "300 MB")
        assertIsolated("nightStart", "22:00")
    }

    @Test
    fun versionAndReleaseNotesStayOnOneLineAtTheLargestFont() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark, textScale = 2f) {
                Box(Modifier.width(240.dp)) {
                    Column {
                        versionRow("version")
                        versionRow("releaseNotes")
                    }
                }
            }
        }
        assertEquals(
            1,
            textLayout(composeRule.onNodeWithTag(SETTINGS_VALUE + "-version", useUnmergedTree = true)).lineCount,
        )
        assertEquals(
            1,
            textLayout(composeRule.onNodeWithTag(SETTINGS_VALUE + "-releaseNotes", useUnmergedTree = true)).lineCount,
        )
    }

    @Test
    fun actionControlsCentreOnTheirRowText() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Box(Modifier.width(390.dp)) {
                        SettingsSites(
                            SettingsPage(
                                snapshot = SettingsSnapshot(AppSettings(), SettingPlatform.ANDROID),
                                rows = emptyList(),
                                sites = listOf(SiteRow("site:example.org", "example.org", readable = true)),
                                removedHosts = listOf("gone.example"),
                                engines = listOf(EngineOption("vichan", SettingsCopy.ENGINE_VICHAN)),
                            ),
                            onIntent = {},
                        )
                    }
                }
            }
        }
        assertControlCentred(SETTINGS_ACTION_ADD, "Add site")
        assertControlCentred(SETTINGS_ACTION_CANCEL, "Cancel")
        assertControlCentred(SETTINGS_ACTION_ENGINE + "-vichan", "vichan")
        assertControlCentred(SETTINGS_ACTION_REMOVE, "example.org")
        assertControlCentred(SETTINGS_ACTION_AGAIN, "gone.example")
    }

    @Test
    fun theEmptyIconSharesTheTitleStartEdgeInLtr() = assertEmptyIcon(LayoutDirection.Ltr)

    @Test
    fun theEmptyIconSharesTheTitleStartEdgeInRtl() = assertEmptyIcon(LayoutDirection.Rtl)

    @Test
    fun typedLatinFieldTextSitsOnTheLeftEdgeInRtl() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    DraftField(label = "Address", text = "example.org", onChange = {})
                }
            }
        }
        assertGlyphEdge("example.org", left = true, slotEdge = { field -> field.left.value })
    }

    @Test
    fun aHebrewFieldValueSitsOnTheRightEdgeInRtl() {
        val hebrew = "שלום"
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    DraftField(label = "Address", text = hebrew, onChange = {})
                }
            }
        }
        assertGlyphEdge(hebrew, left = false, slotEdge = { field -> field.right.value })
    }

    @Test
    fun aWordValueSitsOnTheEndEdgeInRtl() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Box(Modifier.width(390.dp).testTag("word-row")) {
                        valueRow(
                            "downloadOrganization",
                            SettingsCopy.DOWNLOAD_ORGANIZATION,
                            SettingValue.Choice(
                                selected = 0,
                                options = listOf("By board, then thread"),
                                trailing = TrailingKind.WORD,
                            ),
                            "Download folders",
                        )
                    }
                }
            }
        }
        val row = composeRule.onNodeWithTag("word-row").getUnclippedBoundsInRoot()
        val value = composeRule.onNodeWithTag(SETTINGS_VALUE + "-downloadOrganization", useUnmergedTree = true)
        val bounds = value.getUnclippedBoundsInRoot()
        val layout = textLayout(value)
        assertEquals(TextAlign.End, layout.layoutInput.style.textAlign)
        val lineWidth = with(composeRule.density) { (layout.getLineRight(0) - layout.getLineLeft(0)).toDp().value }
        assertTrue(lineWidth > 1f)
        assertTrue(lineWidth <= 160f)
        assertEquals(row.left.value + OrbinMetrics.SCREEN, bounds.left.value, 1f)
    }

    @Test
    fun aLabelWrapsOnlyAtSpacesAtTheLargestFont() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark, textScale = 2f) {
                Box(Modifier.width(390.dp)) {
                    Column {
                        wordRow("downloadOrganization", "Download folders")
                        wordRow("navigationStyle", "Navigation style")
                        wordRow("preloadImages", "Preload images")
                        wordRow("playbackScope", "Playback scope")
                        wordRow("dohProvider", "Encrypted DNS")
                    }
                }
            }
        }
        assertBreaksOnlyAtSpaces("Download folders")
        listOf("Navigation style", "Preload images", "Playback scope", "Encrypted DNS").forEach { label ->
            val layout = textLayout(composeRule.onNodeWithText(label, useUnmergedTree = true))
            assertEquals(1, layout.lineCount, label)
        }
    }

    @Composable
    private fun wordRow(
        id: String,
        title: String,
    ) {
        valueRow(
            id,
            SettingsCopy.DOWNLOAD_ORGANIZATION,
            SettingValue.Choice(
                selected = 0,
                options = listOf("By board, then thread"),
                trailing = TrailingKind.WORD,
            ),
            title,
        )
    }

    private fun showLink(
        direction: LayoutDirection,
        destination: LinkDestination,
    ) {
        val id = if (destination == LinkDestination.IN_APP) "history" else "help"
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Box(Modifier.width(390.dp)) {
                        SettingsRows(
                            SettingRow(
                                id = id,
                                section = SettingsSection.ABOUT,
                                label =
                                    if (destination == LinkDestination.IN_APP) {
                                        SettingsCopy.HISTORY
                                    } else {
                                        SettingsCopy.HELP
                                    },
                                value = SettingValue.Link(destination),
                            ),
                            if (destination == LinkDestination.IN_APP) "History" else "Help",
                            null,
                            {},
                            "",
                            "",
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun assertMarkOnTheEnd(
        direction: LayoutDirection,
        id: String,
        iconTag: String,
    ) {
        val row = composeRule.onNodeWithTag(SETTINGS_LINK + "-" + id).getUnclippedBoundsInRoot()
        val icon = composeRule.onNodeWithTag(iconTag, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val towardEnd = if (direction == LayoutDirection.Ltr) row.right - icon.right else icon.left - row.left
        val towardStart = if (direction == LayoutDirection.Ltr) icon.left - row.left else row.right - icon.right
        assertTrue(towardEnd.value < towardStart.value, "mark should sit on the end edge")
    }

    private fun assertHostOnTheStartEdge(direction: LayoutDirection) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Box(Modifier.width(390.dp).testTag("host-row")) {
                        SettingsSites(
                            SettingsPage(
                                snapshot = SettingsSnapshot(AppSettings(), SettingPlatform.ANDROID),
                                rows = emptyList(),
                                sites = listOf(SiteRow("site:example.org", "example.org", readable = true)),
                            ),
                            onIntent = {},
                        )
                    }
                }
            }
        }
        val row = composeRule.onNodeWithTag("host-row").getUnclippedBoundsInRoot()
        val hostNode = composeRule.onNodeWithTag(SETTINGS_HOST, useUnmergedTree = true)
        val hostLayout = textLayout(hostNode)
        val hostText = hostLayout.layoutInput.text.text
        assertEquals('\u2066', hostText.first())
        assertEquals('\u2069', hostText.last())
        assertEquals("\u2066example.org\u2069", hostText)
        val hostBounds = hostNode.getUnclippedBoundsInRoot()
        val inset = OrbinMetrics.SCREEN.toFloat()
        val glyphLeft = glyphEdge(hostNode, hostLayout.getLineLeft(0))
        if (direction == LayoutDirection.Ltr) {
            assertEquals(row.left.value + inset, glyphLeft, 1f)
        } else {
            assertEquals(row.right.value - inset, hostBounds.right.value, 1f)
            assertEquals(hostBounds.left.value, glyphLeft, 1f)
        }
    }

    private fun assertEmptyIcon(direction: LayoutDirection) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Box(Modifier.width(390.dp)) {
                        SettingsScreen(ScreenState.Empty(MessageKey.EMPTY_NO_SITES), onIntent = {})
                    }
                }
            }
        }
        val root = composeRule.onNodeWithTag(SETTINGS_SCREEN).getUnclippedBoundsInRoot()
        val block = composeRule.onNodeWithTag(SETTINGS_EMPTY).getUnclippedBoundsInRoot()
        val icon = composeRule.onNodeWithTag(StateTags.ICON).getUnclippedBoundsInRoot()
        val title = composeRule.onNodeWithText("Your sites", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(block.top.value + OrbinMetrics.SECTION, icon.top.value, 1f)
        if (direction == LayoutDirection.Ltr) {
            assertEquals(title.left.value, icon.left.value, 1f)
            assertEquals(root.left.value + OrbinMetrics.SECTION, icon.left.value, 1f)
        } else {
            assertEquals(title.right.value, icon.right.value, 1f)
            assertEquals(root.right.value - OrbinMetrics.SECTION, icon.right.value, 1f)
        }
    }

    private fun assertBreaksOnlyAtSpaces(label: String) {
        val layout = textLayout(composeRule.onNodeWithText(label, useUnmergedTree = true))
        val text = layout.layoutInput.text.text
        assertTrue(layout.lineCount > 1, "expected $label to wrap")
        for (line in 0 until layout.lineCount - 1) {
            val end = layout.getLineEnd(line, visibleEnd = true)
            assertTrue(end < text.length && text[end].isWhitespace(), "break at ${text.substring(0, end)}|")
        }
    }

    private fun assertGlyphEdge(
        text: String,
        left: Boolean,
        slotEdge: (androidx.compose.ui.unit.DpRect) -> Float,
    ) {
        val field = composeRule.onNodeWithTag(SETTINGS_FIELD, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val slot = composeRule.onNodeWithTag(SETTINGS_FIELD_TEXT, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val layout = textLayout(composeRule.onNodeWithText(text, useUnmergedTree = true))
        val edge = if (left) layout.getLineLeft(0) else layout.getLineRight(0)
        val glyph = slot.left.value + with(composeRule.density) { edge.toDp().value }
        assertEquals(slotEdge(field), glyph, 1f)
    }

    private fun glyphEdge(
        node: SemanticsNodeInteraction,
        linePx: Float,
    ): Float {
        val bounds = node.getUnclippedBoundsInRoot()
        return bounds.left.value + with(composeRule.density) { linePx.toDp().value }
    }

    private fun assertIsolated(
        id: String,
        raw: String,
    ) {
        val shown =
            textLayout(
                composeRule.onNodeWithTag(SETTINGS_VALUE + "-" + id, useUnmergedTree = true),
            ).layoutInput.text.text
        assertEquals('\u2066', shown.first())
        assertEquals('\u2069', shown.last())
        assertEquals("\u2066$raw\u2069", shown)
    }

    private fun assertControlCentred(
        tag: String,
        rowText: String,
    ) {
        val control = composeRule.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val textNode = textNode(rowText)
        val bounds = textNode.getUnclippedBoundsInRoot()
        val layout = textLayout(textNode)
        val line = layout.getPathForRange(0, layout.layoutInput.text.length).getBounds()
        val lineMid = bounds.top.value + (line.top + line.bottom) / 2f
        val ink = layout.glyphInk()
        val inkMid = bounds.top.value + with(composeRule.density) { ((ink.top + ink.bottom) / 2f).toDp().value }
        val controlMid = (control.top.value + control.bottom.value) / 2f
        assertEquals(lineMid, controlMid, 1f)
        assertTrue(kotlin.math.abs(inkMid - lineMid) <= 2f, "ink $inkMid line $lineMid")
    }

    private fun textNode(rowText: String): SemanticsNodeInteraction {
        val nodes = composeRule.onAllNodesWithText(rowText, substring = true, useUnmergedTree = true)
        val count = nodes.fetchSemanticsNodes().size
        for (index in 0 until count) {
            val candidate = nodes[index]
            val layouts = mutableListOf<TextLayoutResult>()
            val found =
                runCatching {
                    candidate.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                }.isSuccess
            if (found &&
                layouts
                    .single()
                    .layoutInput.text.text
                    .contains(rowText)
            ) {
                return candidate
            }
        }
        error("No text layout for $rowText")
    }

    private fun textLayout(node: SemanticsNodeInteraction): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }
}

@Composable
private fun valueRow(
    id: String,
    label: SettingsCopy,
    value: SettingValue,
    title: String,
) {
    SettingsRows(
        row = SettingRow(id = id, section = SettingsSection.DATA, label = label, value = value),
        label = title,
        hint = null,
        onIntent = {},
        themeName = "",
        importText = "",
    )
}

@Composable
private fun versionRow(id: String) {
    SettingsRows(
        row =
            SettingRow(
                id = id,
                section = SettingsSection.ABOUT,
                label = if (id == "version") SettingsCopy.VERSION else SettingsCopy.RELEASE_NOTES,
                value = SettingValue.Info("1-Test"),
            ),
        label = if (id == "version") "Version" else "Release notes",
        hint = null,
        onIntent = {},
        themeName = "",
        importText = "",
    )
}
