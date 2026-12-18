package com.jamesashley.agentjones.scene

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.Log
import com.jamesashley.agentjones.Game
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.PointLightComponent
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.TextureCreateOption
import com.pico.spatial.core.ecs.resource.TextureMipmapMode
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Chapter 4's library as a wizard's study (the design refresh, Phase 6), round the bookshelves [Board] draws: the essay
 * lies on a carved lectern as a great open book, two tall candlesticks flank it, brass sconces hold candles on the
 * bookcases, an armillary sphere turns slowly on the left, scrolls of star charts hang in front of the shelves, and
 * loose pages and quills drift overhead.
 *
 * The furniture is scripted in Blender (`tools/models/study.py`, glTF in `assets/props`); the flames, scrolls, pages
 * and quills are made here, one mesh a frame (each costs about 15 ms), and their textures painted off the main thread.
 */
class Study(private val root: Entity) {
    private val tasks = ArrayDeque<() -> Unit>()
    /** Set once [loadModels] has made the materials; nothing is shown before. */
    private var ready = false
    private var shown = false
    private var time = 0f
    private val rnd = Random(47)

    private var base: Entity? = null
    private var top: Entity? = null
    private var stand: Entity? = null
    private val rings = ArrayList<Entity>()
    private val sticks = ArrayList<Entity>()
    private val sconces = ArrayList<Entity>()
    /** The book on the lectern: its back cover and page block (seen as a rim round the essay panel), and its front cover, shut, while no board is up. */
    private var body: Entity? = null
    private var cover: Entity? = null
    private var bookW = 0f
    private var bookH = 0f
    private lateinit var leather: PhysicallyBasedMaterial
    private lateinit var pageEdge: PhysicallyBasedMaterial
    private lateinit var gilt: PhysicallyBasedMaterial

    private class Flame(val core: Entity, val halo: Entity, val phase: Float)
    private val flames = ArrayList<Flame>()
    /** One light at each candlestick's flame (owner, 17 Dec: one light between them put a bright flame on the lectern's
     * face where there is no candle). */
    private val candleLights = ArrayList<Entity>()
    /** How far the study is in (0..1). */
    private var level = 0f

    private class Hanging(val e: Entity, val at: Vector3, val yaw: Float, val phase: Float)
    private val scrolls = ArrayList<Hanging>()

    /** Something drifting overhead on a slow circle round the player. */
    private class Drifter(val e: Entity, val a0: Float, val r: Float, val y: Float, val speed: Float, val axis: Vector3, val spin: Float, val phase: Float)
    private val drifters = ArrayList<Drifter>()

    private var flameMat: UnlitMaterial? = null
    private var haloMat: UnlitMaterial? = null
    private var paperMat: PhysicallyBasedMaterial? = null
    private lateinit var woodMat: PhysicallyBasedMaterial
    /** The drifting pages and quills are unlit: the reading light hangs under them, so lit ones are dark on the side the player sees. */
    private var looseMat: UnlitMaterial? = null
    private lateinit var quillMat: UnlitMaterial

    /** Loads the furniture and paints the textures; then queues the meshes, made one a frame by [update]. */
    suspend fun loadModels() {
        suspend fun load(name: String): Entity? = withContext(Dispatchers.IO) {
            runCatching { Entity.load(uriString = "asset://props/$name.glb") }.onFailure { Log.w(Game.TAG, "study: $name failed", it) }.getOrNull()
        }
        fun add(e: Entity) = e.also { root.addChild(it.place(PARKED)) }
        base = load("lectern_base")?.let(::add)
        top = load("lectern_top")?.let(::add)
        stand = load("armillary_stand")?.let(::add)
        for (i in 0 until 3) load("armillary_ring_$i")?.let { rings += add(it) }
        load("candlestick")?.let { c -> sticks += add(c); c.clone(Entity.CloneOptions(recursive = true))?.let { sticks += add(it) } }
        load("sconce")?.let { s ->
            sconces += add(s)
            repeat(SCONCE_AT.size - 1) { s.clone(Entity.CloneOptions(recursive = true))?.let { sconces += add(it) } }
        }
        val t0 = System.nanoTime()
        val (flameTex, haloTex, paperTex) = withContext(Dispatchers.Default) { Triple(paintFlame(), paintHalo(), paintPaper()) }
        Log.i(Game.TAG, "study: ${listOfNotNull(base, top, stand).size + rings.size + sticks.size + sconces.size} models, textures in ${(System.nanoTime() - t0) / 1_000_000} ms")
        flameMat = glow(Color4(1f, 1f, 1f, 1f), 1f).apply { setBaseColorTexture(flameTex); setCullingMode(MaterialCullingMode.NONE); setApplyToneMapping(false) }
        haloMat = glow(Color4(1f, 1f, 1f, 1f), 1f).apply { setBaseColorTexture(haloTex); setCullingMode(MaterialCullingMode.NONE); setApplyToneMapping(false) }
        paperMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1f, 1f, 1f, 1f)); setRoughness(0.85f); setMetallic(0f)
            setBaseColorTexture(paperTex)
        }
        woodMat = pbr(Color4(0.06f, 0.03f, 0.016f, 1f), 0.5f)
        looseMat = UnlitMaterial.create(BlendingMode.OPAQUE).apply { setBaseColor(Color4(0.74f, 0.64f, 0.5f, 1f)); setBaseColorTexture(paperTex); setApplyToneMapping(false) }
        quillMat = UnlitMaterial.create(BlendingMode.OPAQUE).apply { setBaseColor(Color4(0.7f, 0.66f, 0.58f, 1f)); setApplyToneMapping(false) }
        leather = pbr(Color4(0.11f, 0.028f, 0.018f, 1f), 0.55f)
        pageEdge = pbr(Color4(0.62f, 0.52f, 0.36f, 1f), 0.9f)
        // Worn gilt: rough enough that a candle makes a soft sheen on it, not a hot spot (owner, 17 Dec).
        gilt = pbr(Color4(0.5f, 0.36f, 0.13f, 1f), 0.62f).apply { setMetallic(0.85f) }
        queueMeshes()
        ready = true
    }

    private fun pbr(c: Color4, rough: Float) = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply { setBaseColor(c); setRoughness(rough); setMetallic(0f) }

    private fun queueMeshes() {
        // Flames: one mesh each for the flame and its halo, shared by every candle.
        var flameMesh: MeshResource? = null
        var haloMesh: MeshResource? = null
        tasks += {
            flameMesh = MeshBuilder().apply {
                for (k in 0 until 2) {
                    val u = if (k == 0) Vector3(1f, 0f, 0f) else Vector3(0f, 0f, 1f)
                    label(Vector3(0f, FLAME_H / 2, 0f), u, UP, FLAME_W, FLAME_H, floatArrayOf(0f, 0f, 1f, 1f))
                }
            }.build("studyFlame")
        }
        tasks += {
            haloMesh = MeshBuilder().apply {
                for (k in 0 until 3) {
                    val a = k * PI.toFloat() / 3
                    label(Vector3(0f, FLAME_H * 0.4f, 0f), Vector3(cos(a), 0f, sin(a)), UP, HALO, HALO, floatArrayOf(0f, 0f, 1f, 1f))
                }
            }.build("studyHalo")
        }
        tasks += {
            val fm = flameMesh; val hm = haloMesh; val f = flameMat; val h = haloMat
            if (fm != null && hm != null && f != null && h != null) repeat(2 + SCONCE_AT.size) { i ->
                val core = ModelEntity(fm, f).apply { components.set(SortAsUIElementComponent(-430f)) }
                val halo = ModelEntity(hm, h).apply { components.set(SortAsUIElementComponent(-431f)) }
                root.addChild(core.place(PARKED)); root.addChild(halo.place(PARKED))
                flames += Flame(core, halo, rnd.nextFloat() * 10f)
            }
            repeat(2) { candleLights += Entity().place(PARKED).apply { components.set(PointLightComponent(Color4(1f, 0.66f, 0.36f, 1f), CANDLE_LUX, 1.8f)) } }
        }
        // Scrolls: one mesh each (its own cell of the paper texture), and one for the rods and cords.
        var rodMesh: MeshResource? = null
        tasks += {
            rodMesh = MeshBuilder().apply {
                box(this, Vector3(0f, -0.02f, 0f), SCROLL_W + 0.05f, 0.016f, 0.016f)
                box(this, Vector3(0f, -0.05f - SCROLL_L, 0f), SCROLL_W + 0.05f, 0.02f, 0.02f)
                for (sx in listOf(-1f, 1f)) {
                    // A cord from each end of the rod up to the nail; made both ways so it is seen from every side.
                    val end = Vector3(sx * (SCROLL_W + 0.03f) / 2, -0.02f, 0f); val nail = Vector3(0f, 0.12f, 0f)
                    rod(end, nail, 0.003f); rod(nail, end, 0.003f)
                }
            }.build("studyRods")
        }
        for ((i, deg) in SCROLL_AT.withIndex()) tasks += {
            val p = paperMat; val rm = rodMesh
            if (p != null && rm != null) {
                val e = Entity()
                e.addChild(ModelEntity(scrollMesh(i), p))
                e.addChild(ModelEntity(rm, woodMat))
                val a = Math.toRadians(deg.toDouble()).toFloat()
                val at = Vector3(sin(a) * 1.16f, 0f, -cos(a) * 1.16f)
                root.addChild(e.place(PARKED))
                scrolls += Hanging(e, at, kotlin.math.atan2(-at.x, -at.z), rnd.nextFloat() * 6f)
            }
        }
        // Loose pages, each its own cell, and quills.
        for (i in 0 until PAGES) tasks += {
            looseMat?.let { p -> drifter(ModelEntity(pageMesh(i % PAGE_CELLS), p)) }
        }
        var quill: MeshResource? = null
        tasks += { quill = quillMesh() }
        repeat(QUILLS) { tasks += { quill?.let { q -> drifter(ModelEntity(q, quillMat)) } } }
    }

    private fun drifter(e: Entity) {
        root.addChild(e.place(PARKED))
        val k = drifters.size
        drifters += Drifter(e, a0 = k * 2.4f + rnd.nextFloat(), r = 0.6f + rnd.nextFloat() * 0.35f, y = 0.4f + rnd.nextFloat() * 0.45f,
            speed = (0.03f + rnd.nextFloat() * 0.03f) * if (k % 3 == 0) -1f else 1f,
            axis = Vector3(rnd.nextFloat() - 0.5f, 1f, rnd.nextFloat() - 0.5f).normalized(), spin = 0.15f + rnd.nextFloat() * 0.25f, phase = rnd.nextFloat() * 6f)
    }

    /** A box centred on [c], [w] x [h] x [d], all six faces (small parts, seen from any side). */
    private fun box(b: MeshBuilder, c: Vector3, w: Float, h: Float, d: Float) {
        val x = Vector3(w / 2, 0f, 0f); val y = Vector3(0f, h / 2, 0f); val z = Vector3(0f, 0f, d / 2)
        fun face(m: Vector3, u: Vector3, v: Vector3) = b.quad(m - u - v, m + u - v, m + u + v, m - u + v)
        face(c + z, x, y); face(c - z, y, x); face(c + x, z, y); face(c - x, y, z); face(c + y, x, z); face(c - y, z, x)
    }

    /** A scroll hanging from the origin: the paper from just under the top rod, rippled a little, showing cell [i]. */
    private fun scrollMesh(i: Int): MeshResource {
        val b = MeshBuilder()
        val u0 = i * SCROLL_PX / ATLAS.toFloat(); val u1 = (i + 1) * SCROLL_PX / ATLAS.toFloat()
        val vTop = 1f; val vBot = 1f - SCROLL_PY / ATLAS.toFloat()
        val n = 8
        for (k in 0 until n) {
            val f0 = k / n.toFloat(); val f1 = (k + 1) / n.toFloat()
            val y0 = -0.03f - SCROLL_L * f0; val y1 = -0.03f - SCROLL_L * f1
            val z0 = 0.008f * sin(f0 * 7f); val z1 = 0.008f * sin(f1 * 7f)
            val v0 = vTop + (vBot - vTop) * f0; val v1 = vTop + (vBot - vTop) * f1
            b.quadUv(Vector3(-SCROLL_W / 2, y1, z1), Vector3(SCROLL_W / 2, y1, z1), Vector3(SCROLL_W / 2, y0, z0), Vector3(-SCROLL_W / 2, y0, z0),
                com.pico.spatial.core.math.Vector2(u0, v1), com.pico.spatial.core.math.Vector2(u1, v1), com.pico.spatial.core.math.Vector2(u1, v0), com.pico.spatial.core.math.Vector2(u0, v0))
            // The back, wound the other way so it is lit as a face of its own (a two-sided face is dark from behind).
            b.quadUv(Vector3(-SCROLL_W / 2, y0, z0), Vector3(SCROLL_W / 2, y0, z0), Vector3(SCROLL_W / 2, y1, z1), Vector3(-SCROLL_W / 2, y1, z1),
                com.pico.spatial.core.math.Vector2(u0, v0), com.pico.spatial.core.math.Vector2(u1, v0), com.pico.spatial.core.math.Vector2(u1, v1), com.pico.spatial.core.math.Vector2(u0, v1))
        }
        return b.build("studyScroll$i")
    }

    /** A loose page, centred on the origin, bent a little along its length, showing page cell [i]. */
    private fun pageMesh(i: Int): MeshResource {
        val b = MeshBuilder()
        val cw = ATLAS / PAGE_CELLS.toFloat()
        val u0 = i * cw / ATLAS; val u1 = (i + 1) * cw / ATLAS
        val v1 = (ATLAS - SCROLL_PY).toFloat() / ATLAS; val v0 = 0f
        val w = 0.14f; val h = 0.19f
        val n = 4
        for (k in 0 until n) {
            val f0 = k / n.toFloat(); val f1 = (k + 1) / n.toFloat()
            val x0 = -w / 2 + w * f0; val x1 = -w / 2 + w * f1
            val z0 = 0.018f * sin(f0 * PI.toFloat()); val z1 = 0.018f * sin(f1 * PI.toFloat())
            val ua = u0 + (u1 - u0) * f0; val ub = u0 + (u1 - u0) * f1
            b.quadUv(Vector3(x0, -h / 2, z0), Vector3(x1, -h / 2, z1), Vector3(x1, h / 2, z1), Vector3(x0, h / 2, z0),
                com.pico.spatial.core.math.Vector2(ua, v0), com.pico.spatial.core.math.Vector2(ub, v0), com.pico.spatial.core.math.Vector2(ub, v1), com.pico.spatial.core.math.Vector2(ua, v1))
            b.quadUv(Vector3(x0, h / 2, z0), Vector3(x1, h / 2, z1), Vector3(x1, -h / 2, z1), Vector3(x0, -h / 2, z0),
                com.pico.spatial.core.math.Vector2(ua, v1), com.pico.spatial.core.math.Vector2(ub, v1), com.pico.spatial.core.math.Vector2(ub, v0), com.pico.spatial.core.math.Vector2(ua, v0))
        }
        return b.build("studyPage$i")
    }

    /** A quill along y, 26 cm: a thin shaft, and a vane wider on one side, curving a little toward its tip. */
    private fun quillMesh(): MeshResource {
        val b = MeshBuilder()
        b.rod(Vector3(0f, -0.13f, 0f), Vector3(0.012f, 0.13f, 0f), 0.003f)
        b.rod(Vector3(0.012f, 0.13f, 0f), Vector3(0f, -0.13f, 0f), 0.003f)  // and its other two faces
        val n = 14
        for (k in 0 until n) {
            val f0 = k / n.toFloat(); val f1 = (k + 1) / n.toFloat()
            fun at(f: Float) = -0.07f + 0.2f * f
            fun bend(f: Float) = 0.012f * ((at(f) + 0.13f) / 0.26f).let { it * it }
            fun wide(f: Float, side: Float) = (if (side > 0) 0.022f else 0.012f) * sin(PI.toFloat() * f).let { if (it < 0f) 0f else it }.let { Math.pow(it.toDouble(), 0.6).toFloat() }
            for (side in listOf(1f, -1f)) {
                val a0 = Vector3(bend(f0), at(f0), 0f); val a1 = Vector3(bend(f1), at(f1), 0f)
                // The barbs sweep back toward the root, as a feather's do.
                b.quad(a0, a1, a1 + Vector3(side * wide(f1, side), -0.012f, 0.002f), a0 + Vector3(side * wide(f0, side), -0.012f, 0.002f))
                b.quad(a0 + Vector3(side * wide(f0, side), -0.012f, 0.002f), a1 + Vector3(side * wide(f1, side), -0.012f, 0.002f), a1, a0)
            }
        }
        return b.build("studyQuill")
    }

    // ---------------------------------------------------------------- textures

    private fun texture(bmp: Bitmap, name: String): TextureResource {
        val option = TextureCreateOption().apply { this.name = name; mipmapMode = TextureMipmapMode.GENERATE_ALL }
        return TextureResource.create(bmp, option).apply { toGlobal() }.also { bmp.recycle() }
    }

    /** A candle flame: a teardrop, white-gold at its heart, orange to its edge, with a blue root. */
    private fun paintFlame(): TextureResource {
        val w = 64; val h = 128
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val path = Path().apply {
            moveTo(w / 2f, 2f)
            cubicTo(w * 0.62f, h * 0.35f, w * 0.95f, h * 0.62f, w * 0.78f, h * 0.84f)
            cubicTo(w * 0.66f, h * 0.98f, w * 0.34f, h * 0.98f, w * 0.22f, h * 0.84f)
            cubicTo(w * 0.05f, h * 0.62f, w * 0.38f, h * 0.35f, w / 2f, 2f)
            close()
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(w / 2f, h * 0.74f, h * 0.55f,
            intArrayOf(0xFFFFFBEA.toInt(), 0xFFFFE6A0.toInt(), 0xEEFFA040.toInt(), 0x00FF6010), floatArrayOf(0f, 0.25f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(path, p)
        p.shader = RadialGradient(w / 2f, h * 0.9f, w * 0.22f, intArrayOf(0xAA6080FF.toInt(), 0x002040FF), null, Shader.TileMode.CLAMP)
        c.drawCircle(w / 2f, h * 0.9f, w * 0.22f, p)
        return texture(bmp, "study-flame")
    }

    private fun paintHalo(): TextureResource {
        val n = 64
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(n / 2f, n / 2f, n / 2f, intArrayOf(0x66FFB060, 0x22FF9040, 0x00FF8030), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        }
        Canvas(bmp).drawCircle(n / 2f, n / 2f, n / 2f, p)
        return texture(bmp, "study-halo")
    }

    /**
     * Parchment, one 1024 texture: four scrolls across the top (a star chart, the planets' circles, a figure of circles
     * and triangles, a column of writing), five loose pages along the bottom. The writing is made-up script, not words.
     */
    private fun paintPaper(): TextureResource {
        val bmp = Bitmap.createBitmap(ATLAS, ATLAS, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val r = Random(5)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3A2614.toInt(); style = Paint.Style.STROKE; strokeWidth = 2f }
        val red = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF8E2A1A.toInt(); style = Paint.Style.STROKE; strokeWidth = 2.5f }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        fun parchment(x: Float, y: Float, w: Float, h: Float) {
            // Opaque first: a shader is drawn at the paint's alpha, and the flecks below leave it nearly clear (every
            // second page came out black, 17 Dec).
            fill.color = 0xFFFFFFFF.toInt()
            fill.shader = RadialGradient(x + w / 2, y + h / 2, maxOf(w, h) * 0.7f, intArrayOf(0xFFEBDDBC.toInt(), 0xFFD9C397.toInt(), 0xFFA9895A.toInt()),
                floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(x, y, x + w, y + h, fill)
            fill.shader = null
            repeat((w * h / 500f).toInt()) {
                fill.color = android.graphics.Color.argb(10 + r.nextInt(18), 90, 60, 30)
                c.drawCircle(x + r.nextFloat() * w, y + r.nextFloat() * h, 1f + r.nextFloat() * 5f, fill)
            }
        }
        fun script(x: Float, y: Float, w: Float, lines: Int, gap: Float) {
            for (l in 0 until lines) {
                var cx = x
                val cy = y + l * gap
                while (cx < x + w - 10f) {
                    val len = 8f + r.nextFloat() * 26f
                    val path = Path().apply {
                        moveTo(cx, cy)
                        var px = cx
                        while (px < cx + len) { val s = 2f + r.nextFloat() * 3f; quadTo(px + s / 2, cy - 3f - r.nextFloat() * 5f, px + s, cy); px += s }
                    }
                    c.drawPath(path, ink)
                    cx += len + 6f + r.nextFloat() * 4f
                }
            }
        }
        // Scrolls, each SCROLL_PX x SCROLL_PY.
        for (i in 0 until 4) {
            val x = i * SCROLL_PX.toFloat(); val w = SCROLL_PX.toFloat(); val h = SCROLL_PY.toFloat()
            parchment(x, 0f, w, h)
            c.drawRect(x + 10f, 10f, x + w - 10f, h - 10f, red)
            val cx = x + w / 2; val cy = h * 0.4f
            when (i) {
                0 -> { // A star chart: a circle of the sky, stars, a few joined into figures.
                    c.drawCircle(cx, cy, w * 0.4f, ink); c.drawCircle(cx, cy, w * 0.41f, ink)
                    for (k in 0 until 24) { val a = k * PI.toFloat() / 12; c.drawLine(cx + cos(a) * w * 0.38f, cy + sin(a) * w * 0.38f, cx + cos(a) * w * 0.41f, cy + sin(a) * w * 0.41f, ink) }
                    fill.color = 0xFF3A2614.toInt()
                    val stars = List(40) { val a = r.nextFloat() * 6.283f; val d = Math.sqrt(r.nextDouble()).toFloat() * w * 0.36f; Pair(cx + cos(a) * d, cy + sin(a) * d) }
                    stars.forEach { (sx, sy) -> c.drawCircle(sx, sy, 1.5f + r.nextFloat() * 3f, fill) }
                    for (k in 0 until 12) { val (ax, ay) = stars[k * 3]; val (bx, by) = stars[k * 3 + 1]; c.drawLine(ax, ay, bx, by, ink) }
                }
                1 -> { // The planets' circles round the sun.
                    fill.color = 0xFF8E2A1A.toInt(); c.drawCircle(cx, cy, 10f, fill)
                    fill.color = 0xFF3A2614.toInt()
                    for (k in 1..6) { val rr = k * w * 0.065f; c.drawCircle(cx, cy, rr, ink); val a = r.nextFloat() * 6.283f; c.drawCircle(cx + cos(a) * rr, cy + sin(a) * rr, 4f + k, fill) }
                }
                2 -> { // A figure: circles and the triangles and square inside them.
                    c.drawCircle(cx, cy, w * 0.38f, ink); c.drawCircle(cx, cy, w * 0.19f, red)
                    for (s in listOf(3, 4)) {
                        val path = Path(); for (k in 0..s) { val a = -PI.toFloat() / 2 + k * 2 * PI.toFloat() / s; val px = cx + cos(a) * w * 0.38f; val py = cy + sin(a) * w * 0.38f; if (k == 0) path.moveTo(px, py) else path.lineTo(px, py) }
                        c.drawPath(path, if (s == 3) ink else red)
                    }
                }
                else -> script(x + 30f, 60f, w - 60f, 10, 22f)
            }
            script(x + 30f, h * 0.72f, w - 60f, 7, 22f)
        }
        // Loose pages along the bottom.
        val cw = ATLAS / PAGE_CELLS.toFloat(); val top = SCROLL_PY.toFloat(); val ph = (ATLAS - SCROLL_PY).toFloat()
        for (i in 0 until PAGE_CELLS) {
            val x = i * cw
            parchment(x, top, cw, ph)
            if (i % 2 == 0) { fill.color = 0xFF8E2A1A.toInt(); c.drawRect(x + 16f, top + 18f, x + 40f, top + 42f, fill) }
            script(x + 16f + if (i % 2 == 0) 30f else 0f, top + 30f, cw - 32f - if (i % 2 == 0) 30f else 0f, 2, 14f)
            script(x + 16f, top + 58f, cw - 32f, ((ph - 80f) / 14f).toInt(), 14f)
        }
        return texture(bmp, "study-paper")
    }

    // ---------------------------------------------------------------- each frame

    /**
     * One frame. [on]: the library is up. [docAt] and [docTurn]: where the essay lies (the panel's centre and turn, see
     * [Board.libraryDoc]); [docW] x [docH] its size in metres; [open]: a board is up, so the essay panel is on the book.
     * [eye]: the eye's height.
     */
    fun update(dt: Float, on: Boolean, docAt: Vector3, docTurn: Quat, docW: Float, docH: Float, open: Boolean, eye: Float, floor: Float) {
        if (!ready) return
        tasks.removeFirstOrNull()?.invoke()
        time += dt
        // Faded in and out with the shelves (Board.LIBRARY_IN_S / OUT_S), not cut, between the library and the database.
        level = (level + dt / (if (on) Board.LIBRARY_IN_S else Board.LIBRARY_OUT_S) * (if (on) 1f else -1f)).coerceIn(0f, 1f)
        val vis = level > 0.004f
        if (vis != shown) {
            shown = vis
            candleLights.forEach { l -> if (vis) root.addChild(l) else root.removeChild(l) }
            Log.i(Game.TAG, "study: ${if (vis) "up" else "down"}")
            if (!vis) {
                listOfNotNull(base, top, stand, body, cover).forEach { it.move(PARKED) }
                (rings + sticks + sconces).forEach { it.move(PARKED) }
                flames.forEach { it.core.move(PARKED); it.halo.move(PARKED) }
                scrolls.forEach { it.e.move(PARKED) }
                drifters.forEach { it.e.move(PARKED) }
                candleLights.forEach { it.move(PARKED) }
            }
        }
        if (!vis) return
        val k = (level * level * (3 - 2 * level)).coerceIn(0.001f, 1f)
        (listOfNotNull(base, top, stand, body, cover) + rings + sticks + sconces).forEach { it.fade(k) }
        flames.forEach { it.core.fade(k); it.halo.fade(k) }
        scrolls.forEach { it.e.fade(k) }; drifters.forEach { it.e.fade(k) }
        // The book: rebuilt when the panel's size is known or changes (the scale is measured after start).
        if (kotlin.math.abs(docW - bookW) > 0.005f || kotlin.math.abs(docH - bookH) > 0.005f) buildBook(docW, docH)
        fun local(v: Vector3) = docAt + docTurn.rotateVector(v)
        body?.move(docAt, docTurn)
        cover?.move(if (open) PARKED else docAt, docTurn)
        // The desk under it, scaled to the book, its face just behind the back cover.
        top?.let { t ->
            t.move(local(Vector3(0f, 0f, -BOOK_D - 0.004f)), docTurn)
            t.components[TransformComponent::class.java]?.setScaleVector(Vector3((docW + 0.08f) / DESK_W, (docH + 0.06f) / DESK_H, 1f))
        }
        val yawOnly = Layout.facing(docAt)
        base?.let { b ->
            // The column stands under the bracket behind the desk and is stretched to meet it.
            val under = local(Vector3(0f, -(docH + 0.06f) / DESK_H * 0.2f, -BOOK_D - 0.09f))
            b.move(Vector3(under.x, floor, under.z), yawOnly)
            b.components[TransformComponent::class.java]?.setScaleVector(Vector3(1f, ((under.y - floor) / BASE_TOP).coerceIn(0.5f, 1.6f), 1f))
        }
        val right = yawOnly.rotateVector(Vector3(1f, 0f, 0f))
        val toward = yawOnly.rotateVector(Vector3(0f, 0f, 1f))
        // Candlesticks either side of the lectern, sized so their flames burn a little under the book's foot.
        val stickScale = ((eye - 0.36f - floor) / CANDLE_TOP).coerceIn(0.6f, 1.15f)
        val wicks = ArrayList<Vector3>()
        for ((i, s) in sticks.withIndex()) {
            val side = if (i == 0) -1f else 1f
            val at = Vector3(docAt.x, floor, docAt.z) + right * (side * (docW / 2 + 0.2f)) + toward * 0.12f
            s.move(at, yawOnly, stickScale)
            wicks += at + Vector3(0f, CANDLE_TOP * stickScale, 0f)
        }
        // Sconces on the bookcases' uprights, the candle a little over head height.
        for ((i, s) in sconces.withIndex()) {
            val a = Math.toRadians(SCONCE_AT[i].toDouble()).toFloat()
            val at = Vector3(sin(a) * SCONCE_R, eye + 0.3f, -cos(a) * SCONCE_R)
            val turn = Layout.facing(at)
            s.move(at, turn)
            wicks += at + turn.rotateVector(SCONCE_WICK)
        }
        // Flames: each flickers on its own (height and a little sway), the halo breathing with it.
        for ((i, f) in flames.withIndex()) {
            val w = wicks.getOrNull(i)
            if (w == null) { f.core.move(PARKED); f.halo.move(PARKED); continue }
            val t = time * 9f + f.phase
            val k = 1f + 0.12f * sin(t) * sin(t * 0.37f + 1.3f) + 0.06f * sin(t * 2.9f)
            f.core.move(w, Quat(Vector3(0f, 0f, 1f), 0.06f * sin(t * 0.7f)))
            f.core.components[TransformComponent::class.java]?.setScaleVector(Vector3(1f, k, 1f))
            f.halo.move(w, Quat.identity(), 0.9f + 0.1f * k)
        }
        for ((i, light) in candleLights.withIndex()) {
            // Just over the flame, so what it lights and any glint on the wood are where the candle is.
            light.move(wicks.getOrNull(i)?.let { it + Vector3(0f, 0.04f, 0f) } ?: PARKED)
            val t = time * 7f + i * 2.3f
            val c: PointLightComponent? = light.components[PointLightComponent::class.java]
            c?.intensity = level * CANDLE_LUX * (0.85f + 0.1f * sin(t) * sin(t * 0.53f) + 0.05f * sin(t * 3.1f))
        }
        // The armillary sphere, on the left front, its rings turning at their own rates.
        val armAt = run { val a = Math.toRadians(ARM_DEG.toDouble()).toFloat(); Vector3(sin(a) * ARM_R, floor, -cos(a) * ARM_R) }
        val armScale = ((eye - 0.42f - floor) / ARM_Y).coerceIn(0.6f, 1.15f)
        stand?.move(armAt, Layout.facing(armAt), armScale)
        val centre = armAt + Vector3(0f, ARM_Y * armScale, 0f)
        val tilt = Quat(Vector3(1f, 0f, 0f), 0.4f)
        for ((i, rg) in rings.withIndex()) {
            val q = when (i) {
                0 -> Quat(UP, time * 0.11f)
                1 -> Quat(UP, -time * 0.07f + 1f)
                else -> Quat(UP, time * 0.17f + 2f) * tilt
            }
            rg.move(centre, q, armScale)
        }
        // Scrolls sway on their cords.
        for (s in scrolls) {
            val q = Quat(UP, s.yaw) * Quat(Vector3(0f, 0f, 1f), 0.025f * sin(time * 0.6f + s.phase)) * Quat(Vector3(1f, 0f, 0f), 0.02f * sin(time * 0.43f + s.phase * 2f))
            s.e.move(Vector3(s.at.x, eye + SCROLL_HANG, s.at.z), q)
        }
        // Pages and quills drift round overhead, turning over as they go.
        for (d in drifters) {
            val a = d.a0 + time * d.speed
            val p = Vector3(sin(a) * d.r, eye + d.y + 0.04f * sin(time * 0.5f + d.phase), -cos(a) * d.r)
            d.e.move(p, Quat(d.axis, time * d.spin + d.phase) * Quat(Vector3(1f, 0f, 0f), 0.9f))
        }
    }

    /** The book's back cover and page block, and its shut front cover, sized to the essay panel ([w] x [h] metres). */
    private fun buildBook(w: Float, h: Float) {
        bookW = w; bookH = h
        val back = MeshBuilder().apply {
            box(this, Vector3(0f, 0f, -BOOK_D + 0.005f), w + 0.035f, h + 0.03f, 0.01f)
        }
        val pages = MeshBuilder().apply {
            box(this, Vector3(-w / 4 - 0.002f, 0f, -BOOK_D / 2 + 0.002f), w / 2 + 0.006f, h + 0.008f, BOOK_D - 0.012f)
            box(this, Vector3(w / 4 + 0.002f, 0f, -BOOK_D / 2 + 0.002f), w / 2 + 0.006f, h + 0.008f, BOOK_D - 0.012f)
        }
        val front = MeshBuilder().apply { box(this, Vector3(0f, 0f, 0.004f), w + 0.035f, h + 0.03f, 0.008f) }
        val tooling = MeshBuilder().apply {
            // Gilt corners and a ruled frame on the shut cover.
            for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) box(this, Vector3(sx * (w / 2 - 0.01f), sy * (h / 2 - 0.01f), 0.0095f), 0.05f, 0.05f, 0.003f)
            val fw = w - 0.07f; val fh = h - 0.07f
            box(this, Vector3(0f, fh / 2, 0.009f), fw, 0.004f, 0.002f); box(this, Vector3(0f, -fh / 2, 0.009f), fw, 0.004f, 0.002f)
            box(this, Vector3(fw / 2, 0f, 0.009f), 0.004f, fh, 0.002f); box(this, Vector3(-fw / 2, 0f, 0.009f), 0.004f, fh, 0.002f)
            // A ruled lozenge in the middle (it was a solid gilt square, which caught the candles and glowed like a lamp).
            val r = 0.045f
            for (k in 0 until 4) {
                val a0 = k * PI.toFloat() / 2; val a1 = a0 + PI.toFloat() / 2
                val p0 = Vector3(sin(a0) * r, cos(a0) * r * 1.3f, 0.0105f); val p1 = Vector3(sin(a1) * r, cos(a1) * r * 1.3f, 0.0105f)
                strip(p0, p1, 0.004f, Vector3(0f, 0f, 1f)); strip(p1, p0, 0.004f, Vector3(0f, 0f, -1f))
            }
        }
        listOfNotNull(body, cover).forEach { root.removeChild(it) }
        body = Entity().apply {
            addChild(ModelEntity(back.build("bookBack"), leather))
            addChild(ModelEntity(pages.build("bookPages"), pageEdge))
        }.also { root.addChild(it.place(PARKED)) }
        cover = Entity().apply {
            addChild(ModelEntity(front.build("bookCover"), leather))
            addChild(ModelEntity(tooling.build("bookGilt"), gilt))
        }.also { root.addChild(it.place(PARKED)) }
        Log.i(Game.TAG, "study: book %.2f x %.2f m".format(w, h))
    }

    companion object {
        /** From study.py: the desk's face (upright), the column's top, the candlestick's wick, the sconce's wick, the rings' centre. */
        private const val DESK_W = 0.56f
        private const val DESK_H = 0.5f
        private const val BASE_TOP = 1.0f
        private const val CANDLE_TOP = 1.27f
        private val SCONCE_WICK = Vector3(0f, 0.135f, 0.13f)
        private const val ARM_Y = 1.18f
        /** The book's depth behind the essay panel's face: back cover and page block. */
        private const val BOOK_D = 0.045f
        private const val FLAME_W = 0.02f
        private const val FLAME_H = 0.05f
        private const val HALO = 0.16f
        private const val CANDLE_LUX = 520f
        /** Sconces on every other bookcase upright (Board's uprights: from 30 degrees, every 0.7 m of arc at r 1.32). */
        private val SCONCE_AT = listOf(60.4f, 121.2f, 182f, 242.8f, 303.6f)
        /** The uprights' front face. */
        private const val SCONCE_R = 1.195f
        /** Scrolls hang in the middle of bookcases, clear of the shelf card (78 degrees) and the sconces. */
        private val SCROLL_AT = listOf(106f, 166.8f, 227.6f, 288.4f)
        private const val SCROLL_W = 0.26f
        private const val SCROLL_L = 0.62f
        /** The scrolls' cords meet this far over the eye. */
        private const val SCROLL_HANG = 1.15f
        private const val ARM_DEG = -36f
        private const val ARM_R = 1.05f
        private const val PAGES = 7
        private const val QUILLS = 3
        private const val ATLAS = 1024
        private const val SCROLL_PX = 256
        private const val SCROLL_PY = 768
        private const val PAGE_CELLS = 5
    }
}
