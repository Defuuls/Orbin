package com.orbin.uisync

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import com.google.common.truth.Truth.assertThat
import com.orbin.uisync.components.BottomBarOnScroll
import org.junit.Test

class BottomBarOnScrollTest {
    private fun BottomBarOnScroll.scroll(dy: Float) = onPreScroll(Offset(0f, dy), NestedScrollSource.UserInput)

    @Test
    fun theBarHidesAfterAShortScrollDownAndReturnsOnAnyScrollUp() {
        val bar = BottomBarOnScroll()
        bar.scroll(-20f)
        assertThat(bar.visible).isTrue()
        bar.scroll(-40f)
        assertThat(bar.visible).isFalse()
        bar.scroll(20f)
        assertThat(bar.visible).isTrue()
    }

    @Test
    fun aChangeOfDirectionStartsCountingAfreshAndNothingIsConsumed() {
        val bar = BottomBarOnScroll()
        bar.scroll(-40f)
        bar.scroll(10f)
        bar.scroll(-40f)
        // 40 down, 10 up, 40 down: never 48 in one direction, so the bar stays.
        assertThat(bar.visible).isTrue()
        assertThat(bar.scroll(-100f)).isEqualTo(Offset.Zero)
    }
}
