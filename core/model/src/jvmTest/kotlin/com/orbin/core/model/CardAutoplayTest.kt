package com.orbin.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CardAutoplayTest {
    @Test
    fun alwaysPlaysOnAnyConnection() {
        assertThat(CardAutoplayMode.ALWAYS.allowsOnNetwork(isMetered = true, isDataSaver = true)).isTrue()
    }

    @Test
    fun neverPlaysEvenOnWifi() {
        assertThat(CardAutoplayMode.NEVER.allowsOnNetwork(isMetered = false, isDataSaver = false)).isFalse()
    }

    @Test
    fun wifiOnlyNeedsAnUnmeteredConnectionWithoutDataSaver() {
        assertThat(CardAutoplayMode.WIFI_ONLY.allowsOnNetwork(isMetered = false, isDataSaver = false)).isTrue()
        assertThat(CardAutoplayMode.WIFI_ONLY.allowsOnNetwork(isMetered = true, isDataSaver = false)).isFalse()
        assertThat(CardAutoplayMode.WIFI_ONLY.allowsOnNetwork(isMetered = false, isDataSaver = true)).isFalse()
    }

    @Test
    fun cardsDoNotPlayUntilTheReaderTurnsItOn() {
        assertThat(AppSettings.Default.cardAutoplay).isEqualTo(CardAutoplayMode.NEVER)
    }
}
