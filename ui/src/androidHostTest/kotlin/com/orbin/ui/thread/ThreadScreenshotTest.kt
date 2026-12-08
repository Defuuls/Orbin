package com.orbin.ui.thread

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.thread.ThreadAction
import com.orbin.presentation.thread.ThreadContent
import com.orbin.presentation.thread.ThreadMedia
import com.orbin.presentation.thread.ThreadMediaKind
import com.orbin.presentation.thread.ThreadPost
import com.orbin.presentation.thread.ThreadRun
import com.orbin.presentation.thread.ThreadStyle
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

/** The Thread screen in dark, AMOLED, and light, plus the largest font scale. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h840dp-mdpi")
class ThreadScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun dark() = capture("dark", AppearancePreference.Dark, scale = 1f, content = fixture())

    @Test fun amoled() = capture("amoled", AppearancePreference.Amoled, scale = 1f, content = fixture())

    @Test fun light() = capture("light", AppearancePreference.Light, scale = 1f, content = fixture())

    @Test
    @Config(sdk = [35], qualifiers = "en-rUS-w390dp-h1200dp-mdpi")
    fun darkLargestFont() =
        capture("dark_large", AppearancePreference.Dark, scale = 2f, content = fixture().copy(highlightId = null))

    @Test
    fun firstVisitLight() = capture("first_visit_light", AppearancePreference.Light, scale = 1f, content = firstVisit())

    @Test
    fun firstVisitDark() = capture("first_visit_dark", AppearancePreference.Dark, scale = 1f, content = firstVisit())

    private fun capture(
        name: String,
        preference: AppearancePreference,
        scale: Float,
        content: ThreadContent,
        width: Int = SCREEN,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = preference, textScale = scale) {
                    ThreadScreen(
                        state = ScreenState.Content(content),
                        onIntent = {},
                        modifier = Modifier.width(width.dp),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/thread_$name.png")
    }
}

private fun fixture(): ThreadContent =
    ThreadContent(
        title = "A long thread title that wraps at the largest font",
        board = "g",
        posts =
            listOf(
                ThreadPost(
                    id = 1,
                    opening = true,
                    author = "op",
                    time = "1970-01-01 00:00",
                    depth = 0,
                    originalPoster = true,
                    fresh = false,
                    collapsed = false,
                    hiddenChildren = 0,
                    body = listOf(ThreadRun.Words("Opening post with a wide picture.", ThreadStyle.Plain)),
                    plain = "Opening post with a wide picture.",
                    media = listOf(media(index = 0, spoiler = false)),
                    actions = listOf(ThreadAction.Watch, ThreadAction.Save),
                ),
                ThreadPost(
                    id = 2,
                    opening = false,
                    author = "reader",
                    time = "1970-01-01 00:05",
                    depth = 1,
                    originalPoster = false,
                    fresh = true,
                    collapsed = false,
                    hiddenChildren = 0,
                    body =
                        listOf(
                            ThreadRun.Quote(postId = 1, label = ">>1", reachable = true),
                            ThreadRun.Break,
                            ThreadRun.Words("> greentext stays green", ThreadStyle.Green),
                            ThreadRun.Break,
                            ThreadRun.Words("See ", ThreadStyle.Plain),
                            ThreadRun.Web(url = "https://example.test/kettles", label = "https://example.test/kettles"),
                        ),
                    plain = ">>1 greentext",
                    media = listOf(media(index = 1, spoiler = true)),
                    actions = listOf(ThreadAction.Collapse, ThreadAction.CopyText),
                ),
                reply(id = 3, depth = 2, fresh = false, text = "One level deeper."),
                reply(id = 4, depth = 6, fresh = false, text = "Still on the fourth rail.", parentId = 2),
            ),
        newCount = 1,
        highlightId = 2,
        search = "",
        textSelect = false,
        saved = true,
        watched = false,
        fromSavedCopy = false,
        refreshError = null,
        effect = null,
    )

private fun rtlFixture(): ThreadContent {
    val base = fixture()
    val arabic = reply(id = 6, depth = 1, fresh = false, text = ARABIC_POST).copy(author = ARABIC_AUTHOR)
    val hebrew =
        reply(id = 5, depth = 1, fresh = false, text = HEBREW_LEAD).copy(
            author = HEBREW_AUTHOR,
            body =
                listOf(
                    ThreadRun.Words("$HEBREW_LEAD ", ThreadStyle.Plain),
                    ThreadRun.Quote(postId = 1, label = ">>1", reachable = true),
                    ThreadRun.Words(" ", ThreadStyle.Plain),
                    ThreadRun.Web(url = HEBREW_URL, label = HEBREW_URL),
                ),
            plain = "$HEBREW_LEAD >>1 $HEBREW_URL",
        )
    return base.copy(posts = listOf(base.posts.first(), arabic, hebrew) + base.posts.drop(1))
}

private const val ARABIC_POST = "هذا المنشور بالعربية."
private const val ARABIC_AUTHOR = "قارئ"
private const val HEBREW_LEAD = "שלום"
private const val HEBREW_AUTHOR = "קורא"
private const val HEBREW_URL = "https://example.test/ivrit"
private const val LTR_ISOLATE = "\u2066"
private const val POP_ISOLATE = "\u2069"

private fun firstVisit(): ThreadContent =
    fixture().copy(
        posts = fixture().posts.map { it.copy(fresh = false) },
        newCount = 0,
        highlightId = null,
    )

private fun deep(): ThreadContent =
    ThreadContent(
        title = "Deep",
        board = "g",
        posts =
            listOf(
                reply(id = 1, depth = 0, fresh = false, text = "Opening.", opening = true),
                reply(id = 2, depth = 1, fresh = false, text = "Level one."),
                reply(id = 3, depth = 2, fresh = false, text = "Level two."),
                reply(id = 4, depth = 3, fresh = false, text = "Level three."),
                reply(id = 5, depth = 4, fresh = false, text = "Level four."),
                reply(id = 20, depth = 20, fresh = false, text = "Level twenty.", parentId = 19),
            ),
        newCount = 0,
        highlightId = null,
        search = "",
        textSelect = false,
        saved = false,
        watched = false,
        fromSavedCopy = false,
        refreshError = null,
        effect = null,
    )

private fun reply(
    id: Long,
    depth: Int,
    fresh: Boolean,
    text: String,
    parentId: Long? = null,
    opening: Boolean = false,
): ThreadPost =
    ThreadPost(
        id = id,
        opening = opening,
        author = if (opening) "op" else "reader",
        time = "1970-01-01 00:05",
        depth = depth,
        originalPoster = opening,
        fresh = fresh,
        parentId = parentId,
        collapsed = false,
        hiddenChildren = 0,
        body = listOf(ThreadRun.Words(text, ThreadStyle.Plain)),
        plain = text,
        media = emptyList(),
        actions = listOf(ThreadAction.Collapse),
    )

private fun media(
    index: Int,
    spoiler: Boolean,
): ThreadMedia =
    ThreadMedia(
        viewerIndex = index,
        width = 64,
        height = 64,
        kind = if (spoiler) ThreadMediaKind.Still else ThreadMediaKind.Video,
        spoiler = spoiler,
        revealed = false,
        description = "file",
        url = "https://example.test/$index",
    )

private const val SCREEN = 390

/** Dark, default font. Tall enough for the Latin, Arabic, and Hebrew posts. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h1100dp-mdpi")
class ThreadRtlScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun darkRtl() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark, textScale = 1f) {
                    ThreadScreen(
                        state = ScreenState.Content(rtlFixture()),
                        onIntent = {},
                        modifier = Modifier.width(SCREEN.dp),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/thread_dark_rtl.png")
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        val rail = composeRule.onNodeWithTag(ThreadTags.rail(2)).getUnclippedBoundsInRoot()
        val edge = composeRule.onNodeWithTag(ThreadTags.fresh(2)).getUnclippedBoundsInRoot()
        assertTrue(rail.left > root.right / 2, "the rail belongs on the right: $rail in $root")
        assertTrue(edge.left > root.right / 2, "the new-reply edge belongs on the right: $edge in $root")
        assertSubjectUsesContentDirection()
        assertUserText("op", count = 1)
        assertUserText(HEBREW_AUTHOR, count = 1)
        assertUserText(ARABIC_AUTHOR, count = 1)
        assertUserText("Opening post with a wide picture.", count = 1, direction = TextDirection.Ltr)
        assertUserText("> greentext stays green", count = 1, direction = TextDirection.Ltr)
        assertUserText(ARABIC_POST, count = 1, direction = TextDirection.Rtl)
        assertUserText(HEBREW_LEAD, count = 1, substring = true, direction = TextDirection.Rtl)
        assertBodyAlignsWithTheTitle()
        assertEquals(ResolvedTextDirection.Ltr, paragraphDirection("> greentext stays green"))
        assertEquals(ResolvedTextDirection.Ltr, paragraphDirection("Opening post with a wide picture."))
        assertEquals(ResolvedTextDirection.Rtl, paragraphDirection(ARABIC_POST))
        assertEquals(ResolvedTextDirection.Rtl, paragraphDirection(HEBREW_LEAD, substring = true))
        assertClocksReadDateThenTime()
        assertIsolated(">>1", count = 2)
        assertIsolated("https://example.test/kettles", count = 1)
        assertIsolated(HEBREW_URL, count = 1)
        val search = layouts(composeRule.onNodeWithTag(ThreadTags.SEARCH)).single().layoutInput.style
        assertEquals(TextDirection.Content, search.textDirection)
        assertEquals(TextAlign.Start, search.textAlign)
    }

    private fun assertSubjectUsesContentDirection() {
        val nodes = composeRule.onAllNodesWithText("A long thread title", substring = true)
        nodes.assertCountEquals(2)
        val content =
            (0 until 2).count { index ->
                layouts(nodes[index])
                    .single()
                    .layoutInput.style.textDirection == TextDirection.Content
            }
        assertEquals(1, content)
    }

    private fun assertUserText(
        text: String,
        count: Int,
        substring: Boolean = false,
        direction: TextDirection = TextDirection.Content,
    ) {
        val nodes = composeRule.onAllNodesWithText(text, substring = substring)
        nodes.assertCountEquals(count)
        repeat(count) { index ->
            val style = layouts(nodes[index]).single().layoutInput.style
            assertEquals(direction, style.textDirection, text)
            assertEquals(TextAlign.Start, style.textAlign, text)
        }
    }

    private fun assertBodyAlignsWithTheTitle() {
        val title = glyphLeft("A long thread title", substring = true, lowest = true)
        val body = glyphLeft("Opening post with a wide picture.")
        val quote = glyphLeft(">>1", substring = true, without = HEBREW_LEAD)
        assertTrue(
            kotlin.math.abs(title - body) <= 2f,
            "English body left $body did not meet the title left $title",
        )
        assertTrue(
            kotlin.math.abs(quote - body) <= 2f,
            "quote left $quote did not meet the body left $body",
        )
        val opening = layouts(composeRule.onNodeWithText("Opening post with a wide picture.")).single()
        assertTrue(opening.getLineLeft(0) <= 2f, "English line started at ${opening.getLineLeft(0)}")
        val arabicNode = composeRule.onNodeWithText(ARABIC_POST)
        val arabicBounds = arabicNode.getUnclippedBoundsInRoot()
        val arabic = layouts(arabicNode).single()
        val glyphRight = arabicBounds.left.value + arabic.getLineRight(0)
        val contentRight =
            composeRule
                .onNodeWithTag(ThreadTags.post(6))
                .getUnclippedBoundsInRoot()
                .right.value - 28f
        assertTrue(
            arabicBounds.left.value <= 14f && kotlin.math.abs(glyphRight - contentRight) <= 2f,
            "Arabic runs ${arabicBounds.left.value} to $glyphRight, not the content edge $contentRight",
        )
    }

    private fun glyphLeft(
        text: String,
        substring: Boolean = false,
        lowest: Boolean = false,
        without: String? = null,
    ): Float {
        val nodes = composeRule.onAllNodesWithText(text, substring = substring)
        var chosen = 0
        if (lowest || without != null) {
            var bestTop = if (lowest) -1f else Float.MAX_VALUE
            val count = if (lowest) 2 else nodes.fetchSemanticsNodes().size
            repeat(count) { index ->
                val nodeText =
                    nodes[index]
                        .fetchSemanticsNode()
                        .config[androidx.compose.ui.semantics.SemanticsProperties.Text]
                        .single()
                        .text
                if (without != null && nodeText.contains(without)) return@repeat
                val top = nodes[index].getUnclippedBoundsInRoot().top.value
                if (lowest && top > bestTop) {
                    bestTop = top
                    chosen = index
                }
                if (!lowest) {
                    chosen = index
                    return@glyphLeft edgesOf(nodes[chosen])
                }
            }
        }
        return edgesOf(nodes[chosen])
    }

    private fun edgesOf(node: androidx.compose.ui.test.SemanticsNodeInteraction): Float {
        val bounds = node.getUnclippedBoundsInRoot()
        return bounds.left.value + layouts(node).single().getLineLeft(0)
    }

    private fun assertClocksReadDateThenTime() {
        val clocks = composeRule.onAllNodesWithText("1970-01-01", substring = true)
        clocks.assertCountEquals(rtlFixture().posts.size)
        repeat(rtlFixture().posts.size) { index ->
            val text =
                clocks[index]
                    .fetchSemanticsNode()
                    .config[SemanticsProperties.Text]
                    .single()
                    .text
            val body = text.removeSurrounding(LTR_ISOLATE, POP_ISOLATE)
            assertEquals("$LTR_ISOLATE$body$POP_ISOLATE", text)
            assertTrue(body.indexOf("1970-01-01") < body.indexOf("00:"), body)
        }
    }

    private fun assertIsolated(
        label: String,
        count: Int,
    ) {
        val nodes = composeRule.onAllNodesWithText(label, substring = true)
        nodes.assertCountEquals(count)
        repeat(count) { index ->
            val text =
                nodes[index]
                    .fetchSemanticsNode()
                    .config[SemanticsProperties.Text]
                    .single()
                    .text
            assertTrue(text.contains("$LTR_ISOLATE$label$POP_ISOLATE"), text)
        }
    }

    private fun paragraphDirection(
        text: String,
        substring: Boolean = false,
    ): ResolvedTextDirection =
        layouts(composeRule.onNodeWithText(text, substring = substring)).single().getParagraphDirection(0)

    private fun layouts(node: androidx.compose.ui.test.SemanticsNodeInteraction): List<TextLayoutResult> {
        val results = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results
    }

    @Test
    fun aQuoteLineSharesTheHebrewRightEdge() {
        val hebrew = "שלום עולם"
        val post =
            reply(id = 7, depth = 1, fresh = false, text = hebrew).copy(
                body =
                    listOf(
                        ThreadRun.Quote(postId = 1, label = ">>1", reachable = true),
                        ThreadRun.Break,
                        ThreadRun.Words(hebrew, ThreadStyle.Plain),
                    ),
                plain = ">>1 $hebrew",
            )
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark, textScale = 1f) {
                    ThreadScreen(
                        state =
                            ScreenState.Content(
                                rtlFixture().copy(posts = listOf(post), newCount = 0, highlightId = null),
                            ),
                        onIntent = {},
                        modifier = Modifier.width(SCREEN.dp),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val quote = glyphRight(">>1", substring = true)
        val line = glyphRight(hebrew)
        assertTrue(
            kotlin.math.abs(quote - line) <= 2f,
            "quote right $quote and Hebrew right $line are not the same edge",
        )
    }

    private fun glyphRight(
        text: String,
        substring: Boolean = false,
    ): Float {
        val node = composeRule.onNodeWithText(text, substring = substring)
        val bounds = node.getUnclippedBoundsInRoot()
        return bounds.left.value + layouts(node).single().getLineRight(0)
    }
}

/** 320 dp at 2×. The window is only tall enough for the six posts, not a short list inside a tall bitmap. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w320dp-h1280dp-mdpi")
class ThreadDepthScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun depth20() {
        show()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/thread_depth20.png")
    }

    @Test
    fun everyPostHoldsItsLastLineAndRailsMeetTheNextRow() {
        show()
        val posts = deep().posts
        posts.forEach { post ->
            val row = composeRule.onNodeWithTag(ThreadTags.post(post.id)).getUnclippedBoundsInRoot()
            val last = lastContent(post)
            assertTrue(
                row.bottom >= last,
                "post ${post.id} ends at ${row.bottom}, above its content at $last",
            )
        }
        posts.zipWithNext().forEach { (post, next) ->
            if (post.depth == 0) return@forEach
            val rail = composeRule.onNodeWithTag(ThreadTags.rail(post.id)).getUnclippedBoundsInRoot()
            val nextRow = composeRule.onNodeWithTag(ThreadTags.post(next.id)).getUnclippedBoundsInRoot()
            val gap = nextRow.top - rail.bottom
            assertTrue(gap <= 0.5.dp && gap >= 0.dp, "rail ${post.id} leaves a gap of $gap before the next row")
        }
        val tail = posts.last()
        val tailRail = composeRule.onNodeWithTag(ThreadTags.rail(tail.id)).getUnclippedBoundsInRoot()
        val tailRow = composeRule.onNodeWithTag(ThreadTags.post(tail.id)).getUnclippedBoundsInRoot()
        val tailGap = tailRow.bottom - tailRail.bottom
        assertTrue(tailGap <= 0.5.dp && tailGap >= 0.dp, "the last rail stops $tailGap short of its row")
    }

    private fun show() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                OrbinTheme(preference = AppearancePreference.Dark, textScale = 2f) {
                    ThreadScreen(
                        state = ScreenState.Content(deep()),
                        onIntent = {},
                        modifier = Modifier.width(320.dp),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun lastContent(post: ThreadPost): androidx.compose.ui.unit.Dp {
        val text = composeRule.onNodeWithText(post.plain).getUnclippedBoundsInRoot().bottom
        val action =
            post.actions.lastOrNull()?.let { mark ->
                composeRule.onNodeWithTag(ThreadTags.action(post.id, mark.name)).getUnclippedBoundsInRoot().bottom
            }
        return if (action != null && action > text) action else text
    }
}
