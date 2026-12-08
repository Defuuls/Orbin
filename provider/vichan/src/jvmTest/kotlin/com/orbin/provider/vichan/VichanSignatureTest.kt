package com.orbin.provider.vichan

import com.google.common.truth.Truth.assertThat
import com.orbin.provider.api.EngineKind
import com.orbin.provider.testing.DetectionGrid
import org.junit.Test

class VichanSignatureTest {
    @Test
    fun `recognises a vichan site and no other kind of site`() = DetectionGrid.assertRecognisesOnly(VichanSignature)

    @Test
    fun `asks only for the board list`() {
        assertThat(VichanSignature.engine).isEqualTo(EngineKind.VICHAN)
        assertThat(VichanSignature.probes.map(DetectionGrid::key)).containsExactly("/boards.json")
    }

    @Test
    fun `a board without a string code does not count`() {
        val probe = VichanSignature.probes.single()
        assertThat(VichanSignature.matches(mapOf(probe to """{"boards":[{"board":"b"},{"board":7}]}"""))).isFalse()
        assertThat(VichanSignature.matches(emptyMap())).isFalse()
    }
}
