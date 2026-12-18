package com.jamesashley.agentjones.scene

import android.util.Log
import com.jamesashley.agentjones.Game
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * The holodeck (ported from the FUI Lab's "Holodeck Grid" scene, `fui-lab/apps/holodeck`): a virtual 4 x 4 x 2.6 m room
 * centred on the player at [Layout.floor], its floor, walls and ceiling carrying a glowing yellow-orange 0.5 m grid in
 * ~1.5 m tiles, and a free-standing arch 1.9 m ahead. Everything is additive light (a thin core and a 4x wider dim
 * sleeve per line): it shows only over a dark room (the game's DARK look).
 *
 * - Activation (6.5 s, when [update]'s `on` turns true): comet lines race along the floor seams, up the corners and
 *   round the ceiling; the grid floods out from the feet (floor first, ceiling last) behind a floor ripple ring; the
 *   arch grows up out of the floor.
 * - Programs build in with a ripple from the arch's base (Night Sky, Forest Glade, Ocean) and dissolve back to the grid.
 *   `tour` cycles NIGHT -> FOREST -> OCEAN -> GRID every [TOUR_S] s; without it the current program stays.
 * - BED (Jones going to sleep, [sleep]): a wire bed builds in 1.35 m ahead with a ripple; then over [SLEEP_S] s the
 *   other program dissolves, the grid goes out tile by tile from the walls in towards the bed, the arch dims, a few
 *   motes drift over the bed, and the last light, a soft glow on the pillow, fades out; then [onAsleep] once.
 * - Exit (`on` false): programs dissolve, the grid retracts (the flood reversed), the arch sinks; all parks.
 *
 * Meshes (about 170) are built from a queue in [update], a 12 ms budget a frame (a mesh costs ~15 ms, so mostly one a
 * frame; about 2.5 s in all). Nothing is ever removed (SDK 6.2.8 closes a removed entity's material): unused things
 * park at [PARKED]. Meshes that would ring the player (stars, horizon, sea, rings) are split into quarters (AGENTS.md:
 * a mesh spanning a whole ring round the player was culled wrongly).
 *
 * Sounds ([onSound]: name, volume, pitch):
 * - `swell`: activation begins (the lab's: a 3.8 s low swell, 55/82 Hz with a rising partial).
 * - `chirp`: the room is live; a program chosen; exit (pitch 0.8); the bed chosen (pitch 0.85).
 * - `shimmer`: a program (or the bed) builds in (a bright 1.6 s glassy cluster).
 * - `dissolve`: a program dissolves; exit (a 1.5 s gated noise falling).
 * - `settle`: the sleep animation starts (a soft, slow, descending tone; new, not in the lab).
 * - `out`: the last light (the pillow's glow) starts to fade (a very soft low tone; new).
 * Loops ([onLoop]: name, volume; called when a volume changes, 0 when silent; start them looped at 0):
 * - `hum` (the lab's 60 Hz room hum, follows the grid), `crickets` (Night Sky), `birds` (Forest Glade), `sea` (Ocean).
 */
class Holodeck(private val root: Entity) {
    enum class Program { GRID, NIGHT, FOREST, OCEAN, BED }

    /** Sounds: name, volume, pitch. Names: swell, chirp, shimmer, dissolve, settle, out (see the class KDoc). */
    var onSound: ((String, Float, Float) -> Unit)? = null
    /** Looped beds: name, volume (hum, crickets, birds, sea). Called only when a volume changes. */
    var onLoop: ((String, Float) -> Unit)? = null
    /** Called once when the BED program has finished its sleep animation (lights out). */
    var onAsleep: (() -> Unit)? = null

    /** True while the SLEEP control is offered (the BED program not yet chosen). */
    val offeringSleep: Boolean get() = pillWanted

    /** The program showing (or building in). */
    val program: Program get() = Program.values()[prog]

    /** True if [e] is the SLEEP control. */
    fun owns(e: Entity?): Boolean = e != null && pillHit != null && e === pillHit

    /** The program whose button [e] is (the three round buttons on the arch's left post), or null. */
    fun programOf(e: Entity?): Program? = e?.let { t -> pickHits.indexOfFirst { it === t }.takeIf { it >= 0 }?.let { PICKS[it] } }

    /** Chooses BED: builds the bed, then the sleep animation, then [onAsleep]. Held until the room is live. */
    fun sleep() {
        if (bedChosen || pendingBed) return
        when (phase) {
            Phase.LIVE -> chooseBed()
            Phase.IDLE, Phase.ACT -> pendingBed = true
            else -> {}
        }
    }

    /** Chooses a program by hand (BED goes through [sleep]). A running tour picks the next one at its next step. */
    fun select(p: Program) {
        // Chosen by hand (owner, 17 Dec: the player chooses the worlds): the tour stops for good this time round.
        manual = true
        if (p == Program.BED) sleep() else selectIdx(if (p.ordinal == prog) GRID else p.ordinal)
    }

    /**
     * One frame. [on]: the holodeck is up (false: everything retracts and parks). [tour]: cycle the programs every
     * [TOUR_S] s while waiting. [offerSleep]: show the SLEEP control on the arch's right post.
     */
    fun update(dt: Float, on: Boolean, tour: Boolean, offerSleep: Boolean) {
        val d = dt.coerceIn(0f, 0.1f)
        runJobs()
        offer = offerSleep
        if (abs(Layout.floor - deckY) > 0.001f) { deckY = Layout.floor; deck.move(Vector3(0f, deckY, 0f)) }
        when (phase) {
            Phase.IDLE -> if (on && coreBuilt) beginAct() else { idle(); return }
            Phase.ASLEEP -> {
                if (!on) { phase = Phase.IDLE; log("off (was asleep)") }
                idle(); return
            }
            Phase.EXIT -> {}
            else -> if (!on) beginExit()
        }
        allParked = false
        clock += d
        phaseUpdate(d)
        if (phase == Phase.IDLE) { idle(); return }
        if (phase == Phase.LIVE) tourUpdate(d, tour)
        programsUpdate(d)
        if (prog == BED && phase == Phase.LIVE && bed.ready) bedT += d
        val sleeping = prog == BED && phase == Phase.LIVE && bedT > BED_BUILD
        val sleepT = if (sleeping) bedT - BED_BUILD else 0f
        gridUpdate(sleeping, sleepT)
        archUpdate(sleeping, sleepT)
        cometsUpdate()
        skyUpdate()
        forestUpdate()
        oceanUpdate()
        bedUpdate(sleeping, sleepT)
        ripplesUpdate(d)
        pillUpdate(d); picksUpdate(d)
        val pres = smooth(reveal / rMax) * (if (sleeping) 1f - smooth(sleepT / 5f) else 1f)
        loop("hum", 0.11f * pres)
        loop("crickets", 0.32f * smooth(progK[NIGHT]))
        loop("birds", 0.28f * smooth(progK[FOREST]))
        loop("sea", 0.34f * smooth(progK[OCEAN]) * (if (sleeping) 1f - smooth(sleepT / 3f) else 1f))
        if (fallAsleep) {
            fallAsleep = false
            phase = Phase.ASLEEP
            parkAll()
            log("asleep")
            onAsleep?.invoke()
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // State

    private enum class Phase { IDLE, ACT, LIVE, EXIT, ASLEEP }
    private var phase = Phase.IDLE
    private var actT = 0f
    private var exitT = 0f
    private var floodStarted = false
    private var reveal = 0f
    private var archK = 0f
    private var reveal0 = 0f
    private var arch0 = 0f
    private var prog = GRID
    private var bedChosen = false
    private var pendingBed = false
    private var clock = 0f
    private val progK = FloatArray(5)
    private val progT = FloatArray(5)
    private var bedT = 0f
    private var settled = false
    private var outSent = false
    private var asleepSent = false
    private var fallAsleep = false
    private var tourT = 0f
    private var tourNext = 1.5f
    private var tourIdx = 0
    private var offer = false
    private var pillWanted = false
    /** A program was picked by hand: no more touring. */
    private var manual = false
    // The program buttons: one glow and one pick box each, for [PICKS]; [picksK] is how far they are shown.
    private val pickGlows = ArrayList<Glow>()
    private val pickHits = ArrayList<Entity>()
    private var picksK = 0f
    private var picksShown = false
    private var pillK = 0f
    private var pillShown = false
    private var allParked = true
    private var coreBuilt = false
    private var fliesShown = false
    private var motesShown = false
    private val loops = HashMap<String, Float>()

    private val jobs = ArrayDeque<() -> Unit>()
    private val glows = ArrayList<Glow>()
    private val deck: Entity = Entity().place(Vector3(0f, Layout.floor, 0f)).also { root.addChild(it) }
    private var deckY = Layout.floor

    // ---- The room, in the deck's frame (floor at y 0, the player's feet at the origin, ahead is -z) ----
    private class Surf(val o: Vector3, val u: Vector3, val v: Vector3, val n: Vector3, val w: Float, val h: Float) {
        fun at(a: Float, b: Float) = o + u * a + v * b
    }
    private inner class Tile(val glow: Glow, val centre: Vector3) { val dBed = dist(centre, BED_CENTRE) }
    private val surfs = ArrayList<Surf>()
    private val tiles = ArrayList<Tile>()
    private val corners = listOf(Vector3(-HALF, 0f, -HALF), Vector3(HALF, 0f, -HALF), Vector3(HALF, 0f, HALF), Vector3(-HALF, 0f, HALF))
    private val perimLen = 8f * HALF
    private var rMax = 4.5f
    private var bedReach = 4f

    // ---- Things ----
    private val arch: Glow
    private val comet: Glow
    private val ripples = ArrayList<Ripple>()
    private val stars = ArrayList<Glow>()
    private val horizon = ArrayList<Glow>()
    private val moon: Glow
    private val tree: Glow
    private val treeSpots = Array(TREES) { TreeSpot() }
    private val flyMat = ArrayList<UnlitMaterial>()
    private val flies = ArrayList<Fly>()
    private val sea1: Glow
    private val sea2: Glow
    private val farSea: Glow
    private val horizonLine: Glow
    private val bed: Glow
    private val pillowGlow: Glow
    private var moteMat: UnlitMaterial? = null
    private val motes = ArrayList<Fly>()
    private val pill: Glow
    private val pillFill: Glow
    private var pillHit: Entity? = null

    private inner class Ripple(val g: Glow) {
        var on = false; var r = 0f; var speed = 1f; var maxR = 3f; var gain = 1f; var fade = 0f
        var at = ZERO; var n = UP
    }
    private class TreeSpot { var x = 0f; var z = 0f; var yaw = 0f; var scale = 0f; var delay = 0f }
    private class Fly(val e: Entity, val group: Int) { var cx = 0f; var cy = 0f; var cz = 0f; var ph = 0f; var sp = 1f }

    // ---------------------------------------------------------------------------------------------------------------
    // Light: a line-of-light object made of mesh parts (each a thin core and a wide sleeve), its own two materials

    private inner class Glow(val name: String, val color: Color4, val sleeveK: Float, val sort: Float) {
        val coreMat: UnlitMaterial = light()
        val sleeveMat: UnlitMaterial = light()
        val parts = ArrayList<Pair<MeshResource, MeshResource?>>()
        val holders = ArrayList<Entity>()
        var shown = false
        private var lastK = -1f
        val ready get() = holders.isNotEmpty()
        val holder: Entity? get() = holders.firstOrNull()

        init { glows += this }

        fun instance(): Entity {
            val h = Entity()
            for ((c, s) in parts) {
                h.addChild(ModelEntity(c, coreMat).also { it.components.set(SortAsUIElementComponent(sort)) })
                if (s != null) h.addChild(ModelEntity(s, sleeveMat).also { it.components.set(SortAsUIElementComponent(sort - 40f)) })
            }
            h.place(PARKED); deck.addChild(h); holders += h
            return h
        }

        /** Moves every instance (use for single-instance glows). */
        fun put(p: Vector3, r: Quat? = null, s: Float? = null) {
            if (holders.isEmpty()) return
            for (h in holders) h.move(p, r, s)
            shown = true
        }
        /** Shows a still glow at [p] (moves it only the first time). */
        fun still(p: Vector3 = ZERO) { if (!shown) put(p) }
        fun hide() {
            if (!shown) return
            for (h in holders) h.move(PARKED)
            shown = false
        }
        fun set(k: Float) {
            if (abs(k - lastK) < 0.003f) return
            lastK = k
            coreMat.setBaseColor(color.scaled(k))
            sleeveMat.setBaseColor(color.scaled(k * sleeveK))
        }
    }

    private fun mesh(name: String, b: MeshBuilder.() -> Unit): MeshResource? {
        val mb = MeshBuilder().apply(b)
        if (mb.isEmpty) return null
        return mb.build("holo-$name")
    }

    /** Queues a glow's meshes (core then sleeve, one job each, per part) and then its [instances]. */
    private fun glow2(name: String, color: Color4, sleeveK: Float, sort: Float, parts: Int, instances: Int,
                      core: MeshBuilder.(Int) -> Unit, sleeve: (MeshBuilder.(Int) -> Unit)?): Glow {
        val g = Glow(name, color, sleeveK, sort)
        for (p in 0 until parts) {
            var c: MeshResource? = null
            jobs.addLast { c = mesh("$name-c$p") { core(this, p) } }
            jobs.addLast {
                val cm = c
                if (cm != null) g.parts += cm to (if (sleeve != null) mesh("$name-s$p") { sleeve(this, p) } else null)
            }
        }
        jobs.addLast { if (g.parts.isNotEmpty()) repeat(instances) { g.instance() } }
        return g
    }

    /** A glow whose core and sleeve are the same lines at widths [cw] and [sw]. */
    private fun lines(name: String, color: Color4, sleeveK: Float, sort: Float, cw: Float, sw: Float, parts: Int = 1,
                      instances: Int = 1, b: MeshBuilder.(Float, Int) -> Unit): Glow =
        glow2(name, color, sleeveK, sort, parts, instances, { p -> b(this, cw, p) }, { p -> b(this, sw, p) })

    /** A glow with its own materials on [src]'s meshes (queued after them). */
    private fun shared(src: Glow, name: String, color: Color4, sleeveK: Float, sort: Float): Glow {
        val g = Glow(name, color, sleeveK, sort)
        jobs.addLast { g.parts += src.parts; if (g.parts.isNotEmpty()) g.instance() }
        return g
    }

    private fun runJobs() {
        if (jobs.isEmpty()) return
        val t0 = System.nanoTime()
        while (jobs.isNotEmpty()) {
            val job = jobs.removeFirst()
            runCatching { job() }.onFailure { Log.w(Game.TAG, "holodeck: a build step failed", it) }
            if (System.nanoTime() - t0 > 12_000_000L) break
        }
        if (jobs.isEmpty()) log("built: ${glows.size} glows, ${tiles.size} tiles")
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Phases

    private fun beginAct() {
        phase = Phase.ACT; actT = 0f; floodStarted = false
        prog = GRID; bedChosen = false; bedT = 0f; settled = false; outSent = false; asleepSent = false; fallAsleep = false
        progK.fill(0f); progT.fill(0f)
        tourT = 0f; tourNext = 1.5f; tourIdx = 0; manual = false
        reveal = 0f; archK = 0f
        sound("swell", 0.8f)
        log("activating, flood radius %.1f m".format(rMax))
    }

    private fun beginExit() {
        if (phase == Phase.EXIT) return
        reveal0 = reveal; arch0 = archK
        phase = Phase.EXIT; exitT = 0f
        if (prog != GRID) sound("dissolve", 0.6f)
        prog = GRID; bedChosen = false; pendingBed = false
        sound("chirp", 0.4f, 0.8f)
        if (reveal0 > 0.5f) spawnRipple(ARCH, UP, 2.0f, 5.0f, 1f)
        log("exit")
    }

    private fun phaseUpdate(d: Float) {
        when (phase) {
            Phase.ACT -> {
                actT += d
                if (!floodStarted && actT > 2.2f) { floodStarted = true; spawnRipple(FOOT, UP, 1.7f, rMax, 1.2f) }
                reveal = (actT - 2.2f).coerceAtLeast(0f) * 1.7f
                archK = smooth((actT - 4.6f) / 1.6f)
                if (actT > 6.5f) {
                    phase = Phase.LIVE; reveal = rMax; archK = 1f
                    sound("chirp", 0.5f)
                    log("live")
                    if (pendingBed) { pendingBed = false; chooseBed() }
                }
            }
            Phase.LIVE -> { reveal = rMax; archK = 1f }
            Phase.EXIT -> {
                exitT += d
                reveal = (reveal0 - (exitT - 0.6f).coerceAtLeast(0f) * 2.2f).coerceAtLeast(0f)
                archK = arch0 * (1f - smooth((exitT - 0.4f) / 1.5f))
                if (exitT > maxOf(2.2f, 0.9f + reveal0 / 2.2f)) {
                    phase = Phase.IDLE; reveal = 0f; archK = 0f; prog = GRID
                    log("retracted")
                }
            }
            else -> {}
        }
    }

    private fun tourUpdate(d: Float, tour: Boolean) {
        if (!tour || manual || bedChosen || pendingBed) return
        tourT += d
        if (tourT >= tourNext) {
            selectIdx(TOUR[tourIdx % TOUR.size])
            tourIdx++
            tourNext += TOUR_S
        }
    }

    private fun selectIdx(p: Int) {
        if (phase != Phase.LIVE || bedChosen || p == BED) return
        sound("chirp", 0.45f)
        if (p == prog) return
        if (prog != GRID) sound("dissolve", 0.4f)
        prog = p
        if (p != GRID) {
            sound("shimmer", 0.55f)
            spawnRipple(ARCH, UP, 1.9f, 4.8f, 1f)
        }
        log("program ${Program.values()[p]}")
    }

    private fun chooseBed() {
        bedChosen = true; pillWanted = false
        sound("chirp", 0.45f, 0.85f)
        if (prog != GRID) sound("dissolve", 0.45f)
        prog = BED; bedT = 0f; settled = false; outSent = false; asleepSent = false
        sound("shimmer", 0.5f, 0.8f)
        spawnRipple(BED_AT, UP, 1.6f, 4.2f, 1f)
        log("program BED")
    }

    /** Parks everything once (idle or asleep). */
    private fun idle() {
        pillWanted = false
        if (!allParked) parkAll()
    }

    private fun parkAll() {
        for (g in glows) g.hide()
        for (f in flies) f.e.move(PARKED)
        for (m in motes) m.e.move(PARKED)
        fliesShown = false; motesShown = false
        for (r in ripples) { r.on = false; r.fade = 0f }
        pillHit?.move(PARKED); pillShown = false; pillK = 0f
        for (k in loops.keys.toList()) loop(k, 0f)
        allParked = true
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The grid

    private fun gridMul(): Float =
        (1f - 0.88f * smooth(progK[NIGHT]) - 0.3f * smooth(progK[FOREST]) - 0.45f * smooth(progK[OCEAN]) - 0.25f * smooth(progK[BED])).coerceAtLeast(0.1f)

    private fun gridUpdate(sleeping: Boolean, sleepT: Float) {
        val live = reveal > 0.001f
        val dim = gridMul()
        // While falling asleep the grid goes out from the walls inward: a shrinking radius about the bed.
        val reach = if (sleeping) (bedReach + 0.6f) * (1f - smooth(sleepT / GRID_OUT_S)) else 1e6f
        for (t in tiles) {
            if (!t.glow.ready) continue
            var b = 0f
            if (live) {
                val dd = dist(t.centre, FOOT)
                val rev = smooth((reveal - dd) / 0.9f)
                if (rev > 0f) {
                    val ph = (t.centre.x + t.centre.z) * 0.9f + t.centre.y * 0.6f
                    var br = (0.78f + 0.22f * sin(clock * 1.6f - ph)) * dim
                    val edge = (reveal - dd - 0.2f) / 0.6f
                    if (reveal < rMax - 0.5f) br += 0.9f * exp(-edge * edge)
                    for (r in ripples) if (r.on) {
                        val e = dist(t.centre, r.at) - r.r
                        br += r.gain * r.fade * exp(-e * e / 0.8f) * 1.2f
                    }
                    b = rev * br
                    if (sleeping) b *= smooth((reach - t.dBed) / 0.6f)
                }
            }
            if (b < 0.004f) t.glow.hide()
            else { t.glow.still(); t.glow.set(b) }
        }
    }

    private fun archUpdate(sleeping: Boolean, sleepT: Float) {
        val k = archK * (if (sleeping) 1f - smooth((sleepT - 1.0f) / 2.2f) else 1f)
        if (k < 0.002f) { arch.hide(); return }
        arch.put(ARCH, null, 0.15f + 0.85f * archK)
        arch.set(k * (0.92f + 0.08f * sin(clock * 2.3f)) * 1.15f)
    }

    /** A point [s0] metres round the floor's edge, and the direction it runs. */
    private fun perim(s0: Float): Pair<Vector3, Vector3> {
        val side = 2f * HALF
        var s = ((s0 % perimLen) + perimLen) % perimLen
        for (i in 0 until 4) {
            if (s <= side || i == 3) {
                val a = corners[i]; val b = corners[(i + 1) % 4]
                val dir = (b - a) * (1f / side)
                return (a + dir * s) to dir
            }
            s -= side
        }
        return corners[0] to X
    }

    private fun cometsUpdate() {
        val show = phase == Phase.ACT && actT < 4.2f
        if (!show) { comet.hide(); comet.set(0f); return }
        var any = false
        for ((i, h) in comet.holders.withIndex()) {
            val kind = COMET_KIND[i]; val idx = COMET_IDX[i]
            var p = -1f
            var pos = ZERO
            var dir = UP
            when (kind) {
                0 -> { p = (actT - 0.3f) / 1.8f; if (p in 0f..1f) { val (q, dd) = perim((idx * 0.5f + p * 0.5f) * perimLen); pos = q + Vector3(0f, 0.01f, 0f); dir = dd } }
                1 -> { p = (actT - (1.4f + 0.12f * idx)) / 0.9f; if (p in 0f..1f) { pos = corners[idx] + Vector3(0f, p * CEIL, 0f); dir = UP } }
                else -> { p = (actT - 2.0f) / 1.8f; if (p in 0f..1f) { val (q, dd) = perim((idx * 0.5f + (1f - p) * 0.5f) * perimLen); pos = q + Vector3(0f, CEIL - 0.01f, 0f); dir = dd * -1f } }
            }
            if (p < 0f || p > 1f) h.move(PARKED)
            else { h.move(pos - dir * COMET_LEN, upTo(dir), COMET_LEN); any = true }
        }
        comet.shown = true
        comet.set(if (any) 2f else 0f)
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Programs

    private fun programsUpdate(d: Float) {
        for (i in 1 until 5) {
            val target = if (phase == Phase.LIVE && prog == i) 1f else 0f
            progK[i] = if (progK[i] < target) minOf(target, progK[i] + d / 1.4f) else maxOf(target, progK[i] - d / 1.4f)
            if (progK[i] > 0f) progT[i] += d else progT[i] = 0f
        }
    }

    /** Night sky: stars beyond the walls, a horizon glow, a moon. */
    private fun skyUpdate() {
        val sk = smooth(progK[NIGHT])
        if (sk <= 0.002f) {
            for (g in stars) g.hide()
            for (g in horizon) g.hide()
            moon.hide()
            return
        }
        stars.forEachIndexed { g, s -> s.still(); s.set(sk * (0.7f + 0.3f * sin(clock * (1.1f + g * 0.6f) + g * 2f)) * 1.2f) }
        horizon.forEachIndexed { k, h -> h.still(); h.set(sk * HZ_K[k] * (0.92f + 0.08f * sin(clock * 0.5f + k))) }
        moon.still(); moon.set(sk * 0.95f)
    }

    /** Forest glade: outline trees grow up out of the floor, nearest the arch first; fireflies. */
    private fun forestUpdate() {
        val fk = smooth(progK[FOREST])
        if (fk <= 0.002f) {
            tree.hide()
            if (fliesShown) { for (f in flies) f.e.move(PARKED); fliesShown = false }
            return
        }
        tree.set(fk * (0.88f + 0.12f * sin(clock * 1.7f)))
        for ((i, h) in tree.holders.withIndex()) {
            val ts = treeSpots[i]
            val s = ts.scale * smooth((progT[FOREST] - ts.delay) / 1.6f) * fk
            if (s < 0.02f) h.move(PARKED) else h.move(Vector3(ts.x, 0f, ts.z), yawQuat(ts.yaw), s)
        }
        tree.shown = true
        for (g in flyMat.indices) {
            val bl = 0.5f + 0.5f * sin(clock * (1.3f + g * 0.45f) + g * 1.7f)
            flyMat[g].setBaseColor(FLY.scaled(fk * bl * bl * bl * 1.6f))
        }
        for (f in flies) {
            f.e.move(Vector3(f.cx + 0.5f * sin(clock * 0.4f * f.sp + f.ph), f.cy + 0.18f * sin(clock * 0.9f * f.sp + f.ph * 2f),
                f.cz + 0.5f * cos(clock * 0.33f * f.sp + f.ph)), null, 0.6f + 0.4f * fk)
        }
        fliesShown = flies.isNotEmpty()
    }

    /** Ocean: a wire sea rises to just below the floor; its waves travel. */
    private fun oceanUpdate() {
        val ok = smooth(progK[OCEAN])
        if (ok <= 0.002f) { sea1.hide(); sea2.hide(); farSea.hide(); horizonLine.hide(); return }
        val seaY = -1.4f + 1.26f * ok + 0.02f * sin(clock * 0.8f)
        sea1.put(Vector3((clock * 0.5f) % SEA_LAM, seaY, 0f), yawQuat(0f), 1f)
        val rot2 = yawQuat(0.55f)
        sea2.put(Vector3(0f, seaY - 0.03f, 0.3f) + rot2.rotateVector(Vector3((clock * 0.34f) % SEA_LAM, 0f, 0f)), rot2, 1f)
        farSea.put(Vector3(0f, seaY, 0f))
        horizonLine.still(Vector3(0f, -0.12f, 0f))
        sea1.set(ok); sea2.set(ok * 0.7f); farSea.set(ok * 0.5f); horizonLine.set(ok * 1.1f)
    }

    /** The bed: builds in, then the sleep: its lines dim, motes drift over it, the pillow's glow is the last light. */
    private fun bedUpdate(sleeping: Boolean, sleepT: Float) {
        val bk = smooth(progK[BED])
        if (bk <= 0.002f) {
            bed.hide(); pillowGlow.hide()
            if (motesShown) { for (m in motes) m.e.move(PARKED); motesShown = false }
            return
        }
        val grow = smooth(bedT / 1.6f)
        if (grow < 0.02f) bed.hide()
        else {
            bed.put(BED_AT, null, grow)
            val fadeOut = if (sleeping) 1f - smooth((sleepT - 3.0f) / 1.6f) else 1f
            bed.set(bk * fadeOut * (0.9f + 0.1f * sin(clock * 1.3f)))
        }
        if (!sleeping) {
            pillowGlow.hide()
            if (motesShown) { for (m in motes) m.e.move(PARKED); motesShown = false }
            return
        }
        if (!settled) { settled = true; sound("settle", 0.5f); log("falling asleep") }
        if (!outSent && sleepT > 4.4f) { outSent = true; sound("out", 0.35f) }
        // The pillow's glow: rises as the room dims, then the last light goes.
        val pk = smooth(sleepT / 1.5f) * 0.6f * (1f - smooth((sleepT - 4.4f) / 1.6f)) * (0.9f + 0.1f * sin(clock * 0.9f))
        if (pk < 0.003f) pillowGlow.hide() else { pillowGlow.still(BED_AT); pillowGlow.set(pk) }
        // Motes: slow, few, over the bed.
        val mk = smooth((sleepT - 0.3f) / 1.0f) * (1f - smooth((sleepT - 3.6f) / 1.4f))
        moteMat?.setBaseColor(MOTE.scaled(mk * 0.9f))
        if (mk < 0.003f) {
            if (motesShown) { for (m in motes) m.e.move(PARKED); motesShown = false }
        } else {
            for (m in motes) {
                m.e.move(Vector3(m.cx + 0.12f * sin(clock * 0.21f * m.sp + m.ph), m.cy + 0.03f * sleepT + 0.06f * sin(clock * 0.33f * m.sp + m.ph * 2f),
                    m.cz + 0.08f * cos(clock * 0.17f * m.sp + m.ph)))
            }
            motesShown = motes.isNotEmpty()
        }
        if (sleepT >= SLEEP_S + 0.3f && !asleepSent) { asleepSent = true; fallAsleep = true }
    }

    // ---- Ripples ----

    private fun spawnRipple(at: Vector3, n: Vector3, speed: Float, maxR: Float, gain: Float = 1f) {
        val r = ripples.firstOrNull { !it.on && it.g.ready } ?: ripples.filter { it.g.ready }.minByOrNull { it.fade } ?: return
        r.on = true; r.r = 0f; r.speed = speed; r.maxR = maxR; r.gain = gain; r.at = at; r.n = n; r.fade = 1f
    }

    private fun ripplesUpdate(d: Float) {
        for (r in ripples) {
            if (!r.on) { r.g.hide(); continue }
            r.r += r.speed * d
            val f = 1f - r.r / r.maxR
            if (f <= 0f) { r.on = false; r.fade = 0f; r.g.hide(); continue }
            r.fade = f * f
            r.g.put(r.at + r.n * 0.008f, upTo(r.n), r.r.coerceAtLeast(0.03f))
            r.g.set(r.gain * r.fade * 1.4f)
        }
    }

    // ---- The SLEEP control: a glowing pill with a crescent moon and the word, on the arch's right post ----

    /** The program buttons: round, stacked on the arch's left post facing the player, the one showing lit brighter. */
    private fun picksUpdate(d: Float) {
        val want = phase == Phase.LIVE && !bedChosen && !pendingBed && archK > 0.98f && pickGlows.size == PICKS.size && pickGlows.all { it.ready } && pickHits.size == PICKS.size
        picksK = if (want) minOf(1f, picksK + d / 0.4f) else maxOf(0f, picksK - d / 0.4f)
        if (picksK < 0.01f) {
            pickGlows.forEach { it.hide() }
            if (picksShown) { pickHits.forEach { it.move(PARKED) }; picksShown = false }
            return
        }
        val eyeL = (Layout.eye - Layout.floor).coerceIn(1.0f, 2.0f)
        for ((i, g) in pickGlows.withIndex()) {
            val at = Vector3(ARCH.x - 0.65f, (eyeL - 0.05f - i * 0.13f).coerceIn(0.6f, 1.9f), ARCH.z + 0.085f)
            g.put(at)
            val on = PICKS[i].ordinal == prog
            g.set(picksK * (if (on) 1.15f else 0.55f + 0.08f * sin(clock * 1.6f + i)))
            if (want) pickHits[i].move(at)
        }
        if (want) picksShown = true else if (picksShown) { pickHits.forEach { it.move(PARKED) }; picksShown = false }
    }

    private fun pillUpdate(d: Float) {
        pillWanted = phase == Phase.LIVE && offer && !bedChosen && !pendingBed && archK > 0.98f && pill.ready && pillHit != null
        pillK = if (pillWanted) minOf(1f, pillK + d / 0.4f) else maxOf(0f, pillK - d / 0.4f)
        if (pillK < 0.01f) {
            pill.hide(); pillFill.hide()
            if (pillShown) { pillHit?.move(PARKED); pillShown = false }
            return
        }
        val eyeL = (Layout.eye - Layout.floor).coerceIn(1.0f, 2.0f)
        val at = Vector3(ARCH.x + 0.65f, (eyeL - 0.25f).coerceIn(0.85f, 1.75f), ARCH.z + 0.085f)
        pill.put(at); pillFill.put(Vector3(at.x, at.y, at.z - 0.003f))
        pill.set(pillK * (0.88f + 0.12f * sin(clock * 1.8f)) * 1.1f)
        pillFill.set(pillK * 0.16f)
        if (pillWanted) { pillHit?.move(at); pillShown = true }
        else if (pillShown) { pillHit?.move(PARKED); pillShown = false }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Mesh recipes (in the deck's frame, or the object's own: origin on the floor)

    private fun MeshBuilder.tileLines(s: Surf, u0: Float, u1: Float, v0: Float, v1: Float, lastU: Boolean, lastV: Boolean, wd: Float) {
        val off = s.n * 0.003f
        val eps = 1e-3f
        var k = 0
        while (k * SPACING <= u1 + eps) {
            val g = k * SPACING
            if (g >= u0 - eps && (g < u1 - eps || lastU)) strip(s.at(g, v0) + off, s.at(g, v1) + off, wd, s.n)
            k++
        }
        if (lastU && abs(u1 - Math.round(u1 / SPACING) * SPACING) > eps) strip(s.at(u1, v0) + off, s.at(u1, v1) + off, wd, s.n)
        k = 0
        while (k * SPACING <= v1 + eps) {
            val g = k * SPACING
            if (g >= v0 - eps && (g < v1 - eps || lastV)) strip(s.at(u0, g) + off, s.at(u1, g) + off, wd, s.n)
            k++
        }
        if (lastV && abs(v1 - Math.round(v1 / SPACING) * SPACING) > eps) strip(s.at(u0, v1) + off, s.at(u1, v1) + off, wd, s.n)
    }

    /**
     * The arch, in its own frame: origin on the floor in the middle, x across, y up, z towards the player. Two posts
     * 0.3 m wide, 1.3 m high, and a half ring on top (outer radius 0.8, inner 0.5): 2.1 m in all.
     */
    private fun MeshBuilder.archLines(w: Float) {
        val zf = 0.06f
        val top = 1.3f
        for (z in listOf(-zf, zf)) {
            for (x in listOf(-0.8f, -0.5f, 0.5f, 0.8f)) rod(Vector3(x, 0f, z), Vector3(x, top, z), w)
            ring(Vector3(0f, top, z), Z, 0.8f, w, 40, 0f, PIf)
            ring(Vector3(0f, top, z), Z, 0.5f, w, 28, 0f, PIf)
            rod(Vector3(-0.8f, 0f, z), Vector3(-0.5f, 0f, z), w)
            rod(Vector3(0.5f, 0f, z), Vector3(0.8f, 0f, z), w)
            var y = 0.1f
            while (y < top - 0.05f) {
                rod(Vector3(-0.8f, y, z), Vector3(-0.5f, y, z), w * 0.6f)
                rod(Vector3(0.5f, y, z), Vector3(0.8f, y, z), w * 0.6f)
                y += 0.1f
            }
            for (k in 1 until 12) {
                val a = PIf * k / 12f
                rod(Vector3(cos(a) * 0.5f, top + sin(a) * 0.5f, z), Vector3(cos(a) * 0.8f, top + sin(a) * 0.8f, z), w * 0.6f)
            }
        }
        for (x in listOf(-0.8f, -0.5f, 0.5f, 0.8f)) {
            rod(Vector3(x, 0f, -zf), Vector3(x, 0f, zf), w)
            rod(Vector3(x, top, -zf), Vector3(x, top, zf), w)
        }
        for (k in 0..12) {
            val a = PIf * k / 12f
            rod(Vector3(cos(a) * 0.8f, top + sin(a) * 0.8f, -zf), Vector3(cos(a) * 0.8f, top + sin(a) * 0.8f, zf), w)
            rod(Vector3(cos(a) * 0.5f, top + sin(a) * 0.5f, -zf), Vector3(cos(a) * 0.5f, top + sin(a) * 0.5f, zf), w)
        }
    }

    /** A low-poly tree, 2.2 m tall: a four-line trunk and three hexagonal cones, as outlines. Origin at its foot. */
    private fun MeshBuilder.treeLines(w: Float) {
        for (sx in listOf(-1f, 1f)) for (sz in listOf(-1f, 1f)) rod(Vector3(sx * 0.05f, 0f, sz * 0.05f), Vector3(sx * 0.05f, 0.62f, sz * 0.05f), w)
        ring(Vector3(0f, 0.3f, 0f), UP, 0.07f, w * 0.8f, 4)
        ring(ZERO, UP, 0.3f, w * 0.7f, 6)
        for ((b, r, apex) in listOf(Triple(0.45f, 0.62f, 1.35f), Triple(0.9f, 0.48f, 1.8f), Triple(1.3f, 0.34f, 2.2f))) {
            ring(Vector3(0f, b, 0f), UP, r, w, 6)
            ring(Vector3(0f, b + (apex - b) * 0.5f, 0f), UP, r * 0.5f, w * 0.8f, 6)
            for (i in 0 until 6) {
                val a = TAU * i / 6f
                rod(Vector3(cos(a) * r, b, sin(a) * r), Vector3(0f, apex, 0f), w)
            }
        }
    }

    /**
     * One quarter ([quarter]: bit 0 x >= 0, bit 1 z >= 0) of a wire sea: lines along x and z over a 9 m square every
     * [SEA_STEP] m, heights from a wave periodic in x with period [SEA_LAM]: slide the entity along x and the waves
     * travel. Every segment belongs to exactly one quarter (additive light would double a shared one).
     */
    private fun MeshBuilder.seaLines(w: Float, quarter: Int) {
        fun h(x: Float, z: Float): Float =
            SEA_AMP * (sin(TAU * x / SEA_LAM) * (0.65f + 0.35f * cos(TAU * z / (SEA_LAM * 2f))) + 0.25f * sin(TAU * 2f * x / SEA_LAM + 1f))
        fun side(v: Float) = if (v < 0f) 0 else 1
        val qx = quarter % 2; val qz = quarter / 2
        val n = Math.round(SEA_HALF * 2f / SEA_STEP)
        val sub = SEA_STEP / 2f
        for (i in 0..n) {
            val c = -SEA_HALF + i * SEA_STEP
            for (j in 0 until n * 2) {
                val a = -SEA_HALF + j * sub; val b = a + sub; val m = (a + b) / 2f
                if (side(m) == qx && side(c) == qz) strip(Vector3(a, h(a, c), c), Vector3(b, h(b, c), c), w, UP)
                if (side(c) == qx && side(m) == qz) strip(Vector3(c, h(c, a), a), Vector3(c, h(c, b), b), w, UP)
            }
        }
    }

    /** The stars of one quarter of the sky: [n] drawn in all from [seed], on a hemisphere of [radius] about (0, y0, 0). */
    private fun MeshBuilder.starField(seed: Int, n: Int, radius: Float, size: Float, y0: Float, quarter: Int) {
        val rnd = Random(seed)
        for (i in 0 until n) {
            val sinEl = 0.03f + rnd.nextFloat() * 0.97f
            val az = TAU * rnd.nextFloat()
            val s = size * (0.45f + rnd.nextFloat() * rnd.nextFloat() * 1.6f)
            if ((az / (TAU / 4f)).toInt().coerceIn(0, 3) != quarter) continue
            val el = asin(sinEl)
            val dir = Vector3(cos(el) * sin(az), sinEl, -cos(el) * cos(az))
            val pos = Vector3(dir.x * radius, y0 + dir.y * radius, dir.z * radius)
            val u = (if (sinEl > 0.98f) X else UP.cross(dir)).normalized()
            val v = dir.cross(u).normalized()
            quad(pos - u * s - v * s, pos + u * s - v * s, pos + u * s + v * s, pos - u * s + v * s)
        }
    }

    /** A quarter of a tall open cylinder wall (one band of the horizon glow). */
    private fun MeshBuilder.cylBand(r: Float, y0: Float, y1: Float, seg: Int, quarter: Int) {
        val base = quarter * TAU / 4f
        for (i in 0 until seg) {
            val a0 = base + TAU / 4f * i / seg; val a1 = base + TAU / 4f * (i + 1) / seg
            quad(Vector3(cos(a0) * r, y0, sin(a0) * r), Vector3(cos(a1) * r, y0, sin(a1) * r),
                Vector3(cos(a1) * r, y1, sin(a1) * r), Vector3(cos(a0) * r, y1, sin(a0) * r))
        }
    }

    /**
     * A single bed, low-poly wire, in its own frame: origin on the floor at its middle, lying along x (the headboard
     * and pillow at -x, on the left), 1.95 x 0.95 m. Frame and legs, headboard with slats, footboard, the mattress,
     * a puffed pillow, and a blanket over the foot two thirds, its top edge folded back.
     */
    private fun MeshBuilder.bedLines(w: Float) {
        val hx = 0.975f; val hz = 0.475f
        fun v(x: Float, y: Float, z: Float) = Vector3(x, y, z)
        fun rect(cx: Float, y: Float, ax: Float, az: Float, wd: Float) {
            rod(v(cx - ax, y, -az), v(cx + ax, y, -az), wd); rod(v(cx - ax, y, az), v(cx + ax, y, az), wd)
            rod(v(cx - ax, y, -az), v(cx - ax, y, az), wd); rod(v(cx + ax, y, -az), v(cx + ax, y, az), wd)
        }
        // Frame: legs and two rails.
        for (sx in listOf(-1f, 1f)) for (sz in listOf(-1f, 1f)) rod(v(sx * hx, 0f, sz * hz), v(sx * hx, 0.3f, sz * hz), w)
        rect(0f, 0.12f, hx, hz, w * 0.7f)
        rect(0f, 0.3f, hx, hz, w)
        // Headboard: posts to 0.85 m, top and middle rails, slats.
        for (sz in listOf(-1f, 1f)) rod(v(-hx, 0.3f, sz * hz), v(-hx, 0.85f, sz * hz), w)
        rod(v(-hx, 0.85f, -hz), v(-hx, 0.85f, hz), w)
        rod(v(-hx, 0.62f, -hz), v(-hx, 0.62f, hz), w * 0.7f)
        for (k in 1..4) { val z = -hz + 2f * hz * k / 5f; rod(v(-hx, 0.62f, z), v(-hx, 0.85f, z), w * 0.6f) }
        // Footboard to 0.45 m.
        for (sz in listOf(-1f, 1f)) rod(v(hx, 0.3f, sz * hz), v(hx, 0.45f, sz * hz), w)
        rod(v(hx, 0.45f, -hz), v(hx, 0.45f, hz), w)
        // Mattress: its top and its corners.
        val mx = hx - 0.03f; val mz = hz - 0.02f
        rect(0f, 0.5f, mx, mz, w)
        for (sx in listOf(-1f, 1f)) for (sz in listOf(-1f, 1f)) rod(v(sx * mx, 0.3f, sz * mz), v(sx * mx, 0.5f, sz * mz), w * 0.7f)
        // Pillow: a bottom, a puffed middle and a smaller top, corners joined.
        val px = -0.77f
        val levels = listOf(Triple(0.5f, 0.14f, 0.32f), Triple(0.56f, 0.155f, 0.34f), Triple(0.61f, 0.11f, 0.27f))
        for ((y, ax, az) in levels) rect(px, y, ax, az, w * 0.8f)
        for (sx in listOf(-1f, 1f)) for (sz in listOf(-1f, 1f)) {
            for (k in 0 until 2) {
                val (y0, ax0, az0) = levels[k]; val (y1, ax1, az1) = levels[k + 1]
                rod(v(px + sx * ax0, y0, sz * az0), v(px + sx * ax1, y1, sz * az1), w * 0.7f)
            }
        }
        // Blanket: over the mattress from the fold to the foot, draped down the sides and the foot.
        val xf = -0.25f; val yt = 0.52f; val yd = 0.36f; val zt = mz + 0.01f; val zd = mz + 0.04f; val xd = mx + 0.04f
        for (sz in listOf(-1f, 1f)) {
            rod(v(xf, yt, sz * zt), v(mx, yt, sz * zt), w)
            rod(v(xf, yd, sz * zd), v(xd, yd, sz * zd), w * 0.8f)
            var x = xf
            while (x < mx - 0.05f) { rod(v(x, yt, sz * zt), v(x, yd, sz * zd), w * 0.6f); x += 0.3f }
            rod(v(mx, yt, sz * zt), v(xd, yd, sz * zd), w * 0.8f)
        }
        rod(v(mx, yt, -zt), v(mx, yt, zt), w)
        rod(v(xd, yd, -zd), v(xd, yd, zd), w * 0.8f)
        for (x in listOf(0.2f, 0.55f)) rod(v(x, yt + 0.005f, -zt), v(x, yt + 0.005f, zt), w * 0.5f)
        // The fold: the top edge turned back over itself, a band 0.3 m wide lying on the blanket.
        rod(v(xf, yt + 0.005f, -zt), v(xf, yt + 0.005f, zt), w)
        rod(v(xf + 0.3f, yt + 0.03f, -zt), v(xf + 0.3f, yt + 0.03f, zt), w)
        for (sz in listOf(-1f, 1f)) rod(v(xf, yt + 0.01f, sz * zt), v(xf + 0.3f, yt + 0.03f, sz * zt), w * 0.8f)
    }

    /** The pillow's soft glow: three discs one over another (additive, so brightest in the middle). */
    private fun MeshBuilder.pillowDiscs() {
        val c = Vector3(-0.77f, 0.625f, 0f)
        for (r in listOf(0.24f, 0.16f, 0.085f)) band(c, UP, 0f, r, 32)
    }

    /** The SLEEP pill, facing +z: a rounded outline, a crescent moon and the word in stroke letters. */
    private fun MeshBuilder.pillLines(w: Float) {
        outline(ZERO, X, UP, PILL_HW + w / 2f, PILL_HH + w / 2f, w, PILL_HH + w / 2f, 10)
        val lw = w * 0.75f
        // Crescent: an outer arc about c1 opening to the right, an inner arc about c2 (shifted right) between the tips.
        val c1x = -0.085f; val r1 = 0.021f; val a0 = 50f * PIf / 180f
        val c2x = c1x + 0.010f
        val tipX = c1x + r1 * cos(a0); val tipY = r1 * sin(a0)
        val r2 = kotlin.math.sqrt((tipX - c2x) * (tipX - c2x) + tipY * tipY)
        val b0 = atan2(tipY, tipX - c2x)
        val outer = (0..16).map { i -> val a = a0 + (TAU - 2f * a0) * i / 16f; Vector3(c1x + r1 * cos(a), r1 * sin(a), 0.001f) }
        val inner = (0..16).map { i -> val a = b0 + (TAU - 2f * b0) * i / 16f; Vector3(c2x + r2 * cos(a), r2 * sin(a), 0.001f) }
        poly(outer, lw); poly(inner, lw)
        // SLEEP.
        val lh = 0.034f; val lwid = 0.02f; val gap = 0.011f
        var x = -0.05f
        for (ch in "SLEEP") {
            for (stroke in GLYPHS.getValue(ch)) {
                val pts = (0 until stroke.size / 2).map { i -> Vector3(x + stroke[2 * i] * lwid, -lh / 2f + stroke[2 * i + 1] * lh, 0.001f) }
                poly(pts, lw)
            }
            x += lwid + gap
        }
    }

    /** A program button, facing +z: a ring and the program's sign (a moon and star; a pine; waves). */
    private fun MeshBuilder.pickLines(p: Program, w: Float) {
        ring(ZERO, Z, 0.045f, w, 40)
        val lw = w * 0.8f
        fun pts(vararg xy: Float) = (0 until xy.size / 2).map { Vector3(xy[2 * it], xy[2 * it + 1], 0.001f) }
        when (p) {
            Program.NIGHT -> {
                // A crescent (two arcs) and a small four-point star.
                val o = (0..14).map { i -> val a = 0.9f + (TAU - 1.8f) * i / 14f; Vector3(-0.006f + 0.02f * cos(a), 0.02f * sin(a), 0.001f) }
                val n = (0..14).map { i -> val a = 1.25f + (TAU - 2.5f) * i / 14f; Vector3(0.002f + 0.0165f * cos(a), 0.0165f * sin(a), 0.001f) }
                poly(o, lw); poly(n, lw)
                poly(pts(0.02f, 0.006f, 0.02f, 0.024f), lw); poly(pts(0.011f, 0.015f, 0.029f, 0.015f), lw)
            }
            Program.FOREST -> {
                poly(pts(-0.022f, -0.01f, 0f, 0.028f, 0.022f, -0.01f, -0.022f, -0.01f), lw)
                poly(pts(-0.016f, 0.006f, 0.016f, 0.006f), lw)
                poly(pts(0f, -0.01f, 0f, -0.026f), lw)
            }
            Program.OCEAN -> for (row in 0 until 3) {
                val y = 0.014f - row * 0.014f
                poly((0..12).map { i -> val x = -0.026f + 0.052f * i / 12f; Vector3(x, y + 0.005f * sin(x * 240f), 0.001f) }, lw)
            }
            else -> {}
        }
    }

    /** The pill's faint fill: a stadium just inside the outline. */
    private fun MeshBuilder.pillFillMesh() {
        val r = PILL_HH - 0.003f; val hx = PILL_HW - PILL_HH
        quad(Vector3(-hx, -r, 0f), Vector3(hx, -r, 0f), Vector3(hx, r, 0f), Vector3(-hx, r, 0f))
        band(Vector3(-hx, 0f, 0f), Z, 0f, r, 12, PIf / 2f, PIf)
        band(Vector3(hx, 0f, 0f), Z, 0f, r, 12, -PIf / 2f, PIf)
    }

    private fun MeshBuilder.poly(pts: List<Vector3>, w: Float) {
        for (i in 0 until pts.size - 1) strip(pts[i], pts[i + 1], w, Z)
    }

    // ---- Kit helpers (the FUI Lab kit's Fx.kt, kept private here) ----

    /** Additive unlit light: adds to what is behind; black draws nothing. Fade it by darkening its colour. */
    private fun light(): UnlitMaterial = UnlitMaterial.create(BlendingMode.ADD).apply {
        setBaseColor(Color4(0f, 0f, 0f, 1f)); setCullingMode(MaterialCullingMode.NONE); setDepthWrite(false)
    }

    private fun Color4.scaled(k: Float) = Color4(red * k, green * k, blue * k, alpha)
    private fun smooth(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    /** Rotation turning +y onto [dir]. */
    private fun upTo(dir: Vector3): Quat {
        val dn = dir.normalized()
        val axis = UP.cross(dn)
        val s = axis.len()
        val c = dn.y
        if (s < 1e-5f) return if (c > 0f) Quat.identity() else Quat(X, PIf)
        return Quat(axis * (1f / s), atan2(s, c))
    }

    private fun basis(n: Vector3): Pair<Vector3, Vector3> {
        val a = if (abs(n.y) < 0.9f) UP else X
        val u = a.cross(n).normalized()
        return u to n.cross(u).normalized()
    }

    private fun MeshBuilder.ring(c: Vector3, n: Vector3, r: Float, w: Float, seg: Int = 48, a0: Float = 0f, arc: Float = TAU) {
        val (u, v) = basis(n)
        fun p(a: Float) = c + u * (r * cos(a)) + v * (r * sin(a))
        for (i in 0 until seg) rod(p(a0 + arc * i / seg), p(a0 + arc * (i + 1) / seg), w)
    }

    private fun MeshBuilder.band(c: Vector3, n: Vector3, r0: Float, r1: Float, seg: Int = 48, a0: Float = 0f, arc: Float = TAU) {
        val (u, v) = basis(n)
        fun p(a: Float, r: Float) = c + u * (r * cos(a)) + v * (r * sin(a))
        for (i in 0 until seg) {
            val a = a0 + arc * i / seg; val b = a0 + arc * (i + 1) / seg
            quad(p(a, r0), p(b, r0), p(b, r1), p(a, r1))
        }
    }

    private fun sound(name: String, v: Float, pitch: Float = 1f) { onSound?.invoke(name, v, pitch) }

    private fun loop(name: String, v: Float) {
        val last = loops[name]
        if (last != null && abs(last - v) < 0.01f && !(v == 0f && last != 0f)) return
        if (last == null && v == 0f) return
        loops[name] = v
        onLoop?.invoke(name, v)
    }

    private fun log(s: String) { Log.i(Game.TAG, "holodeck: $s") }

    // ---------------------------------------------------------------------------------------------------------------
    // Build: everything is queued here and made in [update], tiles first (the activation waits for them and the arch)

    init {
        // The virtual room: floor, ceiling, four walls (each wall's u runs along it, v up).
        val side = 2f * HALF
        surfs += Surf(Vector3(-HALF, 0f, -HALF), X, Z, UP, side, side)
        surfs += Surf(Vector3(-HALF, CEIL, -HALF), X, Z, UP * -1f, side, side)
        for (n in listOf(Vector3(0f, 0f, 1f), Vector3(0f, 0f, -1f), Vector3(1f, 0f, 0f), Vector3(-1f, 0f, 0f))) {
            val centre = n * -HALF
            val along = UP.cross(n).normalized()
            surfs += Surf(centre - along * HALF, along, UP, n, side, CEIL)
        }
        for ((si, s) in surfs.withIndex()) {
            val nu = ceil(s.w / TILE).toInt().coerceIn(1, 8)
            val nv = ceil(s.h / TILE).toInt().coerceIn(1, 8)
            for (iu in 0 until nu) for (iv in 0 until nv) {
                val u0 = s.w * iu / nu; val u1 = s.w * (iu + 1) / nu; val v0 = s.h * iv / nv; val v1 = s.h * (iv + 1) / nv
                val lastU = iu == nu - 1; val lastV = iv == nv - 1
                val g = lines("t$si-$iu-$iv", GRID_C, 0.22f, -300f, 0.006f, 0.024f) { w, _ -> tileLines(s, u0, u1, v0, v1, lastU, lastV, w) }
                tiles += Tile(g, s.at((u0 + u1) / 2f, (v0 + v1) / 2f))
            }
        }
        rMax = (tiles.maxOfOrNull { dist(it.centre, FOOT) } ?: 3.2f) + 1.3f
        bedReach = tiles.maxOfOrNull { it.dBed } ?: 4f

        arch = lines("arch", ARCH_C, 0.22f, -200f, 0.008f, 0.032f) { w, _ -> archLines(w) }
        comet = lines("comet", COMET_C, 0.3f, -150f, 0.02f / COMET_LEN, 0.08f / COMET_LEN, instances = COMET_KIND.size) { w, _ ->
            rod(ZERO, Vector3(0f, 1f, 0f), w)
        }
        val ripple0 = glow2("ripple", RIPPLE_C, 0.16f, -250f, 4, 1,
            { q -> ring(ZERO, UP, 1f, 0.012f, 18, q * TAU / 4f, TAU / 4f) }, { q -> band(ZERO, UP, 0.8f, 1f, 18, q * TAU / 4f, TAU / 4f) })
        ripples += Ripple(ripple0)
        repeat(7) { ripples += Ripple(shared(ripple0, "ripple", RIPPLE_C, 0.16f, -250f)) }
        jobs.addLast { coreBuilt = true; log("grid and arch ready") }

        // The SLEEP pill and its pick box.
        pill = lines("pill", PILL_C, 0.22f, -140f, 0.0035f, 0.013f) { w, _ -> pillLines(w) }
        pillFill = glow2("pillFill", PILL_C, 0f, -142f, 1, 1, { pillFillMesh() }, null)
        jobs.addLast {
            val g = ModelEntity(MeshResource.createBox(Vector3(0.001f, 0.001f, 0.001f)), glow(PILL_C, 0f)).place(PARKED)
            g.components.set(InteractableComponent())
            g.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3(2f * PILL_HW + 0.03f, 2f * PILL_HH + 0.03f, 0.05f))),
                physicsMaterial = PhysicsMaterialResource()))
            deck.addChild(g)
            pillHit = g
        }

        // The program buttons and their pick boxes (round, 9 cm across).
        for ((i, p) in PICKS.withIndex()) {
            pickGlows += lines("pick$i", PILL_C, 0.22f, -141f, 0.0035f, 0.013f) { w, _ -> pickLines(p, w) }
            jobs.addLast {
                val g = ModelEntity(MeshResource.createBox(Vector3(0.001f, 0.001f, 0.001f)), glow(PILL_C, 0f)).place(PARKED)
                g.components.set(InteractableComponent())
                g.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3(0.1f, 0.1f, 0.05f))),
                    physicsMaterial = PhysicsMaterialResource()))
                deck.addChild(g)
                pickHits += g
            }
        }

        // The bed, its pillow's glow and the motes.
        bed = lines("bed", BED_C, 0.24f, -310f, 0.007f, 0.028f) { w, _ -> bedLines(w) }
        pillowGlow = glow2("pillow", PILLOW_C, 0f, -305f, 1, 1, { pillowDiscs() }, null)
        jobs.addLast {
            val m = light().also { moteMat = it }
            val sphere = MeshResource.createSphere(0.012f)
            val rnd = Random(23)
            repeat(MOTES) {
                val e = ModelEntity(sphere, m).place(PARKED)
                e.components.set(SortAsUIElementComponent(-304f))
                deck.addChild(e)
                motes += Fly(e, 0).apply {
                    cx = BED_AT.x - 0.8f + rnd.nextFloat() * 1.6f; cz = BED_AT.z - 0.35f + rnd.nextFloat() * 0.7f
                    cy = 0.7f + rnd.nextFloat() * 0.45f; ph = rnd.nextFloat() * TAU; sp = 0.6f + rnd.nextFloat() * 0.8f
                }
            }
        }

        // Night sky: three twinkle groups of stars, each in quarters; the horizon's four bands; a moon.
        for (g in 0 until 3) {
            stars += glow2("stars$g", STAR_C, 0.35f, -340f - g, 4, 1,
                // No sleeve: the wider square read as a grey box round each star on the headset's screen (17 Dec).
                { q -> starField(100 + g, 240, 5.2f, 0.017f, eyeLocal(), q) }, null)
        }
        for (k in 0 until 4) {
            horizon += glow2("hz$k", if (k % 2 == 0) HZ_A else HZ_B, 0f, -345f, 4, 1, { q -> cylBand(5.5f, k * 0.16f, (k + 1) * 0.16f, 16, q) }, null)
        }
        moon = glow2("moon", MOON_C, 0.18f, -341f, 1, 1,
            { band(moonAt(), moonAt() * -1f, 0f, 0.3f, 40) }, { band(moonAt(), moonAt() * -1f, 0f, 0.5f, 40) })

        // Forest glade.
        tree = lines("tree", TREE_C, 0.25f, -320f, 0.008f, 0.03f, instances = TREES) { w, _ -> treeLines(w) }
        jobs.addLast {
            val sphere = MeshResource.createSphere(0.016f)
            repeat(4) { flyMat += light() }
            val rnd = Random(12)
            repeat(22) {
                val e = ModelEntity(sphere, flyMat[it % 4]).place(PARKED)
                e.components.set(SortAsUIElementComponent(-321f))
                deck.addChild(e)
                // At least 1.2 m out (0.7 m after their 0.5 m drift): nothing comes near the eyes.
                val a = rnd.nextFloat() * TAU; val r = 1.2f + rnd.nextFloat() * 1.2f
                flies += Fly(e, it % 4).apply {
                    cx = sin(a) * r; cz = -cos(a) * r
                    cy = 0.35f + rnd.nextFloat() * 1.3f; ph = rnd.nextFloat() * TAU; sp = 0.6f + rnd.nextFloat() * 0.9f
                }
            }
        }
        layoutForest()

        // Ocean.
        sea1 = lines("sea", SEA_C, 0.22f, -330f, 0.006f, 0.022f, parts = 4) { w, q -> seaLines(w, q) }
        sea2 = shared(sea1, "sea2", SEA_C, 0.22f, -331f)
        farSea = lines("far", SEA_C, 0.22f, -332f, 0.008f, 0.03f, parts = 4) { w, q ->
            for (r in listOf(3.3f, 4.3f, 5.4f, 6.6f)) ring(ZERO, UP, r, w * (1f + r * 0.12f), 24, q * TAU / 4f, TAU / 4f)
        }
        horizonLine = lines("horizon", HORIZON_C, 0.3f, -333f, 0.012f, 0.05f, parts = 4) { w, q ->
            ring(ZERO, UP, 7.5f, w, 32, q * TAU / 4f, TAU / 4f); ring(Vector3(0f, 0.05f, 0f), UP, 7.5f, w * 0.7f, 32, q * TAU / 4f, TAU / 4f)
        }
        log("queued ${jobs.size} build steps")
    }

    private fun eyeLocal() = (Layout.eye - Layout.floor).coerceIn(1.0f, 2.0f)

    private fun moonAt(): Vector3 {
        val dir = Vector3(-0.45f, 0.5f, -0.74f).normalized()
        return Vector3(dir.x * 5f, eyeLocal() + dir.y * 5f, dir.z * 5f)
    }

    /** Where the trees go: round the player (1.2 to 3.4 m out), in the room, clear of the arch and of each other. */
    private fun layoutForest() {
        val rnd = Random(11)
        var placed = 0
        var tries = 0
        val archFlat = Vector3(ARCH.x, 0f, ARCH.z)
        while (placed < TREES && tries < 600) {
            tries++
            val a = rnd.nextFloat() * TAU
            val r = 1.2f + rnd.nextFloat() * 2.2f
            val x = sin(a) * r; val z = -cos(a) * r
            if (x < -HALF + 0.5f || x > HALF - 0.5f || z < -HALF + 0.5f || z > HALF - 0.5f) continue
            val p = Vector3(x, 0f, z)
            if (dist(p, archFlat) < 1.1f) continue
            if ((0 until placed).any { dist(p, Vector3(treeSpots[it].x, 0f, treeSpots[it].z)) < 0.9f }) continue
            val ts = treeSpots[placed++]
            ts.x = x; ts.z = z; ts.yaw = rnd.nextFloat() * TAU; ts.scale = 0.75f + rnd.nextFloat() * 0.35f
            ts.delay = dist(p, archFlat) * 0.35f + rnd.nextFloat() * 0.3f
        }
        for (i in placed until TREES) treeSpots[i].scale = 0f
    }

    private companion object {
        const val GRID = 0
        const val NIGHT = 1
        const val FOREST = 2
        const val OCEAN = 3
        const val BED = 4
        val TOUR = intArrayOf(NIGHT, FOREST, OCEAN, GRID)
        const val TOUR_S = 7f

        const val TAU = (2 * PI).toFloat()
        const val PIf = PI.toFloat()
        val ZERO = Vector3(0f, 0f, 0f)
        val X = Vector3(1f, 0f, 0f)
        val Z = Vector3(0f, 0f, 1f)

        const val HALF = 2f
        const val CEIL = 2.6f
        const val SPACING = 0.5f
        const val TILE = 1.5f
        const val COMET_LEN = 0.9f
        val COMET_KIND = intArrayOf(0, 0, 1, 1, 1, 1, 2, 2)
        val COMET_IDX = intArrayOf(0, 1, 0, 1, 2, 3, 0, 1)
        const val SEA_HALF = 4.5f
        const val SEA_STEP = 0.3f
        const val SEA_LAM = 1.8f
        const val SEA_AMP = 0.09f
        const val TREES = 16
        const val MOTES = 7

        val FOOT = Vector3(0f, 0f, 0f)
        /** The arch's foot, 1.9 m ahead (the virtual wall is at 2 m). */
        val ARCH = Vector3(0f, 0f, -1.9f)
        /** The bed's middle on the floor, 1.35 m ahead (its back edge clears the arch). */
        val BED_AT = Vector3(0f, 0f, -1.35f)
        val BED_CENTRE = Vector3(0f, 0.3f, -1.35f)
        const val BED_BUILD = 2.0f
        const val SLEEP_S = 6.0f
        const val GRID_OUT_S = 4.2f
        /** The programs the player can pick, top to bottom on the arch's left post. */
        val PICKS = listOf(Program.NIGHT, Program.FOREST, Program.OCEAN)
        const val PILL_HW = 0.125f
        const val PILL_HH = 0.042f

        val HZ_K = floatArrayOf(0.55f, 0.38f, 0.22f, 0.1f)
        val GRID_C = Color4(1.0f, 0.62f, 0.08f, 1f)
        val ARCH_C = Color4(1.0f, 0.74f, 0.2f, 1f)
        val RIPPLE_C = Color4(1.0f, 0.82f, 0.4f, 1f)
        val COMET_C = Color4(1.0f, 0.92f, 0.55f, 1f)
        val STAR_C = Color4(0.85f, 0.88f, 1.0f, 1f)
        val HZ_A = Color4(1.0f, 0.45f, 0.12f, 1f)
        val HZ_B = Color4(0.7f, 0.4f, 0.95f, 1f)
        val MOON_C = Color4(0.95f, 0.9f, 0.7f, 1f)
        val TREE_C = Color4(0.35f, 1.0f, 0.5f, 1f)
        val FLY = Color4(1.0f, 0.95f, 0.5f, 1f)
        val SEA_C = Color4(0.25f, 0.8f, 1.0f, 1f)
        val HORIZON_C = Color4(1.0f, 0.55f, 0.6f, 1f)
        val BED_C = Color4(1.0f, 0.7f, 0.3f, 1f)
        val PILLOW_C = Color4(1.0f, 0.78f, 0.5f, 1f)
        val MOTE = Color4(0.8f, 0.72f, 1.0f, 1f)
        val PILL_C = Color4(0.96f, 0.66f, 0.38f, 1f)

        /** Stroke letters in a unit cell (x right, y up), each a list of polylines (x, y pairs). */
        val GLYPHS: Map<Char, List<FloatArray>> = mapOf(
            'S' to listOf(floatArrayOf(1f, 0.85f, 0.8f, 1f, 0.2f, 1f, 0f, 0.8f, 0f, 0.65f, 0.2f, 0.5f, 0.8f, 0.5f, 1f, 0.35f, 1f, 0.2f, 0.8f, 0f, 0.2f, 0f, 0f, 0.15f)),
            'L' to listOf(floatArrayOf(0f, 1f, 0f, 0f, 1f, 0f)),
            'E' to listOf(floatArrayOf(1f, 1f, 0f, 1f, 0f, 0f, 1f, 0f), floatArrayOf(0f, 0.5f, 0.75f, 0.5f)),
            'P' to listOf(floatArrayOf(0f, 0f, 0f, 1f, 0.75f, 1f, 1f, 0.85f, 1f, 0.65f, 0.75f, 0.5f, 0f, 0.5f)),
        )
    }
}
