package com.orbin.provider.vichan

import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.EngineSignature
import com.orbin.provider.api.Probe
import com.orbin.provider.common.JsonShape
import com.orbin.provider.common.JsonShape.allObjectsWithString
import com.orbin.provider.common.JsonShape.array

/**
 * A vichan site answers `/boards.json` with `{"boards": [{"board": "b", ...}, ...]}`. At least one
 * board is required: an empty list says nothing about the engine, and there would be nothing to read.
 */
object VichanSignature : EngineSignature {
    private val BOARDS = Probe(listOf("boards.json"))

    override val engine: EngineKind = EngineKind.VICHAN

    override val probes: List<Probe> = listOf(BOARDS)

    override fun matches(bodies: Map<Probe, String>): Boolean {
        val boards = JsonShape.objectOrNull(bodies[BOARDS])?.array("boards") ?: return false
        return boards.isNotEmpty() && boards.allObjectsWithString("board")
    }
}
