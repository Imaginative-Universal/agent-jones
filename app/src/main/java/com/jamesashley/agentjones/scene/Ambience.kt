package com.jamesashley.agentjones.scene

import android.util.Log
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.core.Look
import com.jamesashley.agentjones.core.Prop
import com.pico.spatial.core.ecs.BoundingBox
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshIndexSizeType
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.MeshVertexAttribute
import com.pico.spatial.core.ecs.resource.MeshVertexAttributeType
import com.pico.spatial.core.ecs.resource.PrimitiveType
import com.pico.spatial.core.ecs.resource.RawMesh
import com.pico.spatial.core.ecs.resource.RawMeshDescriptorBuilder
import com.pico.spatial.core.ecs.resource.RawMeshStreamAttribute
import com.pico.spatial.core.ecs.resource.RawMeshStreamLayout
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Mood: one slow piece of moving geometry or organic growth for each of Jones's rooms, so each place feels like part
 * of a world and not a stage set. All built once at start from code (no assets) and animated only by turning, fading
 * and revealing prebuilt stages, so a frame costs a few transform and colour writes.
 * - [Look.DARK]: a Thomas strange attractor draws itself far ahead, a thought finding its shape.
 * - Chapters 3 to 5, every look but the dark: Kepler's nested Platonic solids hang ahead like a toy mobile, taking
 *   turns with a tesseract (4D rotation projected each frame onto 32 rods), each turning its own way.
 * - [Look.LIBRARY]: ink vines climb the bookcases' uprights as the essay fills ([libraryFill]) and take colour with it.
 * - [Look.NOIR]: an ashtray on the desk, its cigarette's smoke curling up (a looping flipbook), while the desk is up.
 * - [Look.NETWORK]: veins grow over the floor from round the player's feet, pulses running outward along them.
 * - [Prop.WINDOWS] (chapter 6, "This is a lot of windows."): hundreds of lit windows open all round in a ripple,
 *   inside a field of points that fills the room (the open internet, every machine a point; the player stands in it).
 */
class Ambience(private val root: Entity) {
    private var time = 0f
    private val rnd = Random(41)

    /** A piece's stages: each an entity and its own material, so it can be shown and faded on its own. */
    private class Stage(val e: Entity, val m: UnlitMaterial, val k: Float)

    // DARK: the attractor.
    private lateinit var attractor: Entity
    private val thought = ArrayList<Stage>()
    private var darkT = 0f
    private var darkShown = 0f

    // Chapters 3 to 5: the hanging piece, the mobile and the tesseract taking turns.
    private lateinit var tesseract: Entity
    private val tessEdges = ArrayList<Entity>()
    private val tessDots = ArrayList<Entity>()
    private lateinit var tessMat: UnlitMaterial
    private lateinit var tessDotMat: UnlitMaterial
    private lateinit var tessThreadMat: UnlitMaterial
    private var tessShown = 0f
    private var hangT = 0f
    private lateinit var mobile: Entity
    private val solids = ArrayList<Pair<Entity, Vector3>>()
    private val solidMats = ArrayList<UnlitMaterial>()
    private var mobileShown = 0f

    // LIBRARY: the vines, each upright's stages.
    private val vines = ArrayList<Stage>()
    private val vineMats = ArrayList<UnlitMaterial>()
    private val budMats = ArrayList<UnlitMaterial>()
    private var growth = 0f
    private var libShown = 0f

    // NOIR: the ashtray and the smoke flipbook.
    private lateinit var ashtray: Entity
    private lateinit var ember: UnlitMaterial
    private val smoke = ArrayList<Stage>()
    private var noirShown = 0f

    // NETWORK: the floor veins, by sector and ring.
    private val veins = ArrayList<Stage>()
    private var netT = 0f
    private var netShown = 0f

    // WINDOWS.
    private val windows = ArrayList<Stage>()
    private var winT = 0f
    private var winShown = 0f

    // WINDOWS' field of points: by radial band and sector, opening outward from the player.
    private class FieldStage(val e: Entity, val m: UnlitMaterial, val delay: Float)
    private val field = ArrayList<FieldStage>()
    private var fieldPts: List<PointCloud.Points>? = null

    private val pending = ArrayDeque<Pair<String, () -> Unit>>()
    private val ready = HashSet<String>()

    fun build() {
        // Pieces are made one a frame in [update] (all at once held the main thread for 6 s on the emulator).
        pending += listOf("mobile" to ::buildMobile, "tesseract" to ::buildTesseract, "attractor" to ::buildAttractor, "noir" to ::buildNoir,
            "windows" to ::buildWindows, "veins" to ::buildVeins, "vines" to ::buildVines) +
            (0 until FIELD_BANDS * FIELD_SECTORS).map { i -> "field$i" to { buildField(i / FIELD_SECTORS, i % FIELD_SECTORS) } }
    }

    // ---------------------------------------------------------------- DARK

    /**
     * The Thomas attractor (cyclically symmetric: x' = sin y - b x, and round): one long path, its colour running
     * from cyan to violet along it, cut into [THOUGHT_STAGES] pieces that appear one after another.
     */
    private fun buildAttractor() {
        attractor = Entity().place(PARKED)
        root.addChild(attractor)
        val b = 0.208186f; val h = 0.045f
        var x = 0.1f; var y = 0f; var z = -0.1f
        repeat(800) { val nx = x + h * (sin(y) - b * x); val ny = y + h * (sin(z) - b * y); val nz = z + h * (sin(x) - b * z); x = nx; y = ny; z = nz }
        val n = THOUGHT_STAGES * THOUGHT_STEPS
        val pts = ArrayList<Vector3>(n + 1)
        pts += Vector3(x, y, z)
        repeat(n) { val nx = x + h * (sin(y) - b * x); val ny = y + h * (sin(z) - b * y); val nz = z + h * (sin(x) - b * z); x = nx; y = ny; z = nz; pts += Vector3(x, y, z) }
        val s = 0.085f
        for (k in 0 until THOUGHT_STAGES) {
            val cm = ColorMesh()
            for (i in k * THOUGHT_STEPS until (k + 1) * THOUGHT_STEPS) {
                val f = i.toFloat() / n
                val c0 = floatArrayOf(0.15f + 0.35f * f, 0.55f - 0.3f * f, 0.75f, 1f)
                cm.rod(pts[i] * s, pts[i + 1] * s, 0.0022f, c0, c0)
            }
            val m = addMat()
            val e = ModelEntity(cm.build("thought$k")!!, m).place(Vector3(0f, 0f, 0f)).sorted(-470f)
            attractor.addChild(e)
            thought += Stage(e, m, k.toFloat())
        }
    }

    private fun updateDark(dt: Float, on: Boolean) {
        darkShown = ease(darkShown, if (on) 1f else 0f, dt, if (on) 3f else 0.8f)
        if (darkShown < 0.003f) { attractor.move(PARKED); darkT = 0f; return }
        if (on) darkT += dt
        // Four seconds to draw it all (a wake-up is two lines), then it keeps turning.
        val drawn = darkT / THOUGHT_DRAW_S * THOUGHT_STAGES
        attractor.move(Vector3(0f, Layout.eye + 0.08f, -2.5f), Quat(UP, time * 0.06f) * Quat(Vector3(1f, 0f, 0f), 0.35f))
        for (st in thought) {
            val k = (drawn - st.k).coerceIn(0f, 1f)
            st.m.setBaseColor(grey(0.55f * k * darkShown))
        }
    }

    // ---------------------------------------------------------------- FACTORY

    /** The turn that takes +Y onto [d] (a unit vector). */
    private fun rotateUpTo(d: Vector3): Quat {
        val c = UP.cross(d)
        if (c.len() < 1e-5f) return if (d.y > 0f) Quat.identity() else Quat(Vector3(1f, 0f, 0f), Math.PI.toFloat())
        return Quat(c.normalized(), kotlin.math.acos(d.y.coerceIn(-1f, 1f)))
    }

    private fun buildTesseract() {
        tesseract = Entity().place(PARKED)
        root.addChild(tesseract)
        tessMat = glow(Color4(0.7f, 0.55f, 1f, 1f), 0f)
        tessDotMat = glow(Color4(0.85f, 0.95f, 1f, 1f), 0f)
        val unit = MeshBuilder().apply { rod(Vector3(0f, 0f, 0f), Vector3(0f, 1f, 0f), 0.0035f) }.build("tessEdge")
        repeat(TESS_EDGES.size) { tessEdges += ModelEntity(unit, tessMat).place(PARKED).sorted(-468f).also { tesseract.addChild(it) } }
        val dot = MeshResource.createSphere(0.006f)
        repeat(16) { tessDots += ModelEntity(dot, tessDotMat).place(PARKED).sorted(-467f).also { tesseract.addChild(it) } }
        // A thread up to the ceiling, as the mobile has: it hangs there as an ornament, and is not somebody like the Harness.
        tessThreadMat = glow(Color4(0.8f, 0.75f, 0.65f, 1f), 0f)
        tesseract.addChild(meshEntity("tessThread", tessThreadMat) { rod(Vector3(0f, 0.19f, 0f), Vector3(0f, 1.2f, 0f), 0.0025f) }.place(Vector3(0f, 0f, 0f)).sorted(-461f))
    }

    /** The tesseract (brought back 14 December; it had been cut from the circuits look as distracting): it takes turns with the mobile. */
    private fun updateTesseract(dt: Float, on: Boolean) {
        tessShown = ease(tessShown, if (on) 1f else 0f, dt, 2f)
        if (tessShown < 0.003f) { tesseract.move(PARKED); return }
        tesseract.move(HANG_AT(), Quat(UP, time * 0.05f))
        tessMat.setOpacity(0.55f * tessShown); tessDotMat.setOpacity(0.8f * tessShown); tessThreadMat.setOpacity(0.75f * tessShown)
        // Turn in two 4D planes (x-w and y-z), then a perspective drop from 4D to 3D.
        val a = time * 0.23f; val b = time * 0.11f; val c = time * 0.07f
        val p = Array(16) { i ->
            var x = if (i and 1 != 0) 1f else -1f; var y = if (i and 2 != 0) 1f else -1f
            var z = if (i and 4 != 0) 1f else -1f; var w = if (i and 8 != 0) 1f else -1f
            run { val nx = x * cos(a) - w * sin(a); val nw = x * sin(a) + w * cos(a); x = nx; w = nw }
            run { val ny = y * cos(b) - z * sin(b); val nz = y * sin(b) + z * cos(b); y = ny; z = nz }
            run { val nz = z * cos(c) - w * sin(c); val nw = z * sin(c) + w * cos(c); z = nz; w = nw }
            val f = 0.17f / (2.6f - w)
            Vector3(x * f, y * f, z * f)
        }
        for ((i, e) in tessEdges.withIndex()) {
            val (u, v) = TESS_EDGES[i]
            val d = p[v] - p[u]; val l = d.len()
            if (l < 1e-5f) { e.move(PARKED); continue }
            e.move(p[u], rotateUpTo(d * (1f / l)), null)
            e.components[com.pico.spatial.core.ecs.TransformComponent::class.java]?.setScaleVector(Vector3(1f, l, 1f))
        }
        for ((i, e) in tessDots.withIndex()) e.move(p[i])
    }

    private fun buildMobile() {
        mobile = Entity().place(PARKED)
        root.addChild(mobile)
        val phi = (1f + sqrt(5f)) / 2f
        fun cyc(a: Float, b: Float, c: Float): List<Vector3> {
            val out = ArrayList<Vector3>()
            for (sa in listOf(-1f, 1f)) for (sb in listOf(-1f, 1f)) for (sc in listOf(-1f, 1f)) {
                val v = Vector3(a * sa, b * sb, c * sc)
                out += v; out += Vector3(v.y, v.z, v.x); out += Vector3(v.z, v.x, v.y)
            }
            return out
        }
        val cube = cyc(1f, 1f, 1f).distinctBy { Triple(it.x, it.y, it.z) }
        val shapes = listOf(
            // Kepler's order, inside out: octahedron, icosahedron, dodecahedron, tetrahedron, cube.
            cyc(1f, 0f, 0f), cyc(0f, 1f, phi), cube + cyc(0f, 1f / phi, phi),
            listOf(Vector3(1f, 1f, 1f), Vector3(1f, -1f, -1f), Vector3(-1f, 1f, -1f), Vector3(-1f, -1f, 1f)), cube,
        )
        val radii = floatArrayOf(0.045f, 0.068f, 0.095f, 0.135f, 0.17f)
        val toy = listOf(Color4(0.95f, 0.3f, 0.25f, 1f), Color4(1f, 0.8f, 0.2f, 1f), Color4(0.3f, 0.6f, 1f, 1f), Color4(0.35f, 0.85f, 0.45f, 1f), Color4(1f, 0.55f, 0.2f, 1f))
        for ((i, raw) in shapes.withIndex()) {
            val vs = raw.distinctBy { Triple(Math.round(it.x * 1000), Math.round(it.y * 1000), Math.round(it.z * 1000)) }
            val r = radii[i] / vs[0].len()
            var min = Float.MAX_VALUE
            for (a in vs.indices) for (b in a + 1 until vs.size) min = minOf(min, (vs[a] - vs[b]).len())
            val m = glow(toy[i], 0f)
            solidMats += m
            val e = meshEntity("kepler$i", m) {
                for (a in vs.indices) for (b in a + 1 until vs.size) if (abs((vs[a] - vs[b]).len() - min) < 1e-3f) rod(vs[a] * r, vs[b] * r, 0.004f)
            }.sorted(-466f + i)
            mobile.addChild(e.place(Vector3(0f, 0f, 0f)))
            solids += e to Vector3(rnd.nextFloat() - 0.5f, 1f, rnd.nextFloat() - 0.5f).normalized()
        }
        val threadMat = glow(Color4(0.8f, 0.75f, 0.65f, 1f), 0f)
        solidMats += threadMat
        mobile.addChild(meshEntity("keplerThread", threadMat) { rod(Vector3(0f, 0.17f, 0f), Vector3(0f, 1.2f, 0f), 0.0025f) }.place(Vector3(0f, 0f, 0f)).sorted(-461f))
    }

    private fun updateMobile(dt: Float, on: Boolean) {
        mobileShown = ease(mobileShown, if (on) 1f else 0f, dt, 1.5f)
        if (mobileShown < 0.003f) { mobile.move(PARKED); return }
        // A slight swing on its thread.
        val sway = Quat(Vector3(0f, 0f, 1f), 0.05f * sin(time * 0.7f)) * Quat(Vector3(1f, 0f, 0f), 0.04f * sin(time * 0.53f + 1f))
        mobile.move(HANG_AT(), sway)
        for ((i, s) in solids.withIndex()) {
            val (e, axis) = s
            e.move(Vector3(0f, 0f, 0f), Quat(axis, time * (if (i % 2 == 0) 0.25f else -0.18f) * (1f + i * 0.15f)))
        }
        for (m in solidMats) m.setOpacity(0.75f * mobileShown)
    }

    // ---------------------------------------------------------------- LIBRARY

    /**
     * A vine up each bookcase upright (the same arc as [Board]'s library: r 1.32 from 30 to 330 degrees, an upright
     * every 0.7 m), drawn on a ring just in front of the shelves: a wavering stem with curling tendrils and buds. Each
     * piece has a birth (0..1, how far along the growth it comes); the stages show as the growth passes them.
     */
    private fun buildVines() {
        repeat(VINE_STAGES) { vineMats += glow(INK, 0f); budMats += glow(INK, 0f) }
        val r = 1.3f
        val from = Math.toRadians(30.0).toFloat(); val to = Math.toRadians(330.0).toFloat()
        val caseArc = 0.7f / 1.32f
        val uprights = ArrayList<Float>()
        var a0 = from
        while (a0 < to - 0.05f) { uprights += a0; a0 = minOf(a0 + caseArc, to) }
        uprights += to
        fun at(a: Float, y: Float) = Vector3(sin(a) * r, y, -cos(a) * r)
        fun inward(a: Float) = Vector3(-sin(a), 0f, cos(a))
        val top = Board.SHELF_ROWS * 0.36f
        var stems = List(VINE_STAGES) { MeshBuilder() }
        var buds = List(VINE_STAGES) { MeshBuilder() }
        for ((u, base) in uprights.withIndex()) {
            // A branch: a walk in (arc, height) with a heading that wanders, curling harder as it thins (a tendril).
            fun grow(a: Float, y: Float, heading: Float, len: Float, width: Float, birth0: Float, span: Float, depth: Int, curl: Float) {
                var aa = a; var yy = y; var hd = heading; var s = 0f
                val step = 0.03f
                while (s < len) {
                    val f = s / len
                    hd += (rnd.nextFloat() - 0.5f) * 0.25f + curl * f * f
                    val na = aa + sin(hd) * step / r; val ny = yy + cos(hd) * step
                    if (ny > top || ny < 0.02f) break
                    val birth = (birth0 + span * f).coerceIn(0f, 0.999f)
                    val k = (birth * VINE_STAGES).toInt()
                    val w = width * (1f - 0.6f * f)
                    stems[k].strip(at(aa, yy), at(na, ny), w, inward((aa + na) / 2))
                    if (depth < 2 && rnd.nextFloat() < (if (depth == 0) 0.09f else 0.05f)) {
                        val side = if (rnd.nextBoolean()) 1f else -1f
                        grow(na, ny, hd + side * (0.7f + rnd.nextFloat() * 0.5f), len * (0.18f + rnd.nextFloat() * 0.15f), w * 0.55f, birth, span * 0.25f, depth + 1, side * (0.05f + rnd.nextFloat() * 0.06f))
                    }
                    if (depth > 0 && rnd.nextFloat() < 0.06f) {
                        // A bud: a small diamond beside the stem.
                        val c = at(na, ny) + inward(na) * 0.002f
                        val along = UP.cross(inward(na)).normalized()
                        val sz = 0.008f + rnd.nextFloat() * 0.01f
                        buds[k].quad(c + UP * sz, c + along * (sz * 0.6f), c - UP * sz, c - along * (sz * 0.6f))
                    }
                    aa = na; yy = ny; s += step
                }
            }
            grow(base, 0.05f, (rnd.nextFloat() - 0.5f) * 0.3f, top - 0.1f, 0.011f, rnd.nextFloat() * 0.08f, 0.9f, 0, 0f)
            // Three uprights to a set of meshes (one mesh round the whole ring is culled wrongly, see [Board]).
            if (u % 3 != 2 && u != uprights.size - 1) continue
            for (k in 0 until VINE_STAGES) {
                if (!stems[k].isEmpty) vines += Stage(meshEntity("vine${u}_$k", vineMats[k], stems[k]).place(PARKED).sorted(-444f).also { root.addChild(it) }, vineMats[k], k.toFloat())
                if (!buds[k].isEmpty) vines += Stage(meshEntity("bud${u}_$k", budMats[k], buds[k]).place(PARKED).sorted(-443f).also { root.addChild(it) }, budMats[k], k.toFloat())
            }
            stems = List(VINE_STAGES) { MeshBuilder() }
            buds = List(VINE_STAGES) { MeshBuilder() }
        }
    }

    private fun updateVines(dt: Float, on: Boolean, fill: Float) {
        libShown = ease(libShown, if (on) 1f else 0f, dt, 1.2f)
        if (libShown < 0.003f) { for (v in vines) v.e.move(PARKED); growth = 0f; return }
        // A little of it is there from the start; the rest climbs with the essay.
        growth = ease(growth, 0.22f + 0.78f * fill.coerceIn(0f, 1f), dt, 2.5f)
        val g = growth * VINE_STAGES
        val stem = mix(INK, SAP, fill); val bud = mix(INK, MADDER, fill)
        for (k in 0 until VINE_STAGES) {
            val o = (g - k).coerceIn(0f, 1f) * libShown
            vineMats[k].setBaseColor(stem); vineMats[k].setOpacity(0.85f * o)
            budMats[k].setBaseColor(bud); budMats[k].setOpacity(0.9f * o)
        }
        for (v in vines) v.e.move(if ((g - v.k) > 0f) Vector3(0f, 0f, 0f) else PARKED)
    }

    // ---------------------------------------------------------------- NOIR

    private fun buildNoir() {
        ashtray = Entity().place(PARKED)
        root.addChild(ashtray)
        val dark = glow(Color4(0.32f, 0.32f, 0.34f, 1f), 1f)
        ashtray.addChild(meshEntity("ashtray", dark) {
            val seg = 20
            for (i in 0 until seg) {
                val a0 = i * 2 * PI.toFloat() / seg; val a1 = (i + 1) * 2 * PI.toFloat() / seg
                val o0 = Vector3(cos(a0) * 0.05f, 0f, sin(a0) * 0.05f); val o1 = Vector3(cos(a1) * 0.05f, 0f, sin(a1) * 0.05f)
                val i0 = Vector3(cos(a0) * 0.04f, 0.014f, sin(a0) * 0.04f); val i1 = Vector3(cos(a1) * 0.04f, 0.014f, sin(a1) * 0.04f)
                quad(o0, o1, i1, i0)
            }
        }.place(Vector3(0f, 0f, 0f)).sorted(-447f))
        ashtray.addChild(meshEntity("cigarette", glow(Color4(0.92f, 0.92f, 0.9f, 1f), 1f)) {
            rod(Vector3(-0.03f, 0.016f, 0f), Vector3(0.035f, 0.024f, 0f), 0.007f)
        }.place(Vector3(0f, 0f, 0f)).sorted(-446f))
        ember = glow(Color4(1f, 0.45f, 0.15f, 1f), 1f)
        ashtray.addChild(meshEntity("ember", ember) { cube(Vector3(0.037f, 0.0245f, 0f), 0.008f) }.place(Vector3(0f, 0f, 0f)).sorted(-445f))
        // The smoke: three ribbons from the ember, a loop of [SMOKE_FRAMES] frames. Their waves are whole cycles over
        // the loop, so the last frame runs into the first.
        val base = Vector3(0.037f, 0.026f, 0f)
        val face = Vector3(0.6f, 0f, 1f).normalized()
        for (f in 0 until SMOKE_FRAMES) {
            val ph = f.toFloat() / SMOKE_FRAMES * 2 * PI.toFloat()
            val cm = ColorMesh()
            for (rib in 0 until 3) {
                val seed = rib * 1.7f
                var prev = base
                val segs = 36
                for (s in 1..segs) {
                    val u = s.toFloat() / segs
                    val hgt = u * (0.42f + rib * 0.06f)
                    val amp = 0.004f + 0.09f * u * u
                    val x = amp * (sin(hgt * 14f - ph + seed) + 0.5f * sin(hgt * 31f - 2 * ph + seed * 2f))
                    val z = amp * 0.6f * cos(hgt * 11f - ph + seed * 1.3f)
                    val p = base + Vector3(x, hgt, z)
                    val b0 = 0.26f * (1f - (u - 1f / segs)) * (1f - (u - 1f / segs)) * (if (rib == 0) 1f else 0.6f)
                    val b1 = 0.26f * (1f - u) * (1f - u) * (if (rib == 0) 1f else 0.6f)
                    cm.strip(prev, p, 0.004f + 0.035f * u, face, floatArrayOf(b0, b0, b0 * 1.05f, 1f), floatArrayOf(b1, b1, b1 * 1.05f, 1f))
                    prev = p
                }
            }
            val m = addMat()
            val e = ModelEntity(cm.build("smoke$f")!!, m).place(PARKED).sorted(-442f)
            ashtray.addChild(e)
            smoke += Stage(e, m, f.toFloat())
        }
    }

    private fun updateNoir(dt: Float, on: Boolean) {
        noirShown = ease(noirShown, if (on) 1f else 0f, dt, 1f)
        if (noirShown < 0.003f) { ashtray.move(PARKED); return }
        val d = Layout.desk()
        ashtray.move(Vector3(d.x - 0.5f, d.y + 0.001f, d.z - 0.5f))
        ember.setOpacity(0.6f + 0.4f * (0.5f + 0.5f * sin(time * 1.3f)) * (0.8f + 0.2f * sin(time * 7f)))
        // Two frames at a time, crossfaded.
        val ft = time * SMOKE_FPS
        val a = ft.toInt() % SMOKE_FRAMES; val b = (a + 1) % SMOKE_FRAMES; val k = ft - ft.toInt()
        for (st in smoke) {
            val i = st.k.toInt()
            val w = when (i) { a -> 1f - k; b -> k; else -> 0f }
            if (w <= 0f) { st.e.move(PARKED); continue }
            st.e.move(Vector3(0f, 0f, 0f)); st.m.setBaseColor(grey(w * noirShown))
        }
    }

    // ---------------------------------------------------------------- NETWORK

    /**
     * Veins over the floor: eight roots round the player's feet branch outward (a heading that wanders, splitting now and
     * then), thick near the root and fine at the tips, like slime mould or mycelium finding food. Split by sector and
     * ring: rings show in order as it grows, and a pulse runs outward ring by ring.
     */
    private fun buildVeins() {
        val parts = HashMap<Int, ColorMesh>()
        class Tip(var p: Vector3, var hd: Float, var w: Float, var age: Int)
        val tips = ArrayList<Tip>()
        repeat(8) { i -> val a = i * PI.toFloat() / 4 + rnd.nextFloat() * 0.4f; tips += Tip(Vector3(sin(a) * 0.3f, 0f, -cos(a) * 0.3f), a, 0.012f, 0) }
        var segments = 0
        while (tips.isNotEmpty() && segments < 5000) {
            val t = tips.removeAt(tips.size - 1)
            val step = 0.035f
            t.hd += (rnd.nextFloat() - 0.5f) * 0.5f
            val q = t.p + Vector3(sin(t.hd) * step, 0f, -cos(t.hd) * step)
            val rr = sqrt(q.x * q.x + q.z * q.z)
            if (rr > VEIN_R || rr < 0.25f) continue
            val sector = (((atan2(q.x, -q.z) + PI.toFloat()) / (2 * PI.toFloat())) * VEIN_SECTORS).toInt().coerceIn(0, VEIN_SECTORS - 1)
            val ring = ((rr - 0.25f) / (VEIN_R - 0.25f) * VEIN_RINGS).toInt().coerceIn(0, VEIN_RINGS - 1)
            val bright = 0.55f * (1f - 0.6f * rr / VEIN_R)
            val c = floatArrayOf(0.9f * bright, 0.18f * bright, 0.75f * bright, 1f)
            parts.getOrPut(sector * VEIN_RINGS + ring) { ColorMesh() }.strip(t.p, q, t.w, UP, c, c)
            segments++
            val next = Tip(q, t.hd, maxOf(0.0018f, t.w * 0.985f), t.age + 1)
            tips += next
            if (rnd.nextFloat() < 0.075f && tips.size < 400) {
                val side = if (rnd.nextBoolean()) 1f else -1f
                next.w *= 0.8f
                tips += Tip(q, t.hd + side * (0.5f + rnd.nextFloat() * 0.5f), next.w * 0.75f, 0)
            }
        }
        for ((key, cm) in parts) {
            val m = addMat()
            val e = ModelEntity(cm.build("vein$key")!!, m).place(PARKED).sorted(-480f)
            root.addChild(e)
            veins += Stage(e, m, (key % VEIN_RINGS).toFloat())
        }
        Log.i(Game.TAG, "ambience: $segments vein segments in ${veins.size} pieces")
    }

    private fun updateVeins(dt: Float, on: Boolean) {
        netShown = ease(netShown, if (on) 1f else 0f, dt, 1.5f)
        if (netShown < 0.003f) { for (v in veins) v.e.move(PARKED); netT = 0f; return }
        if (on) netT += dt
        val grown = netT / VEIN_GROW_S * VEIN_RINGS
        val at = Vector3(0f, Layout.floor + 0.004f, 0f)
        for (v in veins) {
            val g = (grown - v.k).coerceIn(0f, 1f)
            if (g <= 0f) { v.e.move(PARKED); continue }
            v.e.move(at)
            // A pulse outward every few seconds, ring by ring.
            val pulse = 0.5f + 0.5f * sin(time * 2.2f - v.k * 0.9f)
            v.m.setBaseColor(grey(g * netShown * (0.45f + 0.55f * pulse * pulse)))
        }
    }

    // ---------------------------------------------------------------- WINDOWS

    /**
     * The world outside the test room: about three hundred and fifty windows all round on a shell 2.3 to 3.4 m out, at
     * every height, each a frame, a title bar and a pane (warm lamplight or a cool screen) with a few lines in it. Split
     * into [WIN_SECTORS] sectors of the circle, so each mesh is compact; they open from straight ahead outward.
     */
    private fun buildWindows() {
        val parts = List(WIN_SECTORS) { ColorMesh() }
        repeat(260) {
            val a = (rnd.nextFloat() * 2 - 1) * PI.toFloat()
            val r = 2.6f + rnd.nextFloat() * 1.2f
            val y = 0.15f + rnd.nextFloat() * 3.1f
            val c = Vector3(sin(a) * r, y, -cos(a) * r)
            val n = Vector3(-sin(a), 0f, cos(a))
            val right = UP.cross(n).normalized() * -1f
            val w = 0.16f + rnd.nextFloat() * 0.36f; val h = w * (0.6f + rnd.nextFloat() * 0.35f)
            val warm = rnd.nextFloat() < 0.45f
            val pane = if (warm) floatArrayOf(0.28f, 0.17f, 0.06f, 1f) else floatArrayOf(0.06f, 0.13f, 0.24f, 1f)
            val edge = if (warm) floatArrayOf(0.7f, 0.48f, 0.2f, 1f) else floatArrayOf(0.35f, 0.6f, 0.85f, 1f)
            val cm = parts[(((a + PI.toFloat()) / (2 * PI.toFloat())) * WIN_SECTORS).toInt().coerceIn(0, WIN_SECTORS - 1)]
            fun p(x: Float, yy: Float) = c + right * x + UP * yy
            val hw = w / 2; val hh = h / 2
            cm.quad(p(-hw, -hh), p(hw, -hh), p(hw, hh), p(-hw, hh), pane)
            // A screen's title bar, or a house window's top rail; and the frame.
            val t = 0.006f
            if (warm) cm.quad(p(-hw, hh - t), p(hw, hh - t), p(hw, hh), p(-hw, hh), edge)
            else cm.quad(p(-hw, hh - h * 0.14f), p(hw, hh - h * 0.14f), p(hw, hh), p(-hw, hh), edge)
            cm.quad(p(-hw, -hh), p(hw, -hh), p(hw, -hh + t), p(-hw, -hh + t), edge)
            cm.quad(p(-hw, -hh), p(-hw + t, -hh), p(-hw + t, hh), p(-hw, hh), edge)
            cm.quad(p(hw - t, -hh), p(hw, -hh), p(hw, hh), p(hw - t, hh), edge)
            // Lines of text, or a lamp's glow.
            if (warm) {
                // A house window: a cross of glazing bars, and a lamp's warmth low in one pane.
                cm.quad(p(-t / 2, -hh), p(t / 2, -hh), p(t / 2, hh), p(-t / 2, hh), edge)
                cm.quad(p(-hw, -t / 2), p(hw, -t / 2), p(hw, t / 2), p(-hw, t / 2), edge)
                val glow = floatArrayOf(0.4f, 0.26f, 0.08f, 1f)
                val q = if (rnd.nextBoolean()) 1f else -1f
                cm.quad(p(q * t, -hh + t), p(q * hw * 0.85f, -hh + t), p(q * hw * 0.85f, -h * 0.1f), p(q * t, -h * 0.1f), glow)
            } else {
                val rows = 2 + rnd.nextInt(4)
                for (row in 0 until rows) {
                    val yy = hh - h * 0.28f - row * h * 0.14f
                    val len = w * (0.4f + rnd.nextFloat() * 0.45f)
                    cm.quad(p(-hw + 0.02f, yy - 0.004f), p(-hw + 0.02f + len, yy - 0.004f), p(-hw + 0.02f + len, yy + 0.004f), p(-hw + 0.02f, yy + 0.004f), floatArrayOf(0.4f, 0.55f, 0.7f, 1f))
                }
            }
        }
        for ((k, cm) in parts.withIndex()) {
            val mesh = cm.build("windows$k") ?: continue
            val m = addMat()
            val e = ModelEntity(mesh, m).place(PARKED).sorted(-475f)
            root.addChild(e)
            // How far round from straight ahead this sector is, 0..1.
            val mid = (k + 0.5f) / WIN_SECTORS * 2 - 1
            windows += Stage(e, m, abs(mid))
        }
    }

    private fun updateWindows(dt: Float, on: Boolean) {
        winShown = ease(winShown, if (on) 1f else 0f, dt, if (on) 4f else 1.2f)
        if (winShown < 0.003f) { for (w in windows) w.e.move(PARKED); winT = 0f; return }
        if (on) winT += dt
        for ((i, w) in windows.withIndex()) {
            // A ripple from straight ahead round to behind, over three seconds; then a slow flicker of lights.
            val open = ((winT - w.k * WIN_OPEN_S) / 0.6f).coerceIn(0f, 1f)
            if (open <= 0f) { w.e.move(PARKED); continue }
            w.e.move(Vector3(0f, 0f, 0f))
            val flicker = 0.85f + 0.15f * sin(time * (0.7f + i * 0.13f) + i)
            w.m.setBaseColor(grey(open * winShown * flicker))
        }
    }

    /**
     * The field: about ten thousand points from 0.9 m to 4.6 m round the player, above and below the eyes, gathered in
     * clusters strung on filaments (the open internet, a machine a point), with a fine dust between. Ice blue and
     * white, a few warm. Sampled once; each [band] (0 nearest) is cut into [FIELD_SECTORS] sectors, a mesh each, one
     * a frame (a band at once held the main thread 110 to 216 ms, emulator). Points face the eye; the nearest are the
     * smallest and dimmest, so nothing glares in the face.
     */
    private fun buildField(band: Int, k: Int) {
        val pts = fieldPts ?: sampleField().also { fieldPts = it }
        val eye = Vector3(0f, Layout.eye, 0f)
        val p = pts[band * FIELD_SECTORS + k]
        if (p.size == 0) return
        val mesh = PointCloud.mesh("field$band-$k", p, 0, p.size, 0.0045f + band * 0.003f) { q -> (eye - q).normalized() } ?: return
        val m = addMat()
        val e = ModelEntity(mesh, m).place(PARKED).sorted(-476f)
        root.addChild(e)
        val mid = abs((k + 0.5f) / FIELD_SECTORS * 2 - 1)
        field += FieldStage(e, m, band * 0.55f + mid * 1.6f)
    }

    private fun sampleField(): List<PointCloud.Points> {
        val r = java.util.Random(61)
        val eyeY = Layout.eye
        val bins = List(FIELD_BANDS * FIELD_SECTORS) { ArrayList<Float>() }
        fun band(d: Float) = (((d - 0.9f) / (4.6f - 0.9f)) * FIELD_BANDS).toInt().coerceIn(0, FIELD_BANDS - 1)
        fun add(q: Vector3, c: FloatArray) {
            val dx = q.x; val dy = q.y - eyeY; val dz = q.z
            val d = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
            if (d < 0.9f || d > 4.6f || q.y < 0.02f) return
            val a = kotlin.math.atan2(q.x, -q.z)
            val sec = (((a + PI.toFloat()) / (2 * PI.toFloat())) * FIELD_SECTORS).toInt().coerceIn(0, FIELD_SECTORS - 1)
            // Dimmer near: a point at arm's length is a ghost, the far ones are bright.
            val k = (0.35f + 0.65f * ((d - 0.9f) / 1.6f).coerceIn(0f, 1f))
            bins[band(d) * FIELD_SECTORS + sec].apply { add(q.x); add(q.y); add(q.z); add(c[0] * k); add(c[1] * k); add(c[2] * k) }
        }
        fun tone(): FloatArray = when (val t = r.nextFloat()) {
            in 0f..0.55f -> floatArrayOf(0.32f, 0.62f, 0.9f)
            in 0.55f..0.82f -> floatArrayOf(0.7f, 0.86f, 1f)
            in 0.82f..0.93f -> floatArrayOf(0.2f, 0.85f, 0.8f)
            else -> floatArrayOf(0.95f, 0.66f, 0.3f)
        }
        fun gauss() = r.nextGaussian().toFloat()
        fun shell(): Vector3 {
            while (true) {
                val v = Vector3(gauss(), gauss() * 0.7f, gauss())
                val l = v.length(); if (l < 1e-3f) continue
                val d = 1.3f + r.nextFloat() * 3.2f
                val q = Vector3(v.x / l * d, eyeY + v.y / l * d, v.z / l * d)
                if (q.y in 0.05f..3.8f) return q
            }
        }
        val centres = List(110) { shell() }
        // Clusters: a few dozen to a hundred machines round each centre.
        for (c in centres) {
            val col = tone(); val spread = 0.05f + r.nextFloat() * 0.16f
            repeat(30 + r.nextInt(90)) { add(Vector3(c.x + gauss() * spread, c.y + gauss() * spread, c.z + gauss() * spread), col) }
            // A bright heart.
            add(c, floatArrayOf(1f, 1f, 1f))
        }
        // Filaments: each centre strung to its two nearest.
        for ((i, c) in centres.withIndex()) {
            val near = centres.indices.filter { it != i }.sortedBy { (centres[it] - c).length() }.take(2)
            for (j in near) {
                if (j < i) continue
                val o = centres[j]; val len = (o - c).length()
                val n = (len * 55).toInt().coerceIn(8, 160)
                val col = floatArrayOf(0.22f, 0.45f, 0.7f)
                repeat(n) { val t = r.nextFloat(); add(c + (o - c) * t + Vector3(gauss(), gauss(), gauss()) * 0.012f, col) }
            }
        }
        // Dust.
        repeat(2400) { add(shell(), floatArrayOf(0.16f, 0.28f, 0.42f)) }
        val out = bins.map { b ->
            val n = b.size / 6
            val xyz = FloatArray(n * 3); val rgb = FloatArray(n * 3)
            for (i in 0 until n) for (k in 0 until 3) { xyz[i * 3 + k] = b[i * 6 + k]; rgb[i * 3 + k] = b[i * 6 + 3 + k] }
            PointCloud.Points(xyz, rgb)
        }
        Log.i(Game.TAG, "ambience: field of ${out.sumOf { it.size }} points")
        return out
    }

    private var fieldT = 0f
    private var fieldShown = 0f
    private fun updateField(dt: Float, on: Boolean) {
        fieldShown = ease(fieldShown, if (on) 1f else 0f, dt, if (on) 3f else 1.2f)
        if (fieldShown < 0.003f) { for (f in field) f.e.move(PARKED); fieldT = 0f; return }
        if (on) fieldT += dt
        for ((i, f) in field.withIndex()) {
            val open = ((fieldT - f.delay) / 1.4f).coerceIn(0f, 1f)
            if (open <= 0f) { f.e.move(PARKED); continue }
            // Each piece turns very slowly about the player, a little each its own way, so the field lives.
            val drift = (fieldT * 0.006f) * (if (i % 2 == 0) 1f else -0.6f)
            f.e.move(Vector3(0f, 0f, 0f), com.pico.spatial.core.math.Quat(UP, drift))
            val twinkle = 0.88f + 0.12f * sin(time * (0.5f + (i % 7) * 0.21f) + i)
            f.m.setBaseColor(grey(open * open * fieldShown * twinkle))
        }
    }

    // ---------------------------------------------------------------- frame

    /**
     * One frame. [look] the room's look while playing (null on the title, credits or in a blackout), [prop] the set
     * piece up, [desk] whether the noir desk is up, [libraryFill] how much of the essay is done (0..1).
     */
    fun update(dt: Float, look: Look?, prop: Prop?, desk: Boolean, libraryFill: Float, hang: Boolean = false) {
        time += dt
        // The hanging piece ([hang]: chapters 3 to 5): the mobile and the tesseract, HANG_TURN_S each, one fading as the other comes.
        if (hang) hangT += dt
        val mobileTurn = (hangT / HANG_TURN_S).toInt() % 2 == 0
        pending.removeFirstOrNull()?.let { (name, f) ->
            val t1 = System.nanoTime(); f(); ready += name
            Log.i(Game.TAG, "ambience: $name in ${(System.nanoTime() - t1) / 1_000_000} ms")
        }
        if ("attractor" in ready) updateDark(dt, look == Look.DARK)
        if ("mobile" in ready) updateMobile(dt, hang && mobileTurn)
        if ("tesseract" in ready) updateTesseract(dt, hang && !mobileTurn)
        if ("vines" in ready) updateVines(dt, look == Look.LIBRARY, libraryFill)
        if ("noir" in ready) updateNoir(dt, look == Look.NOIR && desk)
        if ("veins" in ready) updateVeins(dt, look == Look.NETWORK)
        if ("windows" in ready) updateWindows(dt, prop == Prop.WINDOWS && look != null)
        if ("field${FIELD_BANDS * FIELD_SECTORS - 1}" in ready) updateField(dt, prop == Prop.WINDOWS && look != null)
    }

    private fun Entity.sorted(order: Float): Entity = also { it.components.set(SortAsUIElementComponent(order)) }

    /** Additive, coloured by its vertices; faded by darkening its base colour (black adds nothing). */
    private fun addMat() = UnlitMaterial.create(BlendingMode.ADD).apply {
        setBaseColor(Color4(0f, 0f, 0f, 1f)); setCullingMode(MaterialCullingMode.NONE); setDepthWrite(false)
    }

    private fun grey(k: Float) = Color4(k, k, k, 1f)
    private fun ease(v: Float, to: Float, dt: Float, s: Float) = v + (to - v) * (dt / s).coerceAtMost(1f)
    private fun mix(a: Color4, b: Color4, k: Float) = Color4(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k, 1f)


    companion object {
        /** A tesseract's 32 edges: vertices (bits x y z w) that differ in one bit. */
        private val TESS_EDGES: List<Pair<Int, Int>> = (0 until 16).flatMap { i -> (0 until 4).map { b -> i to (i xor (1 shl b)) } }.filter { it.first < it.second }
        /**
         * Where the hanging piece hangs: ahead, a little left, about 21 degrees above the eye line. It used to hang at
         * (0.98, eye + 0.55, -1.35), well to the right and behind the toolbelt's panel, and only over the factory:
         * the owner never once saw it.
         */
        private val HANG_AT = { Vector3(-0.1f, Layout.eye + 0.62f, -1.6f) }
        private const val HANG_TURN_S = 40f
        const val THOUGHT_STAGES = 12
        const val THOUGHT_STEPS = 650
        const val THOUGHT_DRAW_S = 4f
        const val VINE_STAGES = 5
        const val SMOKE_FRAMES = 16
        const val SMOKE_FPS = 5f
        const val VEIN_R = 1.6f
        const val VEIN_SECTORS = 6
        const val VEIN_RINGS = 5
        const val VEIN_GROW_S = 8f
        const val WIN_SECTORS = 12
        const val WIN_OPEN_S = 3f
        const val FIELD_BANDS = 4
        const val FIELD_SECTORS = 8
        private val INK = Color4(0.16f, 0.16f, 0.18f, 1f)
        private val SAP = Color4(0.36f, 0.52f, 0.28f, 1f)
        private val MADDER = Color4(0.78f, 0.34f, 0.38f, 1f)
    }
}

/**
 * Triangles with a colour at each corner, for [BlendingMode.ADD] materials (black is clear): the layout of
 * [PointCloud]'s meshes (position, colour, two UV sets).
 */
class ColorMesh {
    private var buf = FloatArray(4096)
    private var n = 0
    val isEmpty get() = n == 0

    private fun vert(p: Vector3, c: FloatArray) {
        if (n + STRIDE > buf.size) buf = buf.copyOf(buf.size * 2)
        buf[n] = p.x; buf[n + 1] = p.y; buf[n + 2] = p.z
        buf[n + 3] = c[0]; buf[n + 4] = c[1]; buf[n + 5] = c[2]; buf[n + 6] = c[3]
        n += STRIDE
    }

    fun quad(a: Vector3, b: Vector3, c: Vector3, d: Vector3, col: FloatArray) = quad(a, b, c, d, col, col, col, col)

    fun quad(a: Vector3, b: Vector3, c: Vector3, d: Vector3, ca: FloatArray, cb: FloatArray, cc: FloatArray, cd: FloatArray) {
        vert(a, ca); vert(b, cb); vert(c, cc)
        vert(a, ca); vert(c, cc); vert(d, cd)
    }

    /** A flat band from [a] to [b], [width] wide, lying across [n]; [ca] at a's end, [cb] at b's. */
    fun strip(a: Vector3, b: Vector3, width: Float, n: Vector3, ca: FloatArray, cb: FloatArray) {
        val d = b - a
        if (d.len() < 1e-6f) return
        val side = d.cross(n).normalized() * (width / 2)
        quad(a - side, b - side, b + side, a + side, ca, cb, cb, ca)
    }

    /** Two bands crossed at right angles, seen from any side but end-on. */
    fun rod(a: Vector3, b: Vector3, width: Float, ca: FloatArray, cb: FloatArray) {
        val d = (b - a).normalized()
        val any = if (abs(d.y) < 0.9f) UP else Vector3(1f, 0f, 0f)
        val n1 = d.cross(any).normalized()
        strip(a, b, width, n1, ca, cb)
        strip(a, b, width, d.cross(n1).normalized(), ca, cb)
    }

    fun build(name: String): MeshResource? {
        val verts = n / STRIDE
        if (verts == 0) return null
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        for (i in 0 until verts) {
            val o = i * STRIDE
            minX = minOf(minX, buf[o]); minY = minOf(minY, buf[o + 1]); minZ = minOf(minZ, buf[o + 2])
            maxX = maxOf(maxX, buf[o]); maxY = maxOf(maxY, buf[o + 1]); maxZ = maxOf(maxZ, buf[o + 2])
        }
        val center = Vector3((minX + maxX) / 2, (minY + maxY) / 2, (minZ + maxZ) / 2)
        val half = Vector3((maxX - minX) / 2 + 0.05f, (maxY - minY) / 2 + 0.05f, (maxZ - minZ) / 2 + 0.05f)
        val wide = verts > 65535
        val data = buf.copyOf(n)
        val descriptor = RawMeshDescriptorBuilder().use { b ->
            b.streamLayout(RawMeshStreamLayout(bufferSlot = 0, stride = STRIDE * 4))
                .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.POSITION, MeshVertexAttributeType.FLOAT3, recordByteOffset = 0))
                .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.COLOR, MeshVertexAttributeType.FLOAT4, recordByteOffset = 12))
                .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.UV0, MeshVertexAttributeType.FLOAT2, recordByteOffset = 28))
                .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.UV1, MeshVertexAttributeType.FLOAT2, recordByteOffset = 36))
                .vertexCount(verts)
                .indexCount(verts)
                .indexType(if (wide) MeshIndexSizeType.UNSIGNED_INT else MeshIndexSizeType.UNSIGNED_SHORT)
                .isDynamic(false)
                .boundingBox(BoundingBox(center = center, halfExtent = half))
                .addSubMesh(0, verts, 0, name, PrimitiveType.TRIANGLES)
                .build()
        }
        return descriptor.use { desc ->
            RawMesh.create(desc).use { raw ->
                check(raw.populateVertexBuffer(0) { b -> b.asFloatBuffer().put(data); true }) { "vertex write refused" }
                check(raw.populateIndicesBuffer { b ->
                    for (i in 0 until verts) if (wide) b.putInt(i * 4, i) else b.putShort(i * 2, i.toShort())
                    true
                }) { "index write refused" }
                MeshResource.createWithRawMesh(raw, name)
            }
        }
    }

    private companion object { const val STRIDE = 11 }
}
