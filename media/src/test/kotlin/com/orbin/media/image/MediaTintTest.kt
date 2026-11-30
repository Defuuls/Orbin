package com.orbin.media.image

import androidx.compose.ui.graphics.Color
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MediaTintTest {
    @Test
    fun `a tint stays dark and leans towards the picture's colour`() {
        val tint = mediaTint(Color(0xFFFF0000))
        assertThat(tint.red).isGreaterThan(tint.green)
        assertThat(tint.red).isLessThan(0.5f)
        assertThat(tint.alpha).isEqualTo(1f)
    }

    @Test
    fun `a black picture keeps the black background`() {
        assertThat(mediaTint(Color.Black)).isEqualTo(Color.Black)
    }
}
