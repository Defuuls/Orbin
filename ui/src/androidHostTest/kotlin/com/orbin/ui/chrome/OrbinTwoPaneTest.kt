package com.orbin.ui.chrome

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.orbin.core.model.paneWidths
import com.orbin.core.model.readerPaneWidths
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Chrome geometry for [OrbinTwoPane]. Widths are [readerPaneWidths]: five twelfths of the width
 * after the 1 dp divider, rounded down, and capped at 420 dp.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w1280dp-h900dp-mdpi")
class OrbinTwoPaneTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun listPaneIs291dpAt700AndTheDividerIs1dp() {
        assertSplit(width = 700, catalogDp = 291)
        val divider = composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).captureToImage()
        assertEquals(HAIRLINE, divider.argb(divider.width / 2, divider.height / 2))
        val list = composeRule.onNodeWithTag(OrbinTwoPaneTags.LIST).captureToImage()
        assertEquals(SURFACE, list.argb(list.width / 2, list.height / 2))
    }

    @Test
    fun listPaneIs349dpAt840AndTheDividerIs1dp() {
        assertSplit(width = 840, catalogDp = 349)
    }

    @Test
    fun listPaneIsCappedAt420dpAt1024AndTheDividerIs1dp() {
        assertSplit(width = 1024, catalogDp = 420)
    }

    @Test
    fun listPaneStaysOnTheStartSideInRtl() {
        val width = 840
        val panes = readerPaneWidths(width)
        showPanes(width.dp, direction = LayoutDirection.Rtl)

        val frame = composeRule.onNodeWithTag(FRAME).getUnclippedBoundsInRoot()
        val list = composeRule.onNodeWithTag(OrbinTwoPaneTags.LIST).getUnclippedBoundsInRoot()
        val divider = composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).getUnclippedBoundsInRoot()
        val detail = composeRule.onNodeWithTag(OrbinTwoPaneTags.DETAIL).getUnclippedBoundsInRoot()
        assertEquals(panes.catalogDp.toFloat(), (list.right - list.left).value, 0.5f)
        assertEquals(1f, (divider.right - divider.left).value, 0.5f)
        assertEquals(frame.right.value, list.right.value, 0.5f, "list pane should sit on the start edge")
        assertEquals(frame.left.value, detail.left.value, 0.5f, "detail pane should sit on the end edge")
        assertTrue(list.left.value > detail.right.value, "list pane should be to the right of the detail pane")
        assertEquals(list.left.value, divider.right.value, 0.5f)
        assertEquals(divider.left.value, detail.right.value, 0.5f)
    }

    @Test
    fun backClosesTheOpenDetailBeforeCallingOnBack() {
        val dispatcher = NavigationEventDispatcher()
        val owner =
            object : NavigationEventDispatcherOwner {
                override val navigationEventDispatcher = dispatcher
            }
        var selected by mutableStateOf(true)
        val events = mutableListOf<String>()
        composeRule.setContent {
            CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Box(Modifier.size(840.dp, windowHeight)) {
                        OrbinTwoPane(
                            selected = selected,
                            onCloseDetail = {
                                events += "close"
                                selected = false
                            },
                            onBack = { events += "leave" },
                            list = { BasicText("List") },
                            detail = { BasicText("Thread", Modifier.testTag("thread")) },
                            detailEmpty = { BasicText("Empty", Modifier.testTag("empty")) },
                        )
                    }
                }
            }
        }
        composeRule.onNodeWithTag("thread").assertIsDisplayed()
        val input = DirectNavigationEventInput()
        composeRule.runOnUiThread {
            dispatcher.addInput(input)
            input.backCompleted()
        }
        composeRule.waitForIdle()
        assertEquals(listOf("close"), events)
        composeRule.onNodeWithTag("empty").assertIsDisplayed()
        composeRule.onNodeWithTag("thread").assertDoesNotExist()
        composeRule.runOnUiThread { input.backCompleted() }
        composeRule.waitForIdle()
        assertEquals(listOf("close", "leave"), events)
        composeRule.runOnUiThread { dispatcher.removeInput(input) }
    }

    @Test
    fun selectionSurvivesAWidthChangeAcross700dp() {
        var width by mutableStateOf(840.dp)
        val closes = mutableListOf<String>()
        composeRule.setContent {
            var selected by rememberSaveable { mutableStateOf(false) }
            OrbinTheme(preference = AppearancePreference.Dark) {
                Box(Modifier.size(width, windowHeight).testTag(FRAME)) {
                    OrbinTwoPane(
                        selected = selected,
                        onCloseDetail = {
                            closes += "close"
                            selected = false
                        },
                        onBack = {},
                        list = {
                            BasicText(
                                "List",
                                Modifier.testTag("pick").clickable { selected = true },
                            )
                        },
                        detail = { BasicText("Thread", Modifier.testTag("thread")) },
                        detailEmpty = { BasicText("Empty", Modifier.testTag("empty")) },
                    )
                }
            }
        }
        composeRule.onNodeWithTag("empty").assertIsDisplayed()
        composeRule.onNodeWithTag("pick").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("thread").assertIsDisplayed()
        composeRule.onNodeWithTag("empty").assertDoesNotExist()

        width = 640.dp
        composeRule.waitForIdle()
        assertTrue(closes.isEmpty(), "narrowing the window cleared the selection")
        composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).assertDoesNotExist()
        composeRule.onNodeWithTag("thread").assertIsDisplayed()

        width = 1024.dp
        composeRule.waitForIdle()
        assertTrue(closes.isEmpty(), "widening the window cleared the selection")
        composeRule.onNodeWithTag("thread").assertIsDisplayed()
        composeRule.onNodeWithTag("empty").assertDoesNotExist()
        val list = composeRule.onNodeWithTag(OrbinTwoPaneTags.LIST).getUnclippedBoundsInRoot()
        assertEquals(readerPaneWidths(1024).catalogDp.toFloat(), (list.right - list.left).value, 0.5f)
    }

    @Test
    fun publishedWindowSplitsTheLeftoverAndKeeps700By600() {
        showPublished(windowWidth = 700.dp, boxWidth = 620.dp)
        val panes = paneWidths(620)
        val list = composeRule.onNodeWithTag(OrbinTwoPaneTags.LIST).getUnclippedBoundsInRoot()
        val detail = composeRule.onNodeWithTag(OrbinTwoPaneTags.DETAIL).getUnclippedBoundsInRoot()
        assertEquals(panes.catalogDp.toFloat(), (list.right - list.left).value, 0.5f)
        assertEquals(panes.threadDp.toFloat(), (detail.right - detail.left).value, 0.5f)
        assertTrue(panes.threadDp >= 360)
    }

    @Test
    fun publishedWindowCollapsesWhenLeftoverDetailIsUnder360() {
        showPublished(windowWidth = 840.dp, boxWidth = 600.dp)
        composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).assertDoesNotExist()
        composeRule.onNodeWithTag(OrbinTwoPaneTags.LIST).assertIsDisplayed()
        composeRule.onNodeWithTag(OrbinTwoPaneTags.DETAIL).assertDoesNotExist()
    }

    @Test
    fun publishedWideWindowStillSplitsBesideTheSidebar() {
        showPublished(windowWidth = 1024.dp, boxWidth = 784.dp)
        val panes = paneWidths(784)
        val list = composeRule.onNodeWithTag(OrbinTwoPaneTags.LIST).getUnclippedBoundsInRoot()
        assertEquals(panes.catalogDp.toFloat(), (list.right - list.left).value, 0.5f)
        assertEquals(457, panes.threadDp)
    }

    private fun assertSplit(
        width: Int,
        catalogDp: Int,
    ) {
        val panes = readerPaneWidths(width)
        assertEquals(catalogDp, panes.catalogDp, "FeedLayout catalog width at $width")
        assertEquals(1, panes.dividerDp)
        assertEquals(minOf((width - 1) * 5 / 12, 420), panes.catalogDp)
        assertEquals(width - 1 - catalogDp, panes.threadDp)
        showPanes(width.dp)

        val frame = composeRule.onNodeWithTag(FRAME).getUnclippedBoundsInRoot()
        val list = composeRule.onNodeWithTag(OrbinTwoPaneTags.LIST).getUnclippedBoundsInRoot()
        val divider = composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).getUnclippedBoundsInRoot()
        val detail = composeRule.onNodeWithTag(OrbinTwoPaneTags.DETAIL).getUnclippedBoundsInRoot()
        val listWidth = (list.right - list.left).value
        val dividerWidth = (divider.right - divider.left).value
        val detailWidth = (detail.right - detail.left).value
        assertEquals(catalogDp.toFloat(), listWidth, 0.5f, "list pane at $width")
        assertEquals(1f, dividerWidth, 0.5f, "divider at $width")
        assertEquals(panes.threadDp.toFloat(), detailWidth, 0.5f, "detail pane at $width")
        assertEquals(width.toFloat(), listWidth + dividerWidth + detailWidth, 0.5f)
        assertEquals(frame.left.value, list.left.value, 0.5f, "list pane should sit on the start edge")
        assertEquals(list.right.value, divider.left.value, 0.5f)
        assertEquals(divider.right.value, detail.left.value, 0.5f)
        assertEquals(frame.right.value, detail.right.value, 0.5f)
        assertTrue(listWidth <= 420f + 0.5f)
    }

    private fun showPanes(
        width: Dp,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    Box(Modifier.size(width, windowHeight).testTag(FRAME)) {
                        OrbinTwoPane(
                            selected = false,
                            onCloseDetail = {},
                            onBack = {},
                            list = {},
                            detail = {},
                            detailEmpty = {},
                        )
                    }
                }
            }
        }
    }

    private fun showPublished(
        windowWidth: Dp,
        boxWidth: Dp,
    ) {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                CompositionLocalProvider(LocalRawWindow provides DpSize(windowWidth, windowHeight)) {
                    Box(Modifier.size(boxWidth, windowHeight).testTag(FRAME)) {
                        OrbinTwoPane(
                            selected = false,
                            onCloseDetail = {},
                            onBack = {},
                            list = {},
                            detail = {},
                            detailEmpty = {},
                        )
                    }
                }
            }
        }
    }
}

private fun ImageBitmap.argb(
    x: Int,
    y: Int,
): Int {
    val buffer = IntArray(1)
    readPixels(buffer, startX = x, startY = y, width = 1, height = 1)
    return buffer[0]
}

private const val FRAME = "orbin-two-pane-frame"
private val windowHeight = 800.dp

private const val SURFACE = 0xFF16123A.toInt()
private const val HAIRLINE = 0xFF3A3468.toInt()
