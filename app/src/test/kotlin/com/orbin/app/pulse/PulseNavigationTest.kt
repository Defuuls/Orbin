package com.orbin.app.pulse

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.stream.StreamLens
import com.orbin.core.reader.pulse.PulseLenses
import com.orbin.uinext.components.NextDestination
import org.junit.Test

class PulseNavigationTest {
    @Test
    fun everyLensPulseOffersIsEitherAScreenOrALensOfItsOwn() {
        PulseLenses.forEach { lens ->
            assertThat(lens.destination() != null || lens in PulseStreamLenses).isTrue()
        }
    }

    @Test
    fun aLensIsNeverBothAScreenAndALensOfItsOwn() {
        PulseStreamLenses.forEach { assertThat(it.destination()).isNull() }
    }

    @Test
    fun homeFeedsAndSettingsOpenTheirScreensAndTheRestStayInTheStream() {
        assertThat(StreamLens.Home.destination()).isEqualTo(NextDestination.FEED)
        assertThat(StreamLens.Feeds.destination()).isEqualTo(NextDestination.BOARDS)
        assertThat(StreamLens.Settings.destination()).isEqualTo(NextDestination.SETTINGS)
        assertThat(PulseStreamLenses)
            .containsExactly(StreamLens.Watched, StreamLens.Saved, StreamLens.History, StreamLens.Clips)
        assertThat(StreamLens.Feeds in PulseStreamLenses).isFalse()
    }

    @Test
    fun settingsIsAlwaysReachableSoPulseCanBeSwitchedOff() {
        assertThat(PulseLenses).contains(StreamLens.Settings)
    }
}
