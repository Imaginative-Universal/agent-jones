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
    /** Brightness setters for the core and the ring: light materials when the graphs load, else flat opacity. */
    private lateinit var coreFade: (Float) -> Unit
    private lateinit var ringFade: (Float) -> Unit
    private val moons = ArrayList<Entity>()
    private lateinit var ring: Entity
    private var shown = 0f
    private var level = 0f
    private var time = 0f

    fun build() {
        pivot = Entity().place(PARKED)
        root.addChild(pivot)
        // Her core: violet glass with light inside (Orb) in a glow (Halo); her ring a line of light (Tube).
        val orb = Shaders.params("Orb") { set("Core", VIOLET); set("Glass", Color4(0.05f, 0.02f, 0.07f, 1f)) }
        val coreMat = glow(VIOLET_HOT, 0.9f)
        pivot.addChild(ModelEntity(MeshResource.createSphere(0.03f), orb?.material ?: coreMat).place(Vector3(0f, 0f, 0f)).also { it.components.set(SortAsUIElementComponent(-400f)) })
        val halo = if (orb != null) Shaders.params("Halo") { set("Color", VIOLET); set("Inner", 0.45f) } else null
        halo?.let { h -> pivot.addChild(ModelEntity(MeshResource.createSphere(0.066f), h.material).place(Vector3(0f, 0f, 0f))) }
        coreFade = if (orb != null) { v -> orb.set("Gain", 0.4f + 1.6f * v, 0.01f); orb.set("Charge", v, 0.01f); halo?.set("Gain", 0.15f + 0.35f * v, 0.01f) } else { v -> coreMat.setOpacity(v) }
        val tube = Shaders.params("Tube") { set("Color", VIOLET); set("Pulse", 0.6f); set("Density", 12f); set("Speed", 0.08f) }
        val ringMat = glow(VIOLET, 0.7f)
        ringFade = if (tube != null) { v -> tube.set("Gain", 1.4f * v, 0.01f) } else { v -> ringMat.setOpacity(v) }
        val w = if (tube != null) 2.6f else 1f
        ring = meshEntity("mara_ring", tube?.material ?: ringMat) {
            val seg = 40; val r = 0.065f
            for (k in 0 until seg) {
                val a0 = k * 2 * Math.PI.toFloat() / seg; val a1 = (k + 1) * 2 * Math.PI.toFloat() / seg
                strip(Vector3(cos(a0) * r, 0f, sin(a0) * r), Vector3(cos(a1) * r, 0f, sin(a1) * r), 0.004f * w, UP, u0 = k * r * 2 * Math.PI.toFloat() / seg)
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
        coreFade(0.55f + 0.45f * level)
        ringFade(0.5f + 0.3f * level)
        ring.move(Vector3(0f, 0f, 0f), Quat(Vector3(1f, 0f, 0.3f).normalized(), 0.5f) * Quat(UP, time * 0.6f))
        for ((k, m) in moons.withIndex()) {
            val a = time * (1.4f + 0.35f * k) + k * 2.1f
            val tilt = 0.6f * (k - 1)
            m.move(Vector3(cos(a) * 0.05f, sin(a) * 0.05f * sin(tilt) , sin(a) * 0.05f * cos(tilt)))
        }
    }
}
