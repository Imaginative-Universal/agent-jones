package com.jamesashley.agentjones.scene

import android.util.Log
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.platform.WallSpan
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * The scans that run over the room as the circuits come on. The owner asked for no scan to look like the one before
 * (17 December): each is drawn from a kind (a line rising up the walls, falling from the top, running across each wall,
 * a curtain of laser lines crossing the room from one wall to the other, or a curtain turning round the player), a
 * direction, a colour, a way the light moves along it, and sometimes a ring spreading over the floor. A combination
 * is not used again until every one has been.
 *
 * Meshes are made when first needed or ahead, one a frame (a mesh costs about 15 ms); a kind whose meshes are not
 * ready yet is not chosen.
 */
class Scans(private val root: Entity) {
    private enum class Kind { RISE, FALL, ALONG, SWEEP_X, SWEEP_Z, SPIN }

    /** How light moves along the line: the Tube graph's pulses, and a flicker in its brightness. */
    private class Effect(val name: String, val pulse: Float, val density: Float, val speed: Float, val flicker: Boolean = false)

    private val effects = listOf(
        Effect("glow", 0.3f, 3f, 2f),
        Effect("solid", 0f, 1f, 0f),
        Effect("dashes", 1f, 9f, 6f),
        Effect("throb", 0.85f, 0.7f, 0.6f),
        Effect("flicker", 0.5f, 5f, 3f, flicker = true),
    )
    private val colours = listOf(
        "cyan" to Color4(0.75f, 1f, 1f, 1f),
        "magenta" to Color4(1f, 0.75f, 1f, 1f),
        "amber" to Color4(1f, 0.82f, 0.45f, 1f),
        "ice" to Color4(0.9f, 0.95f, 1f, 1f),
        "green" to Color4(0.6f, 1f, 0.7f, 1f),
        "violet" to Color4(0.78f, 0.62f, 1f, 1f),
        "coral" to Color4(1f, 0.62f, 0.52f, 1f),
    )

    private val tube: Params? = Shaders.params("Tube") { set("Gain", 0f) }
    private val ringTube: Params? = Shaders.params("Tube") { set("Gain", 0f) }

    private var spans: List<WallSpan> = emptyList()
    private var floorY = 0f
    private var tall = Layout.ROOM_TALL
    private var minX = -2f; private var maxX = 2f; private var minZ = -2f; private var maxZ = 2f

    /** The line along the foot of every wall (rise and fall), from [Room.prepareWalls]. */
    private var feet: Entity? = null
    private val walls = ArrayList<Entity>()            // ALONG: one upright line per wall, at its base
    private var sheetX: Entity? = null                 // SWEEP_X: a curtain in the plane x = c
    private var sheetZ: Entity? = null                 // SWEEP_Z: a curtain in the plane z = c
    private var arm: Entity? = null                    // SPIN: a curtain from the player out to the walls
    private var ring: Entity? = null                   // the floor ring, radius 1 (scaled)
    private val pending = ArrayDeque<() -> Unit>()

    private val used = HashSet<String>()
    private var rnd = Random(System.nanoTime())

    private var kind = Kind.RISE
    private var dir = 1f
    private var bounce = false
    private var effect = effects[0]
    private var withRing = false
    private var t = -1f
    private var dur = 2f

    /** New walls: the scans fit them. [feetMesh] is the line along the foot of every wall. */
    fun setRoom(use: List<WallSpan>, feetMesh: MeshBuilder, tallest: Float) {
        clear()
        spans = use; tall = tallest
        floorY = use.minOfOrNull { it.base.y } ?: Layout.floor
        val ends = use.flatMap { s -> listOf(s.base - s.along * (s.width / 2), s.base + s.along * (s.width / 2)) }
        if (ends.isNotEmpty()) { minX = ends.minOf { it.x }; maxX = ends.maxOf { it.x }; minZ = ends.minOf { it.z }; maxZ = ends.maxOf { it.z } }
        val m = tube?.material ?: return
        feet = meshEntity("scan", m, feetMesh).place(PARKED).also { add(it) }
        // The rest ahead of time, one a frame.
        for ((i, s) in use.withIndex()) pending += {
            walls += meshEntity("scanWall$i", m) {
                val o = s.normal * 0.014f
                strip(o, o + UP * s.height, 0.022f, s.normal); strip(o, o + UP * s.height, 0.16f, s.normal)
            }.place(PARKED).also { add(it) }
        }
        pending += { sheetZ = curtain("scanSheetZ", maxX - minX + 0.2f, centred = true).also { add(it) } }
        pending += { sheetX = curtain("scanSheetX", maxZ - minZ + 0.2f, centred = true).also { add(it) } }
        pending += { arm = curtain("scanArm", reach(), centred = false).also { add(it) } }
        ringTube?.material?.let { r -> pending += {
            ring = meshEntity("scanRing", r) {
                val n = 72
                for (i in 0 until n) {
                    val a0 = 2 * PI.toFloat() * i / n; val a1 = 2 * PI.toFloat() * (i + 1) / n
                    val p0 = Vector3(cos(a0), 0f, sin(a0)); val p1 = Vector3(cos(a1), 0f, sin(a1))
                    strip(p0, p1, 0.006f, UP, u0 = i / n.toFloat() * 6.3f); strip(p0, p1, 0.03f, UP, u0 = i / n.toFloat() * 6.3f)
                }
            }.place(PARKED).also { add(it) }
        } }
    }

    private fun add(e: Entity) { e.components.set(SortAsUIElementComponent(-499f)); root.addChild(e) }

    /** Scans of rooms before this one: parked, never removed (removing them closed the shared tube material, and the
     *  next room's scans then crashed on "a closed ShaderGraphMaterial": seen 17 Dec when the walls changed). */
    private val retired = ArrayList<Entity>()

    private fun clear() {
        (listOfNotNull(feet, sheetX, sheetZ, arm, ring) + walls).forEach { it.move(PARKED); retired += it }
        feet = null; sheetX = null; sheetZ = null; arm = null; ring = null; walls.clear(); pending.clear(); t = -1f
    }

    /** From the player out to the farthest corner of the walls. */
    private fun reach() = max(max(hypot(minX, minZ), hypot(maxX, maxZ)), max(hypot(minX, maxZ), hypot(maxX, minZ))) + 0.2f

    /**
     * A curtain of light in its own x-y plane, [w] wide ([centred] on x = 0, or from 0 out to [w]), floor to ceiling:
     * a bright edge all round and five fine laser lines across it.
     */
    private fun curtain(name: String, w: Float, centred: Boolean): Entity {
        val m = tube!!.material
        val x0 = if (centred) -w / 2 else 0f; val x1 = if (centred) w / 2 else w
        val n = Vector3(0f, 0f, 1f)
        return meshEntity(name, m) {
            val bl = Vector3(x0, 0f, 0f); val br = Vector3(x1, 0f, 0f); val tl = Vector3(x0, tall, 0f); val tr = Vector3(x1, tall, 0f)
            for ((a, b) in listOf(bl to br, tl to tr)) { strip(a, b, 0.024f, n); strip(a, b, 0.14f, n) }
            for ((a, b) in listOf(bl to tl, br to tr)) { strip(a, b, 0.018f, n); strip(a, b, 0.08f, n) }
            for (i in 1..5) { val y = tall * i / 6f; strip(Vector3(x0, y, 0f), Vector3(x1, y, 0f), 0.007f, n) }
        }.place(PARKED)
    }

    /** One frame: makes a waiting mesh, and runs the scan if one is going. */
    fun update(dt: Float) {
        pending.removeFirstOrNull()?.invoke()
        if (t < 0f) return
        t += dt
        val k0 = (t / dur).coerceIn(0f, 1f)
        if (t >= dur) { stop(); return }
        // Bounce: there and back, the return shorter. Otherwise an ease out.
        val k = if (bounce) { if (k0 < 0.62f) ease(k0 / 0.62f) else 1f - 0.55f * ease((k0 - 0.62f) / 0.38f) } else ease(k0)
        val env = smooth(0f, 0.08f, k0) * (1f - smooth(0.82f, 1f, k0))
        val gain = 1.7f * env * (if (effect.flicker) 0.55f + 0.45f * (if (rnd.nextFloat() < 0.18f) 0.1f else 1f) else 1f)
        tube?.set("Gain", gain, 0.01f)
        val f = floorY
        when (kind) {
            Kind.RISE -> feet?.move(Vector3(0f, tall * k, 0f))
            Kind.FALL -> feet?.move(Vector3(0f, tall * (1f - k), 0f))
            Kind.ALONG -> for ((i, s) in spans.withIndex()) {
                val hw = s.width / 2
                walls.getOrNull(i)?.move(s.base + s.along * (dir * (-hw + 2 * hw * k)))
            }
            Kind.SWEEP_X -> sheetX?.move(Vector3(if (dir > 0) minX + (maxX - minX) * k else maxX - (maxX - minX) * k, f, (minZ + maxZ) / 2),
                yawQuat(PI.toFloat() / 2))
            Kind.SWEEP_Z -> sheetZ?.move(Vector3((minX + maxX) / 2, f, if (dir > 0) minZ + (maxZ - minZ) * k else maxZ - (maxZ - minZ) * k))
            Kind.SPIN -> arm?.move(Vector3(0f, f, 0f), yawQuat(startYaw + dir * 2 * PI.toFloat() * k))
        }
        if (withRing) {
            ringTube?.set("Gain", 1.4f * env, 0.01f)
            ring?.move(Vector3(0f, f + 0.01f, 0f), scale = 0.15f + reach() * ease(k0))
        }
    }

    private var startYaw = 0f

    /** Starts a scan unlike any before it. */
    fun start() {
        val kinds = Kind.entries.filter { ready(it) }
        if (kinds.isEmpty()) return
        var sig = ""
        for (attempt in 0 until 80) {
            kind = kinds[rnd.nextInt(kinds.size)]
            dir = if (rnd.nextBoolean()) 1f else -1f
            bounce = kind in setOf(Kind.RISE, Kind.FALL, Kind.ALONG) && rnd.nextFloat() < 0.35f
            val c = colours[rnd.nextInt(colours.size)]
            effect = effects[rnd.nextInt(effects.size)]
            withRing = ring != null && rnd.nextFloat() < 0.45f
            sig = "${kind.name}/${if (kind == Kind.RISE || kind == Kind.FALL) "" else dir}/${if (bounce) "bounce" else ""}/${c.first}/${effect.name}/${if (withRing) "ring" else ""}"
            if (sig !in used) {
                tube?.set("Color", c.second)
                // The ring in a second colour, never the line's own.
                val rc = colours.filter { it != c }[rnd.nextInt(colours.size - 1)]
                ringTube?.set("Color", rc.second)
                break
            }
            if (attempt == 79) used.clear()
        }
        used += sig
        for (p in listOfNotNull(tube, ringTube)) { p.set("Pulse", effect.pulse); p.set("Density", effect.density); p.set("Speed", effect.speed) }
        dur = when (kind) {
            Kind.RISE, Kind.FALL -> 1.8f + rnd.nextFloat() * 0.8f
            Kind.ALONG -> 2.0f + rnd.nextFloat() * 1.0f
            Kind.SWEEP_X, Kind.SWEEP_Z -> 2.4f + rnd.nextFloat() * 1.0f
            Kind.SPIN -> 2.6f + rnd.nextFloat() * 1.0f
        }
        if (bounce) dur *= 1.35f
        startYaw = rnd.nextFloat() * 2 * PI.toFloat()
        t = 0f
        Log.i(Game.TAG, "room: scan $sig over %.1f s (%d used)".format(dur, used.size))
    }

    private fun ready(k: Kind) = when (k) {
        Kind.RISE, Kind.FALL -> feet != null
        Kind.ALONG -> spans.isNotEmpty() && walls.size == spans.size
        Kind.SWEEP_X -> sheetX != null
        Kind.SWEEP_Z -> sheetZ != null
        Kind.SPIN -> arm != null
    }

    private fun stop() {
        t = -1f
        tube?.set("Gain", 0f); ringTube?.set("Gain", 0f)
        (listOfNotNull(feet, sheetX, sheetZ, arm, ring) + walls).forEach { it.move(PARKED) }
    }

    private fun ease(x: Float) = x.coerceIn(0f, 1f).let { it * (2f - it) }
    private fun smooth(a: Float, b: Float, x: Float) = ((x - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
}
