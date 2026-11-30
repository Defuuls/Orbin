package com.orbin.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MediaPreloadTest {
    @Test
    fun defaultsKeepThumbnailsAndClipsAheadAndFullImagesOnWifi() {
        assertThat(MediaPreload())
            .isEqualTo(MediaPreload(SharpPreviewsMode.ALWAYS, SharpPreviewsMode.WIFI_ONLY, SharpPreviewsMode.ALWAYS))
    }

    @Test
    fun eachChoiceFollowsItsNetworkRule() {
        assertThat(allowsPreload(SharpPreviewsMode.ALWAYS, isMetered = true, isDataSaver = false)).isTrue()
        assertThat(allowsPreload(SharpPreviewsMode.WIFI_ONLY, isMetered = false, isDataSaver = false)).isTrue()
        assertThat(allowsPreload(SharpPreviewsMode.WIFI_ONLY, isMetered = true, isDataSaver = false)).isFalse()
        assertThat(allowsPreload(SharpPreviewsMode.WIFI_ONLY, isMetered = false, isDataSaver = true)).isFalse()
        assertThat(allowsPreload(SharpPreviewsMode.NEVER, isMetered = false, isDataSaver = false)).isFalse()
    }
}
