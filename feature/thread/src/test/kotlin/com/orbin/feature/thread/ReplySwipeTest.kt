package com.orbin.feature.thread

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.LiveRefreshInterval
import com.orbin.core.model.SequentialSwipeSet
import com.orbin.core.model.SwipeAction
import com.orbin.core.model.SwipeSettings
import com.orbin.core.model.SwipeTarget
import com.orbin.core.model.ThreadReadingSettings
import com.orbin.uinext.screens.ThreadReadingStyle
import org.junit.Test

class ReplySwipeTest {
    private fun settings(
        enabled: Boolean,
        vararg actions: SwipeAction,
    ) = SwipeSettings.Default.withSurface(
        SwipeTarget.REPLY,
        SwipeSettings.Default.replies.copy(sequential = SequentialSwipeSet(enabled, actions.toList(), vibrate = true)),
    )

    @Test
    fun offByDefaultSoRepliesDoNotSwipe() {
        assertThat(ReplySwipe.from(SwipeSettings.Default).actions).isEmpty()
    }

    @Test
    fun keepsOnlyActionsRepliesCanRunInOrder() {
        val swipe = ReplySwipe.from(settings(true, SwipeAction.WATCH, SwipeAction.HIDE, SwipeAction.COPY_LINK))
        assertThat(swipe.actions).containsExactly(SwipeAction.HIDE, SwipeAction.COPY_LINK).inOrder()
        assertThat(swipe.vibrate).isTrue()
    }

    @Test
    fun dragStepsThroughActionsAndHoldsTheLast() {
        val swipe = ReplySwipe.from(settings(true, SwipeAction.COLLAPSE, SwipeAction.SHARE))
        assertThat(swipe.actionAt(10f)).isNull()
        assertThat(swipe.actionAt(-200f)).isNull()
        assertThat(swipe.actionAt(70f)).isEqualTo(SwipeAction.COLLAPSE)
        assertThat(swipe.actionAt(150f)).isEqualTo(SwipeAction.SHARE)
        assertThat(swipe.actionAt(900f)).isEqualTo(SwipeAction.SHARE)
    }

    @Test
    fun postLinksUseEachEnginesAnchor() {
        assertThat(
            postWebUrl("https://boards.example/g/thread/1", "5"),
        ).isEqualTo("https://boards.example/g/thread/1#p5")
        assertThat(
            postWebUrl("https://chan.example/b/res/1.html", "5"),
        ).isEqualTo("https://chan.example/b/res/1.html#5")
        assertThat(postWebUrl(null, "5")).isNull()
    }

    @Test
    fun readingSettingsMapOntoTheThreadStyle() {
        val defaults = ThreadReadingSettings.Default.toStyle()
        assertThat(defaults.newReplyDot).isTrue()
        assertThat(defaults.newReplyBackground).isTrue()
        assertThat(defaults.markOpReplies).isTrue()
        assertThat(defaults.indentColors).isEqualTo(ThreadReadingStyle.ColorfulIndents)
        val off =
            ThreadReadingSettings(
                highlightNewReplies = false,
                colorfulIndents = false,
                liveRefresh = LiveRefreshInterval.OFF,
            ).toStyle()
        assertThat(off.newReplyDot).isFalse()
        assertThat(off.newReplyBackground).isFalse()
        assertThat(off.indentColors).isEmpty()
    }
}
