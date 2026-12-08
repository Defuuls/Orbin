package com.orbin.provider.lynxchan

import com.google.common.truth.Truth.assertThat
import com.orbin.provider.api.EngineKind
import com.orbin.provider.testing.DetectionGrid
import org.junit.Test

class LynxChanSignatureTest {
    @Test
    fun `recognises a LynxChan site and no other kind of site`() = DetectionGrid.assertRecognisesOnly(LynxChanSignature)

    @Test
    fun `asks only for the board list in JSON`() {
        assertThat(LynxChanSignature.engine).isEqualTo(EngineKind.LYNXCHAN)
        assertThat(LynxChanSignature.probes.map(DetectionGrid::key)).containsExactly("/boards.js?json=1")
    }

    @Test
    fun `the envelope must say ok and list boards by uri`() {
        val probe = LynxChanSignature.probes.single()
        assertThat(LynxChanSignature.matches(mapOf(probe to """{"status":"ok","data":{}}"""))).isFalse()
        assertThat(LynxChanSignature.matches(mapOf(probe to """{"status":"ok","data":{"boards":{}}}"""))).isFalse()
        assertThat(LynxChanSignature.matches(emptyMap())).isFalse()
    }
}
