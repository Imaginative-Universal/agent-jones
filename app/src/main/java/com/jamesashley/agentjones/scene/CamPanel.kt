package com.jamesashley.agentjones.scene

import android.content.Context
import android.media.MediaPlayer
import android.util.Log
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.R
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.VideoComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.SurfaceRenderTexture
import com.pico.spatial.core.ecs.resource.VideoMaterial
import com.pico.spatial.core.ecs.video.VideoDimensionMode
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3

/**
 * Kevin's webcam, flat (`res/raw/kevin_cam.mp4`, looping): a MediaPlayer into a [SurfaceRenderTexture] behind a
 * [VideoMaterial] on a [VideoComponent] (hindsight-pico's FilmScreen; umber-pico's transparent SurfaceLayer, so it can
 * fade). Placed by [Outside] where the webcam's picture would hang if the player's eye were the webcam, so the points
 * that replace it land on the picture.
 */
class CamPanel(private val context: Context) {
    private var player: MediaPlayer? = null
    private var entity: Entity? = null
    val up get() = entity != null

    /** Under [parent] (the swing, so it sits in the lifted pose with the points), at [at] facing along [rotation]'s +Z. */
    fun show(parent: Entity, at: Vector3, rotation: Quat, w: Float, h: Float) {
        if (entity != null) return
        val mp = runCatching { MediaPlayer.create(context, R.raw.kevin_cam) }.onFailure { Log.w(Game.TAG, "cam: $it") }.getOrNull()
            ?: run { Log.w(Game.TAG, "cam: no kevin_cam.mp4"); return }
        val tex = SurfaceRenderTexture(1280, 720).apply { toGlobal() }
        if (!tex.valid) { mp.release(); Log.w(Game.TAG, "cam: no surface texture"); return }
        val material = VideoMaterial(BlendingMode.TRANSPARENT, VideoDimensionMode.MONO, MaterialCullingMode.NONE, Color4(0f, 0f, 0f, 0f))
        material.bindSurfaceRenderTexture(tex)
        val s = tex.acquireSurface() ?: run { mp.release(); return }
        mp.setSurface(s)
        mp.isLooping = true
        mp.setVolume(0f, 0f)
        val e = Entity().apply { components.set(VideoComponent(MeshResource.createVideoPanel(w, h, 0f), material)) }.place(at, rotation)
        parent.addChild(e)
        runCatching { frame(e, w, h) }.onFailure { Log.w(Game.TAG, "cam: no frame: $it") }
        mp.start()
        player = mp; entity = e
        Log.i(Game.TAG, "cam: playing kevin_cam.mp4 (%d ms) on a %.2f x %.2f m panel".format(mp.duration, w, h))
    }

    /** Moves the picture (in its parent's frame) to [at], at [scale] of its size. */
    fun put(at: Vector3, scale: Float) { entity?.move(at, null, scale) }

    /** Where the loop is, seconds, or null when not playing. */
    fun seconds(): Float? = player?.let { runCatching { it.currentPosition / 1000f }.getOrNull() }

    fun fade(o: Float) { val k = o.coerceIn(0.001f, 1f); entity?.fade(k); for (p in parts) p.fade(k) }

    // The frame round the picture: a monitoring station's bezel, all of it light. Rulers along the top and left edges,
    // corner brackets, a reticle and a scan line over the picture, a recording light and a running clock above it, and
    // to the right two dials, a level meter and a number that will not hold still. Children of the picture, so they
    // hang, swing and come down with it. Meshes are static: needles turn, bars stretch, digits are seven bars each
    // that step aside when off.
    private val parts = ArrayList<Entity>()
    private val owned = ArrayList<MeshResource>()
    private var needles = emptyList<Entity>()
    private var bars = emptyList<Entity>()
    private var clock = emptyList<List<Entity>>()
    private var number = emptyList<List<Entity>>()
    private var segHome = HashMap<Entity, Vector3>()
    private var scan: Entity? = null
    private var rec: Entity? = null
    private var pip: Entity? = null
    private var pipFrom = Vector3(0f, 0f, 0f)
    private var pipSpan = 0f
    private var scanH = 0f
    private var t = 0f
    private var shownClock = -1
    private var shownNumber = -1

    private fun frame(host: Entity, w: Float, h: Float) {
        val u = w / 1.2f                       // everything is sized to the picture
        val x = Vector3(1f, 0f, 0f); val y = Vector3(0f, 1f, 0f); val z = Vector3(0f, 0f, 1f)
        val hw = w / 2; val hh = h / 2; val m = 0.03f * u; val front = 0.006f
        val line = glow(Color4(0.45f, 0.95f, 1f, 1f), 0.85f)
        val dim = glow(Color4(0.45f, 0.95f, 1f, 1f), 0.35f)
        val red = glow(Color4(1f, 0.25f, 0.2f, 1f), 0.95f)
        val amber = glow(Color4(1f, 0.72f, 0.28f, 1f), 0.95f)
        fun add(mesh: MeshResource, mat: com.pico.spatial.core.ecs.resource.UnlitMaterial, at: Vector3 = Vector3(0f, 0f, front)): Entity {
            owned += mesh
            return com.pico.spatial.core.ecs.ModelEntity(mesh, mat).place(at).also { host.addChild(it); parts += it }
        }
        fun at(px: Float, py: Float, pz: Float = 0f) = Vector3(px, py, pz)

        // The bezel: an outline, heavier brackets at the corners, rulers along the top and the left.
        add(MeshBuilder().apply {
            outline(at(0f, 0f), x, y, hw + m, hh + m, 0.0035f * u, 0.016f * u)
            val b = 0.09f * u; val o = m + 0.02f * u; val t2 = 0.008f * u
            for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) {
                val cx = sx * (hw + o); val cy = sy * (hh + o)
                strip(at(cx, cy), at(cx - sx * b, cy), t2, z); strip(at(cx, cy + sy * t2 / 2), at(cx, cy - sy * b), t2, z)
            }
            val ticks = 48
            for (i in 0..ticks) {
                val px = -hw + w * i / ticks; val len = (if (i % 12 == 0) 0.034f else if (i % 4 == 0) 0.022f else 0.012f) * u
                strip(at(px, hh + m + 0.008f * u), at(px, hh + m + 0.008f * u + len), 0.003f * u, z)
            }
            val rows = 27
            for (i in 0..rows) {
                val py = -hh + h * i / rows; val len = (if (i % 9 == 0) 0.034f else if (i % 3 == 0) 0.022f else 0.012f) * u
                strip(at(-hw - m - 0.008f * u, py), at(-hw - m - 0.008f * u - len, py), 0.003f * u, z)
            }
        }.build("camBezel"), line)
        // Over the picture, faint: a reticle round the middle, thirds marks, and the scan line that sweeps it.
        add(MeshBuilder().apply {
            val r = 0.16f * u; val l = 0.045f * u; val t2 = 0.004f * u
            for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) {
                strip(at(sx * r, sy * r), at(sx * (r - l), sy * r), t2, z); strip(at(sx * r, sy * r), at(sx * r, sy * (r - l)), t2, z)
            }
            strip(at(-0.02f * u, 0f), at(0.02f * u, 0f), t2, z); strip(at(0f, -0.02f * u), at(0f, 0.02f * u), t2, z)
            for (k in listOf(-1f, 1f)) {
                strip(at(k * w / 6, hh - 0.03f * u), at(k * w / 6, hh), t2, z); strip(at(k * w / 6, -hh + 0.03f * u), at(k * w / 6, -hh), t2, z)
                strip(at(hw - 0.03f * u, k * h / 6), at(hw, k * h / 6), t2, z); strip(at(-hw + 0.03f * u, k * h / 6), at(-hw, k * h / 6), t2, z)
            }
        }.build("camReticle"), dim, at(0f, 0f, front * 2))
        scan = add(MeshBuilder().apply { strip(at(-hw, 0f), at(hw, 0f), 0.004f * u, z) }.build("camScan"), dim, at(0f, 0f, front * 2))
        scanH = hh

        // Above the picture, left: the recording light and the clock (minutes, seconds). Right: frame pips, one running.
        val top = hh + m + 0.085f * u
        rec = add(MeshResource.createSphere(0.012f * u), red, at(-hw + 0.02f * u, top, front))
        val dw = 0.024f * u; val dh = 0.044f * u
        val hbar = MeshBuilder().apply { strip(at(-dw / 2 + 0.003f * u, 0f), at(dw / 2 - 0.003f * u, 0f), 0.006f * u, z) }.build("camSegH")
        val vbar = MeshBuilder().apply { strip(at(0f, -dh / 4 + 0.003f * u), at(0f, dh / 4 - 0.003f * u), 0.006f * u, z) }.build("camSegV")
        owned += hbar; owned += vbar
        fun digit(cx: Float, cy: Float, mat: com.pico.spatial.core.ecs.resource.UnlitMaterial): List<Entity> {
            // Segments a to g: top, top right, bottom right, bottom, bottom left, top left, middle.
            val spots = listOf(at(cx, cy + dh / 2, front) to hbar, at(cx + dw / 2, cy + dh / 4, front) to vbar, at(cx + dw / 2, cy - dh / 4, front) to vbar,
                at(cx, cy - dh / 2, front) to hbar, at(cx - dw / 2, cy - dh / 4, front) to vbar, at(cx - dw / 2, cy + dh / 4, front) to vbar, at(cx, cy, front) to hbar)
            return spots.map { (p, mesh) -> com.pico.spatial.core.ecs.ModelEntity(mesh, mat).place(p).also { host.addChild(it); parts += it; segHome[it] = p } }
        }
        val cx0 = -hw + 0.07f * u; val step = dw + 0.014f * u
        clock = listOf(digit(cx0, top, red), digit(cx0 + step, top, red), digit(cx0 + step * 2 + 0.014f * u, top, red), digit(cx0 + step * 3 + 0.014f * u, top, red))
        add(MeshBuilder().apply { val px = cx0 + step * 1.5f + 0.007f * u; square(at(px, top + dh / 5), 0.006f * u, x, y); square(at(px, top - dh / 5), 0.006f * u, x, y) }.build("camColon"), red)
        pipSpan = 0.36f * u; pipFrom = at(hw - pipSpan, top, front)
        add(MeshBuilder().apply { for (i in 0..12) square(at(hw - pipSpan + pipSpan * i / 12, top), 0.008f * u, x, y) }.build("camPips"), dim)
        pip = add(MeshBuilder().apply { square(at(0f, 0f), 0.014f * u, x, y) }.build("camPip"), line, pipFrom)

        // To the right: two dials, a level meter, a number.
        val colX = hw + m + 0.115f * u
        val ring = MeshBuilder().apply {
            val r = 0.07f * u; val n = 40
            // Three quarters of a circle, open at the bottom, with ticks; the needle sweeps it.
            for (k in 0 until n) {
                val a0 = Math.toRadians(-45.0 + 270.0 * k / n).toFloat(); val a1 = Math.toRadians(-45.0 + 270.0 * (k + 1) / n).toFloat()
                strip(at(kotlin.math.cos(a0) * r, kotlin.math.sin(a0) * r), at(kotlin.math.cos(a1) * r, kotlin.math.sin(a1) * r), 0.004f * u, z)
            }
            for (k in 0..9) {
                val a = Math.toRadians(-45.0 + 270.0 * k / 9).toFloat(); val r0 = r * (if (k % 3 == 0) 0.72f else 0.84f)
                strip(at(kotlin.math.cos(a) * r0, kotlin.math.sin(a) * r0), at(kotlin.math.cos(a) * r * 0.97f, kotlin.math.sin(a) * r * 0.97f), 0.004f * u, z)
            }
            square(at(0f, 0f), 0.012f * u, x, y)
        }.build("camDial")
        owned += ring
        val needle = MeshBuilder().apply { strip(at(0f, 0f), at(0.06f * u, 0f), 0.005f * u, z) }.build("camNeedle")
        owned += needle
        val dialY = listOf(hh - 0.07f * u, hh - 0.25f * u)
        needles = dialY.map { dy ->
            com.pico.spatial.core.ecs.ModelEntity(ring, line).place(at(colX, dy, front)).also { host.addChild(it); parts += it }
            com.pico.spatial.core.ecs.ModelEntity(needle, amber).place(at(colX, dy, front * 2)).also { host.addChild(it); parts += it }
        }
        val barMesh = MeshBuilder().apply { quad(at(-0.006f * u, 0f), at(0.006f * u, 0f), at(0.006f * u, 0.12f * u), at(-0.006f * u, 0.12f * u)) }.build("camBar")
        owned += barMesh
        val barY = -hh + 0.1f * u
        bars = (0 until 8).map { i -> com.pico.spatial.core.ecs.ModelEntity(barMesh, if (i >= 6) amber else line).place(at(colX - 0.063f * u + i * 0.018f * u, barY, front)).also { host.addChild(it); parts += it } }
        add(MeshBuilder().apply {
            strip(at(colX - 0.078f * u, barY - 0.008f * u), at(colX + 0.078f * u, barY - 0.008f * u), 0.003f * u, z)
            for (k in 0..4) strip(at(colX + 0.082f * u, barY + 0.03f * u * k), at(colX + 0.096f * u, barY + 0.03f * u * k), 0.003f * u, z)
        }.build("camMeter"), dim)
        val numY = barY - 0.06f * u
        number = listOf(digit(colX - step, numY, line), digit(colX, numY, line), digit(colX + step, numY, line))
        Log.i(Game.TAG, "cam: frame built, ${parts.size} parts")
    }

    private val SEGS = listOf(0b0111111, 0b0000110, 0b1011011, 0b1001111, 0b1100110, 0b1101101, 0b1111101, 0b0000111, 0b1111111, 0b1101111)
    private fun show(digit: List<Entity>, n: Int) {
        for ((i, e) in digit.withIndex()) e.move(if (SEGS[n % 10] shr i and 1 == 1) segHome[e] ?: PARKED else PARKED)
    }

    /** One frame of the instruments. */
    fun update(dt: Float) {
        if (entity == null || parts.isEmpty()) return
        t += dt
        val s = (seconds() ?: t).toInt()
        if (s != shownClock && clock.size == 4) {
            shownClock = s
            show(clock[0], s / 600); show(clock[1], s / 60); show(clock[2], s % 60 / 10); show(clock[3], s)
        }
        rec?.fade(if (t % 1.2f < 0.7f) 1f else 0.08f)
        scan?.move(Vector3(0f, scanH - (t * 0.18f % 1f) * 2f * scanH, 0.012f))
        pip?.move(Vector3(pipFrom.x + pipSpan * ((t * 30f).toInt() % 13) / 12f, pipFrom.y, pipFrom.z))
        // Needles: signal (steady, a tremble) and focus (hunting slowly). 0 points down-left, 1 down-right.
        val v = listOf(0.72f + 0.05f * kotlin.math.sin(t * 7.3f) + 0.03f * kotlin.math.sin(t * 23f), 0.5f + 0.3f * kotlin.math.sin(t * 0.6f) + 0.04f * kotlin.math.sin(t * 5.1f))
        for ((i, n) in needles.withIndex()) n.components[com.pico.spatial.core.ecs.TransformComponent::class.java]?.quaternion =
            Quat(Vector3(0f, 0f, 1f), Math.toRadians(225.0 - 270.0 * v[i].coerceIn(0f, 1f)).toFloat())
        // The level meter: a room with a man breathing in it, and now and then his voice.
        val talk = (0.5f + 0.5f * kotlin.math.sin(t * 0.9f)).let { it * it }
        for ((i, b) in bars.withIndex()) {
            val l = (0.12f + talk * (0.45f + 0.4f * kotlin.math.abs(kotlin.math.sin(t * (6f + i * 1.7f) + i))) * (1f - i / 11f)).coerceIn(0.05f, 1f)
            b.components[com.pico.spatial.core.ecs.TransformComponent::class.java]?.setScaleVector(Vector3(1f, l, 1f))
        }
        val n = 480 + (20f * kotlin.math.sin(t * 0.7f)).toInt() + (t * 2f).toInt() % 3
        if (n != shownNumber && number.size == 3) { shownNumber = n; show(number[0], n / 100); show(number[1], n / 10); show(number[2], n) }
    }

    fun stop() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        entity?.let { runCatching { it.removeFromParent() } }
        entity = null
        for (m in owned) runCatching { m.close() }
        owned.clear(); parts.clear(); segHome.clear(); needles = emptyList(); bars = emptyList(); clock = emptyList(); number = emptyList()
        scan = null; rec = null; pip = null; shownClock = -1; shownNumber = -1
    }
}
