package com.jamesashley.agentjones.scene

import android.util.Log
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.core.Look
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Where everything stands, in the root's frame: the player at the origin's floor point looking down -Z. */
object Layout {
    /** The eye's height, read at launch. */
    var eye = 1.55f
    fun title() = Vector3(0f, eye, -1.25f)
    fun chat() = Vector3(-0.45f, eye - 0.02f, -1.1f)
    /** Over the chat's reply box (its lower edge), a little in front of the panel. */
    fun slot() = Vector3(-0.45f, eye - 0.268f, -1.085f)
    fun caption() = Vector3(0f, eye - 0.52f, -1.0f)
    fun cloud() = Vector3(0.24f, eye, -0.98f)
    fun optionHome(i: Int) = Vector3(if (i % 2 == 0) 0.06f else 0.42f, eye + if (i < 2) 0.13f else -0.15f, -0.78f)
    /** A label floats this far above its orb. */
    val LABEL_UP = Vector3(0f, 0.125f, 0f)
    /** The turn that makes a panel at [p] face the player. */
    fun facing(p: Vector3) = yawQuat(atan2(-p.x, -p.z))

    /** Half the width of the virtual room the circuits are drawn on, and its height. */
    const val ROOM_HALF = 1.9f
    const val ROOM_TALL = 2.5f
    /** A dragged answer is taken if released this close to the reply slot. */
    const val DROP_REACH = 0.16f
    const val OPTIONS = 4
}

private val CYAN = Color4(0.25f, 0.95f, 1f, 1f)
private val CYAN_HOT = Color4(0.75f, 1f, 1f, 1f)
private val RED = Color4(1f, 0.3f, 0.3f, 1f)

/**
 * The room Jones wakes in: the dark dome, circuits on four virtual walls around the player, the vector database's
 * cloud, the answers that come out of it and the slot they are dropped into. All under [root].
 *
 * The walls are virtual for now (a square room 3.8 m across): drawing on the real walls found by the room scan comes
 * next, with these as the fallback when the scan finds nothing or is not allowed.
 */
class Room(private val root: Entity) {
    private lateinit var dome: Entity
    private lateinit var domeMat: UnlitMaterial
    private val traces = ArrayList<Entity>()
    private val lit = ArrayList<Entity>()
    private lateinit var litMat: UnlitMaterial
    private lateinit var cloud: Entity
    private lateinit var slot: Entity
    private lateinit var slotMat: UnlitMaterial
    private val orbs = ArrayList<Orb>()

    var labels: List<Entity?> = emptyList()

    private var darkness = 0f
    private var circuits = 0f
    private var cloudShown = 0f
    private var time = 0f

    private class Orb(val entity: Entity, val material: UnlitMaterial, val index: Int) {
        var pos = PARKED
        var out = 0f
        var dragging = false
        var flash = 0f
        var taken = false
    }

    fun build() {
        domeMat = UnlitMaterial.create(com.pico.spatial.core.ecs.resource.BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.0f, 0.004f, 0.012f, 1f))
            setOpacity(0f)
            setDepthWrite(false)
            setCullingMode(com.pico.spatial.core.ecs.resource.MaterialCullingMode.NONE)
        }
        // Hindsight: a 3 m dome drew on the emulator where an 8 m one did not; a negative sort bias draws it first.
        dome = ModelEntity(MeshResource.createSphere(2.8f), domeMat).place(Vector3(0f, Layout.eye, 0f))
        dome.components.set(SortAsUIElementComponent(-1000f))
        root.addChild(dome)

        val traceMat = glow(CYAN, 0.22f)
        litMat = glow(CYAN_HOT, 0f)
        val rnd = Random(7)
        for (wall in 0 until 4) {
            val (dim, hot) = circuitWall(wall, rnd)
            traces += meshEntity("traces$wall", traceMat) { dim(this) }.place(PARKED)
            lit += meshEntity("lit$wall", litMat) { hot(this) }.place(PARKED)
        }
        // Drawn after the dome and before everything else, so the panels are never crossed by a trace.
        (traces + lit).forEach { it.components.set(SortAsUIElementComponent(-500f)); root.addChild(it) }

        cloud = meshEntity("cloud", glow(CYAN, 0.8f)) { cloudPoints(this) }.place(PARKED)
        root.addChild(cloud)

        slotMat = glow(CYAN, 0.5f)
        slot = meshEntity("slot", slotMat) {
            val n = Vector3(0f, 0f, 1f)
            val w = 0.56f; val h = 0.06f
            strip(Vector3(-w / 2, -h / 2, 0f), Vector3(w / 2, -h / 2, 0f), 0.006f, n)
            strip(Vector3(-w / 2, h / 2, 0f), Vector3(w / 2, h / 2, 0f), 0.006f, n)
            strip(Vector3(-w / 2, -h / 2, 0f), Vector3(-w / 2, h / 2, 0f), 0.006f, n)
            strip(Vector3(w / 2, -h / 2, 0f), Vector3(w / 2, h / 2, 0f), 0.006f, n)
        }.place(PARKED)
        root.addChild(slot)

        val sphere = MeshResource.createSphere(0.032f)
        for (i in 0 until Layout.OPTIONS) {
            val m = glow(CYAN, 0.95f)
            val e = ModelEntity(sphere, m).place(PARKED)
            e.components.set(InteractableComponent())
            e.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3(0.11f, 0.11f, 0.11f))), physicsMaterial = PhysicsMaterialResource()))
            e.components.set(HoverEffectComponent())
            root.addChild(e)
            orbs += Orb(e, m, i)
        }
        Log.i(Game.TAG, "room built")
    }

    /** The answer orb [entity] is, if it is one. */
    fun orbOf(entity: Entity?): Int? = entity?.let { e -> orbs.firstOrNull { it.entity.id == e.id }?.index }

    fun dragStart(i: Int) { orbs.getOrNull(i)?.dragging = true }

    fun dragBy(i: Int, delta: Vector3) {
        val o = orbs.getOrNull(i) ?: return
        o.pos = o.pos + delta
    }

    /** The drag ended. True if the orb was let go over the reply slot. */
    fun dragEnd(i: Int): Boolean {
        val o = orbs.getOrNull(i) ?: return false
        o.dragging = false
        return (o.pos - Layout.slot()).len() < Layout.DROP_REACH
    }

    /** The answer was taken: it flies into the slot. */
    fun taken(i: Int) { orbs.getOrNull(i)?.taken = true }

    /** The answer was refused: it flashes and goes home. */
    fun refused(i: Int) { orbs.getOrNull(i)?.flash = 1f }

    /**
     * One frame. [title] the title is up; [blackout] a session has ended; [options] how many answers the open pick has
     * (0 when none is open).
     */
    fun update(dt: Float, look: Look, title: Boolean, blackout: Boolean, options: Int) {
        time += dt
        val wantDark = when {
            blackout -> 1f
            title -> 0.75f
            look == Look.DARK -> 0.97f
            else -> 0.95f
        }
        darkness = ease(darkness, wantDark, dt, if (wantDark > darkness) 0.25f else 1.2f)
        domeMat.setOpacity(darkness)

        val wantCircuits = if (blackout || title || look == Look.DARK) 0f else 1f
        circuits = if (wantCircuits < circuits) ease(circuits, wantCircuits, dt, 0.15f) else ease(circuits, wantCircuits, dt, 1.4f)
        val wallsOn = circuits > 0.01f
        for (i in 0 until 4) {
            val at = if (wallsOn) Vector3(0f, 0f, 0f) else PARKED
            traces[i].move(at); lit[i].move(at)
            traces[i].fade(circuits * flicker(i))
        }
        litMat.setOpacity(circuits * (0.15f + 0.55f * (0.5f + 0.5f * sin(time * 1.7f))))

        val wantCloud = if (!blackout && !title && look == Look.CLOUD) 1f else 0f
        cloudShown = ease(cloudShown, wantCloud, dt, 0.5f)
        cloud.move(if (cloudShown > 0.01f) Layout.cloud() else PARKED, yawQuat(time * 0.12f), 0.6f + 0.4f * cloudShown)
        cloud.fade(cloudShown)

        val picking = options > 0 && !blackout
        slot.move(if (picking) Layout.slot() else PARKED, Layout.facing(Layout.slot()))
        val near = orbs.any { it.dragging && (it.pos - Layout.slot()).len() < Layout.DROP_REACH }
        slotMat.setBaseColor(if (near) CYAN_HOT else CYAN)
        slotMat.setOpacity(if (near) 1f else 0.35f + 0.25f * sin(time * 3f))

        for (o in orbs) {
            val active = picking && o.index < options && !o.taken
            if (!picking) { o.taken = false; o.out = 0f; o.dragging = false }
            if (o.taken) {
                o.pos = lerp(o.pos, Layout.slot(), (dt * 8f).coerceAtMost(1f))
                if ((o.pos - Layout.slot()).len() < 0.01f) o.out = 0f
            } else if (active) {
                o.out = (o.out + dt / 0.7f).coerceAtMost(1f)
                if (!o.dragging) {
                    val home = Layout.optionHome(o.index)
                    o.pos = if (o.out < 1f) lerp(Layout.cloud(), home, smooth(o.out)) else lerp(o.pos, home, (dt * 6f).coerceAtMost(1f))
                }
            }
            o.flash = (o.flash - dt * 1.5f).coerceAtLeast(0f)
            o.material.setBaseColor(if (o.flash > 0f) RED else if (o.dragging) CYAN_HOT else CYAN)
            val shown = (active || (o.taken && o.out > 0f))
            o.entity.move(if (shown) o.pos else PARKED, null, 0.4f + 0.6f * smooth(o.out))
            labels.getOrNull(o.index)?.let { label ->
                val at = o.pos + Layout.LABEL_UP
                label.move(if (active && o.out > 0.6f) at else PARKED, Layout.facing(at))
            }
        }
    }

    private fun flicker(wall: Int): Float {
        // Now and then a wall stutters, like a bad contact.
        val t = time * 0.9f + wall * 2.3f
        return if (sin(t * 3.1f) > 0.97f) 0.4f else 1f
    }

    private fun ease(now: Float, target: Float, dt: Float, tau: Float): Float {
        val next = target + (now - target) * exp(-dt / tau)
        return if (kotlin.math.abs(next - target) < 0.002f) target else next
    }

    private fun smooth(t: Float) = t * t * (3 - 2 * t)

    /**
     * The traces for wall [wall] (0 ahead, then clockwise), as two builders: the dim board and the lit signals.
     * Random walks on a 5 cm grid, turning at right angles or 45 degrees, each ending in a pad.
     */
    private fun circuitWall(wall: Int, rnd: Random): Pair<(MeshBuilder) -> Unit, (MeshBuilder) -> Unit> {
        val angle = -wall * (Math.PI / 2).toFloat()
        // The wall's centre, its along-the-wall direction and its normal (pointing in, at the player).
        val n = Vector3(-sin(angle), 0f, cos(angle)) * -1f
        val centre = Vector3(sin(angle) * -Layout.ROOM_HALF, 0f, -cos(angle) * Layout.ROOM_HALF)
        val along = UP.cross(n).normalized()
        val g = 0.05f
        val cols = (2 * Layout.ROOM_HALF / g).toInt() - 2
        val rows = (Layout.ROOM_TALL / g).toInt() - 2
        fun at(c: Int, r: Int) = centre + along * ((c - cols / 2) * g) + UP * (0.1f + r * g) + n * 0.01f
        val used = HashSet<Int>()
        val paths = ArrayList<List<Pair<Int, Int>>>()
        val dirs = listOf(0 to 1, 1 to 0, -1 to 0, 1 to 1, -1 to 1, 0 to -1)
        repeat(70) {
            var c = rnd.nextInt(cols); var r = rnd.nextInt(rows)
            if (!used.add(c * 1000 + r)) return@repeat
            val path = arrayListOf(c to r)
            var d = dirs[rnd.nextInt(dirs.size)]
            for (step in 0 until 6 + rnd.nextInt(14)) {
                if (rnd.nextFloat() < 0.35f) d = dirs[rnd.nextInt(dirs.size)]
                val len = 1 + rnd.nextInt(4)
                var moved = false
                for (k in 0 until len) {
                    val nc = c + d.first; val nr = r + d.second
                    if (nc !in 0 until cols || nr !in 0 until rows || !used.add(nc * 1000 + nr)) break
                    c = nc; r = nr; moved = true
                }
                if (moved) path += c to r
            }
            if (path.size > 2) paths += path
        }
        fun draw(b: MeshBuilder, subset: List<List<Pair<Int, Int>>>, width: Float) {
            for (p in subset) {
                for (k in 0 until p.size - 1) b.strip(at(p[k].first, p[k].second), at(p[k + 1].first, p[k + 1].second), width, n)
                b.square(at(p.first().first, p.first().second), 0.022f, along, UP)
                b.square(at(p.last().first, p.last().second), 0.03f, along, UP)
            }
        }
        val hot = paths.filterIndexed { i, _ -> i % 4 == wall % 4 }
        return Pair({ b -> draw(b, paths, 0.007f) }, { b -> draw(b, hot, 0.009f) })
    }

    /** The vector database: clusters of meaning, each a knot of points with threads to its nearest neighbours. */
    private fun cloudPoints(b: MeshBuilder) {
        val rnd = Random(11)
        val centres = List(7) { Vector3(rnd.gauss() * 0.11f, rnd.gauss() * 0.09f, rnd.gauss() * 0.11f) }
        val pts = ArrayList<Vector3>()
        for (c in centres) repeat(60) { pts += c + Vector3(rnd.gauss() * 0.045f, rnd.gauss() * 0.045f, rnd.gauss() * 0.045f) }
        repeat(80) { pts += Vector3(rnd.gauss() * 0.16f, rnd.gauss() * 0.13f, rnd.gauss() * 0.16f) }
        pts.forEach { b.cube(it, 0.006f + rnd.nextFloat() * 0.004f) }
        val n = Vector3(0f, 0f, 1f)
        for ((i, p) in pts.withIndex()) {
            if (i % 3 != 0) continue
            val near = pts.filter { it !== p }.minByOrNull { (it - p).len() } ?: continue
            b.strip(p, near, 0.0016f, n)
        }
    }
}

private fun Random.gauss(): Float {
    // Box-Muller, enough for scattering points.
    val u = nextFloat().coerceAtLeast(1e-6f); val v = nextFloat()
    return (kotlin.math.sqrt(-2f * kotlin.math.ln(u)) * cos(2f * Math.PI.toFloat() * v))
}
