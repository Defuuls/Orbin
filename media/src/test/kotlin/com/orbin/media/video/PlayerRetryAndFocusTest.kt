package com.orbin.media.video

import androidx.compose.ui.geometry.Offset
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlayerRetryAndFocusTest {
    @Test
    fun `a failure that is not a rate limit offers Retry`() {
        assertThat(showsManualRetry(isRateLimited = false, autoRetryPending = false)).isTrue()
        assertThat(showsManualRetry(isRateLimited = false, autoRetryPending = true)).isTrue()
    }

    @Test
    fun `a rate limit offers Retry once automatic retries are used up`() {
        assertThat(showsManualRetry(isRateLimited = true, autoRetryPending = false)).isTrue()
        assertThat(showsManualRetry(isRateLimited = true, autoRetryPending = true)).isFalse()
    }

    @Test
    fun `only an unmuted video takes audio focus`() {
        assertThat(handlesAudioFocus(muted = false)).isTrue()
        assertThat(handlesAudioFocus(muted = true)).isFalse()
    }

    @Test
    fun `a zoomed video cannot be panned past its edges`() {
        assertThat(clampVideoPan(Offset(900f, -5000f), 2f, 1000f, 2000f)).isEqualTo(Offset(500f, -1000f))
    }

    @Test
    fun `an unzoomed video stays centred`() {
        assertThat(clampVideoPan(Offset(50f, 50f), 1f, 1000f, 2000f)).isEqualTo(Offset.Zero)
    }
}
