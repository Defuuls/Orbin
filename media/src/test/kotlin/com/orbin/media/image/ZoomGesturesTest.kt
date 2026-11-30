package com.orbin.media.image

import androidx.compose.ui.geometry.Offset
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ZoomGesturesTest {
    @Test
    fun `dragging down zooms in and dragging up zooms out`() {
        assertThat(oneFingerZoomFactor(0f)).isEqualTo(1f)
        assertThat(oneFingerZoomFactor(ONE_FINGER_ZOOM_DRAG_PX)).isGreaterThan(1f)
        assertThat(oneFingerZoomFactor(-ONE_FINGER_ZOOM_DRAG_PX)).isLessThan(1f)
        // The same drag back undoes it.
        assertThat(oneFingerZoomFactor(80f) * oneFingerZoomFactor(-80f)).isWithin(1e-5f).of(1f)
    }

    @Test
    fun `zooming around the centre keeps the picture centred`() {
        val center = Offset(500f, 1000f)
        assertThat(zoomAroundOffset(Offset.Zero, center, center, 2f)).isEqualTo(Offset.Zero)
    }

    @Test
    fun `zooming around a corner keeps that point under the finger`() {
        val center = Offset(500f, 1000f)
        val anchor = Offset(100f, 200f)
        val offset = zoomAroundOffset(Offset.Zero, anchor, center, 2f)
        // A point at the anchor maps to (anchor - center) * zoom + center + offset.
        val mapped = (anchor - center) * 2f + center + offset
        assertThat(mapped.x).isWithin(1e-3f).of(anchor.x)
        assertThat(mapped.y).isWithin(1e-3f).of(anchor.y)
    }
}
