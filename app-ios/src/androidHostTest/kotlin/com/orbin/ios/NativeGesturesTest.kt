package com.orbin.ios

import com.orbin.core.model.EdgeSwipeSet
import com.orbin.core.model.SurfaceSwipeSettings
import com.orbin.core.model.SwipeAction
import com.orbin.core.model.SwipeSettings
import com.orbin.core.model.SwipeTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Swipes, context menus, Back and the status-bar return of the native reader, from the shared swipe model. */
class NativeGesturesTest {
    private val settings = SwipeSettings.Default

    @Test
    fun postAndReplySwipesReadTheirOwnEdgeSets() {
        assertEquals("WATCH", nativeSwipeState(settings, SwipeTarget.POST, 80f).action?.name)
        assertEquals("SAVE", nativeSwipeState(settings, SwipeTarget.POST, 150f).action?.name)
        assertEquals("HIDE", nativeSwipeState(settings, SwipeTarget.POST, -80f).action?.name)
        assertEquals("SHARE", nativeSwipeState(settings, SwipeTarget.POST, -150f).action?.name)
        assertEquals("COLLAPSE", nativeSwipeState(settings, SwipeTarget.REPLY, -80f).action?.name)
        assertEquals("COPY_TEXT", nativeSwipeState(settings, SwipeTarget.REPLY, -150f).action?.name)
        val long = nativeSwipeState(settings, SwipeTarget.POST, 150f)
        assertTrue(long.isLong)
        assertTrue(long.isLeading)
        assertEquals("POSITIVE", long.action?.colorToken)
        assertNull(nativeSwipeState(settings, SwipeTarget.POST, 20f).action)
    }

    @Test
    fun aLongSwipeOnAnEmptyLongSlotRunsTheShortOne() {
        val set = EdgeSwipeSet(leadingShort = SwipeAction.SHARE)
        val custom = settings.copy(posts = SurfaceSwipeSettings(edge = set))

        assertEquals("SHARE", nativeSwipeState(custom, SwipeTarget.POST, 200f).action?.name)
        assertFalse(nativeEdgeHasActions(custom, SwipeTarget.POST, leading = false))
        assertTrue(nativeEdgeHasActions(custom, SwipeTarget.POST, leading = true))
    }

    @Test
    fun actionsTheReaderCannotRunDoNothing() {
        val set = EdgeSwipeSet(leadingShort = SwipeAction.MARK_READ, trailingShort = SwipeAction.FILTER_POSTER_ID)
        val custom = settings.copy(posts = SurfaceSwipeSettings(edge = set))

        assertNull(nativeSwipeState(custom, SwipeTarget.POST, 80f).action)
        assertFalse(nativeEdgeHasActions(custom, SwipeTarget.POST, leading = true))
        assertEquals("NONE", nativeSwipeSlot(custom, SwipeTarget.POST, leading = true, long = false).name)
    }

    @Test
    fun swipeAnywhereBackOwnsRightwardDragsInAThread() {
        assertNull(nativeSwipeState(settings, SwipeTarget.REPLY, 150f, backOwnsLeading = true).action)
        val trailing = nativeSwipeState(settings, SwipeTarget.REPLY, -80f, backOwnsLeading = true)
        assertEquals("COLLAPSE", trailing.action?.name)
        assertFalse(nativeEdgeHasActions(settings, SwipeTarget.REPLY, leading = true, backOwnsLeading = true))

        assertTrue(nativeBackSwipeCommits(true, settings, 160f, 20f))
        assertFalse(nativeBackSwipeCommits(false, settings, 160f, 20f))
        assertFalse(nativeBackSwipeCommits(true, settings, 90f, 0f))
        assertFalse(nativeBackSwipeCommits(true, settings, 160f, 120f))
        assertFalse(nativeBackSwipeCommits(true, settings, -160f, 0f))
    }

    @Test
    fun contextMenusLeadWithTheSwipeActionsAndStayReadOnly() {
        val post = nativeContextMenu(settings, SwipeTarget.POST, hasMedia = false).map { it.name }
        val reply = nativeContextMenu(settings, SwipeTarget.REPLY, hasMedia = true).map { it.name }

        assertEquals(listOf("WATCH", "SAVE", "HIDE", "SHARE"), post.take(4))
        assertFalse("OPEN_MEDIA" in post)
        assertFalse("COLLAPSE" in post)
        assertTrue("COPY_LINK" in post)
        assertEquals(listOf("WATCH", "SAVE", "COLLAPSE", "COPY_TEXT"), reply.take(4))
        assertTrue("OPEN_MEDIA" in reply)
        assertTrue(post.none { it == "MARK_READ" || it == "FILTER_POSTER_ID" || it == "NONE" })
    }

    @Test
    fun settingASlotKeepsTheOthersAndRejectsActionsForTheOtherTarget() {
        val changed = nativeWithSwipeSlot(settings, SwipeTarget.REPLY, leading = true, long = false, "SHARE")

        assertEquals(SwipeAction.SHARE, changed.replies.edge.leadingShort)
        assertEquals(SwipeAction.SAVE, changed.replies.edge.leadingLong)
        assertEquals(settings.posts, changed.posts)
        val rejected = nativeWithSwipeSlot(settings, SwipeTarget.POST, leading = true, long = false, "COLLAPSE")
        assertEquals(SwipeAction.NONE, rejected.posts.edge.leadingShort)
        assertEquals("NONE", nativeSwipeChoices(SwipeTarget.POST).first().name)
        assertFalse(nativeSwipeChoices(SwipeTarget.POST).any { it.name == "COLLAPSE" })
    }

    @Test
    fun postLinksUseTheSiteAnchor() {
        assertEquals("https://x.org/g/thread/1#p5", nativePostWebUrl("https://x.org/g/thread/1", 5))
        assertEquals("https://y.org/g/res/1.html#5", nativePostWebUrl("https://y.org/g/res/1.html", 5))
    }

    @Test
    fun statusBarTapGoesToTheTopThenBackToWhereTheReaderWas() {
        val scroll = NativeScrollReturn()

        assertEquals(-50.0, scroll.onStatusBarTap(offset = 900.0, top = -50.0))
        assertTrue(scroll.canReturn)
        assertEquals(900.0, scroll.onStatusBarTap(offset = -50.0, top = -50.0))
        assertFalse(scroll.canReturn)
        assertEquals(-50.0, scroll.onStatusBarTap(offset = -50.0, top = -50.0))
        assertFalse(scroll.canReturn)
    }

    @Test
    fun scrollingByHandForgetsTheReturnPoint() {
        val scroll = NativeScrollReturn()
        scroll.onStatusBarTap(offset = 900.0, top = 0.0)

        scroll.onUserScroll()

        assertFalse(scroll.canReturn)
        assertEquals(0.0, scroll.onStatusBarTap(offset = 0.0, top = 0.0))
    }
}
