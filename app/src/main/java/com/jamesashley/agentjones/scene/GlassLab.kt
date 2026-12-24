package com.jamesashley.agentjones.scene

import android.util.Log
import com.jamesashley.agentjones.Game
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sin

/**
 * The design refresh's three spikes in one view (a `glasslab` file beside `autoplay`; the title is kept out of the way).
 * - The panel [GLASSLAB] (ui/GlassLab.kt): the system's frosted glass at each thickness, with a floating layer
 *   raised by `zOffset`, beside a plain translucent tile.
 * - Glass text slabs (the `Slab` graph, [TextPlate]): English and Chinese, face on and turned 40 degrees, one of them
 *   "hot" (its edge pulsing), at reading distance below the panel.
 * - In front of the panel's last two tiles, 2 cm off its face: an opaque PBR box, a `Tube` line of light and a slab.
 *   Do panels hide them (the notes disagree)?
 */
class GlassLab(private val root: Entity) {
    fun build(scope: CoroutineScope) {
        val eye = Layout.eye
        val plate = TextPlate("lab")
        val cards = listOf(
            TextPlate.Card("Your father would have liked this trellis.", 0.20f, 0.11f, title = "answer"),
            TextPlate.Card("周年纪念：一个刻了字的浇水壶。", 0.20f, 0.11f, title = "回答", chinese = true),
            TextPlate.Card("Ten years, a tin watering can, engraved.", 0.20f, 0.11f, title = "answer"),
            TextPlate.Card("In front of the panel", 0.15f, 0.08f, title = "over"),
        )
        plate.paint(cards) { tex ->
            val slabs = listOf(
                Triple(Vector3(-0.24f, eye - 0.34f, -0.78f), 0f, 0),
                Triple(Vector3(0.0f, eye - 0.34f, -0.78f), 0f, 1),
                Triple(Vector3(0.25f, eye - 0.34f, -0.78f), -0.7f, 2),
                // 2 cm in front of the fourth tile's face (the panel stands at z -1.0).
                Triple(Vector3(0.176f, eye - 0.02f, -0.98f), 0f, 3),
            )
            val hot = ArrayList<Params>()
            for ((at, yaw, i) in slabs) {
                val c = cards[i]
                val m = Shaders.params("Slab") ?: run { Log.w(Game.TAG, "glass lab: no Slab graph"); return@paint }
                runCatching { m.material.setParameter("Text", tex) }.onFailure { Log.w(Game.TAG, "glass lab: Text parameter refused", it) }
                m.set("HW", c.w / 2); m.set("HH", c.h / 2)
                if (i == 2) hot += m
                root.addChild(ModelEntity(TextPlate.slab("labSlab$i", c.w, c.h, 0.012f, plate.cells[i]), m.material).place(at, Quat(UP, yaw)))
            }
            scope.launch {
                var t = 0f
                while (true) { delay(33); t += 0.033f; hot.forEach { it.set("Hot", 0.5f + 0.5f * sin(t * 2.5f)) } }
            }
            Log.i(Game.TAG, "glass lab: slabs up")
        }
        // In front of the fifth tile: an opaque box and a line of light, 2 cm off the panel's face.
        val x5 = 0.352f
        val box = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply { setBaseColor(Color4(0.9f, 0.4f, 0.2f, 1f)); setRoughness(0.3f) }
        root.addChild(ModelEntity(MeshResource.createBox(Vector3(0.05f, 0.05f, 0.02f), 0.004f), box).place(Vector3(x5 - 0.04f, eye - 0.02f, -0.98f)))
        Shaders.params("Tube")?.let { m ->
            m.set("Color", Color4(0.4f, 1f, 0.9f, 1f)); m.set("Pulse", 1f)
            val b = MeshBuilder().apply { rod(Vector3(x5 + 0.04f, eye - 0.1f, -0.98f), Vector3(x5 + 0.04f, eye + 0.06f, -0.98f), 0.02f) }
            root.addChild(ModelEntity(b.build("labOverTube"), m.material))
        }
        Log.i(Game.TAG, "glass lab: built")
    }

    companion object {
        /** Where the test panel stands. */
        fun panelAt() = Vector3(0f, Layout.eye - 0.02f, -1.0f)
    }
}
