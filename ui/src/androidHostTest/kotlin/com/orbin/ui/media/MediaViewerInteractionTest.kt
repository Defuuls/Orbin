package com.orbin.ui.media

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.orbin.presentation.media.MediaViewerController
import com.orbin.presentation.media.PageLoad
import com.orbin.presentation.media.ViewerActions
import com.orbin.presentation.media.ViewerFile
import com.orbin.presentation.media.ViewerIntent
import com.orbin.presentation.media.ViewerKind
import com.orbin.presentation.media.ViewerLoad
import com.orbin.presentation.media.ViewerMetrics
import com.orbin.presentation.media.pageLoad
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.OrbinMetrics
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w600dp-h640dp-mdpi")
class MediaViewerInteractionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun playBadgeOpensThePlayerAndDoesNotSave() {
        var plays by mutableIntStateOf(0)
        var saves by mutableIntStateOf(0)
        show(video(), plays = { plays += 1 }, saves = { saves += 1 })
        val badge = composeRule.onNodeWithTag(ViewerTags.PLAY).getUnclippedBoundsInRoot()
        assertEquals(OrbinMetrics.VIDEO_PLAY.dp, badge.bottom - badge.top)
        assertEquals(OrbinMetrics.VIDEO_PLAY.dp, badge.right - badge.left)
        composeRule.onNodeWithTag(ViewerTags.PLAY).performClick()
        assertEquals(1, plays)
        assertEquals(0, saves)
    }

    @Test
    fun aVideoWithNoStillIsReadyAndOffersPlay() {
        var plays by mutableIntStateOf(0)
        var frames by mutableIntStateOf(0)
        val file = video().copy(still = "")
        val controller = showLoading(file, plays = { plays += 1 }) { _, _ -> frames += 1 }
        assertEquals(ViewerLoad.Ready, phaseOf(controller, file.key))
        assertEquals(0, frames)
        composeRule.onNodeWithTag(ViewerTags.FAILURE).assertDoesNotExist()
        composeRule.onNodeWithTag(ViewerTags.PLAY).performClick()
        assertEquals(1, plays)
    }

    @Test
    fun aVideoWhoseStillFailsStillOffersPlay() {
        var plays by mutableIntStateOf(0)
        val file = video()
        val controller = showLoading(file, plays = { plays += 1 }) { _, onFailed -> onFailed(true) }
        assertEquals(ViewerLoad.Ready, phaseOf(controller, file.key))
        composeRule.onNodeWithTag(ViewerTags.FAILURE).assertDoesNotExist()
        composeRule.onNodeWithTag(ViewerTags.PLAY).performClick()
        assertEquals(1, plays)
    }

    @Test
    fun anImageWhoseStillFailsIsNotReady() {
        val file = image()
        val controller = showLoading(file) { _, onFailed -> onFailed(false) }
        val phase = phaseOf(controller, file.key)
        assertTrue(phase == ViewerLoad.Waiting || phase == ViewerLoad.Failed, "an image failure is not ready: $phase")
        composeRule.onNodeWithTag(ViewerTags.PLAY).assertDoesNotExist()
    }

    @Test
    fun doubleTapZoomDoesNotSave() {
        var saves by mutableIntStateOf(0)
        val controller = show(image(), saves = { saves += 1 })
        val zoom =
            composeRule
                .onNodeWithTag(ViewerTags.ROOT)
                .fetchSemanticsNode()
                .config[SemanticsActions.CustomActions]
                .first { it.label == "Zoom in" }
        check(zoom.action())
        composeRule.waitForIdle()
        assertEquals(ViewerMetrics.DOUBLE_TAP_SCALE, controller.state.value.scale)
        assertEquals(0, saves)
    }

    @Test
    fun aLongNameClearsTheCountAndTheCloseControl() {
        val files = List(7) { index -> sample(ViewerKind.Image).copy(key = "file-$index", name = LONG_NAME) }
        val controller =
            MediaViewerController(
                files = files,
                initialIndex = 1,
                initialLoads = files.associate { it.key to PageLoad(phase = ViewerLoad.Ready) },
            )
        showController(controller)
        val name = composeRule.onNodeWithTag(ViewerTags.NAME).getUnclippedBoundsInRoot()
        val count = composeRule.onNodeWithTag(ViewerTags.COUNT).getUnclippedBoundsInRoot()
        val close = composeRule.onNodeWithTag(ViewerTags.CLOSE).getUnclippedBoundsInRoot()
        assertTrue(name.right <= count.left)
        assertTrue(name.left >= close.right)
        assertTrue(count.right <= composeRule.onNodeWithTag(ViewerTags.SAVE).getUnclippedBoundsInRoot().left)
    }

    @Test
    fun saveCallsTheHostAndDoesNotPlay() {
        var plays by mutableIntStateOf(0)
        var saves by mutableIntStateOf(0)
        show(image(), plays = { plays += 1 }, saves = { saves += 1 })
        composeRule.onNodeWithTag(ViewerTags.SAVE).performClick()
        assertEquals(1, saves)
        assertEquals(0, plays)
    }

    @Test
    fun closeStaysWhenTheChromeHides() {
        val controller = show(image())
        controller.onIntent(ViewerIntent.ToggleChrome)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ViewerTags.CLOSE).assertIsDisplayed()
        composeRule.onNodeWithTag(ViewerTags.SAVE).assertDoesNotExist()
    }

    private fun show(
        file: ViewerFile,
        plays: () -> Unit = {},
        saves: () -> Unit = {},
    ): MediaViewerController {
        val controller =
            MediaViewerController(
                files = listOf(file),
                initialLoads = mapOf(file.key to PageLoad(phase = ViewerLoad.Ready)),
            )
        composeRule.setContent {
            val state by controller.state.collectAsState()
            OrbinTheme {
                CompositionLocalProvider(
                    LocalViewerFrames provides
                        ViewerFrames { _, _, _, _ ->
                            Box(Modifier.fillMaxSize())
                        },
                ) {
                    MediaViewerScreen(
                        files = controller.files,
                        state = state,
                        onIntent = controller::onIntent,
                        actions =
                            ViewerActions(
                                onPlay = { plays() },
                                onSave = { saves() },
                            ),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        return controller
    }

    /** Starts the page loading, with a frame that calls [frame] with its ready and failed callbacks. */
    private fun showLoading(
        file: ViewerFile,
        plays: () -> Unit = {},
        frame: (() -> Unit, (Boolean) -> Unit) -> Unit,
    ): MediaViewerController {
        val controller = MediaViewerController(files = listOf(file))
        composeRule.setContent {
            val state by controller.state.collectAsState()
            OrbinTheme {
                CompositionLocalProvider(
                    LocalViewerFrames provides
                        ViewerFrames { _, _, onReady, onFailed ->
                            LaunchedEffect(Unit) { frame(onReady, onFailed) }
                            Box(Modifier.fillMaxSize())
                        },
                ) {
                    MediaViewerScreen(
                        files = controller.files,
                        state = state,
                        onIntent = controller::onIntent,
                        actions = ViewerActions(onPlay = { plays() }),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        return controller
    }

    private fun showController(controller: MediaViewerController) {
        composeRule.setContent {
            val state by controller.state.collectAsState()
            OrbinTheme {
                CompositionLocalProvider(
                    LocalViewerFrames provides
                        ViewerFrames { _, _, _, _ ->
                            Box(Modifier.fillMaxSize())
                        },
                ) {
                    MediaViewerScreen(
                        files = controller.files,
                        state = state,
                        onIntent = controller::onIntent,
                        actions = ViewerActions(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }
}

private fun phaseOf(
    controller: MediaViewerController,
    key: String,
): ViewerLoad {
    val state = controller.state.value
    return state.pageLoad(key).phase
}

private const val LONG_NAME = "evening-board-capture-very-long-file-name-that-must-not-cover-the-count.jpg"

private fun image() = sample(ViewerKind.Image)

private fun video() = sample(ViewerKind.Video)

private fun sample(kind: ViewerKind) =
    ViewerFile(
        key = "a",
        name = "evening-board-capture.jpg",
        url = "https://example.com/evening-board-capture.jpg",
        still = "https://example.com/evening-board-capture.jpg",
        width = 800,
        height = 600,
        sizeBytes = 2048,
        kind = kind,
        spoiler = false,
    )
