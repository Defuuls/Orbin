package com.orbin.ui

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import coil3.ColorImage
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import com.orbin.ui.media.CoilMediaRenderer
import com.orbin.ui.media.LocalCoilImageLoader
import com.orbin.ui.media.MediaImage
import com.orbin.ui.media.MediaKind
import com.orbin.ui.media.MediaTags
import com.orbin.ui.media.MediaVisual
import com.orbin.ui.post.PostCard
import com.orbin.ui.post.PostRow
import com.orbin.ui.post.PostSummary
import com.orbin.ui.post.PostTags
import com.orbin.ui.post.ReplyRow
import com.orbin.ui.post.ReplySummary
import com.orbin.ui.post.ReplyTags
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.OrbinMetrics
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-mdpi")
class MediaImageRequestTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun spoilerIssuesExactlyOneNetworkFetchAfterTap() {
        val fetches = AtomicInteger(0)
        var revealed by mutableStateOf(false)
        val loader = countingLoader { fetches.incrementAndGet() }
        val media =
            MediaVisual(
                width = 16,
                height = 9,
                kind = MediaKind.Still,
                spoiler = true,
                description = "hidden",
                model = BytesKey(NETWORK_MODEL),
            )
        composeRule.setContent {
            CompositionLocalProvider(LocalCoilImageLoader provides loader) {
                OrbinTheme {
                    MediaImage(
                        media = media,
                        revealed = revealed,
                        onReveal = { revealed = true },
                        onRetry = {},
                        modifier = Modifier.width(OrbinMetrics.LIST_THUMB_SIZE.dp),
                        renderer = CoilMediaRenderer,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, fetches.get())
        composeRule.onAllNodesWithTag(MediaTags.REQUEST, useUnmergedTree = true).assertCountEquals(0)
        composeRule
            .onNodeWithTag(MediaTags.SPOILER, useUnmergedTree = true)
            .assert(hasContentDescription("Spoiler") and hasClickAction())
        val spoiler = composeRule.onNodeWithTag(MediaTags.SPOILER).fetchSemanticsNode()
        assertEquals("reveal", spoiler.config[SemanticsActions.OnClick].label)
        composeRule.onNodeWithTag(MediaTags.SPOILER).performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 5_000) { fetches.get() == 1 }
        composeRule.waitForIdle()
        Thread.sleep(LATE_FETCH_WINDOW)
        composeRule.waitForIdle()
        assertEquals(1, fetches.get())
    }

    private fun countingLoader(onFetch: () -> Unit): ImageLoader {
        val context = RuntimeEnvironment.getApplication()
        return ImageLoader
            .Builder(context)
            .components { add(CountingFetchers(onFetch)) }
            .build()
    }
}

private class CountingFetchers(
    private val onFetch: () -> Unit,
) : Fetcher.Factory<BytesKey> {
    override fun create(
        data: BytesKey,
        options: Options,
        imageLoader: ImageLoader,
    ): Fetcher =
        Fetcher {
            onFetch()
            ImageFetchResult(
                image = ColorImage(Color.Magenta.toArgb(), width = 8, height = 8),
                isSampled = false,
                dataSource = DataSource.NETWORK,
            )
        }
}

private data class BytesKey(
    val url: String,
)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h2000dp-mdpi")
class TouchBoundsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun listThumbnailIs64SquareForWideAndTallSources() {
        composeRule.setContent {
            OrbinTheme {
                androidx.compose.foundation.layout.Column {
                    PostRow(
                        post = sample(WIDE),
                        mediaRevealed = true,
                        onClick = {},
                        onRevealMedia = {},
                        onRetryMedia = {},
                    )
                    PostRow(
                        post = sample(TALL),
                        mediaRevealed = true,
                        onClick = {},
                        onRevealMedia = {},
                        onRetryMedia = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(64, OrbinMetrics.LIST_THUMB_SIZE)
        assertEquals(4, OrbinMetrics.LIST_THUMB_RADIUS)
        val thumbs = composeRule.onAllNodesWithTag(PostTags.THUMB, useUnmergedTree = true)
        thumbs[0].assertTouchWidthIsEqualTo(64.dp)
        thumbs[0].assertTouchHeightIsEqualTo(64.dp)
        thumbs[1].assertTouchWidthIsEqualTo(64.dp)
        thumbs[1].assertTouchHeightIsEqualTo(64.dp)
        val row = composeRule.onAllNodesWithTag(PostTags.ROW)[0].getUnclippedBoundsInRoot()
        assertTrue(row.right - row.left >= OrbinMetrics.TOUCH_ANDROID.dp)
        assertTrue(row.bottom - row.top >= OrbinMetrics.TOUCH_ANDROID.dp)
    }

    @Test
    fun aScreenThatProvidesNoRendererStillLoadsRealImages() {
        val fetches = AtomicInteger(0)
        val loader =
            ImageLoader
                .Builder(RuntimeEnvironment.getApplication())
                .components { add(CountingFetchers { fetches.incrementAndGet() }) }
                .build()
        composeRule.setContent {
            CompositionLocalProvider(LocalCoilImageLoader provides loader) {
                OrbinTheme {
                    PostRow(
                        post = sample(WIDE.copy(model = BytesKey(NETWORK_MODEL))),
                        mediaRevealed = true,
                        onClick = {},
                        onRevealMedia = {},
                        onRetryMedia = {},
                    )
                }
            }
        }
        composeRule.waitUntil(5_000) { fetches.get() > 0 }
    }

    @Test
    fun spoilerThumbnailKeepsTheSquareAndDoesNotFetch() {
        var fetches by mutableIntStateOf(0)
        composeRule.setContent {
            CompositionLocalProvider(LocalCoilImageLoader provides networkLoader { fetches += 1 }) {
                OrbinTheme {
                    PostRow(
                        post = sample(WIDE.copy(spoiler = true, model = NETWORK_MODEL)),
                        mediaRevealed = false,
                        onClick = {},
                        onRevealMedia = {},
                        onRetryMedia = {},
                        renderer = CoilMediaRenderer,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, fetches)
        composeRule
            .onNodeWithTag(PostTags.THUMB, useUnmergedTree = true)
            .assertTouchWidthIsEqualTo(64.dp)
            .assertTouchHeightIsEqualTo(64.dp)
    }

    @Test
    fun rowAndCardTouchTargetsMeetThePlatformMinimum() {
        composeRule.setContent {
            OrbinTheme {
                PostCard(
                    post = sample(WIDE),
                    mediaRevealed = true,
                    onClick = {},
                    onRevealMedia = {},
                    onRetryMedia = {},
                )
            }
        }
        val card = composeRule.onNodeWithTag(PostTags.CARD).getUnclippedBoundsInRoot()
        assertTrue(card.right - card.left >= OrbinMetrics.TOUCH_ANDROID.dp)
        assertTrue(card.bottom - card.top >= OrbinMetrics.TOUCH_ANDROID.dp)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS")
class ReplyRowLabelTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun newLabelIsVisibleAndAnnounced() {
        composeRule.setContent {
            OrbinTheme {
                ReplyRow(
                    ReplySummary(
                        author = "anon",
                        body = "hello",
                        time = "1h",
                        depth = 1,
                        originalPoster = true,
                        fresh = true,
                    ),
                )
            }
        }
        composeRule.onNodeWithText("NEW").assertIsDisplayed()
        composeRule.onNodeWithText("OP").assertIsDisplayed()
        composeRule.onNodeWithTag(ReplyTags.FRESH, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNode(hasContentDescription("New reply"), useUnmergedTree = true).assertIsDisplayed()
    }
}

private fun networkLoader(onFetch: () -> Unit): ImageLoader {
    val context = RuntimeEnvironment.getApplication()
    return ImageLoader
        .Builder(context)
        .components {
            add(
                Fetcher.Factory<String> { _, _, _ ->
                    Fetcher {
                        onFetch()
                        ImageFetchResult(
                            image = ColorImage(Color.Magenta.toArgb(), width = 4, height = 4),
                            isSampled = false,
                            dataSource = DataSource.NETWORK,
                        )
                    }
                },
            )
        }.build()
}

private fun sample(media: MediaVisual) =
    PostSummary(
        title = "Title",
        board = "g",
        replies = 3,
        time = "02:14",
        media = media,
    )

private val WIDE =
    MediaVisual(width = 1600, height = 400, kind = MediaKind.Still, spoiler = false, description = "wide")
private val TALL =
    MediaVisual(width = 400, height = 1600, kind = MediaKind.Still, spoiler = false, description = "tall")
private const val NETWORK_MODEL = "https://files.example/spoiler.jpg"
private const val LATE_FETCH_WINDOW = 300L
