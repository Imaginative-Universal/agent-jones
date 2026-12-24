package com.jamesashley.agentjones.scene

import android.util.Log
import com.jamesashley.agentjones.Game
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * The tesseract (chapter 4, the card Jones left himself; FUI Lab's Tesseract, after the bookshelf space in the film,
 * brought into the library). On the turn to the right, the bookcase that holds the card opens: in its place stands a
 * copy of it drawn in amber light, and behind that copy another, and another, down a corridor of threads, one faint
 * copy for every session Jones has forgotten. Touch a thread (or tap the corridor): it rings, a pulse runs down every
 * thread from the far end toward the player, a book twitches on each copy as it passes, and when it arrives the card
 * slides out of the present shelf (the note then comes down as before). Untouched, it rings by itself after 8 s.
 * When the player turns back ahead, it folds away and the bookcase returns.
 *
 * Frame: the library's ring of shelves is centred on the root's origin (Board, radius 1.32 m); the corridor runs
 * outward along the card's bearing [A]. [D] is that way, [S] to its right, so a point is D * r + S * u + UP * y.
 * No film names, logos, quotes or audio; everything here is drawn and synthesised.
 *
 * Nothing is ever removed (a removed entity can close its material, and a later colour write on it crashes):
 * hidden things are parked and blacked out.
 */
class Tesseract(private val root: Entity) {
    /** 0 the bookcase stands; 1 it is gone (the corridor in its place). Read by the board each frame. */
    var caseOpen = 0f; private set
    /** 0 the card is tucked into the shelf, unseen; 1 it is out and glowing. Read by the board each frame. */
    var cardOut = 1f; private set
    /** The thread has been rung (by touch, tap or on its own). */
    var rung = false; private set
    /** The pulse has reached the present shelf and the card is out. */
    var arrived = false; private set
    var onSound: ((String, Float, Float, Float) -> Unit)? = null

    private var built = false
    private var openK = 0f
    private var time = 0f
    private var ringT = 0f
    private var lastOn = false
    private var cardR = 1.28f; private var cardU = 0f; private var cardY = 1.7f
    private val passed = BooleanArray(N)

    private val copies = ArrayList<Entity>(); private val copyMat = ArrayList<UnlitMaterial>()
    private val books = ArrayList<Entity>(); private val bookMat = ArrayList<UnlitMaterial>()
    private val notes = ArrayList<Entity>(); private val noteMat = ArrayList<UnlitMaterial>()
    private val bands = ArrayList<Entity>(); private val bandMat = ArrayList<UnlitMaterial>()
    private var hot: Entity? = null; private var hotMat: UnlitMaterial? = null
    private val pulses = ArrayList<Entity>(); private var pulseMat: UnlitMaterial? = null
    private var pick: Entity? = null
    private var pickY = 1.6f
    /** The corridor's bearing (the card's bookcase's middle, from the board), that way, its right, the case's half width. */
    private var A = 0f; private var D = Vector3(0f, 0f, -1f); private var S = Vector3(1f, 0f, 0f); private var HALF = 0.35f
    private val threads = ArrayList<Pair<Float, Float>>() // (u, y) of each thread running down the corridor

    /** Made once, as the library comes up: [cardAt] is where the card waits on the shelf (Board.shelfCardAt). */
    fun build(cardAt: Vector3, bearing: Float, half: Float) {
        if (built) return
        built = true
        A = bearing; D = Vector3(sin(A), 0f, -cos(A)); S = Vector3(cos(A), 0f, sin(A)); HALF = half
        val t0 = System.nanoTime()
        cardR = cardAt.x * D.x + cardAt.z * D.z; cardU = cardAt.x * S.x + cardAt.z * S.z; cardY = cardAt.y
        val rows = (0 until 9).map { 0.16f + it * 0.36f }.filter { it in 0.5f..2.8f }
        val yLo = rows.first(); val yHi = rows.last() + 0.36f
        pickY = (yLo + yHi) / 2f
        val bookRow = rows.minByOrNull { abs(it - (cardY - 0.075f)) } ?: rows[2]
        for (u in listOf(-HALF, HALF)) for (y in rows) threads += u to y
        for (u in listOf(-HALF * 0.33f, HALF * 0.33f)) threads += u to yHi

        // One copy of the bookcase, in its own frame (x to the right, y up, -z away), shared by every copy: uprights and
        // boards, and the lattice running on past them (boards out sideways, uprights up and down out of sight).
        val frame = MeshBuilder().apply {
            for (x in listOf(-HALF, HALF)) rod(Vector3(x, yLo - 0.7f, 0f), Vector3(x, yHi + 1.4f, 0f), 0.006f)
            for (x in listOf(-HALF * 3f, HALF * 3f)) rod(Vector3(x, yLo - 0.7f, 0f), Vector3(x, yHi + 1.4f, 0f), 0.004f)
            for (y in rows + yHi) {
                rod(Vector3(-HALF, y, 0f), Vector3(HALF, y, 0f), 0.006f)
                rod(Vector3(-HALF * 4f, y, 0f), Vector3(-HALF, y, 0f), 0.003f)
                rod(Vector3(HALF, y, 0f), Vector3(HALF * 4f, y, 0f), 0.003f)
            }
        }.build("tessCopy")
        // The books on it, as faint panes of light; the same books on every copy (it is one shelf, many times). A gap
        // where the card's book stands.
        val rnd = Random(41)
        val bookMesh = MeshBuilder().apply {
            for (y in rows) {
                var x = -HALF + 0.03f
                while (x < HALF - 0.05f) {
                    val w = 0.014f + rnd.nextFloat() * 0.02f; val h = 0.17f + rnd.nextFloat() * 0.13f
                    val gap = y == bookRow && x + w > cardU - 0.03f && x < cardU + 0.03f
                    if (!gap && rnd.nextFloat() > 0.05f) quad(Vector3(x, y + 0.01f, 0.01f), Vector3(x + w * 0.8f, y + 0.01f, 0.01f),
                        Vector3(x + w * 0.8f, y + 0.01f + h, 0.01f), Vector3(x, y + 0.01f + h, 0.01f))
                    x += w + 0.003f
                }
            }
        }.build("tessBooks")
        // The book that twitches: one on each copy, where the card stands on the present shelf.
        val noteMesh = MeshBuilder().apply {
            rod(Vector3(-0.012f, 0.012f, 0f), Vector3(-0.012f, 0.25f, 0f), 0.004f)
            rod(Vector3(0.012f, 0.012f, 0f), Vector3(0.012f, 0.25f, 0f), 0.004f)
            quad(Vector3(-0.012f, 0.012f, 0.01f), Vector3(0.012f, 0.012f, 0.01f), Vector3(0.012f, 0.25f, 0.01f), Vector3(-0.012f, 0.25f, 0.01f))
        }.build("tessNote")
        val turn = yawQuat(-A)
        for (k in 0 until N) {
            val at = D * rOf(k)
            copyMat += light(); copies += ModelEntity(frame, copyMat[k]).place(PARKED, turn)
            bookMat += light(); books += ModelEntity(bookMesh, bookMat[k]).place(PARKED, turn)
            noteMat += light(); notes += ModelEntity(noteMesh, noteMat[k]).place(PARKED, turn)
            if (k == 0) Log.i(Game.TAG, "tesseract: first copy at r %.2f, card at r %.2f u %.2f y %.2f".format(at.len(), cardR, cardU, cardY))
        }
        (copies + books + notes).forEach { root.addChild(it) }

        // The threads down the corridor, in bands by distance so they fade with it; and the same threads again in one
        // mesh, for the flash when one is rung.
        val bandB = List(BANDS) { MeshBuilder() }; val hotB = MeshBuilder()
        for ((u, y) in threads) {
            var r = R_IN
            while (r < R_OUT - 1e-3f) {
                val r1 = minOf(r + 0.6f, R_OUT)
                val a = D * r + S * u + UP * y; val b = D * r1 + S * u + UP * y
                val band = (((r + r1) / 2 - R0) / (SPACING * N / BANDS)).toInt().coerceIn(0, BANDS - 1)
                bandB[band].rod(a, b, 0.004f); hotB.rod(a, b, 0.007f)
                r = r1
            }
        }
        for (b in 0 until BANDS) { bandMat += light(); bands += ModelEntity(bandB[b].build("tessBand$b"), bandMat[b]).place(PARKED) }
        hotMat = light(); hot = ModelEntity(hotB.build("tessHot"), hotMat!!).place(PARKED)
        val pulseMesh = MeshBuilder().apply { rod(Vector3(0f, 0f, 0.14f), Vector3(0f, 0f, -0.14f), 0.012f) }.build("tessPulse")
        pulseMat = light()
        for (i in threads.indices) pulses += ModelEntity(pulseMesh, pulseMat!!).place(PARKED, turn)
        (bands + listOfNotNull(hot) + pulses).forEach { root.addChild(it) }

        // The tap target on the emulator (and for a pinch on the headset): the corridor's mouth.
        pick = Entity().apply {
            components.set(InteractableComponent())
            components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3(HALF * 2f, yHi - yLo, 0.9f))), physicsMaterial = PhysicsMaterialResource()))
            place(PARKED, turn)
        }
        root.addChild(pick!!)
        instance = this
        Log.i(Game.TAG, "tesseract: built in ${(System.nanoTime() - t0) / 1_000_000} ms, ${N} copies, ${threads.size} threads, ${copies.size * 3 + bands.size + 1 + pulses.size} entities")
    }

    /**
     * Each frame: [on] while the card's turn is playing (chapter 4); [prepared] while the card still waits for it (the
     * card is tucked away until it is rung out); [tips] the fingertips; [autoRing] the game's word to ring it itself.
     */
    fun update(dt: Float, on: Boolean, prepared: Boolean, tips: List<Vector3?>, autoRing: Boolean) {
        if (!built) return
        time += dt
        if (on && !lastOn) { rung = false; arrived = false; ringT = 0f; passed.fill(false); Log.i(Game.TAG, "tesseract: open"); onSound?.invoke("lift", 0.55f, 0.6f, 0.8f) }
        if (!on && lastOn) { Log.i(Game.TAG, "tesseract: fold"); onSound?.invoke("lift", 0.3f, 0.6f, 0.6f) }
        lastOn = on
        openK = (openK + dt / (if (on) OPEN_S else CLOSE_S) * (if (on) 1f else -1f)).coerceIn(0f, 1f)
        caseOpen = smooth(openK * 4f)
        val g = openK * (N + 2f)
        val shown = openK > 0.001f

        if (on && !rung && openK > 0.6f) {
            val by = if (autoRing) "itself" else tips.firstNotNullOfOrNull { it?.let(::touching) }
            if (by != null) ring(by)
        }
        if (rung) ringT += dt
        // The pulse runs in from the far end; each copy's book twitches as it passes; the card comes out at the end.
        val rp = R_OUT - (R_OUT - cardR) * (ringT / TRAVEL_S).coerceAtMost(1f)
        if (rung) for (k in 0 until N) if (!passed[k] && rp <= rOf(k)) {
            passed[k] = true
            onSound?.invoke("step", 0.12f + 0.25f * (1f - k / N.toFloat()), 0.6f, 1.6f - 0.06f * k)
        }
        if (rung && !arrived && ringT >= TRAVEL_S) { arrived = true; Log.i(Game.TAG, "tesseract: card out"); onSound?.invoke("ts_arrive", 0.6f, 0.6f, 1f) }
        val outK = if (arrived) smooth((ringT - TRAVEL_S) / 0.5f) else 0f
        cardOut = if (prepared && !arrived) 0f else if (arrived) outK else 1f

        val turn = yawQuat(-A)
        for (k in 0 until N) {
            val vis = smooth(g - k)
            val breathe = 0.85f + 0.15f * sin(time * 0.8f + k * 0.9f)
            val base = COPY_K * Math.pow(FALL.toDouble(), k.toDouble()).toFloat() * vis * breathe
            if (!shown || vis < 0.002f) { copies[k].move(PARKED); books[k].move(PARKED); notes[k].move(PARKED); continue }
            val at = D * rOf(k)
            copies[k].move(at, turn); books[k].move(at, turn)
            // The flash of the reveal, and again as the pulse passes.
            val flash = exp(-abs(g - k - 0.6f) * 3f) * (1f - openK * 0.6f) + (if (rung) exp(-abs(rp - rOf(k)) * 6f) else 0f)
            copyMat[k].setBaseColor(AMBER.scaled(base * (1f + 1.5f * flash)))
            bookMat[k].setBaseColor(AMBER.scaled(base * 0.33f * (1f + flash)))
            // The twitch: out toward the player and back, 0.35 s, as the pulse goes by.
            val since = if (passed[k]) ringT - (R_OUT - rOf(k)) / (R_OUT - cardR) * TRAVEL_S else -1f
            val tw = if (since in 0f..0.35f) sin(PI.toFloat() * since / 0.35f) else 0f
            notes[k].move(D * (rOf(k) - 0.05f * tw) + S * cardU + UP * (cardY - 0.075f), turn)
            noteMat[k].setBaseColor((if (tw > 0f) HOT else AMBER).scaled(base * (0.9f + 2.5f * tw)))
        }
        for (b in 0 until BANDS) {
            val vis = smooth(g - b * N / BANDS.toFloat())
            if (!shown || vis < 0.002f) { bands[b].move(PARKED); continue }
            bands[b].move(Vector3(0f, 0f, 0f))
            bandMat[b].setBaseColor(AMBER.scaled(THREAD_K * Math.pow(0.62, b.toDouble()).toFloat() * vis))
        }
        val flashK = if (rung) exp(-ringT * 1.6f) else 0f
        if (shown && flashK > 0.01f) { hot?.move(Vector3(0f, 0f, 0f)); hotMat?.setBaseColor(HOT.scaled(0.8f * flashK * openK)) }
        else { hot?.move(PARKED); hotMat?.setBaseColor(BLACK) }
        val pulsing = rung && ringT < TRAVEL_S + 0.15f && shown
        for ((i, p) in pulses.withIndex()) {
            val (u, y) = threads[i]
            if (pulsing) p.move(D * rp + S * u + UP * y, turn) else p.move(PARKED)
        }
        pulseMat?.setBaseColor(if (pulsing) HOT.scaled(1.6f) else BLACK)
        pick?.move(if (on && !rung && openK > 0.6f) D * (R0 + 0.15f) + UP * pickY else PARKED, turn)
    }

    /** A fingertip on a thread near the player (within reach, inside the first copy), or null. */
    private fun touching(p: Vector3): String? {
        val r = p.x * D.x + p.z * D.z; val u = p.x * S.x + p.z * S.z
        if (r < R_IN || r > R0 + 0.1f) return null
        for ((tu, ty) in threads) if (hypot(u - tu, p.y - ty) < TOUCH_M) return "touch"
        // The first copy's uprights, too.
        if (abs(r - R0) < 0.04f && (abs(u - HALF) < TOUCH_M || abs(u + HALF) < TOUCH_M)) return "touch"
        return null
    }

    private fun ring(by: String) {
        if (rung) return
        rung = true; ringT = 0f
        Log.i(Game.TAG, "tesseract: rung by $by")
        onSound?.invoke("ts_pluck", 0.8f, 0.6f, 1f)
    }

    private fun owns(e: Entity?): Boolean = e != null && e == pick

    private fun light(): UnlitMaterial = UnlitMaterial.create(BlendingMode.ADD).apply {
        setBaseColor(BLACK); setCullingMode(MaterialCullingMode.NONE); setDepthWrite(false)
    }

    private fun Color4.scaled(k: Float) = Color4(red * k, green * k, blue * k, alpha)
    private fun smooth(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    private fun rOf(k: Int) = R0 + SPACING * k

    companion object {
        const val N = 9
        const val R0 = 1.32f
        const val SPACING = 0.6f
        const val R_IN = 0.8f
        val R_OUT = R0 + SPACING * N
        const val BANDS = 4
        const val TOUCH_M = 0.03f
        const val OPEN_S = 2.4f
        const val CLOSE_S = 1.4f
        const val TRAVEL_S = 1.3f
        const val COPY_K = 0.9f
        const val FALL = 0.78f
        const val THREAD_K = 0.55f
        val AMBER = Color4(1f, 0.62f, 0.26f, 1f)
        val HOT = Color4(0.75f, 0.9f, 1f, 1f)
        val BLACK = Color4(0f, 0f, 0f, 1f)

        private var instance: Tesseract? = null
        /** A tap on the corridor rings it. */
        fun tap(e: Entity?): Boolean {
            val t = instance ?: return false
            if (!t.owns(e)) return false
            t.ring("tap"); return true
        }
    }
}
