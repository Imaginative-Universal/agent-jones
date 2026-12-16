package com.jamesashley.agentjones.scene

import android.util.Log
import com.jamesashley.agentjones.Game
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import kotlin.random.Random

/**
 * Now and then a pulse runs along a trace of the wall circuits: a bright head with a fading tail, fast as a spark on
 * a wire, that flashes on the pad where the trace ends. Usually one at a time, every few seconds; now and then a surge
 * of three on different traces at once. Seen only while the circuits are (it takes their strength), cyan, or magenta
 * in the network.
 */
class WallSparks(private val root: Entity) {
    /** One trace, as points in the root's frame, with the distance along it at each point. */
    private class Path(val pts: List<Vector3>, val at: FloatArray) { val length get() = at.last() }

    private class Spark(val head: Entity, val halo: Entity, val tail: List<Entity>, val glow: Params? = null) {
        var path: Path? = null
        var s = 0f
        var speed = 1f
        /** Set once the head reaches the end pad: the flash's age, s; -1 while running. */
        var flash = -1f
    }

    private var paths: List<Path> = emptyList()
    private val sparks = ArrayList<Spark>()
    private lateinit var hot: UnlitMaterial
    private lateinit var soft: UnlitMaterial
    private val rnd = Random(System.nanoTime())
    private var wait = 3f
    private var neon: Boolean? = null
    /** All sparks parked: nothing to move until the circuits come back. */
    private var idle = false

    fun build() {
        hot = glow(CORE)
        soft = glow(GLOW)
        repeat(MAX) {
            fun ball(r: Float, m: UnlitMaterial) = ModelEntity(MeshResource.createSphere(r), m).also {
                it.components.set(SortAsUIElementComponent(-499f)); root.addChild(it.place(PARKED))
            }
            // The head's glow: a soft light round it (the Halo graph), or a faint flat ball if that fails to load.
            val g = Shaders.params("Halo") { set("Inner", 0f); set("Gain", 0f) }
            val halo = if (g != null) ModelEntity(MeshResource.createSphere(0.045f), g.material).also {
                it.components.set(SortAsUIElementComponent(-499f)); root.addChild(it.place(PARKED))
            } else ball(0.04f, soft)
            sparks += Spark(ball(0.014f, hot), halo, (1..TAIL).map { k -> ball(0.011f * (1f - k / (TAIL + 3f)), hot) }, g)
        }
    }

    /** The traces drawn now (each a list of points along one trace, root frame). */
    fun setPaths(traces: List<List<Vector3>>) {
        paths = traces.filter { it.size >= 2 }.map { pts ->
            val at = FloatArray(pts.size)
            for (i in 1 until pts.size) at[i] = at[i - 1] + (pts[i] - pts[i - 1]).len()
            Path(pts, at)
        }.filter { it.length > 0.25f }
        sparks.forEach { it.path = null }
        Log.i(Game.TAG, "sparks: ${paths.size} traces")
    }

    /** One frame. [strength] how strongly the circuits show now (0: gone); [network] the magenta look; [busy] the credits: a storm. */
    fun update(dt: Float, strength: Float, network: Boolean, busy: Boolean = false) {
        if (neon != network) {
            neon = network
            hot.setBaseColor(if (network) CORE_NEON else CORE)
            soft.setBaseColor(if (network) GLOW_NEON else GLOW)
            sparks.forEach { it.glow?.set("Color", if (network) GLOW_NEON else GLOW) }
        }
        if (strength < 0.05f || paths.isEmpty()) {
            // Put away once, not every frame: most of the game shows no circuits.
            if (!idle) { sparks.forEach { park(it); it.path = null }; idle = true }
            return
        }
        idle = false
        wait -= dt
        if (wait <= 0f) {
            // Mostly one; a surge of three one time in five.
            val n = if (rnd.nextFloat() < 0.2f) 3 else 1
            repeat(n) { launch() }
            wait = if (busy) 0.25f + rnd.nextFloat() * 0.6f else 2f + rnd.nextFloat() * 4f
        }
        for (sp in sparks) {
            val p = sp.path ?: continue
            val bright = strength.coerceIn(0f, 1f) * (0.75f + 0.25f * rnd.nextFloat())
            if (sp.flash < 0f) {
                sp.s += sp.speed * dt
                if (sp.s >= p.length) { sp.s = p.length; sp.flash = 0f }
            } else sp.flash += dt
            if (sp.flash > FLASH) { park(sp); sp.path = null; continue }
            val head = point(p, sp.s)
            val fl = if (sp.flash < 0f) 0f else sp.flash / FLASH
            // At the pad the head swells and goes out; the tail catches up into it.
            sp.head.move(head, null, 1f + 2.5f * fl)
            sp.head.fade(bright * (1f - fl))
            sp.halo.move(head, null, 1f + 1.5f * fl)
            if (sp.glow != null) sp.glow.set("Gain", bright * 0.9f * (1f - fl) + 0.6f * fl * (1f - fl), 0.01f)
            else sp.halo.fade(bright * 0.16f * (1f - fl))
            for ((k, e) in sp.tail.withIndex()) {
                val back = (k + 1) * GAP * (1f - fl)
                if (sp.s - back < 0f) { e.move(PARKED); continue }
                e.move(point(p, sp.s - back))
                e.fade(bright * (1f - (k + 1f) / (TAIL + 1f)) * (1f - fl))
            }
        }
    }

    private fun launch() {
        val sp = sparks.firstOrNull { it.path == null } ?: return
        val busy = sparks.mapNotNull { it.path }.toSet()
        val free = paths.filter { it !in busy && it.length >= MIN_RUN }.ifEmpty { paths.filter { it !in busy } }
        // Mostly where the player is looking (within 50 degrees of the face), so a pulse is seen; now and then anywhere,
        // to be caught from the corner of the eye.
        val eye = Gaze.eye
        val ahead = if (eye == null || rnd.nextFloat() < 0.25f) free else {
            val fx = -kotlin.math.sin(Gaze.yaw); val fz = -kotlin.math.cos(Gaze.yaw)
            free.filter { p ->
                val m = p.pts[p.pts.size / 2]
                val dx = m.x - eye.x; val dz = m.z - eye.z; val d = kotlin.math.hypot(dx, dz)
                // In front, not too far, and not down at the skirting board or up at the ceiling.
                d > 0.3f && d < 6f && m.y > eye.y - 1.1f && m.y < eye.y + 0.8f && (dx * fx + dz * fz) / d > COS_VIEW
            }.ifEmpty { free }
        }
        val p = ahead.randomOrNull(rnd) ?: return
        sp.path = p; sp.s = 0f; sp.flash = -1f
        sp.speed = 0.55f + rnd.nextFloat() * 0.6f
        Log.d(Game.TAG, "sparks: %.2f m from (%.2f, %.2f, %.2f) at %.1f m/s".format(p.length, p.pts[0].x, p.pts[0].y, p.pts[0].z, sp.speed))
    }

    private fun park(sp: Spark) { sp.head.move(PARKED); sp.halo.move(PARKED); sp.tail.forEach { it.move(PARKED) } }

    private fun point(p: Path, s: Float): Vector3 {
        var i = 1
        while (i < p.pts.size - 1 && p.at[i] < s) i++
        val a = p.at[i - 1]; val b = p.at[i]
        val t = if (b > a) ((s - a) / (b - a)).coerceIn(0f, 1f) else 0f
        return lerp(p.pts[i - 1], p.pts[i], t)
    }

    private companion object {
        const val MAX = 4
        /** Traces shorter than this (m) are skipped when longer ones are free: a pulse on them is over too soon. */
        const val MIN_RUN = 0.45f
        /** cos 50 degrees: how far off the face a trace may be and still count as in view. */
        const val COS_VIEW = 0.64f
        const val TAIL = 12
        /** Spacing of the tail's dots, m. */
        const val GAP = 0.012f
        /** How long the end pad's flash lasts, s. */
        const val FLASH = 0.28f
        val CORE = Color4(0.85f, 1f, 1f, 1f)
        val GLOW = Color4(0.3f, 0.95f, 1f, 1f)
        val CORE_NEON = Color4(1f, 0.85f, 1f, 1f)
        val GLOW_NEON = Color4(1f, 0.35f, 0.95f, 1f)
    }
}
