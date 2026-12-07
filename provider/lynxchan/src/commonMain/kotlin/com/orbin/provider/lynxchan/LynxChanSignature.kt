package com.orbin.provider.lynxchan

import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.EngineSignature
import com.orbin.provider.api.Probe
import com.orbin.provider.common.JsonShape
import com.orbin.provider.common.JsonShape.allObjectsWithString
import com.orbin.provider.common.JsonShape.array
import com.orbin.provider.common.JsonShape.obj
import kotlinx.serialization.json.JsonPrimitive

/**
 * A LynxChan site answers `/boards.js?json=1` with its status/data envelope:
 * `{"status": "ok", "data": {"boards": [{"boardUri": "b", ...}, ...]}}`. The envelope is distinctive
 * enough that a new site with no boards yet still matches.
 */
object LynxChanSignature : EngineSignature {
    private val BOARDS = Probe(listOf("boards.js"), mapOf("json" to "1"))

    override val engine: EngineKind = EngineKind.LYNXCHAN

    override val probes: List<Probe> = listOf(BOARDS)

    override fun matches(bodies: Map<Probe, String>): Boolean {
        val envelope = JsonShape.objectOrNull(bodies[BOARDS]) ?: return false
        val ok = (envelope["status"] as? JsonPrimitive)?.content == "ok"
        val boards = envelope.obj("data")?.array("boards") ?: return false
        return ok && boards.allObjectsWithString("boardUri")
    }
}
