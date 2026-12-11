package com.jamesashley.agentjones.scene

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

private val AMBER = Color4(1f, 0.6f, 0.16f, 1f)
private val AMBER_HOT = Color4(1f, 0.86f, 0.55f, 1f)
/** The whole figure, scaled up from the sizes below (about 14 cm across the cage). */
private const val SIZE = 1.3f

/**
 * The Harness made visible: a small amber machine hanging in the air beside the chat. A wire icosahedron round a
 * counter-turning octahedron, a hot core, a faint halo, and a tilted ring (the private eye's hat brim). Idle, it turns
 * slowly and breathes; when it speaks, everything swells and flares with the loudness of its voice, syllable by
 * syllable. It flickers into being the first time it speaks in a session and collapses to a point at the blackout.
 */
class Harness(private val root: Entity) {
    private val parts = ArrayList<Part>()
    private class Part(val entity: Entity, val material: UnlitMaterial, val base: Float)

    private lateinit var cage: Part
    private lateinit var inner: Part
    private lateinit var brim: Part
    private lateinit var core: Part
    private lateinit var halo: Part

    private var shown = 0f
    private companion object {
        /** The follow spring, a little under-damped: it overshoots and settles. */
        const val STIFF = 9f
        const val DAMP = 4.2f
    }
    private var level = 0f
    private var spin = 0f
    private var innerSpin = 0f
    private var time = 0f
    /** Where it floats now, and how fast it is going: it trails the head (see [goal]). */
    private var pos: Vector3? = null
    private var vel = Vector3(0f, 0f, 0f)
    private var followYaw = 0f
    /** A spot in the room it flies to and keeps while the player is shown round ([com.jamesashley.agentjones.core.Beat.Turn]); null: beside the face. */
    var perch: Vector3? = null

    fun build() {
        val r = 0.055f
        val phi = (1f + sqrt(5f)) / 2f
        val ico = ArrayList<Vector3>()
        for (a in listOf(-1f, 1f)) for (b in listOf(-phi, phi)) {
            ico += Vector3(0f, a, b); ico += Vector3(a, b, 0f); ico += Vector3(b, 0f, a)
        }
        val scale = r / sqrt(1f + phi * phi)
        cage = part("harness_cage", glow(AMBER, 0.75f), 0.75f) {
            for (i in ico.indices) for (j in i + 1 until ico.size) {
                if (kotlin.math.abs((ico[i] - ico[j]).len() - 2f) < 0.01f) rod(ico[i] * scale, ico[j] * scale, 0.0026f)
            }
        }
        val o = 0.032f
        val oct = listOf(Vector3(o, 0f, 0f), Vector3(-o, 0f, 0f), Vector3(0f, o, 0f), Vector3(0f, -o, 0f), Vector3(0f, 0f, o), Vector3(0f, 0f, -o))
        inner = part("harness_inner", glow(AMBER_HOT, 0.6f), 0.6f) {
            for (i in oct.indices) for (j in i + 1 until oct.size) {
                if ((oct[i] + oct[j]).len() > 1e-4f) rod(oct[i], oct[j], 0.0022f)
            }
        }
        brim = part("harness_brim", glow(AMBER, 0.45f), 0.45f) {
            val n = 48; val rr = 0.088f
            for (k in 0 until n) {
                val a0 = k * 2 * Math.PI.toFloat() / n; val a1 = (k + 1) * 2 * Math.PI.toFloat() / n
                rod(Vector3(rr * kotlin.math.cos(a0), 0f, rr * sin(a0)), Vector3(rr * kotlin.math.cos(a1), 0f, rr * sin(a1)), 0.0022f)
            }
            // Four ticks on the ring, so its turning shows.
            for (k in 0 until 4) {
                val a = k * Math.PI.toFloat() / 2
                val c = Vector3(kotlin.math.cos(a), 0f, sin(a))
                rod(c * (rr - 0.008f), c * (rr + 0.008f), 0.004f)
            }
        }
        core = sphere(0.017f, glow(AMBER_HOT, 1f), 1f)
        halo = sphere(0.05f, glow(AMBER, 0.04f), 0.04f)
        parts += listOf(cage, inner, brim, core, halo)
    }

    private fun sphere(radius: Float, m: UnlitMaterial, base: Float): Part {
        val e = ModelEntity(MeshResource.createSphere(radius), m)
        e.components.set(SortAsUIElementComponent(-300f))
        root.addChild(e.place(PARKED))
        return Part(e, m, base)
    }

    private fun part(name: String, m: UnlitMaterial, base: Float, b: MeshBuilder.() -> Unit): Part {
        val e = meshEntity(name, m, b)
        e.components.set(SortAsUIElementComponent(-300f))
        root.addChild(e.place(PARKED))
        return Part(e, m, base)
    }

    /** One frame. [here] the Harness is in this session; [speaking] its voice's loudness now, 0..1. */
    fun update(dt: Float, here: Boolean, speaking: Float) {
        time += dt
        shown = ease(shown, if (here) 1f else 0f, dt, if (here) 0.35f else 0.12f)
        // Fast to rise with a syllable, slower to fall: a pulse, not a strobe.
        level = if (speaking > level) level + (speaking - level) * (1 - exp(-dt / 0.03f)) else level + (speaking - level) * (1 - exp(-dt / 0.14f))
        if (shown < 0.01f) { parts.forEach { it.entity.move(PARKED) }; pos = null; vel = Vector3(0f, 0f, 0f); return }

        // It goes with the player: a spring pulls it toward a point off the left of the face, so it lags when the
        // head turns, swings past a little and settles, and it drifts on its own. It leans into its motion.
        val g = goal(dt)
        val p0 = pos ?: g
        val acc = (g - p0) * STIFF - vel * DAMP
        vel = vel + acc * dt
        val at = p0 + vel * dt
        pos = at
        val speed = vel.len()
        val axis = UP.cross(vel)
        val lean = if (speed > 1e-3f && axis.len() > 1e-4f) Quat(axis.normalized(), (speed * 1.6f).coerceAtMost(0.45f)) else Quat.identity()
        spin += dt * (0.35f + 2.2f * level)
        innerSpin -= dt * (0.6f + 3.5f * level)
        // Appearing, it stutters on like a bad contact.
        val flick = if (shown < 0.95f && sin(time * 53f) > 0.3f) 0.25f else 1f
        val grow = SIZE * shown * shown * (3 - 2 * shown)
        val breathe = 1f + 0.03f * sin(time * 2.1f)

        cage.entity.move(at, lean * Quat(UP, spin) * Quat(Vector3(1f, 0f, 0f), 0.4f), grow * breathe * (1f + 0.3f * level))
        inner.entity.move(at, lean * Quat(Vector3(0.3f, 1f, 0.2f).normalized(), innerSpin), grow * (1f + 0.55f * level))
        brim.entity.move(at, lean * Quat(Vector3(0f, 0f, 1f), 0.28f + 0.05f * sin(time * 0.7f)) * Quat(UP, spin * 0.4f), grow * (1f + 0.12f * level))
        core.entity.move(at, null, grow * (0.8f + 0.9f * level))
        halo.entity.move(at, null, grow * (1f + 0.7f * level))

        cage.material.setOpacity(shown * flick * (cage.base + 0.25f * level))
        inner.material.setOpacity(shown * flick * (inner.base + 0.4f * level))
        brim.material.setOpacity(shown * flick * (brim.base + 0.35f * level))
        core.material.setOpacity(shown * flick * (0.7f + 0.3f * level))
        halo.material.setOpacity(shown * flick * (halo.base + 0.1f * level))
    }

    /**
     * Where it wants to be: 0.8 m out and 0.5 m to the left of where the face points, a little above the eyes, plus a
     * slow wander. Head-locked (the owner's call): it turns with the face, trailing on the spring.
     * Without head tracking: its fixed spot ([Layout.harness]).
     */
    private fun goal(dt: Float): Vector3 {
        val wander = Vector3(0.09f * sin(time * 0.43f) + 0.03f * sin(time * 1.1f), 0.06f * sin(time * 0.71f + 1f) + 0.015f * sin(time * 1.7f), 0.07f * sin(time * 0.31f + 2f))
        perch?.let { return it + wander * 0.5f }
        val eye = Gaze.eye ?: return Layout.harness() + wander
        // Head-locked: it keeps its place off the left of the face however the head turns; the spring in update
        // gives it the lag and swing.
        followYaw = Gaze.yaw
        val c = kotlin.math.cos(followYaw); val s = sin(followYaw)
        // Forward is (-sin, 0, -cos); right is (cos, 0, -sin).
        val fwd = 0.8f; val side = -0.5f
        return Vector3(eye.x - s * fwd + c * side, eye.y + 0.06f, eye.z - c * fwd - s * side) + wander
    }

    private fun ease(now: Float, target: Float, dt: Float, tau: Float): Float {
        val next = target + (now - target) * exp(-dt / tau)
        return if (kotlin.math.abs(next - target) < 0.002f) target else next
    }
}
