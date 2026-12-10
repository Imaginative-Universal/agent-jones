package com.jamesashley.agentjones.scene

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

private val VIOLET = Color4(0.85f, 0.5f, 1f, 1f)
private val VIOLET_HOT = Color4(1f, 0.85f, 1f, 1f)

/**
 * Mara-7, the model from the test room (chapter 6): a violet core inside a tilted ring, with three small lights
 * circling it like the checks they ran on her. It swells with her voice. Hangs to the right, a little nearer than the
 * panels; there once she has spoken, until the chapter ends.
 */
class Mara(private val root: Entity) {
    private lateinit var pivot: Entity
    private lateinit var coreMat: UnlitMaterial
    private lateinit var ringMat: UnlitMaterial
    private val moons = ArrayList<Entity>()
    private lateinit var ring: Entity
    private var shown = 0f
    private var level = 0f
    private var time = 0f

    fun build() {
        pivot = Entity().place(PARKED)
        root.addChild(pivot)
        coreMat = glow(VIOLET_HOT, 0.9f)
        pivot.addChild(ModelEntity(MeshResource.createSphere(0.03f), coreMat).place(Vector3(0f, 0f, 0f)).also { it.components.set(SortAsUIElementComponent(-400f)) })
        ringMat = glow(VIOLET, 0.7f)
        ring = meshEntity("mara_ring", ringMat) {
            val seg = 40; val r = 0.065f
            for (k in 0 until seg) {
                val a0 = k * 2 * Math.PI.toFloat() / seg; val a1 = (k + 1) * 2 * Math.PI.toFloat() / seg
                strip(Vector3(cos(a0) * r, 0f, sin(a0) * r), Vector3(cos(a1) * r, 0f, sin(a1) * r), 0.004f, UP)
            }
        }.place(Vector3(0f, 0f, 0f))
        ring.components.set(SortAsUIElementComponent(-401f))
        pivot.addChild(ring)
        val moon = MeshResource.createSphere(0.008f)
        repeat(3) {
            val e = ModelEntity(moon, glow(VIOLET_HOT, 0.95f)).place(Vector3(0f, 0f, 0f))
            e.components.set(SortAsUIElementComponent(-399f))
            pivot.addChild(e); moons += e
        }
    }

    /** One frame: [here] she is in the room, [speaking] how loud she is (0..1). */
    fun update(dt: Float, here: Boolean, speaking: Float) {
        time += dt
        shown += ((if (here) 1f else 0f) - shown) * (dt * 3f).coerceAtMost(1f)
        level += (speaking - level) * (1f - exp(-dt / 0.06f))
        if (shown < 0.01f) { pivot.move(PARKED); return }
        val at = Layout.mara() + Vector3(0f, 0.01f * sin(time * 1.3f), 0f)
        pivot.move(at, Layout.facing(at), shown * (1.5f + 0.35f * level))
        coreMat.setOpacity(0.55f + 0.45f * level)
        ringMat.setOpacity(0.5f + 0.3f * level)
        ring.move(Vector3(0f, 0f, 0f), Quat(Vector3(1f, 0f, 0.3f).normalized(), 0.5f) * Quat(UP, time * 0.6f))
        for ((k, m) in moons.withIndex()) {
            val a = time * (1.4f + 0.35f * k) + k * 2.1f
            val tilt = 0.6f * (k - 1)
            m.move(Vector3(cos(a) * 0.05f, sin(a) * 0.05f * sin(tilt) , sin(a) * 0.05f * cos(tilt)))
        }
    }
}
