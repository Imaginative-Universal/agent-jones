package com.jamesashley.agentjones.scene

import android.util.Log
import com.jamesashley.agentjones.Game
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.Material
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
    /** A part, and how to set its brightness (0..1+): a line of light's gain, or the flat old look's opacity. */
    private class Part(val entity: Entity, val base: Float, val fade: (Float) -> Unit)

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
        /** How long after its last word it stays in front before drifting back out, s. */
        /**
         * After the panels (they draw at 0). Not enough on its own: the chat still covers it, even from behind it (on the
         * emulator, at order 10 and 1000 alike), so it also keeps out of their way (see [goal]).
         */
        const val DRAW_ORDER = 10f
        const val TALK_HOLD = 1.2f
        /** Where it hangs, out from the face and to its side (m): at rest in the periphery, and come in to speak. */
        const val REST_FWD = 0.8f; const val REST_SIDE = 0.5f; const val REST_UP = 0.06f
        const val TALK_FWD = 0.7f; const val TALK_SIDE = 0.2f; const val TALK_UP = 0.0f
        /** A turn toward it this far (rad, about 14 degrees) catches it; [SWEEP_TAU] forgets old turning (s). */
        const val CATCH_SWEEP = 0.24f
        const val SWEEP_TAU = 2f
        /** It lets go once it has been more than 55 degrees off the face for [AWAY_S] seconds. */
        val COS_AWAY = kotlin.math.cos(Math.toRadians(55.0)).toFloat()
        const val AWAY_S = 1.2f
        /** Room kept round a panel or the globe (m), and the step it moves out or up by to keep clear of one. */
        const val CLEARANCE = 0.09f
        const val DODGE_STEP = 0.08f
        /** How far it rises over a panel that comes up in front of its spot in the room (m). */
        const val PERCH_LIFT = 0.34f
    }
    /** The move it made to keep clear of a panel, kept while it still works. */
    private var dodge: Vector3? = null
    private var level = 0f
    private var spin = 0f
    private var innerSpin = 0f
    private var time = 0f
    /** Where it floats now, and how fast it is going: it trails the head (see [goal]). */
    private var pos: Vector3? = null
    private var vel = Vector3(0f, 0f, 0f)
    private var followYaw = 0f
    /** 0 at rest in the periphery, 1 come in toward the front to speak; eased (see [update]). */
    private var talking = 0f
    /** When its voice was last heard (this class's clock), so the gaps between words do not send it back. */
    private var lastSpoke = -100f
    /** Which side of the face it keeps to: -1 left, 1 right. Chosen afresh each time it appears. */
    private var side = -1f
    private val pickSide = kotlin.random.Random(System.nanoTime())
    /**
     * Caught: the player turned toward it, to look at it. Head-locked, it would slide away as fast as the head came
     * round (a playtester chased it like a dog after its tail), so while caught it stops following the head's turn and
     * holds its place in the room at [heldYaw]'s frame, still moving with the player's position. It lets go once the
     * player has looked well away from it for a moment, and settles on whichever side of the face it then is.
     */
    private var caught = false
    private var heldYaw = 0f
    /** How far the head has swept toward its side lately (rad): a slow turn counts as well as a quick one. */
    private var sweep = 0f
    private var yawWas = Float.NaN
    private var lookedAway = 0f
    private var lastLeftOnly = false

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
        cage = part("harness_cage", AMBER, 0.75f) { w ->
            for (i in ico.indices) for (j in i + 1 until ico.size) {
                if (kotlin.math.abs((ico[i] - ico[j]).len() - 2f) < 0.01f) rod(ico[i] * scale, ico[j] * scale, 0.0026f * w)
            }
        }
        val o = 0.032f
        val oct = listOf(Vector3(o, 0f, 0f), Vector3(-o, 0f, 0f), Vector3(0f, o, 0f), Vector3(0f, -o, 0f), Vector3(0f, 0f, o), Vector3(0f, 0f, -o))
        inner = part("harness_inner", AMBER_HOT, 0.6f) { w ->
            for (i in oct.indices) for (j in i + 1 until oct.size) {
                if ((oct[i] + oct[j]).len() > 1e-4f) rod(oct[i], oct[j], 0.0022f * w)
            }
        }
        brim = part("harness_brim", AMBER, 0.45f) { w ->
            val n = 48; val rr = 0.088f
            for (k in 0 until n) {
                val a0 = k * 2 * Math.PI.toFloat() / n; val a1 = (k + 1) * 2 * Math.PI.toFloat() / n
                rod(Vector3(rr * kotlin.math.cos(a0), 0f, rr * sin(a0)), Vector3(rr * kotlin.math.cos(a1), 0f, rr * sin(a1)), 0.0022f * w)
            }
            // Four ticks on the ring, so its turning shows.
            for (k in 0 until 4) {
                val a = k * Math.PI.toFloat() / 2
                val c = Vector3(kotlin.math.cos(a), 0f, sin(a))
                rod(c * (rr - 0.008f), c * (rr + 0.008f), 0.004f * w)
            }
        }
        // The core: a ball of amber glass with light in it (the network's Orb graph), in a soft glow (Halo).
        val orb = Shaders.params("Orb") { set("Core", AMBER); set("Glass", Color4(0.08f, 0.04f, 0.01f, 1f)); set("Rough", 0.05f) }
        core = if (orb != null) sphere(0.017f, orb.material, 1f) { orb.set("Gain", 0.6f + 1.4f * it, 0.01f); orb.set("Charge", (it - 0.7f).coerceIn(0f, 1f) * 3f, 0.01f) }
            else glow(AMBER_HOT, 1f).let { m -> sphere(0.017f, m, 1f) { m.setOpacity(it) } }
        val glowMat = if (orb != null) Shaders.params("Halo") { set("Color", AMBER); set("Inner", 0.3f) } else null
        halo = if (glowMat != null) sphere(0.06f, glowMat.material, 0.04f) { glowMat.set("Gain", (it * 6f).coerceAtMost(0.7f), 0.01f) }
            else glow(AMBER, 0.04f).let { m -> sphere(0.05f, m, 0.04f) { m.setOpacity(it) } }
        parts += listOf(cage, inner, brim, core, halo)
    }

    private fun sphere(radius: Float, m: Material, base: Float, fade: (Float) -> Unit): Part {
        val e = ModelEntity(MeshResource.createSphere(radius), m)
        e.components.set(SortAsUIElementComponent(DRAW_ORDER))
        root.addChild(e.place(PARKED))
        return Part(e, base, fade)
    }

    /**
     * Lines of [color]: lines of light (the Tube graph) drawn [b] with widths times 2.4 (the light fades to its edges),
     * or the flat old look if the graph did not load. [b] is handed the width factor.
     */
    private fun part(name: String, color: Color4, base: Float, b: MeshBuilder.(Float) -> Unit): Part {
        val tube = Shaders.params("Tube") { set("Color", color) }
        val e: Entity
        val fade: (Float) -> Unit
        if (tube != null) {
            e = meshEntity(name, tube.material) { b(2.4f) }
            fade = { tube.set("Gain", it * 1.5f, 0.01f) }
        } else {
            val m = glow(color, base)
            e = meshEntity(name, m) { b(1f) }
            fade = { m.setOpacity(it) }
        }
        e.components.set(SortAsUIElementComponent(DRAW_ORDER))
        root.addChild(e.place(PARKED))
        return Part(e, base, fade)
    }

    /**
     * One frame. [here] the Harness is in this session; [speaking] its voice's loudness now, 0..1. [leftOnly]: something
     * else holds the right (Mara-7), so it keeps to the left.
     */
    fun update(dt: Float, here: Boolean, speaking: Float, leftOnly: Boolean = false) {
        time += dt
        // Each time it appears it takes a side: sometimes the left of the face, sometimes the right.
        if (here && shown < 0.01f) {
            side = if (leftOnly || pickSide.nextBoolean()) -1f else 1f
            caught = false; sweep = 0f; dodge = null
            Log.i(Game.TAG, "harness: appears on the ${if (side < 0) "left" else "right"}")
        }
        if (leftOnly) side = -1f
        lastLeftOnly = leftOnly
        shown = ease(shown, if (here) 1f else 0f, dt, if (here) 0.35f else 0.12f)
        // It comes in toward the front while it speaks, and drifts back out to the side once it has been quiet a moment.
        if (speaking > 0.02f) lastSpoke = time
        val wantTalk = if (time - lastSpoke < TALK_HOLD) 1f else 0f
        talking = ease(talking, wantTalk, dt, if (wantTalk > talking) 0.45f else 0.9f)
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

        cage.fade(shown * flick * (cage.base + 0.25f * level))
        inner.fade(shown * flick * (inner.base + 0.4f * level))
        brim.fade(shown * flick * (brim.base + 0.35f * level))
        core.fade(shown * flick * (0.7f + 0.3f * level))
        halo.fade(shown * flick * (halo.base + 0.1f * level))
    }

    /**
     * Where it wants to be: 0.8 m out and 0.5 m to its side (left or right, see [side]) of where the face points, a
     * little above the eyes, plus a slow wander; while it speaks, 0.7 m out and 0.2 m to the side, nearer the front. Head-locked (the owner's call): it turns with the face, trailing on the spring.
     * Without head tracking: its fixed spot ([Layout.harness]).
     */
    private fun goal(dt: Float): Vector3 {
        val wander = Vector3(0.09f * sin(time * 0.43f) + 0.03f * sin(time * 1.1f), 0.06f * sin(time * 0.71f + 1f) + 0.015f * sin(time * 1.7f), 0.07f * sin(time * 0.31f + 2f))
        perch?.let { spot ->
            caught = false; sweep = 0f
            // Waiting at a spot in the room, it still must be seen: if a panel came up in front of it (the note off the
            // shelf), it rises over it.
            val eye = Gaze.eye
            val lifted = if (eye != null && Blockers.hides(eye, spot, CLEARANCE)) spot + Vector3(0f, PERCH_LIFT, 0f) else spot
            return lifted + wander * 0.5f
        }
        val eye = Gaze.eye ?: return Layout.harness() + wander
        // Head-locked: it keeps its place off the side of the face however the head turns; the spring in update
        // gives it the lag and swing. Unless the player is turning to look at it (see [caught]).
        watch(dt, eye)
        followYaw = if (caught) heldYaw else Gaze.yaw
        val c = kotlin.math.cos(followYaw); val s = sin(followYaw)
        // Forward is (-sin, 0, -cos); right is (cos, 0, -sin). Speaking, it comes in from its side toward the front;
        // not while caught: it is already where the player is looking.
        val k = if (caught) 0f else talking * talking * (3 - 2 * talking)
        val fwd = REST_FWD + (TALK_FWD - REST_FWD) * k
        val off = side * (REST_SIDE + (TALK_SIDE - REST_SIDE) * k)
        val up = REST_UP + (TALK_UP - REST_UP) * k
        // It wanders less while it speaks, so it holds still to be listened to.
        val g = Vector3(eye.x - s * fwd + c * off, eye.y + up, eye.z - c * fwd - s * off) + wander * (1f - 0.6f * k)
        // It must always be seen. A panel is drawn over it whether it is in front or behind (see [Blockers.hides]), so
        // it never hangs over one: it slides out to its side, or rises, whichever is the smaller move, and keeps that
        // move while it still works, so it does not hop between the two.
        val outward = Vector3(c * side, 0f, -s * side)
        dodge?.let { if (!Blockers.hides(eye, g + it, CLEARANCE)) {
            // Back to its own place once that is clear by a margin.
            if (!Blockers.hides(eye, g, CLEARANCE + 0.04f)) dodge = null else return g + it
        } else dodge = null }
        if (!Blockers.hides(eye, g, CLEARANCE)) return g
        var best: Vector3? = null
        for (i in 1..6) {
            val o = outward * (DODGE_STEP * i)
            if (!Blockers.hides(eye, g + o, CLEARANCE)) { best = o; break }
        }
        for (i in 1..6) {
            val o = Vector3(0f, DODGE_STEP * i, 0f)
            if (o.len() >= (best?.len() ?: Float.MAX_VALUE)) break
            if (!Blockers.hides(eye, g + o, CLEARANCE)) { best = o; break }
        }
        if (best == null) return g
        dodge = best
        Log.i(Game.TAG, "harness: moved %s %.2f m to keep clear of a panel".format(if (best.y > 0f) "up" else "out", best.len()))
        return g + best
    }

    /** Notices the player turning toward it (catch) and looking away again (let go). */
    private fun watch(dt: Float, eye: Vector3) {
        val yaw = Gaze.yaw
        val d = if (yawWas.isNaN()) 0f else wrap(yaw - yawWas)
        yawWas = yaw
        // A turn to the left raises the yaw; its side is -1 on the left. Turning back the other way undoes it fast.
        val toward = -side * d
        sweep = (if (toward >= 0f) sweep + toward else sweep + 2f * toward).coerceAtLeast(0f) * exp(-dt / SWEEP_TAU)
        if (!caught && sweep > CATCH_SWEEP) {
            caught = true
            // Hold the frame from before the turn began: about where it hung when the player set out toward it.
            heldYaw = yaw - side * -sweep
            lookedAway = 0f
            Log.i(Game.TAG, "harness: caught (the player turned to it)")
        }
        if (!caught) return
        val at = pos ?: return
        val dx = at.x - eye.x; val dz = at.z - eye.z
        val len = sqrt(dx * dx + dz * dz).coerceAtLeast(1e-3f)
        val c = kotlin.math.cos(yaw); val s = sin(yaw)
        val facing = (dx * -s + dz * -c) / len
        lookedAway = if (facing < COS_AWAY) lookedAway + dt else 0f
        if (lookedAway > AWAY_S) {
            caught = false; sweep = 0f
            // Back to the periphery on whichever side of the face it is now, so it does not cross the view.
            if (!lastLeftOnly) side = if (dx * c + dz * -s > 0f) 1f else -1f
            Log.i(Game.TAG, "harness: let go, keeps to the ${if (side < 0) "left" else "right"}")
        }
    }

    private fun wrap(a: Float): Float {
        var x = a
        while (x > Math.PI) x -= 2f * Math.PI.toFloat()
        while (x < -Math.PI) x += 2f * Math.PI.toFloat()
        return x
    }

    private fun ease(now: Float, target: Float, dt: Float, tau: Float): Float {
        val next = target + (now - target) * exp(-dt / tau)
        return if (kotlin.math.abs(next - target) < 0.002f) target else next
    }
}
