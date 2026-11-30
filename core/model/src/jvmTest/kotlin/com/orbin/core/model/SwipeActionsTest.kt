package com.orbin.core.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeActionsTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun defaultsKeepTodaysSwipesOnBothPlatforms() {
        val defaults = SwipeSettings.Default
        assertEquals(EdgeSwipeSet.PostDefault, defaults.posts.edge)
        assertEquals(EdgeSwipeSet.ReplyDefault, defaults.replies.edge)
        // The untouched four-slot default migrates to exactly the edge post default.
        assertEquals(EdgeSwipeSet.PostDefault, ApolloSwipeConfig().toEdgeSwipeSet())
        // Android today: only swipe-to-hide on posts, no sequential actions anywhere.
        assertTrue(defaults.swipeToHidePosts)
        assertFalse(defaults.posts.sequential.enabled)
        assertFalse(defaults.replies.sequential.enabled)
        assertFalse(defaults.posts.sequential.vibrate)
        assertEquals(SwipeAction.NONE, defaults.resolveSequential(SwipeTarget.POST, 1))
        assertEquals(SwipeThresholds(64f, 140f, 80f), defaults.thresholds)
        assertEquals(defaults, AppSettings.Default.swipeSettings)
    }

    @Test
    fun edgeLayoutResolvesEverySlotAndFallsBackFromAnEmptyLongSlot() {
        val set = EdgeSwipeSet(SwipeAction.WATCH, SwipeAction.SAVE, SwipeAction.SHARE, SwipeAction.NONE)
        assertEquals(SwipeAction.WATCH, resolveSwipe(set, SwipeEdge.LEADING, SwipeDistance.SHORT))
        assertEquals(SwipeAction.SAVE, resolveSwipe(set, SwipeEdge.LEADING, SwipeDistance.LONG))
        assertEquals(SwipeAction.SHARE, resolveSwipe(set, SwipeEdge.TRAILING, SwipeDistance.SHORT))
        assertEquals(SwipeAction.SHARE, resolveSwipe(set, SwipeEdge.TRAILING, SwipeDistance.LONG))
        // A short swipe never escalates to the long slot.
        val longOnly = EdgeSwipeSet(leadingLong = SwipeAction.HIDE)
        assertEquals(SwipeAction.NONE, resolveSwipe(longOnly, SwipeEdge.LEADING, SwipeDistance.SHORT))
        assertEquals(
            EdgeSwipeSet(trailingLong = SwipeAction.HIDE),
            EdgeSwipeSet().with(SwipeEdge.TRAILING, SwipeDistance.LONG, SwipeAction.HIDE),
        )
    }

    @Test
    fun edgeLayoutResolvesDragOffsetsAgainstThresholds() {
        val set = EdgeSwipeSet.PostDefault
        assertNull(swipeStop(63.9f))
        assertEquals(SwipeEdge.LEADING to SwipeDistance.SHORT, swipeStop(64f))
        assertEquals(SwipeEdge.LEADING to SwipeDistance.LONG, swipeStop(140f))
        assertEquals(SwipeEdge.TRAILING to SwipeDistance.SHORT, swipeStop(-100f))
        assertEquals(SwipeAction.NONE, resolveSwipeOffset(set, 10f))
        assertEquals(SwipeAction.WATCH, resolveSwipeOffset(set, 80f))
        assertEquals(SwipeAction.SAVE, resolveSwipeOffset(set, 200f))
        assertEquals(SwipeAction.HIDE, resolveSwipeOffset(set, -80f))
        assertEquals(SwipeAction.SHARE, SwipeSettings.Default.resolveEdgeOffset(SwipeTarget.POST, -200f))
        assertEquals(SwipeAction.WATCH, resolveSwipeOffset(set, 30f, SwipeThresholds(short = 20f, long = 50f)))
    }

    @Test
    fun sequentialLayoutStepsThroughUpToThreeActions() {
        val set =
            SequentialSwipeSet(
                enabled = true,
                actions =
                    listOf(
                        SwipeAction.WATCH,
                        SwipeAction.NONE,
                        SwipeAction.SAVE,
                        SwipeAction.WATCH,
                        SwipeAction.HIDE,
                        SwipeAction.SHARE,
                    ),
                vibrate = true,
            )
        assertEquals(listOf(SwipeAction.WATCH, SwipeAction.SAVE, SwipeAction.HIDE), set.activeActions(SwipeTarget.POST))
        assertEquals(0, sequentialStage(63f))
        assertEquals(1, sequentialStage(64f))
        assertEquals(2, sequentialStage(-144f))
        assertEquals(3, sequentialStage(224f))
        assertEquals(SwipeAction.NONE, resolveSequentialSwipe(set, SwipeTarget.POST, 0))
        assertEquals(SwipeAction.WATCH, resolveSequentialSwipe(set, SwipeTarget.POST, 1))
        assertEquals(SwipeAction.SAVE, resolveSequentialOffset(set, SwipeTarget.POST, 150f))
        // Dragging past the last action keeps the last one.
        assertEquals(SwipeAction.HIDE, resolveSequentialOffset(set, SwipeTarget.POST, 900f))
        assertEquals(SwipeAction.NONE, resolveSequentialSwipe(set.copy(enabled = false), SwipeTarget.POST, 1))
        val replies = SequentialSwipeSet(enabled = true, actions = listOf(SwipeAction.OPEN_BOARD, SwipeAction.COLLAPSE))
        assertEquals(SwipeAction.COLLAPSE, resolveSequentialSwipe(replies, SwipeTarget.REPLY, 1))
        assertEquals(SwipeAction.COLLAPSE, resolveSequentialSwipe(replies, SwipeTarget.REPLY, 3))
        assertEquals(listOf(SwipeAction.COLLAPSE), replies.sanitizedFor(SwipeTarget.REPLY).actions)
        assertTrue(replies.sanitizedFor(SwipeTarget.REPLY).enabled)
    }

    @Test
    fun actionsOutsideTheirTargetResolveToNone() {
        val settings =
            SwipeSettings(
                posts = SurfaceSwipeSettings(edge = EdgeSwipeSet(leadingShort = SwipeAction.COLLAPSE)),
                replies = SurfaceSwipeSettings(edge = EdgeSwipeSet(leadingShort = SwipeAction.OPEN_BOARD)),
            )
        assertEquals(SwipeAction.NONE, settings.resolveEdge(SwipeTarget.POST, SwipeEdge.LEADING, SwipeDistance.SHORT))
        assertEquals(SwipeAction.NONE, settings.resolveEdgeOffset(SwipeTarget.REPLY, 100f))
        assertTrue(settings.edgeSet(SwipeTarget.POST).isEmpty)
        assertFalse(SwipeAction.COLLAPSE in SwipeAction.choicesFor(SwipeTarget.POST))
        assertTrue(SwipeAction.COLLAPSE in SwipeAction.choicesFor(SwipeTarget.REPLY))
        assertEquals(SwipeAction.NONE, SwipeAction.choicesFor(SwipeTarget.REPLY).first())
    }

    @Test
    fun longPressMenuIsLedByTheChosenLayoutsActions() {
        val defaults = SwipeSettings.Default
        val edgeMenu = defaults.longPressMenu(SwipeTarget.REPLY, SwipeLayout.EDGE)
        assertEquals(
            listOf(SwipeAction.WATCH, SwipeAction.SAVE, SwipeAction.COLLAPSE, SwipeAction.COPY_TEXT),
            edgeMenu.take(4),
        )
        val sequentialMenu = defaults.longPressMenu(SwipeTarget.REPLY, SwipeLayout.SEQUENTIAL)
        assertEquals(listOf(SwipeAction.COLLAPSE, SwipeAction.COPY_TEXT, SwipeAction.SHARE), sequentialMenu.take(3))
        for (menu in listOf(edgeMenu, sequentialMenu)) {
            assertFalse(SwipeAction.NONE in menu)
            assertEquals(menu.distinct(), menu)
            assertEquals(SwipeAction.choicesFor(SwipeTarget.REPLY).toSet() - SwipeAction.NONE, menu.toSet())
        }
        val postMenu = longPressMenuActions(SwipeTarget.POST, listOf(SwipeAction.COLLAPSE, SwipeAction.SHARE))
        assertEquals(SwipeAction.SHARE, postMenu.first())
        assertFalse(SwipeAction.COLLAPSE in postMenu)
    }

    @Test
    fun everyActionHasDistinctNonBlankTokens() {
        val keys = SwipeAction.entries.map { it.iconKey }
        assertEquals(keys.distinct(), keys)
        assertTrue(
            SwipeAction.entries.all { it.label.isNotBlank() && it.iconKey.isNotBlank() && it.targets.isNotEmpty() },
        )
    }

    @Test
    fun migratesASavedFourSlotConfigIntoTheEdgeLayout() {
        val legacy =
            ApolloSwipeConfig(
                shortRight = ApolloSwipeAction.SAVE,
                longRight = ApolloSwipeAction.OPEN_BOARD,
                shortLeft = ApolloSwipeAction.COLLAPSE,
                longLeft = ApolloSwipeAction.NONE,
            )
        val migrated = migrateSwipeSettings(legacy)
        assertEquals(
            EdgeSwipeSet(SwipeAction.SAVE, SwipeAction.OPEN_BOARD, SwipeAction.HIDE, SwipeAction.NONE),
            migrated.posts.edge,
        )
        assertEquals(SwipeSettings.Default.posts.sequential, migrated.posts.sequential)
        assertEquals(SwipeSettings.Default.replies, migrated.replies)
        assertEquals(SwipeSettings.Default, migrateSwipeSettings(null))
        // Projecting back keeps every expressible choice.
        assertEquals(legacy.copy(shortLeft = ApolloSwipeAction.HIDE), migrated.posts.edge.toLegacySwipeConfig())
        assertEquals(
            ApolloSwipeAction.NONE,
            EdgeSwipeSet(leadingShort = SwipeAction.COPY_LINK).toLegacySwipeConfig().shortRight,
        )
    }

    @Test
    fun serializationRoundTripsBothLayoutsAndToleratesUnknownActions() {
        val settings =
            SwipeSettings(
                posts =
                    SurfaceSwipeSettings(
                        edge =
                            EdgeSwipeSet(
                                SwipeAction.MARK_READ,
                                SwipeAction.OPEN_IN_BROWSER,
                                SwipeAction.FILTER_POSTER_ID,
                                SwipeAction.COPY_LINK,
                            ),
                        sequential =
                            SequentialSwipeSet(
                                true,
                                listOf(SwipeAction.HIDE, SwipeAction.OPEN_MEDIA),
                                vibrate = true,
                            ),
                    ),
                replies =
                    SurfaceSwipeSettings(
                        edge =
                            EdgeSwipeSet(
                                SwipeAction.COLLAPSE,
                                SwipeAction.OPEN_MEDIA,
                                SwipeAction.HIDE,
                                SwipeAction.NONE,
                            ),
                        sequential = SequentialSwipeSet(true, listOf(SwipeAction.FILTER_POSTER_ID)),
                    ),
                swipeToHidePosts = false,
                thresholds = SwipeThresholds(50f, 120f, 60f),
            )
        assertEquals(settings, json.decodeFromString<SwipeSettings>(json.encodeToString(settings)))
        val inAppSettings = AppSettings(swipeSettings = settings)
        assertEquals(inAppSettings, json.decodeFromString<AppSettings>(json.encodeToString(inAppSettings)))
        assertEquals(SwipeSettings.Default, json.decodeFromString<AppSettings>("{}").swipeSettings)

        val future =
            """{"posts":{"edge":{"leadingShort":"TELEPORT","leadingLong":"SAVE"},""" +
                """"sequential":{"enabled":true,"actions":["TELEPORT","WATCH"]}}}"""
        val decoded = json.decodeFromString<SwipeSettings>(future)
        assertEquals(EdgeSwipeSet(leadingShort = SwipeAction.NONE, leadingLong = SwipeAction.SAVE), decoded.posts.edge)
        assertEquals(listOf(SwipeAction.WATCH), decoded.posts.sequential.activeActions(SwipeTarget.POST))
        assertEquals(SwipeSettings.Default.replies, decoded.replies)
    }
}
