package com.orbin.uipulse

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PulseMediaTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val labels =
        PulseMediaLabels(
            image = "Image",
            video = "Video",
            covered = "Covered, tap to show",
            noPreview = "No preview",
            close = "Close",
            more = { "+$it more" },
        )

    /** Every load the module asks for, so a test can prove what was and was not fetched. */
    private val loads = mutableListOf<String>()

    private val slots =
        PulseMediaSlots(
            preview = { media, modifier ->
                loads += "preview:${media.id}"
                Text("preview:${media.id}", modifier)
            },
            full = { media, active, modifier ->
                loads += "full:${media.id}"
                Text("full:${media.id}:$active", modifier)
            },
        )

    private fun media(
        id: String,
        covered: Boolean = false,
        video: Boolean = false,
        preview: String = "https://x.example/$id-s.jpg",
    ) = PulseMediaUi(
        id = id,
        previewUrl = preview,
        sourceUrl = "https://x.example/$id.jpg",
        video = video,
        covered = covered,
        details = "JPG",
    )

    private fun post(
        number: Long,
        vararg items: PulseMediaUi,
    ) = PulseLineUi(
        id = "p:$number",
        age = "1h",
        title = "",
        sub = "No.$number",
        number = number,
        body = listOf(PulseBodyLine(listOf(PulsePart.Text("post $number")))),
        media = items.toList(),
    )

    private fun hostMedia(
        revealed: Set<String> = emptySet(),
        onReveal: (String) -> Unit = {},
        onOpen: (String) -> Unit = {},
    ) = PulseStreamMedia(slots, labels, revealed, onReveal, onOpen)

    // Pure rules.

    @Test
    fun streamMediaIsEveryAttachmentInReadingOrderOnce() {
        val a = media("a")
        val b = media("b")
        val c = media("c")
        val lines = listOf(post(1, a, b), post(2), post(3, c, a))
        assertEquals(listOf("a", "b", "c"), streamMedia(lines).map { it.id })
    }

    @Test
    fun aMissingChoiceIsNeverTheFirstFile() {
        val items = listOf(media("a"), media("b"))
        assertEquals(1, mediaIndexOf(items, "b"))
        assertEquals(-1, mediaIndexOf(items, "gone"))
        assertEquals(-1, mediaIndexOf(items, null))
    }

    @Test
    fun inlineShapeIsBoundedAndStableWhenUnknown() {
        assertEquals(UNKNOWN_ASPECT, inlineAspect(0f))
        assertEquals(UNKNOWN_ASPECT, inlineAspect(-2f))
        assertEquals(UNKNOWN_ASPECT, inlineAspect(Float.NaN))
        assertEquals(MAX_ASPECT, inlineAspect(10f))
        assertEquals(MIN_ASPECT, inlineAspect(0.1f))
        assertEquals(1.5f, inlineAspect(1.5f))
    }

    @Test
    fun aCoveredFileStaysHiddenUntilRevealed() {
        val covered = media("a", covered = true)
        assertTrue(isHidden(covered, emptySet()))
        assertTrue(!isHidden(covered, setOf("a")))
        assertTrue(!isHidden(media("b"), emptySet()))
    }

    @Test
    fun viewerPositionCountsFromOne() {
        assertEquals("2 / 5", viewerPosition(1, 5))
    }

    // Inline.

    @Test
    fun aStreamWithoutMediaDrawsNoneAndLoadsNothing() {
        composeRule.setContent {
            MaterialTheme {
                PulseStream("Thread", "1 post", "Menu", listOf(post(1, media("a"))), {}, {})
            }
        }
        composeRule.onNodeWithText("post 1").assertExists()
        composeRule.onNodeWithTag(pulseMediaTag("a")).assertDoesNotExist()
        assertTrue(loads.isEmpty())
    }

    @Test
    fun anAttachmentShowsUnderItsPostAndOpensTheViewer() {
        val opened = mutableListOf<String>()
        val lineTaps = mutableListOf<String>()
        composeRule.setContent {
            MaterialTheme {
                PulseStream(
                    "Thread",
                    "1 post",
                    "Menu",
                    listOf(post(1, media("a"))),
                    onLineClick = { lineTaps += it },
                    onOpenControls = {},
                    media = hostMedia(onOpen = { opened += it }),
                )
            }
        }
        composeRule.onNodeWithText("preview:a").assertExists()
        composeRule.onNodeWithTag(pulseMediaTag("a")).performClick()
        assertEquals(listOf("a"), opened)
        assertTrue(lineTaps.isEmpty())
    }

    @Test
    fun aCoveredAttachmentLoadsNothingAndATapRevealsIt() {
        val revealed = mutableListOf<String>()
        val opened = mutableListOf<String>()
        composeRule.setContent {
            MaterialTheme {
                PulseStream(
                    "Thread",
                    "1 post",
                    "Menu",
                    listOf(post(1, media("a", covered = true))),
                    onLineClick = {},
                    onOpenControls = {},
                    media = hostMedia(onReveal = { revealed += it }, onOpen = { opened += it }),
                )
            }
        }
        composeRule.onNodeWithText("Covered, tap to show").assertExists()
        assertTrue(loads.isEmpty())
        composeRule.onNodeWithTag(pulseMediaTag("a")).performClick()
        assertEquals(listOf("a"), revealed)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun aRevealedAttachmentLoadsItsPreview() {
        composeRule.setContent {
            MaterialTheme {
                PulseStream(
                    "Thread",
                    "1 post",
                    "Menu",
                    listOf(post(1, media("a", covered = true))),
                    onLineClick = {},
                    onOpenControls = {},
                    media = hostMedia(revealed = setOf("a")),
                )
            }
        }
        composeRule.onNodeWithText("preview:a").assertExists()
    }

    @Test
    fun anAttachmentWithoutAPreviewSaysSoAndStillOpens() {
        val opened = mutableListOf<String>()
        composeRule.setContent {
            MaterialTheme {
                PulseStream(
                    "Thread",
                    "1 post",
                    "Menu",
                    listOf(post(1, media("a", preview = ""))),
                    onLineClick = {},
                    onOpenControls = {},
                    media = hostMedia(onOpen = { opened += it }),
                )
            }
        }
        composeRule.onNodeWithText("No preview").assertExists()
        assertTrue(loads.isEmpty())
        composeRule.onNodeWithTag(pulseMediaTag("a")).performClick()
        assertEquals(listOf("a"), opened)
    }

    @Test
    fun aMediaOnlyPostIsStillAPostWithItsAttachment() {
        val line = post(1, media("a")).copy(body = emptyList(), title = "No.1")
        composeRule.setContent {
            MaterialTheme {
                PulseStream("Thread", "1 post", "Menu", listOf(line), {}, {}, media = hostMedia())
            }
        }
        composeRule.onNodeWithText("preview:a").assertExists()
    }

    @Test
    fun manyAttachmentsShowTheFirstFewAndOpenTheRest() {
        val opened = mutableListOf<String>()
        val items = (1..6).map { media("m$it") }
        composeRule.setContent {
            MaterialTheme {
                PulseStream(
                    "Thread",
                    "1 post",
                    "Menu",
                    listOf(post(1).copy(media = items)),
                    onLineClick = {},
                    onOpenControls = {},
                    media = hostMedia(onOpen = { opened += it }),
                )
            }
        }
        composeRule.onNodeWithTag(pulseMediaTag("m5")).assertDoesNotExist()
        composeRule.onNodeWithText("+2 more").performScrollTo().performClick()
        assertEquals(listOf("m5"), opened)
    }

    // Viewer.

    @Test
    fun theViewerOpensAtTheChosenFileAndCloses() {
        var closed = false
        val items = listOf(media("a"), media("b"), media("c"))
        composeRule.setContent {
            MaterialTheme {
                PulseViewer(items, "b", slots, labels, emptySet(), onReveal = {}, onClose = { closed = true })
            }
        }
        composeRule.onNodeWithText("2 / 3").assertExists()
        composeRule.onNodeWithText("full:b:true").assertExists()
        composeRule.onNodeWithText("Close").performClick()
        assertTrue(closed)
    }

    @Test
    fun theViewerPagesSideways() {
        val items = listOf(media("a"), media("b"))
        composeRule.setContent {
            MaterialTheme {
                PulseViewer(items, "a", slots, labels, emptySet(), onReveal = {}, onClose = {})
            }
        }
        composeRule.onNodeWithTag(PULSE_VIEWER_TAG).performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("2 / 2").assertExists()
        composeRule.onNodeWithText("full:b:true").assertExists()
    }

    @Test
    fun theViewerShowsNothingForAMissingChoice() {
        composeRule.setContent {
            MaterialTheme {
                PulseViewer(listOf(media("a")), "gone", slots, labels, emptySet(), onReveal = {}, onClose = {})
            }
        }
        composeRule.onNodeWithTag(PULSE_VIEWER_TAG).assertDoesNotExist()
        assertTrue(loads.isEmpty())
    }

    @Test
    fun aCoveredPageLoadsNothingUntilRevealed() {
        val revealed = mutableListOf<String>()
        composeRule.setContent {
            MaterialTheme {
                PulseViewer(
                    listOf(media("a", covered = true)),
                    "a",
                    slots,
                    labels,
                    emptySet(),
                    onReveal = { revealed += it },
                    onClose = {},
                )
            }
        }
        assertTrue(loads.isEmpty())
        composeRule.onNodeWithText("Covered, tap to show").performClick()
        assertEquals(listOf("a"), revealed)
    }
}
