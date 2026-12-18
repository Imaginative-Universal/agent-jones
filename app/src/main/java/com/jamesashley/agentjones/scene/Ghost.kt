package com.jamesashley.agentjones.scene

import android.content.Context
import android.util.Log
import com.jamesashley.agentjones.Game
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

/**
 * Chapter 7's replay ([com.jamesashley.agentjones.core.Prop.GHOST]): a year ago, read back from Jones's notes. Kevin
 * at his desk as points of pale light (chapter 2's flipbook, `assets/cloud/kevin.bin`, typing on its loop), two metres
 * ahead and a little left, side on, his screen in front of him; the first question comes up over the screen (the small
 * exhibit panel, at [noteAt], 1.1 m out so it can be read). The points gather out of the air, and drift up and apart when the prop goes.
 *
 * The room is lit in chapter 7 (bare passthrough), where additive light draws nothing, so the points are alpha-blended
 * in one pale colour: their vertex colours (each point's shade) are kept, in case the material uses them.
 */
class Ghost(private val root: Entity, private val context: Context) {
    private var kevin: KevinCloud? = null
    private var loading = false
    private var body: BodyMesh? = null
    private var bodyE: Entity? = null
    private var setE: Entity? = null
    private var mat: UnlitMaterial? = null
    private var setMat: UnlitMaterial? = null
    private var scatter: FloatArray? = null
    private var xyz: FloatArray? = null
    private var shown = 0f
    private var t = 0f
    private var since = 0f
    private var seat = Vector3(0f, 0f, 0f)
    private var fwd = Vector3(0f, 0f, -1f)
    private var right = Vector3(1f, 0f, 0f)

    /** Where the first question hangs: over Kevin's screen. Null until he is built. */
    var noteAt: Vector3? = null
        private set

    /** Off the main thread: reads the flipbook once chapter 7 is near. */
    suspend fun load() {
        if (kevin != null || loading) return
        loading = true
        kevin = withContext(Dispatchers.IO) { KevinCloud.load(context) }
        loading = false
    }

    private fun world(x: Float, y: Float, z: Float) = seat + right * x + UP * y + fwd * z

    private fun build(k: KevinCloud) {
        val t0 = System.nanoTime()
        // Ahead and a little left, two metres off; he faces to the right, so the player sees him side on, typing, his
        // screen in front of him.
        seat = Vector3(-0.8f, Layout.floor, -2.05f)
        val a = Math.toRadians(66.0).toFloat()
        fwd = Vector3(sin(a), 0f, -cos(a))
        right = fwd.cross(UP).normalized()
        val pale = Color4(0.62f, 0.9f, 1f, 1f)
        fun ghostMat() = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(pale); setOpacity(0f); setDepthWrite(false); setCullingMode(MaterialCullingMode.NONE); setApplyToneMapping(false)
        }
        val m = ghostMat().also { mat = it }
        val sm = ghostMat().also { setMat = it }
        // The set: chair, desk, keyboard, mug, seedlings, and the screen brighter.
        val n = k.setFlag.size
        val sx = FloatArray(n * 3); val sc = FloatArray(n * 3)
        var mx = 0f; var my = 0f; var mz = 0f; var mc = 0
        for (i in 0 until n) {
            val w = world(k.setXyz[i * 3], k.setXyz[i * 3 + 1], k.setXyz[i * 3 + 2])
            sx[i * 3] = w.x; sx[i * 3 + 1] = w.y; sx[i * 3 + 2] = w.z
            val screen = k.setFlag[i].toInt() == 1
            val g = if (screen) 1f else 0.45f + 0.45f * k.setShade[i]
            sc[i * 3] = g; sc[i * 3 + 1] = g; sc[i * 3 + 2] = g
            if (screen) { mx += w.x; my += w.y; mz += w.z; mc++ }
        }
        val eye = Vector3(0f, Layout.eye, 0f)
        PointCloud.mesh("ghost-set", PointCloud.Points(sx, sc), 0, n, 0.0042f) { q -> (eye - q).normalized() }?.let { mesh ->
            setE = ModelEntity(mesh, sm).place(PARKED).also { it.components.set(SortAsUIElementComponent(-420f)); root.addChild(it) }
        }
        val screen = if (mc > 0) Vector3(mx / mc, my / mc, mz / mc) else world(0f, 1.1f, 0.5f)
        // The question hangs on the way from the eye to just over his screen, 1.1 m out, so it can be read.
        val over = screen + UP * 0.3f; val e0 = Vector3(0f, Layout.eye, 0f)
        noteAt = e0 + (over - e0).normalized() * 1.1f
        // The body, its shade as grey; each point gathers from a random place up to 0.7 m off.
        val rgb = FloatArray(k.n * 3) { 0.55f + 0.45f * k.shade[it / 3] }
        val bm = BodyMesh(k.n, rgb, world(0f, 0.8f, 0.2f), 0.0042f)
        body = bm
        bodyE = ModelEntity(bm.mesh, m).place(PARKED).also { it.components.set(SortAsUIElementComponent(-419f)); root.addChild(it) }
        val r = java.util.Random(7)
        scatter = FloatArray(k.n * 3) { (r.nextFloat() * 2 - 1) * 0.7f }
        xyz = FloatArray(k.n * 3)
        Log.i(Game.TAG, "ghost: Kevin built, ${k.n} + $n points, screen at (%.2f, %.2f, %.2f) in ${(System.nanoTime() - t0) / 1_000_000} ms".format(screen.x, screen.y, screen.z))
    }

    /** One frame. [on]: the replay is staged. */
    fun update(dt: Float, on: Boolean) {
        val k = kevin ?: return
        if (on && body == null) build(k)
        val bm = body ?: return
        val going = !on
        shown = if (on) (shown + dt / 2.2f).coerceAtMost(1f) else (shown - dt / 1.8f).coerceAtLeast(0f)
        if (shown <= 0f) {
            bodyE?.move(PARKED); setE?.move(PARKED); since = 0f; t = 0f
            return
        }
        // Kevin's points are not shown (owner, 18 Dec: "It looks a little strange"); the question still comes up where
        // his screen would be ([noteAt]).
        if (!SHOW_KEVIN) { bodyE?.move(PARKED); setE?.move(PARKED); return }
        bodyE?.move(Vector3(0f, 0f, 0f)); setE?.move(Vector3(0f, 0f, 0f))
        t += dt; since += dt
        // Gathering: eased in. Going: each point rises and spreads as it fades.
        val g = shown * shown * (3 - 2 * shown)
        mat?.setOpacity(0.85f * g); setMat?.setOpacity(0.55f * g)
        if (since < 1f / 30f) return
        since = 0f
        val sc = scatter ?: return; val out = xyz ?: return
        val off = 1f - g
        for (i in 0 until k.n) {
            k.at(i, t, out, i * 3)
            val w = world(out[i * 3], out[i * 3 + 1], out[i * 3 + 2])
            val lift = if (going) off * 0.5f else 0f
            out[i * 3] = w.x + sc[i * 3] * off
            out[i * 3 + 1] = w.y + sc[i * 3 + 1] * off + lift
            out[i * 3 + 2] = w.z + sc[i * 3 + 2] * off
        }
        val face = (Vector3(0f, Layout.eye, 0f) - world(0f, 1.1f, 0f)).normalized()
        bm.update(out, face)
    }
}

/** Whether chapter 7's replay draws Kevin at his desk (off since 18 Dec). */
private const val SHOW_KEVIN = false
