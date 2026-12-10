package com.orbin.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.orbin.presentation.nav.RootTab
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
class ChromeTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun sharedIconsAreNamedPreviousShareAndImage() {
        assertEquals("Previous", OrbinIcons.Previous.name)
        assertEquals("Share", OrbinIcons.Share.name)
        assertEquals("OpenExternal", OrbinIcons.OpenExternal.name)
        assertEquals("Image", OrbinIcons.Image.name)
        assertEquals("Chat", OrbinIcons.Chat.name)
    }

    @Test
    fun backChevronMirrorsInRtl() {
        assertTrue(OrbinIcons.Back.autoMirror)
        assertFalse(OrbinIcons.Share.autoMirror)
        assertFalse(OrbinIcons.OpenExternal.autoMirror)
        assertFalse(OrbinIcons.Chat.autoMirror)
        assertFalse(OrbinIcons.Collapse.autoMirror)
        assertFalse(OrbinIcons.Previous.autoMirror)
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                Row(Modifier.background(Color.Black)) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OrbinIconButton(
                            icon = OrbinIcons.Back,
                            label = "Back left",
                            onClick = {},
                            modifier = Modifier.testTag("back-ltr"),
                        )
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        OrbinIconButton(
                            icon = OrbinIcons.Back,
                            label = "Back right",
                            onClick = {},
                            modifier = Modifier.testTag("back-rtl"),
                        )
                    }
                }
            }
        }
        val ltr = composeRule.onNodeWithTag("back-ltr").captureToImage()
        val rtl = composeRule.onNodeWithTag("back-rtl").captureToImage()
        assertTrue(ltr.halfInk(left = true) > ltr.halfInk(left = false), "LTR chevron should point left")
        assertTrue(rtl.halfInk(left = false) > rtl.halfInk(left = true), "RTL chevron should point right")
    }

    @Test
    fun iconButtonCarriesItsLabelAndA48Target() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                OrbinIconButton(icon = OrbinIcons.Back, label = "Back", onClick = {})
            }
        }
        val button = composeRule.onNodeWithContentDescription("Back")
        val bounds = button.getUnclippedBoundsInRoot()
        assertEquals(48f, (bounds.bottom - bounds.top).value, 0.5f)
        assertEquals(48f, (bounds.right - bounds.left).value, 0.5f)
        button.captureToImage().readsAs(TEXT, not = VIOLET_MARK)
    }

    @Test
    fun tabHitTargetMeasures48AtTheLargestFont() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark, textScale = LARGEST) {
                OrbinTabs(
                    tabs = listOf(OrbinTabSpec("posts", "A very long board name that must stay on one line")),
                    selectedId = "posts",
                    onSelect = {},
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        val hit = composeRule.onNodeWithTag(ChromeTags.tab("posts")).getUnclippedBoundsInRoot()
        val visual =
            composeRule.onNodeWithTag(ChromeTags.tabVisual("posts"), useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(48f, (hit.bottom - hit.top).value, 0.5f)
        assertEquals(40f, (visual.bottom - visual.top).value, 0.5f)
    }

    @Test
    fun tabsKeepA16GapAnUnderlineAndAHairline() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                OrbinTabs(
                    tabs =
                        listOf(
                            OrbinTabSpec("posts", "Posts"),
                            OrbinTabSpec("catalog", "Catalog"),
                        ),
                    selectedId = "catalog",
                    onSelect = {},
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        composeRule.onNodeWithTag(ChromeTags.tab("catalog")).assertIsSelected()
        composeRule.onNodeWithTag(ChromeTags.tab("posts")).assertIsNotSelected()
        val postsLabel =
            composeRule.onNodeWithTag(ChromeTags.tabLabel("posts"), useUnmergedTree = true).getUnclippedBoundsInRoot()
        val catalogLabel =
            composeRule
                .onNodeWithTag(ChromeTags.tabLabel("catalog"), useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        val tabs = composeRule.onNodeWithTag(ChromeTags.TABS).getUnclippedBoundsInRoot()
        assertEquals(16f, (postsLabel.left - tabs.left).value, 0.5f)
        assertEquals(16f, (catalogLabel.left - postsLabel.right).value, 0.5f)
        val postsHit = composeRule.onNodeWithTag(ChromeTags.tab("posts")).getUnclippedBoundsInRoot()
        val catalogHit = composeRule.onNodeWithTag(ChromeTags.tab("catalog")).getUnclippedBoundsInRoot()
        assertEquals(postsHit.right.value, catalogHit.left.value, 0.5f)
        assertTrue(postsHit.right.value <= catalogHit.left.value + 0.5f)
        val label =
            composeRule.onNodeWithTag(ChromeTags.tabLabel("catalog"), useUnmergedTree = true).getUnclippedBoundsInRoot()
        val line =
            composeRule
                .onNodeWithTag(ChromeTags.tabUnderline("catalog"), useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        val lineWidth = (line.right - line.left).value
        assertTrue(lineWidth > 1f, "underline collapsed to $lineWidth")
        assertEquals((label.right - label.left).value, lineWidth, 0.5f)
        assertEquals(2f, (line.bottom - line.top).value, 0.5f)
        val underline = composeRule.onNodeWithTag(ChromeTags.tabUnderline("catalog"), useUnmergedTree = true)
        val underlineImage = underline.captureToImage()
        assertEquals(VIOLET_MARK, underlineImage.argb(underlineImage.width / 2, underlineImage.height / 2))
        val hairline = composeRule.onNodeWithTag(ChromeTags.TAB_HAIRLINE)
        val hairlineBounds = hairline.getUnclippedBoundsInRoot()
        assertEquals(1f, (hairlineBounds.bottom - hairlineBounds.top).value, 0.5f)
        assertEquals((tabs.right - tabs.left).value, (hairlineBounds.right - hairlineBounds.left).value, 0.5f)
        val hairlineImage = hairline.captureToImage()
        assertEquals(HAIRLINE, hairlineImage.argb(hairlineImage.width / 2, 0))
    }

    @Test
    fun everyTabIsDisplayedWithARealWidth() {
        val specs =
            listOf(
                OrbinTabSpec("posts", "Posts"),
                OrbinTabSpec("catalog", "Catalog"),
                OrbinTabSpec("archive", "Archive"),
                OrbinTabSpec("media", "Most media"),
                OrbinTabSpec("long", "A very long board name"),
            )
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                OrbinTabs(
                    tabs = specs,
                    selectedId = "catalog",
                    onSelect = {},
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        val row = composeRule.onNodeWithTag(ChromeTags.TAB_ROW).getUnclippedBoundsInRoot()
        specs.forEach { tab ->
            val node = composeRule.onNodeWithTag(ChromeTags.tab(tab.id))
            node.performScrollTo()
            node.assertIsDisplayed()
            val bounds = node.getUnclippedBoundsInRoot()
            val width = (bounds.right - bounds.left).value
            assertTrue(width > 0f, "${tab.id} laid out at $width")
            assertTrue(bounds.left.value >= row.left.value - 0.5f, "${tab.id} starts before the row")
            assertTrue(bounds.right.value <= row.right.value + 0.5f, "${tab.id} ends past the row")
            assertTrue(bounds.top.value >= row.top.value - 0.5f, "${tab.id} sits above the row")
            assertTrue(bounds.bottom.value <= row.bottom.value + 0.5f, "${tab.id} sits below the row")
            val line =
                composeRule
                    .onNodeWithTag(ChromeTags.tabUnderline(tab.id), useUnmergedTree = true)
                    .getUnclippedBoundsInRoot()
            assertTrue((line.right - line.left).value > 0f, "${tab.id} underline collapsed")
        }
    }

    @Test
    fun navIs56AndATapAnywhereSelectsTheCell() {
        var selected = RootTab.Home
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                OrbinBottomNav(
                    selected = selected,
                    onSelect = { selected = it },
                    insets = WindowInsets(0.dp),
                )
            }
        }
        val bar = composeRule.onNodeWithTag(ChromeTags.NAV_BAR).getUnclippedBoundsInRoot()
        assertEquals(56f, (bar.bottom - bar.top).value, 0.5f)
        val whole = composeRule.onNodeWithTag(ChromeTags.BOTTOM_NAV).getUnclippedBoundsInRoot()
        assertEquals(56f, (whole.bottom - whole.top).value, 0.5f)
        composeRule.onNodeWithTag(ChromeTags.navItem("Home")).assertIsSelected()
        composeRule.onNodeWithTag(ChromeTags.navItem("Boards")).assertIsNotSelected()
        val pill = composeRule.onNodeWithTag(ChromeTags.NAV_PILL, useUnmergedTree = true)
        val pillBounds = pill.getUnclippedBoundsInRoot()
        assertEquals(44f, (pillBounds.right - pillBounds.left).value, 0.5f)
        assertEquals(28f, (pillBounds.bottom - pillBounds.top).value, 0.5f)
        val pillImage = pill.captureToImage()
        assertEquals(RAISED, pillImage.argb(2, pillImage.height / 2))
        val home = composeRule.onNodeWithTag(ChromeTags.navItem("Home")).captureToImage()
        assertTrue(home.count(VIOLET_TEXT) > 0, "active icon should be violetText")
        assertTrue(home.count(TEXT) > 0, "active label should be color.text")
        composeRule.onNodeWithText("Boards").performClick()
        composeRule.waitForIdle()
        assertEquals(RootTab.Boards, selected)
    }

    @Test
    fun navLabelsStayOnOneLineAtTheLargestFont() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark, textScale = LARGEST) {
                OrbinBottomNav(selected = RootTab.Home, onSelect = {}, insets = WindowInsets(0.dp))
            }
        }
        RootTab.entries.forEach { tab ->
            val bounds =
                composeRule
                    .onNodeWithTag(ChromeTags.navLabel(tab.name), useUnmergedTree = true)
                    .getUnclippedBoundsInRoot()
            val height = bounds.bottom - bounds.top
            val oneLine = (OrbinMetrics.caption.line * LARGEST + 4).dp
            assertTrue(height < oneLine, "${tab.name} wrapped to $height")
        }
    }

    @Test
    fun sheetRowsAre56AndKeepTheIconSlot() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                OrbinSheet(onDismiss = {}, reserveIconSlot = true) {
                    OrbinSheetRow(label = "Dark", selected = true, onClick = {}, icon = OrbinIcons.Layout)
                    OrbinSheetRow(label = "Light", selected = false, onClick = {})
                    OrbinSheetRow(label = "AMOLED", selected = false, onClick = {}, icon = OrbinIcons.Watch)
                }
            }
        }
        listOf("Dark", "Light", "AMOLED").forEach { label ->
            val row = composeRule.onNodeWithTag(ChromeTags.sheetRow(label)).getUnclippedBoundsInRoot()
            assertEquals(56f, (row.bottom - row.top).value, 0.5f, "$label row")
        }
        val dark = composeRule.onNodeWithText("Dark", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val light = composeRule.onNodeWithText("Light", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(dark.left.value, light.left.value, 0.5f)
        composeRule.onNodeWithTag(ChromeTags.SHEET_CLOSE).assertContentDescriptionEquals("Close")
    }

    @Test
    fun sheetIsADialogAndEscapeOrARealBackDismissesIt() {
        var dismissed = 0
        val dispatcher = NavigationEventDispatcher()
        val owner =
            object : NavigationEventDispatcherOwner {
                override val navigationEventDispatcher = dispatcher
            }
        composeRule.setContent {
            CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    OrbinSheet(onDismiss = { dismissed += 1 }) {
                        OrbinSheetRow(label = "Dark", selected = true, onClick = {})
                    }
                }
            }
        }
        composeRule.onNodeWithTag(ChromeTags.SHEET).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.IsDialog))
        composeRule.onNodeWithTag(ChromeTags.SHEET).performKeyInput {
            keyDown(Key.Escape)
            keyUp(Key.Escape)
        }
        composeRule.waitForIdle()
        assertEquals(1, dismissed)
        val input = DirectNavigationEventInput()
        composeRule.runOnUiThread {
            dispatcher.addInput(input)
            input.backCompleted()
        }
        composeRule.waitForIdle()
        assertEquals(2, dismissed)
        composeRule.runOnUiThread { dispatcher.removeInput(input) }
    }

    @Test
    fun topBarTitleEllipsizesOnOneLine() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark, textScale = LARGEST) {
                Column {
                    OrbinTopBar(
                        title = "A title long enough that it must ellipsize beside the icon buttons",
                        back = BarAction(OrbinIcons.Back, "Back", tag = "back") {},
                        actions =
                            listOf(
                                BarAction(OrbinIcons.Search, "Search", tag = "search") {},
                                BarAction(OrbinIcons.Refresh, "Refresh", secondary = true, tag = "refresh") {},
                            ),
                        overflow = listOf(BarAction(OrbinIcons.Sort, "Sort", tag = "sort") {}),
                        overflowTag = "overflow",
                        insets = WindowInsets(top = OrbinMetrics.TOP_INSET_ANDROID.dp),
                    )
                }
            }
        }
        val title = composeRule.onNodeWithTag(ChromeTags.TITLE).getUnclippedBoundsInRoot()
        val titleHeight = title.bottom - title.top
        val oneLine = (OrbinMetrics.header.line * LARGEST + 8).dp
        assertTrue(titleHeight < oneLine, "title wrapped to $titleHeight")
        composeRule.onNodeWithContentDescription("Back").assertExists()
        composeRule.onNodeWithContentDescription("Search").assertExists()
        composeRule.onNodeWithContentDescription("Refresh").assertExists()
        composeRule.onNodeWithContentDescription("More").assertExists()
        listOf("back", "search", "refresh", "overflow").forEach { tag ->
            composeRule.onNodeWithTag(tag).assertExists()
        }
        composeRule.onNodeWithContentDescription("Refresh").captureToImage().readsAs(MUTED, not = VIOLET_MARK)
        composeRule.onNodeWithTag(ChromeTags.TITLE).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @Test
    fun everyTabHitIsAtLeast48AndTheActiveLabelIsTextColour() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                OrbinTabs(
                    tabs =
                        listOf(
                            OrbinTabSpec("posts", "Posts"),
                            OrbinTabSpec("a", "A"),
                            OrbinTabSpec("ok", "OK"),
                            OrbinTabSpec("catalog", "Catalog"),
                        ),
                    selectedId = "catalog",
                    onSelect = {},
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        listOf("posts", "a", "ok", "catalog").forEach { id ->
            val hit = composeRule.onNodeWithTag(ChromeTags.tab(id)).getUnclippedBoundsInRoot()
            val width = (hit.right - hit.left).value
            assertTrue(width >= OrbinMetrics.ICON_BUTTON.toFloat(), "$id hit is $width")
            assertEquals(OrbinMetrics.ICON_BUTTON.toFloat(), (hit.bottom - hit.top).value, 0.5f)
        }
        val catalogHit = composeRule.onNodeWithTag(ChromeTags.tab("catalog")).getUnclippedBoundsInRoot()
        val catalogLabel =
            composeRule
                .onNodeWithTag(ChromeTags.tabLabel("catalog"), useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        val underline =
            composeRule
                .onNodeWithTag(ChromeTags.tabUnderline("catalog"), useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        val labelWidth = (catalogLabel.right - catalogLabel.left).value
        assertEquals(labelWidth + TAB_PADDING, (catalogHit.right - catalogHit.left).value, 0.5f)
        assertEquals(labelWidth, (underline.right - underline.left).value, 0.5f)
        composeRule
            .onNodeWithTag(ChromeTags.tabLabel("catalog"), useUnmergedTree = true)
            .captureToImage()
            .readsAs(TEXT, not = MUTED)
    }

    @Config(sdk = [35], qualifiers = "en-rUS-w360dp-mdpi")
    @Test
    fun navLabelsStayOneLineAt2xOnA360dpScreen() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark, textScale = LARGEST) {
                OrbinBottomNav(selected = RootTab.Settings, onSelect = {}, insets = WindowInsets(0.dp))
            }
        }
        val bar = composeRule.onNodeWithTag(ChromeTags.BOTTOM_NAV).getUnclippedBoundsInRoot()
        assertEquals(NARROW_SCREEN, (bar.right - bar.left).value, 0.5f)
        RootTab.entries.forEach { tab ->
            val layout = textLayout(ChromeTags.navLabel(tab.name))
            assertEquals(1, layout.lineCount, tab.name)
            if (tab == RootTab.Settings) {
                assertFalse(layout.isLineEllipsized(0), "Settings did not fit")
                assertEquals(layout.layoutInput.text.length, layout.getLineEnd(0, true))
            }
        }
    }

    @Test
    fun aThirdTrailingActionMovesIntoTheOverflowMenu() {
        var tapped = ""
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                OrbinTopBar(
                    title = "Title",
                    actions =
                        listOf(
                            BarAction(OrbinIcons.Search, "Search") { tapped = "search" },
                            BarAction(OrbinIcons.Refresh, "Refresh") { tapped = "refresh" },
                            BarAction(OrbinIcons.Sort, "Sort", tag = "sort") { tapped = "sort" },
                        ),
                    insets = WindowInsets(0.dp),
                )
            }
        }
        composeRule.onNodeWithContentDescription("Search").assertExists()
        composeRule.onNodeWithContentDescription("Refresh").assertExists()
        composeRule.onNodeWithContentDescription("More").performClick()
        composeRule.onNodeWithTag(ChromeTags.overflowIcon("Sort"), useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Sort").assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        composeRule.onNodeWithText("Sort").performClick()
        assertEquals("sort", tapped)
    }

    @Test
    fun reserveIconSlotLinesLabelsUpAndDoesNotLeakBetweenSheets() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                Column {
                    OrbinSheet(onDismiss = {}, reserveIconSlot = true) {
                        OrbinSheetRow(label = "Plain", selected = false, onClick = {})
                        OrbinSheetRow(label = "Marked", selected = false, onClick = {}, icon = OrbinIcons.Layout)
                    }
                    OrbinSheet(onDismiss = {}, reserveIconSlot = false) {
                        OrbinSheetRow(label = "Loose", selected = false, onClick = {})
                        OrbinSheetRow(label = "Icon", selected = false, onClick = {}, icon = OrbinIcons.Watch)
                    }
                }
            }
        }
        val plain = composeRule.onNodeWithText("Plain", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val marked = composeRule.onNodeWithText("Marked", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(plain.left.value, marked.left.value, 0.5f)
        val loose = composeRule.onNodeWithText("Loose", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val icon = composeRule.onNodeWithText("Icon", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(loose.left.value < icon.left.value - 8f, "an icon row reserved the slot after the fact")
    }

    @Test
    fun sheetOpensWithoutANavigationOwnerAndEscapeStillDismissesIt() {
        var dismissed = 0
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                OrbinSheet(onDismiss = { dismissed += 1 }) {
                    OrbinSheetRow(label = "Dark", selected = true, onClick = {})
                }
            }
        }
        composeRule.onNodeWithTag(ChromeTags.SHEET).assertIsDisplayed()
        composeRule.onNodeWithTag(ChromeTags.SHEET).performKeyInput {
            keyDown(Key.Escape)
            keyUp(Key.Escape)
        }
        composeRule.waitForIdle()
        assertEquals(1, dismissed)
    }

    private fun textLayout(tag: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule
            .onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }
}

private fun ImageBitmap.halfInk(left: Boolean): Int {
    val buffer = IntArray(width * height)
    readPixels(buffer)
    var count = 0
    for (y in 0 until height) {
        for (x in 0 until width) {
            val pixel = buffer[y * width + x]
            val onLeft = x < width / 2
            if (onLeft == left && pixel != BLACK) count += 1
        }
    }
    return count
}

private fun ImageBitmap.argb(
    x: Int,
    y: Int,
): Int {
    val buffer = IntArray(1)
    readPixels(buffer, startX = x, startY = y, width = 1, height = 1)
    return buffer[0]
}

private fun ImageBitmap.count(color: Int): Int {
    val buffer = IntArray(width * height)
    readPixels(buffer)
    return buffer.count { it == color }
}

private fun ImageBitmap.readsAs(
    role: Int,
    not: Int,
) {
    val buffer = IntArray(width * height)
    readPixels(buffer)
    val ink = buffer.filter { (it ushr 24) == 0xFF && it != GROUND && it != RAISED }
    assertTrue(ink.isNotEmpty(), "icon did not draw")
    val lightest = ink.maxBy { it.luminance() }
    assertTrue(lightest.dist(role) < lightest.dist(not), "ink ${"%08X".format(lightest)} is not the expected role")
}

private fun Int.luminance(): Int = (this shr 16 and 0xFF) + (this shr 8 and 0xFF) + (this and 0xFF)

private fun Int.dist(other: Int): Int {
    val dr = (this shr 16 and 0xFF) - (other shr 16 and 0xFF)
    val dg = (this shr 8 and 0xFF) - (other shr 8 and 0xFF)
    val db = (this and 0xFF) - (other and 0xFF)
    return dr * dr + dg * dg + db * db
}

private const val LARGEST = 2f
private const val NARROW_SCREEN = 360f
private const val TAB_PADDING = 16f
private const val TEXT = 0xFFF3F1FF.toInt()
private const val MUTED = 0xFFB9B3D9.toInt()
private const val VIOLET_TEXT = 0xFFA78BFA.toInt()
private const val VIOLET_MARK = 0xFF8B5CF6.toInt()
private const val RAISED = 0xFF1E1850.toInt()
private const val HAIRLINE = 0xFF3A3468.toInt()
private const val GROUND = 0xFF0E0B24.toInt()
private const val BLACK = 0xFF000000.toInt()
