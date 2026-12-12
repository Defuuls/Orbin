package com.orbin.ui.immersive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.presentation.feed.FeedAge
import com.orbin.presentation.feed.FeedContent
import com.orbin.presentation.feed.FeedHeading
import com.orbin.presentation.feed.FeedIntent
import com.orbin.presentation.feed.FeedMedia
import com.orbin.presentation.feed.FeedMediaKind
import com.orbin.presentation.feed.FeedPost
import com.orbin.presentation.immersive.IMMERSIVE_PHONE_COLUMN_DP
import com.orbin.presentation.immersive.ImmersiveContent
import com.orbin.presentation.immersive.ImmersiveDecode
import com.orbin.presentation.immersive.ImmersiveIntent
import com.orbin.presentation.immersive.ImmersivePlayback
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.feed.FeedScreen
import com.orbin.ui.media.MediaRenderer
import com.orbin.ui.media.MediaTags
import com.orbin.ui.theme.OrbinTheme
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h1400dp-mdpi")
class ImmersiveChromeTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun aSpoilerStaysCoveredAndDoesNotRequestBytes() {
        val intents = mutableListOf<ImmersiveIntent>()
        show(content(files = listOf(file("secret", spoiler = true))), intents)
        composeRule.onNodeWithTag(ImmersiveTags.SPOILER, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onAllNodesWithTag(MediaTags.REQUEST, useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithText("reveal").performClick()
        assertTrue(intents.contains(ImmersiveIntent.Reveal("secret")))
    }

    @Test
    fun anImageRequestsOnlyTheListedFileAndTheOverlayNamesTheThread() {
        val post = sample(listOf(file("still"), file("next")))
        show(
            content(
                posts = listOf(post),
                decode = listOf(ImmersiveDecode(post.id, "still", "https://example.test/still")),
            ),
        )
        composeRule.onNodeWithText("Subject 1").assertIsDisplayed()
        composeRule.onNodeWithTag(ImmersiveTags.PROGRESS).assertIsDisplayed()
        composeRule.onNodeWithTag(ImmersiveTags.segment(0)).assertIsDisplayed()
        composeRule.onAllNodesWithTag(MediaTags.REQUEST, useUnmergedTree = true).assertCountEquals(1)
        composeRule.onNodeWithTag(ImmersiveTags.COLUMN).assertWidthIsEqualTo(390.dp)
    }

    @Test
    fun aTextThreadIsAFullScreenCard() {
        show(content(posts = listOf(sample(emptyList(), body = "Just words"))))
        composeRule.onNodeWithTag(ImmersiveTags.TEXT, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Just words", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onAllNodesWithTag(MediaTags.REQUEST, useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithTag(ImmersiveTags.PROGRESS).assertCountEquals(0)
        val close = composeRule.onNodeWithTag(ImmersiveTags.CLOSE).getUnclippedBoundsInRoot()
        val card = composeRule.onNodeWithTag(ImmersiveTags.TEXT, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(card.top >= close.bottom)
    }

    @Test
    fun autoAdvanceStaysOnOneLine() {
        show(content(files = listOf(file("clip", FeedMediaKind.Video))))
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText("Auto-advance").performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
            it(layouts)
        }
        assertEquals(1, layouts.single().lineCount)
    }

    @Test
    fun theDarkSpoilerIconIsDrawn() {
        show(content(files = listOf(file("secret", spoiler = true))))
        composeRule.onNodeWithTag(ImmersiveTags.SPOILER_ICON, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun buttonsSendThePagerIntents() {
        val intents = mutableListOf<ImmersiveIntent>()
        show(content(files = listOf(file("clip", FeedMediaKind.Video))), intents)
        composeRule.onNodeWithTag(ImmersiveTags.action("next-thread")).performClick()
        composeRule.onNodeWithTag(ImmersiveTags.action("pause")).performClick()
        composeRule.onNodeWithTag(ImmersiveTags.action("mute")).performClick()
        composeRule.onNodeWithTag(ImmersiveTags.CLOSE).performClick()
        assertTrue(intents.contains(ImmersiveIntent.NextThread))
        assertTrue(intents.contains(ImmersiveIntent.TogglePause))
        assertTrue(intents.contains(ImmersiveIntent.ToggleMute))
        assertTrue(intents.contains(ImmersiveIntent.Close))
    }

    @Test
    fun anActiveVideoContractComposesThePlayerSlot() {
        val post = sample(listOf(file("clip", FeedMediaKind.Video)))
        var played = false
        show(
            content(
                posts = listOf(post),
                playback =
                    ImmersivePlayback(
                        active = true,
                        fileId = "clip",
                        sourceUrl = "https://example.test/clip",
                    ),
                decode = listOf(ImmersiveDecode(post.id, "clip", "https://example.test/clip-thumb")),
            ),
            player = { played = true },
        )
        composeRule.onNodeWithTag(ImmersiveTags.PLAY, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag(ImmersiveTags.PLAYING, useUnmergedTree = true).assertIsDisplayed()
        assertTrue(played)
    }

    @Test
    fun theLayoutSheetOffersImmersiveOnlyWhenAsked() {
        val intents = mutableListOf<FeedIntent>()
        composeRule.setContent {
            OrbinTheme(immersive = true) {
                FeedScreen(
                    state = ScreenState.Content(FeedContent(heading = FeedHeading.Home, layoutSheet = true)),
                    onIntent = { intents += it },
                    showImmersive = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.onNodeWithText("Immersive").performClick()
        assertEquals(FeedIntent.OpenImmersive, intents.single())
    }

    @Test
    fun recordedGoldensKeepTheReservedNames() {
        val folder = File("src/androidHostTest/screenshots")
        IMMERSIVE_GOLDEN_NAMES.forEach { name ->
            assertTrue(File(folder, name).isFile, name)
        }
    }

    private fun show(
        content: ImmersiveContent,
        intents: MutableList<ImmersiveIntent> = mutableListOf(),
        player: @Composable (ImmersivePlayback) -> Unit = {},
    ) {
        composeRule.setContent {
            OrbinTheme(immersive = true) {
                ImmersiveScreen(
                    state = ScreenState.Content(content),
                    onIntent = { intents += it },
                    modifier = Modifier.fillMaxSize(),
                    renderer = countingRenderer(),
                    player = player,
                )
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w1024dp-h800dp-mdpi")
class ImmersiveWideTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun aWideWindowKeepsAPhoneColumnAndShowsReplies() {
        val post = sample(listOf(file("still")), body = "Body copy")
        val shown =
            content(
                posts = listOf(post),
                decode = listOf(ImmersiveDecode(post.id, "still", "https://example.test/still")),
                repliesOpen = true,
            )
        composeRule.setContent {
            OrbinTheme(immersive = true) {
                ImmersiveScreen(
                    state = ScreenState.Content(shown),
                    onIntent = {},
                    modifier = Modifier.width(1024.dp).height(800.dp),
                )
            }
        }
        composeRule.onNodeWithTag(ImmersiveTags.COLUMN).assertWidthIsEqualTo(IMMERSIVE_PHONE_COLUMN_DP.dp)
        composeRule.onNodeWithTag(ImmersiveTags.REPLIES).assertIsDisplayed()
        composeRule.onNodeWithText("Body copy").assertIsDisplayed()
    }
}

@Composable
private fun countingRenderer(): MediaRenderer =
    MediaRenderer { _, _ ->
        Box(Modifier.fillMaxSize())
    }

private fun content(
    files: List<FeedMedia> = emptyList(),
    posts: List<FeedPost>? = null,
    decode: List<ImmersiveDecode> = emptyList(),
    playback: ImmersivePlayback = ImmersivePlayback(),
    repliesOpen: Boolean = false,
): ImmersiveContent {
    val rows = posts ?: listOf(sample(files))
    return ImmersiveContent(
        posts = rows.toPersistentList(),
        decode = decode,
        playback = playback,
        repliesOpen = repliesOpen,
    )
}

private fun sample(
    files: List<FeedMedia>,
    body: String = "",
): FeedPost =
    FeedPost(
        key = ThreadKey(ProviderId("alpha"), BoardId("g"), ThreadId(1)),
        title = "Subject 1",
        board = "/g/",
        replies = 4,
        images = files.size,
        age = FeedAge.Hours,
        ageCount = 1,
        media = files.firstOrNull(),
        saved = false,
        watched = false,
        unread = 0,
        files = files.toPersistentList(),
        body = body,
        previews = persistentListOf("a reply"),
    )

private fun file(
    id: String,
    kind: FeedMediaKind = FeedMediaKind.Still,
    spoiler: Boolean = false,
): FeedMedia =
    FeedMedia(
        id = id,
        fileName = id,
        extension = "jpg",
        kind = kind,
        spoiler = spoiler,
        width = 16,
        height = 9,
        thumbnailUrl = "https://example.test/$id-thumb",
        sourceUrl = "https://example.test/$id",
        description = id,
    )

/** Goldens [ImmersiveScreenshotTest] records. */
internal val IMMERSIVE_GOLDEN_NAMES =
    listOf(
        "immersive_image_dark_600.png",
        "immersive_image_light_600.png",
        "immersive_image_amoled_600.png",
        "immersive_spoiler_dark_600.png",
        "immersive_text_dark_600.png",
        "immersive_video_still_dark_600.png",
        "immersive_overlay_hidden_dark_600.png",
        "immersive_replies_dark_1024.png",
        "immersive_rtl_840.png",
        "immersive_large_600.png",
    )
