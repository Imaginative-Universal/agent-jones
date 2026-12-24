package com.jamesashley.agentjones.scene

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.jamesashley.agentjones.Game
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.TextureCreateOption
import com.pico.spatial.core.ecs.resource.TextureMipmapMode
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector2
import com.pico.spatial.core.math.Vector3
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The orrery (chapter 6, `Prop.WINDOWS`, before "This is a lot of windows."): FUI Lab's Orrery scene brought into the
 * windows moment. A seed of light 1 m ahead unfolds into a star map that fills the room (about 36,000 points, 0.8 to
 * 4 m out, spiral galaxies, clusters, filaments, dust), overshoots a little as it reaches the player and turns slowly
 * about them; the windows hang inside it. Among the stars, 12 invented worlds glow, each with a halo, some with dashed
 * orbit rings and tiny moons. Look at one: its halo brightens, a ping, a leader line and a label (name, type,
 * distance). Tap it: it flies to 0.45 m ahead and opens as a small point-cloud planet with an atmosphere, three tilted
 * rings with moons, and a composition panel and a spectrum panel either side. Tap it again: it goes home.
 *
 * Optional play: the story never waits on it. With autoplay it hovers one world and pulls it by itself.
 * No film names, logos, quotes or audio: worlds, data and labels are invented (as in the lab).
 *
 * Cost: everything is made once, a piece a frame, after [Ambience]'s own pieces ([step]); the sampling and the text
 * plate are made off the main thread. A frame then costs transform and colour writes. Nothing is ever removed (removing
 * an entity can close its material, and a later colour write on it crashes): things are parked at [PARKED].
 */
class Orrery(private val root: Entity) {

    /** What a world is made of: its look in the detailed view, its glow on the map and its atmosphere's mix. */
    private enum class Kind(
        val en: String, val zh: String, val variant: Int,
        val land: Color4, val sea: Color4, val atmo: Color4, val glow: Color4,
        val comp: List<Triple<String, String, Float>>,
    ) {
        TERRAN("Terran", "类地行星", 0, hex(0x6BD66F), hex(0x2E7BFF), hex(0x6FB4FF), hex(0x9FE0FF),
            listOf(Triple("Nitrogen", "氮", 74f), Triple("Oxygen", "氧", 20f), Triple("Argon", "氩", 3f), Triple("Carbon dioxide", "二氧化碳", 2f), Triple("Water vapour", "水蒸气", 1f))),
        OCEAN("Ocean", "海洋行星", 0, hex(0xE8D9A0), hex(0x1D6BFF), hex(0x59C8FF), hex(0x7FE6D8),
            listOf(Triple("Nitrogen", "氮", 68f), Triple("Oxygen", "氧", 17f), Triple("Water vapour", "水蒸气", 12f), Triple("Argon", "氩", 2f), Triple("Methane", "甲烷", 1f))),
        ICE("Ice", "冰冻行星", 2, hex(0xEAF6FF), hex(0x6FA2D8), hex(0xBFE6FF), hex(0xCFEFFF),
            listOf(Triple("Nitrogen", "氮", 82f), Triple("Methane", "甲烷", 9f), Triple("Argon", "氩", 5f), Triple("Neon", "氖", 3f), Triple("Helium", "氦", 1f))),
        GAS("Gas giant", "气态巨行星", 1, hex(0xFFD08A), hex(0xC8743A), hex(0xFFC27A), hex(0xFFD9A0),
            listOf(Triple("Hydrogen", "氢", 74f), Triple("Helium", "氦", 22f), Triple("Methane", "甲烷", 2.5f), Triple("Ammonia", "氨", 1f), Triple("Water", "水", 0.5f))),
        LAVA("Volcanic", "火山行星", 2, hex(0xFF7A2A), hex(0x7A2A14), hex(0xFF5A2E), hex(0xFF9A5A),
            listOf(Triple("Sulphur dioxide", "二氧化硫", 54f), Triple("Carbon dioxide", "二氧化碳", 28f), Triple("Nitrogen", "氮", 10f), Triple("Argon", "氩", 5f), Triple("Sodium", "钠", 3f))),
        DESERT("Desert", "沙漠行星", 0, hex(0xF0B25A), hex(0xA05A2A), hex(0xFFC890), hex(0xFFD7A0),
            listOf(Triple("Carbon dioxide", "二氧化碳", 91f), Triple("Nitrogen", "氮", 5f), Triple("Argon", "氩", 2f), Triple("Oxygen", "氧", 1.5f), Triple("Dust", "尘埃", 0.5f))),
    }

    private class Orbit(val ringE: Entity?, val moon: Entity, val radius: Float, val tilt: Quat, val speed: Float, val spin: Float, val phase: Float, val moonR: Float)

    /** One world on the map: where it is, how it looks, what its label and panels say. The facts are made at once (pure,
     *  read by the painter off the main thread); the entities in [makeWorld], a world a frame. */
    private inner class World(
        val idx: Int, val name: String, val zh: String, val kind: Kind, val ly: Float, az: Float, el: Float, val d: Float,
        val ringCount: Int, val moonCount: Int,
    ) {
        val code = "OR-%03d".format(idx + 1)
        val local: Vector3 = (d * sin(el)).let { y -> Vector3(d * cos(el) * sin(az), if (y < 0f) y * down else y, -d * cos(el) * cos(az)) }
        val size = 0.03f + 0.017f * d
        val rnd = java.util.Random(idx * 7919L + 3L)
        // Invented facts for the panels.
        val mass = 0.2f + rnd.nextFloat() * 14f * (if (kind == Kind.GAS) 8f else 1f)
        val radiusKm = (2400 + rnd.nextInt(9000)) * (if (kind == Kind.GAS) 5 else 1)
        val dayH = 6f + rnd.nextFloat() * 60f
        val tempK = when (kind) { Kind.LAVA -> 700 + rnd.nextInt(400); Kind.GAS -> 120 + rnd.nextInt(80); Kind.ICE -> 60 + rnd.nextInt(60); Kind.DESERT -> 330 + rnd.nextInt(90); else -> 255 + rnd.nextInt(50) }
        val comp: List<Triple<String, String, Float>> = kind.comp.map { Triple(it.first, it.second, it.third * (0.85f + 0.3f * rnd.nextFloat())) }
            .let { l -> val s = l.sumOf { it.third.toDouble() }.toFloat(); l.map { Triple(it.first, it.second, it.third / s * 100f) } }
        /** Spectrum lines (centre, strength: negative absorbs). */
        val lines = FloatArray(14) { if (it % 2 == 0) rnd.nextFloat() else (rnd.nextFloat() - 0.5f) * 1.2f }
        fun spectrum(x: Float): Float {
            var v = 0.42f + 0.10f * sin(x * 5f + idx)
            for (k in 0 until 7) { val dx = (x - lines[k * 2]) / 0.022f; v += lines[k * 2 + 1] * exp(-dx * dx) * 0.5f }
            return v.coerceIn(0.04f, 1f)
        }

        // Entities, once [made].
        var made = false
        val holder = Entity()
        val hot: Color4 = mix(kind.glow, Color4(1f, 1f, 1f, 1f), 0.45f)
        lateinit var coreMat: UnlitMaterial
        lateinit var ringCore: UnlitMaterial
        lateinit var ringSleeve: UnlitMaterial
        lateinit var moonMat: UnlitMaterial
        var halo: Params? = null
        val orbits = ArrayList<Orbit>()
        var pos = PARKED            // where it sits on the map this frame
        var cur = PARKED            // where it is drawn (flying to or from the pull point)
        var heat = 0f
        var pullK = 0f
        var lastLevel = -1f
        var lastVis = -1f
    }

    private class Stage(val e: Entity, val m: UnlitMaterial, val band: Int, val sector: Int) { var last = -1f }

    // ---- Build state.
    private var down = 1f
    private lateinit var worlds: List<World>
    private val jobs = ArrayDeque<Pair<String, () -> Unit>>()
    @Volatile private var sampled: Sampled? = null
    private class Sampled(val bins: List<OrreryField.Bin>, val planets: List<Pair<PointCloud.Points, PointCloud.Points>>, val ms: Float)
    private var basicsDone = false
    private var detailDone = false
    private var fieldQueued = 0
    private var fieldPoints = 0
    private var fieldMs = 0f
    private var fieldWorst = 0f
    private var fieldLogged = false
    private var plate: TextureResource? = null
    private var plateZh = false
    private var painting = false
    private var quadsQueued = false

    // ---- Entities.
    private lateinit var mapRoot: Entity
    private lateinit var unitSphere: MeshResource
    private lateinit var dashCore: MeshResource
    private lateinit var dashSleeve: MeshResource
    private val stages = ArrayList<Stage>()
    private lateinit var seedCore: Entity
    private lateinit var seedMat: UnlitMaterial
    private var seedHalo: Params? = null
    private lateinit var seedHaloE: Entity
    private lateinit var leader: Entity
    private lateinit var leaderCoreE: Entity
    private lateinit var leaderSleeveE: Entity
    private lateinit var leaderCore: UnlitMaterial
    private lateinit var leaderSleeve: UnlitMaterial
    private lateinit var labelHolder: Entity
    private lateinit var labelMat: UnlitMaterial
    private val labelQuads = ArrayList<Entity>()
    private lateinit var compHolder: Entity
    private lateinit var compMat: UnlitMaterial
    private val compQuads = ArrayList<Entity>()
    private lateinit var specHolder: Entity
    private lateinit var specMat: UnlitMaterial
    private val specQuads = ArrayList<Entity>()
    private lateinit var cursor: Entity
    private lateinit var cursorMat: UnlitMaterial
    // The pulled planet's detailed view.
    private lateinit var detail: Entity
    private lateinit var planetRot: Entity
    private val variantE = ArrayList<Entity>()
    private lateinit var landMat: UnlitMaterial
    private lateinit var seaMat: UnlitMaterial
    private var atmo: Params? = null
    private val detailOrbits = ArrayList<Orbit>()
    private val detailMats = ArrayList<Pair<UnlitMaterial, Color4>>()

    // ---- Play state.
    private var time = 0f
    private var open = false
    private var shown = 0f
    private var openT = 0f
    private var centre = Vector3(0f, 1.55f, 0f)
    private var openYaw = 0f
    private var spin = 0f
    private var aim: Float? = null
    private var mapPos = PARKED
    private var mapScale = 0.01f
    private var hover = -1
    private var hoverSeen = -10f
    private var autoHover = -1
    private var autoStep = -1
    private var pulled = -1
    private var detailIdx = -1
    private var anchor = PARKED
    private var anchorEye = PARKED
    private var anchorYaw = 0f
    private var detailYaw = 0f
    private var lastTap = -10f
    private var labelK = 0f
    private var shownLabel = -1
    private var lastLabel = -1f
    private var panelK = 0f
    private var shownPanel = -1
    private var lastPanel = -1f
    private var lastDetail = -1f

    init { live = this }

    // ---------------------------------------------------------------------------------------------------------------
    // Building

    /** Starts the sampling and the text plate off the main thread and queues the pieces; [step] makes them. */
    fun build() {
        val below = (Layout.eye - Layout.floor).coerceIn(0.8f, 2.2f)
        down = OrreryField.squash(below)
        worlds = listOf(
            World(0, "Veridia Prime", "维里迪亚星", Kind.TERRAN, 4.2f, 0f, 0.09f, 1.9f, 1, 1),
            World(1, "Kell-Anwar", "凯尔-安瓦", Kind.GAS, 11.8f, 0.70f, 0.14f, 2.6f, 1, 2),
            World(2, "Oru Sethi", "奥鲁·塞提", Kind.ICE, 23.1f, 1.65f, 0.61f, 3.2f, 0, 1),
            World(3, "Halcyra", "哈尔西拉", Kind.OCEAN, 8.7f, 2.60f, -0.35f, 2.2f, 2, 1),
            World(4, "Tamsin's Reach", "塔姆辛之境", Kind.DESERT, 6.4f, -0.87f, 0.07f, 1.5f, 0, 2),
            World(5, "Nyx Aurelle", "尼克斯·奥勒", Kind.LAVA, 31.0f, -1.92f, 0.44f, 3.0f, 1, 1),
            World(6, "Brannoch IV", "布兰诺克四号", Kind.GAS, 15.5f, -2.88f, -0.10f, 3.4f, 0, 1),
            World(7, "Ilium Vey", "伊利姆·维", Kind.ICE, 19.9f, 0.35f, 0.96f, 2.4f, 1, 1),
            World(8, "Sarn Dolor", "萨恩·多洛", Kind.TERRAN, 12.3f, -1.40f, -0.79f, 1.3f, 0, 1),
            World(9, "Quillon", "奎隆", Kind.OCEAN, 27.4f, 2.27f, 0.0f, 3.7f, 1, 2),
            World(10, "Myrrh", "没药星", Kind.DESERT, 3.1f, 0.44f, -0.38f, 0.72f, 1, 1),
            World(11, "Ostara-9", "奥斯塔拉-9", Kind.ICE, 5.6f, -1.05f, 0.31f, 0.68f, 0, 1),
        )
        jobs += "basics" to ::buildBasics
        for (w in worlds) jobs += "world ${w.idx}" to { makeWorld(w) }
        jobs += "detail" to ::buildDetail
        // The points: sampled once off the main thread; the meshes are queued when they arrive.
        Thread({
            val t0 = System.nanoTime()
            val made = runCatching {
                val bins = OrreryField.sample(below)
                val planets = (0..2).map { OrreryField.planet(it, PLANET_POINTS, PLANET_R) }
                Sampled(bins, planets, (System.nanoTime() - t0) / 1e6f)
            }.onFailure { Log.w(Game.TAG, "orrery: sampling failed", it) }.getOrNull()
            sampled = made
        }, "orrery-sample").apply { isDaemon = true; start() }
        paintPlate(Game.chinese)
    }

    /**
     * Makes queued pieces: one, and more while the frame has spent under 3 ms on them. Returns whether there was
     * anything to make. [Ambience] calls it only once its own pieces are made, so two meshes never share a frame.
     */
    fun step(): Boolean {
        sampled?.let { s -> sampled = null; queueSampled(s) }
        if (jobs.isEmpty()) {
            if (!fieldLogged && fieldQueued > 0) {
                fieldLogged = true
                Log.i(Game.TAG, "orrery: field complete: $fieldPoints points in ${stages.size} meshes, %.0f ms of building (largest %.1f ms), %.1f s after start".format(fieldMs, fieldWorst, time))
            }
            return false
        }
        val f0 = System.nanoTime()
        do {
            val (name, f) = jobs.removeFirst()
            val t0 = System.nanoTime()
            runCatching { f() }.onFailure { Log.w(Game.TAG, "orrery: $name failed", it) }
            val ms = (System.nanoTime() - t0) / 1e6f
            if (!name.startsWith("field")) Log.i(Game.TAG, "orrery: $name in %.1f ms".format(ms))
        } while (jobs.isNotEmpty() && System.nanoTime() - f0 < 3_000_000L)
        return true
    }

    private fun queueSampled(s: Sampled) {
        fieldPoints = s.bins.sumOf { it.count }
        Log.i(Game.TAG, "orrery: sampled $fieldPoints points into ${s.bins.size} bins and 3 planets of $PLANET_POINTS in %.0f ms off the main thread".format(s.ms))
        // The planets first (the pull needs them; the field can arrive bin by bin).
        for ((v, pair) in s.planets.withIndex()) {
            for ((half, pts) in listOf(pair.first, pair.second).withIndex()) {
                var from = 0
                while (from < pts.size) {
                    val to = minOf(pts.size, from + PLANET_PIECE)
                    val a = from
                    jobs += "planet $v${if (half == 0) "a" else "b"} $a-$to" to { planetPiece(v, half, pts, a, to) }
                    from = to
                }
            }
        }
        for (b in s.bins) if (b.count > 0) { jobs += "field" to { fieldMesh(b) }; fieldQueued++ }
    }

    private fun buildBasics() {
        unitSphere = MeshResource.createSphere(1f)
        val o = Vector3(0f, 0f, 0f)
        dashCore = MeshBuilder().apply { for (k in 0 until 36) ring(o, UP, 1f, 0.014f, 3, TAU * k / 36, TAU / 36 * 0.58f) }.build("orrery-dash-core")
        dashSleeve = MeshBuilder().apply { for (k in 0 until 36) ring(o, UP, 1f, 0.05f, 3, TAU * k / 36, TAU / 36 * 0.58f) }.build("orrery-dash-sleeve")
        mapRoot = Entity().place(PARKED, Quat.identity(), 0.01f)
        root.addChild(mapRoot)

        // The seed: one bright point where the map is born.
        seedMat = light(Color4(0f, 0f, 0f, 1f))
        seedCore = ModelEntity(unitSphere, seedMat).place(PARKED, Quat.identity(), 0.012f).sorted(-455f)
        root.addChild(seedCore)
        seedHalo = Shaders.params("Halo") { set("Inner", 0f); set("Gain", 0f); set("Color", hex(0xFFD58A)) }
        seedHaloE = ModelEntity(unitSphere, seedHalo?.material ?: light(Color4(0f, 0f, 0f, 1f))).place(PARKED, Quat.identity(), 0.2f).sorted(-450f)
        root.addChild(seedHaloE)

        // The leader from a looked-at world to its label: a unit rod along +Y, drawn twice, stretched to length.
        leaderCore = light(Color4(0f, 0f, 0f, 1f)); leaderSleeve = light(Color4(0f, 0f, 0f, 1f))
        leader = Entity().place(PARKED)
        leaderCoreE = ModelEntity(MeshBuilder().apply { rod(o, UP, 0.0016f) }.build("orrery-lead-core"), leaderCore).place(o).sorted(-444f)
        leaderSleeveE = ModelEntity(MeshBuilder().apply { rod(o, UP, 0.007f) }.build("orrery-lead-sleeve"), leaderSleeve).place(o).sorted(-445f)
        leader.addChild(leaderCoreE); leader.addChild(leaderSleeveE)
        root.addChild(leader)

        // The text: one plate texture (painted off the main thread), on additive quads (black is clear).
        labelMat = plateMat(); compMat = plateMat(); specMat = plateMat()
        labelHolder = Entity().place(PARKED); root.addChild(labelHolder)
        compHolder = Entity().place(PARKED); root.addChild(compHolder)
        specHolder = Entity().place(PARKED); root.addChild(specHolder)
        cursorMat = light(Color4(0f, 0f, 0f, 1f))
        cursor = ModelEntity(MeshBuilder().apply { rod(Vector3(0f, -SPEC_H * 0.15f, 0f), Vector3(0f, SPEC_H * 0.15f, 0f), 0.0012f) }.build("orrery-cursor"), cursorMat)
            .place(PARKED).sorted(-438f)
        specHolder.addChild(cursor)
        basicsDone = true
        applyPlate()
    }

    private fun makeWorld(w: World) {
        val h = w.holder
        w.coreMat = light(Color4(0f, 0f, 0f, 1f))
        w.ringCore = light(Color4(0f, 0f, 0f, 1f))
        w.ringSleeve = light(Color4(0f, 0f, 0f, 1f))
        w.moonMat = light(Color4(0f, 0f, 0f, 1f))
        val o = Vector3(0f, 0f, 0f)
        h.addChild(ModelEntity(unitSphere, w.coreMat).place(o, Quat.identity(), w.size).sorted(-455f))
        w.halo = Shaders.params("Halo") { set("Inner", 0f); set("Gain", 0f); set("Color", w.kind.glow) }
        w.halo?.let { p -> h.addChild(ModelEntity(unitSphere, p.material).place(o, Quat.identity(), w.size * 3.6f).sorted(-450f)) }
        for (j in 0 until w.ringCount) {
            val f = 2.0f + 0.7f * j + 0.3f * w.rnd.nextFloat()
            val tilt = Quat(X_AXIS, 0.35f + 0.5f * j + 0.3f * w.rnd.nextFloat()) * Quat(UP, w.rnd.nextFloat() * TAU)
            val ringE = Entity().place(o, tilt, w.size * f)
            ringE.addChild(ModelEntity(dashCore, w.ringCore).place(o).sorted(-460f))
            ringE.addChild(ModelEntity(dashSleeve, w.ringSleeve).place(o).sorted(-461f))
            h.addChild(ringE)
            val moon = ModelEntity(unitSphere, w.moonMat).place(o, Quat.identity(), w.size * 0.17f).sorted(-456f)
            h.addChild(moon)
            w.orbits += Orbit(ringE, moon, w.size * f, tilt, 0.5f + 0.3f * w.rnd.nextFloat(), 0.08f * (1 - 2 * (j % 2)), w.rnd.nextFloat() * TAU, w.size * 0.17f)
        }
        if (w.ringCount == 0) {
            for (j in 0 until w.moonCount) {
                val f = 1.9f + 0.8f * j
                val tilt = Quat(X_AXIS, 0.3f + w.rnd.nextFloat()) * Quat(UP, w.rnd.nextFloat() * TAU)
                val moon = ModelEntity(unitSphere, w.moonMat).place(o, Quat.identity(), w.size * 0.17f).sorted(-456f)
                h.addChild(moon)
                w.orbits += Orbit(null, moon, w.size * f, tilt, 0.6f + 0.4f * w.rnd.nextFloat(), 0f, w.rnd.nextFloat() * TAU, w.size * 0.17f)
            }
        }
        // A pick box (the lab's size: at least 12 cm, larger far away); it scales with the holder.
        val b = 0.12f + 0.04f * w.d
        h.components.set(InteractableComponent())
        h.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3(b, b, b))), physicsMaterial = PhysicsMaterialResource()))
        h.place(PARKED)
        root.addChild(h)
        w.made = true
    }

    private fun buildDetail() {
        landMat = light(Color4(0f, 0f, 0f, 1f)); seaMat = light(Color4(0f, 0f, 0f, 1f))
        val o = Vector3(0f, 0f, 0f)
        detail = Entity().place(PARKED)
        detail.components.set(InteractableComponent())
        detail.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3(0.32f, 0.32f, 0.32f))), physicsMaterial = PhysicsMaterialResource()))
        planetRot = Entity().place(o)
        detail.addChild(planetRot)
        // The three looks' points come later ([planetPiece]), a piece a frame, into these holders.
        repeat(3) { val holder = Entity().place(PARKED); planetRot.addChild(holder); variantE += holder }
        atmo = Shaders.params("Halo") { set("Inner", 0f); set("Gain", 0f); set("Color", hex(0x6FB4FF)) }
        atmo?.let { p -> detail.addChild(ModelEntity(unitSphere, p.material).place(o, Quat.identity(), PLANET_R * 1.4f).sorted(-447f)) }
        // Three rings, each tipped its own way, and a moon on each.
        val radii = floatArrayOf(0.15f, 0.176f, 0.205f)
        val tilts = arrayOf(Quat(X_AXIS, 0.35f), Quat(X_AXIS, -0.7f) * Quat(UP, 0.9f), Quat(X_AXIS, 1.1f) * Quat(UP, 2.2f))
        val cols = arrayOf(hex(0xFFD27A), hex(0x4FE3D0), hex(0xEAF2FF))
        for (j in 0..2) {
            val core = light(Color4(0f, 0f, 0f, 1f)); val sleeve = light(Color4(0f, 0f, 0f, 1f)); val moonM = light(Color4(0f, 0f, 0f, 1f))
            val ringE = Entity().place(o, tilts[j], radii[j])
            ringE.addChild(ModelEntity(dashCore, core).place(o).sorted(-460f))
            ringE.addChild(ModelEntity(dashSleeve, sleeve).place(o).sorted(-461f))
            detail.addChild(ringE)
            val mr = floatArrayOf(0.008f, 0.011f, 0.007f)[j]
            val moon = ModelEntity(unitSphere, moonM).place(o, Quat.identity(), mr).sorted(-456f)
            detail.addChild(moon)
            detailOrbits += Orbit(ringE, moon, radii[j], tilts[j], floatArrayOf(0.55f, -0.38f, 0.8f)[j], floatArrayOf(0.12f, -0.09f, 0.05f)[j], j * 2.1f, mr)
            detailMats += core to cols[j].scaled(0.8f); detailMats += sleeve to cols[j].scaled(0.2f); detailMats += moonM to Color4(0.95f, 0.95f, 1f, 1f)
        }
        root.addChild(detail)
        detailDone = true
    }

    /** One piece (at most [PLANET_PIECE] points) of planet look [v]'s set A (land, tinted by [landMat]) or B (sea). */
    private fun planetPiece(v: Int, half: Int, pts: PointCloud.Points, from: Int, to: Int) {
        val mesh = PointCloud.mesh("orrery-planet$v-$half-$from", pts, from, to, 0.0055f) { q -> q.normalized() } ?: return
        variantE[v].addChild(ModelEntity(mesh, if (half == 0) landMat else seaMat).place(Vector3(0f, 0f, 0f)).sorted(if (half == 0) -452f else -453f))
    }

    /** One bin of the star field: a static mesh, points facing the map's centre, under [mapRoot]. Logged like the lab. */
    private fun fieldMesh(b: OrreryField.Bin) {
        val t0 = System.nanoTime()
        val p = PointCloud.Points(b.xyz.array(), b.rgb.array())
        val r = OrreryField.POINT_R[b.band] * (if (b.big) OrreryField.BIG_K else 1f)
        val mesh = PointCloud.mesh("orrery${b.band}${if (b.big) "b" else "d"}${b.sector}", p, 0, p.size, r) { q -> (Vector3(0f, 0f, 0f) - q).normalized() } ?: return
        val m = light(Color4(0f, 0f, 0f, 1f))
        val e = ModelEntity(mesh, m).place(Vector3(0f, 0f, 0f)).sorted(-480f + b.band)
        mapRoot.addChild(e)
        stages += Stage(e, m, b.band, b.sector)
        val ms = (System.nanoTime() - t0) / 1e6f
        fieldMs += ms; fieldWorst = maxOf(fieldWorst, ms)
        Log.i(Game.TAG, "orrery: mesh ${stages.size}/$fieldQueued band ${b.band} sector ${b.sector}${if (b.big) " big" else ""}: ${b.count} points in %.1f ms".format(ms))
    }

    /** The text quads of every world (label, composition, spectrum), once the plate's cells are known. */
    private fun queueQuads() {
        if (quadsQueued) return
        quadsQueued = true
        for (w in worlds) jobs += "text ${w.idx}" to {
            labelQuads += ModelEntity(quad("orrery-label${w.idx}", LABEL_W, LABEL_H, cell(0, w.idx)), labelMat).place(PARKED).sorted(-440f).also { labelHolder.addChild(it) }
            compQuads += ModelEntity(quad("orrery-comp${w.idx}", COMP_W, COMP_H, cell(1, w.idx)), compMat).place(PARKED).sorted(-440f).also { compHolder.addChild(it) }
            specQuads += ModelEntity(quad("orrery-spec${w.idx}", SPEC_W, SPEC_H, cell(2, w.idx)), specMat).place(PARKED).sorted(-440f).also { specHolder.addChild(it) }
        }
    }

    private fun quad(name: String, w: Float, h: Float, c: FloatArray): MeshResource = MeshBuilder().apply {
        val hw = w / 2; val hh = h / 2
        quadUv(Vector3(-hw, -hh, 0f), Vector3(hw, -hh, 0f), Vector3(hw, hh, 0f), Vector3(-hw, hh, 0f),
            Vector2(c[0], c[1]), Vector2(c[2], c[1]), Vector2(c[2], c[3]), Vector2(c[0], c[3]))
    }.build(name)

    // ---------------------------------------------------------------------------------------------------------------
    // The frame

    private fun fwdOf(a: Float) = Vector3(-sin(a), 0f, -cos(a))
    private fun sideOf(a: Float) = Vector3(cos(a), 0f, -sin(a))
    private fun wrap(a: Float): Float = atan2(sin(a), cos(a))
    private fun eyeNow(): Vector3 = Gaze.eye ?: centre
    private fun yawNow(): Float = if (Gaze.eye != null) Gaze.yaw else openYaw
    /** A turn about +Y that has a quad's face (+Z) look back at [eye] from [p]. */
    private fun facing(p: Vector3, eye: Vector3) = Quat(UP, atan2(-(p.x - eye.x), -(p.z - eye.z)))

    /** One frame. [on]: the windows' prop is up (and the room is being played). */
    fun update(dt: Float, on: Boolean) {
        time += dt
        if (!basicsDone || !detailDone || worlds.any { !it.made }) return
        if (on && !open) openUp()
        if (!open) return
        shown = ease(shown, if (on) 1f else 0f, dt, if (on) 0.5f else 1.0f)
        if (!on) { pulled = -1; autoHover = -1; aim = null }
        if (!on && shown < 0.004f) { shutDown(); return }
        openT += dt

        // The unfold: the map scales up from the seed with an overshoot (about 8%) while its centre glides to the eye.
        val k = (openT / UNFOLD_S).coerceIn(0f, 1f)
        val x = k - 1f
        val back = 1f + 2.5f * x * x * x + 1.5f * x * x
        mapScale = 0.01f + 0.99f * back
        mapPos = lerp(centre + fwdOf(openYaw) * 1f, centre, smooth(k))
        // It turns slowly about the player; autoplay's aim swings a world round to the front.
        val a = aim
        if (a != null) spin += wrap(a - spin) * (dt / 0.8f).coerceAtMost(1f) else spin += AUTO_SPIN * dt
        val rot = Quat(UP, spin)
        mapRoot.move(mapPos, rot, mapScale)

        updateField()
        updateSeed()
        updateHover(dt)
        updateWorlds(dt, rot)
        updateDetail(dt)
        updateLabel()
        updatePanels(dt)
        if (Game.autoplay && on) autoplay()
    }

    private fun openUp() {
        open = true
        shown = 0f; openT = 0f
        centre = Gaze.eye ?: Vector3(0f, Layout.eye, 0f)
        openYaw = if (Gaze.eye != null) Gaze.yaw else 0f
        spin = openYaw; aim = null
        hover = -1; autoHover = -1; autoStep = -1; pulled = -1; detailIdx = -1
        labelK = 0f; panelK = 0f
        for (w in worlds) { w.pullK = 0f; w.heat = 0f }
        Game.outsideSound("swing", 0.35f, 0f, 1.1f)
        // The plate is in the language of the build; a later switch is repainted (one more texture, only then).
        if (Game.chinese != plateZh && plate != null) paintPlate(Game.chinese)
        Log.i(Game.TAG, "orrery: open (${stages.size} field meshes made of $fieldQueued, ${if (plate != null) "plate ready" else "no plate yet"})")
    }

    /** Everything parked, ready to unfold again (a replay of the chapter). Nothing is removed. */
    private fun shutDown() {
        open = false
        mapRoot.move(PARKED); seedCore.move(PARKED); seedHaloE.move(PARKED); seedHalo?.set("Gain", 0f)
        for (w in worlds) { w.holder.move(PARKED); w.pos = PARKED; w.cur = PARKED; w.halo?.set("Gain", 0f) }
        detail.move(PARKED); atmo?.set("Gain", 0f)
        leader.move(PARKED); labelHolder.move(PARKED); compHolder.move(PARKED); specHolder.move(PARKED)
        for (s in stages) { s.last = -1f; s.m.setBaseColor(Color4(0f, 0f, 0f, 1f)) }
        Log.i(Game.TAG, "orrery: closed")
    }

    private fun updateField() {
        for (s in stages) {
            // Band by band outward as the map opens, then a slow breath from band to band; dimmer while a world is pulled.
            val reveal = smooth((openT - 0.3f - s.band * 0.35f) / 1.2f)
            val breathe = 0.88f + 0.12f * sin(time * 0.55f - s.band * 0.9f + s.sector * 0.45f)
            val f = reveal * breathe * (if (pulled >= 0) 0.8f else 1f) * shown
            if (abs(f - s.last) > 0.004f) { s.last = f; s.m.setBaseColor(Color4(f, f, f, 1f)) }
        }
    }

    private fun updateSeed() {
        val fade = (1f - smooth((openT - 0.3f) / 1.9f)) * shown
        if (fade <= 0.002f) { seedCore.move(PARKED); seedHaloE.move(PARKED); seedHalo?.set("Gain", 0f); return }
        val grow = 1f + 2.2f * smooth(openT / 2f)
        seedCore.move(mapPos, null, 0.012f * (0.8f + 0.2f * grow))
        seedMat.setBaseColor(Color4(fade, fade * 0.92f, fade * 0.7f, 1f))
        seedHaloE.move(mapPos, null, 0.2f * grow)
        seedHalo?.set("Gain", 1.2f * fade * (0.9f + 0.1f * sin(time * 9f)), 0.01f)
    }

    private fun updateHover(dt: Float) {
        val can = pulled < 0 && openT > UNFOLD_S && shown > 0.5f
        var best = when {
            !can -> -1
            autoHover >= 0 -> autoHover
            else -> Gaze.pick(worlds.map { if (it.made && it.lastVis > 0.3f) it.pos else null })
        }
        // A short hold, so a look at the edge of a world does not flicker its label.
        if (best < 0 && can && hover >= 0 && time - hoverSeen < 0.3f) best = hover
        if (best >= 0) hoverSeen = time
        if (best != hover) {
            hover = best
            if (best >= 0) {
                val w = worlds[best]
                val v = w.pos - eyeNow(); val l = v.len()
                val s = sideOf(yawNow())
                val pan = if (l < 0.01f) 0f else (v.x * s.x + v.z * s.z) / l
                Game.outsideSound("hk_open", 0.3f, pan.coerceIn(-0.8f, 0.8f), 0.75f + 0.05f * best)
                Log.i(Game.TAG, "orrery: hover ${w.name}")
            }
        }
        labelK = ease(labelK, if (hover >= 0) 1f else 0f, dt, 0.18f)
    }

    private fun updateWorlds(dt: Float, rot: Quat) {
        for (w in worlds) {
            val wp = mapPos + rot.rotateVector(w.local) * mapScale
            w.pos = wp
            val target = if (pulled == w.idx) 1f else 0f
            w.pullK = (w.pullK + (if (target > w.pullK) dt else -dt) / PULL_S).coerceIn(0f, 1f)
            val e = smooth(w.pullK)
            // Each world lights in turn as the map opens; a pulled one gives way to its detailed view.
            val vis = (1f - smooth((e - 0.45f) / 0.4f)) * smooth((openT - 1.0f - 0.12f * w.idx) / 1.0f) * shown
            val p = if (e > 0f) lerp(wp, anchor, e) + UP * (0.07f * sin(PI.toFloat() * e)) else wp
            w.cur = p
            w.heat = ease(w.heat, if (hover == w.idx) 1f else 0f, dt, 0.2f)
            w.holder.move(if (vis < 0.002f && e < 0.01f) PARKED else p, null, mapScale * (1f + 1.2f * e))
            val level = vis * (1f + 0.6f * w.heat)
            if (abs(level - w.lastLevel) > 0.004f) { w.lastLevel = level; w.coreMat.setBaseColor(w.hot.scaled(level)) }
            if (abs(vis - w.lastVis) > 0.004f) {
                w.lastVis = vis
                w.ringCore.setBaseColor(w.kind.glow.scaled(0.7f * vis)); w.ringSleeve.setBaseColor(w.kind.glow.scaled(0.18f * vis))
                w.moonMat.setBaseColor(Color4(0.9f * vis, 0.92f * vis, vis, 1f))
            }
            w.halo?.set("Gain", (0.38f + 0.06f * sin(time * 1.3f + w.idx) + 1.0f * w.heat) * vis, 0.01f)
            for (o in w.orbits) {
                val ang = time * o.speed + o.phase
                o.ringE?.move(Vector3(0f, 0f, 0f), o.tilt * Quat(UP, time * o.spin), o.radius)
                o.moon.move(o.tilt.rotateVector(Vector3(cos(ang) * o.radius, 0f, sin(ang) * o.radius)), null, o.moonR)
            }
        }
        // Once a released world is back home, its detailed view goes.
        if (detailIdx >= 0 && pulled != detailIdx && worlds[detailIdx].pullK <= 0.001f) detailIdx = -1
    }

    private fun updateDetail(dt: Float) {
        val idx = detailIdx
        val w = worlds.getOrNull(idx)
        val ds = if (w == null) 0f else smooth((smooth(w.pullK) - 0.35f) / 0.65f)
        val level = ds * shown
        if (w == null || level < 0.01f) {
            detail.move(PARKED); atmo?.set("Gain", 0f)
            if (lastDetail != 0f) { lastDetail = 0f; landMat.setBaseColor(Color4(0f, 0f, 0f, 1f)); seaMat.setBaseColor(Color4(0f, 0f, 0f, 1f)); for ((m, _) in detailMats) m.setBaseColor(Color4(0f, 0f, 0f, 1f)) }
            return
        }
        detail.move(w.cur, null, ds)
        detailYaw += 0.22f * dt
        planetRot.move(Vector3(0f, 0f, 0f), Quat(X_AXIS, 0.25f) * Quat(UP, detailYaw))
        atmo?.set("Gain", (0.5f + 0.08f * sin(time * 1.1f)) * level, 0.01f)
        if (abs(level - lastDetail) > 0.004f) {
            lastDetail = level
            landMat.setBaseColor(w.kind.land.scaled(level)); seaMat.setBaseColor(w.kind.sea.scaled(level))
            for ((m, c) in detailMats) m.setBaseColor(c.scaled(level))
        }
        for (o in detailOrbits) {
            val ang = time * o.speed + o.phase
            o.ringE?.move(Vector3(0f, 0f, 0f), o.tilt * Quat(UP, time * o.spin), o.radius)
            o.moon.move(o.tilt.rotateVector(Vector3(cos(ang) * o.radius, 0f, sin(ang) * o.radius)), null, o.moonR)
        }
    }

    /** The leader and the label of the world looked at. */
    private fun updateLabel() {
        val w = worlds.getOrNull(hover)
        val lvl = labelK * shown
        if (w == null || lvl < 0.02f || pulled >= 0) {
            leader.move(PARKED); labelHolder.move(PARKED)
            if (lastLabel != 0f) { lastLabel = 0f; leaderCore.setBaseColor(Color4(0f, 0f, 0f, 1f)); leaderSleeve.setBaseColor(Color4(0f, 0f, 0f, 1f)); labelMat.setBaseColor(Color4(0f, 0f, 0f, 1f)) }
            return
        }
        val eye = eyeNow(); val side = sideOf(yawNow())
        val d = (w.pos - eye).len()
        val dir = (side * 0.78f + UP * 0.55f).normalized()
        val len = (0.10f + 0.05f * d) * labelK
        val start = w.pos + dir * (w.size * 1.5f * mapScale)
        leader.move(start, upTo(dir))
        leader.components[TransformComponent::class.java]?.setScaleVector(Vector3(1f, len.coerceAtLeast(0.001f), 1f))
        val g = lvl * (0.85f + 0.15f * sin(time * 6f))
        leaderCore.setBaseColor(Color4(1f * g, 0.88f * g, 0.55f * g, 1f)); leaderSleeve.setBaseColor(Color4(0.22f * g, 0.2f * g, 0.12f * g, 1f))
        if (labelQuads.size == worlds.size) {
            if (shownLabel != w.idx) { for ((i, e) in labelQuads.withIndex()) e.move(if (i == w.idx) Vector3(0f, 0f, 0f) else PARKED); shownLabel = w.idx }
            val sc = (d * 0.5f).coerceIn(0.85f, 2.1f)
            val at = start + dir * len + side * (0.5f * LABEL_W * sc) + UP * (0.015f * sc)
            labelHolder.move(at, facing(at, eye), sc)
            if (abs(lvl - lastLabel) > 0.004f) { lastLabel = lvl; labelMat.setBaseColor(Color4(lvl, lvl, lvl, 1f)) }
        } else labelHolder.move(PARKED)
    }

    /** The composition panel left of the pulled planet, the spectrum panel right of it, both turned to the player. */
    private fun updatePanels(dt: Float) {
        val pw = worlds.getOrNull(pulled)
        val ready = compQuads.size == worlds.size && specQuads.size == worlds.size
        panelK = ease(panelK, if (pw != null && pw.pullK > 0.85f && ready) 1f else 0f, dt, 0.25f)
        val lvl = panelK * shown
        val idx = detailIdx
        if (lvl < 0.01f || idx < 0 || !ready) {
            compHolder.move(PARKED); specHolder.move(PARKED)
            if (lastPanel != 0f) { lastPanel = 0f; compMat.setBaseColor(Color4(0f, 0f, 0f, 1f)); specMat.setBaseColor(Color4(0f, 0f, 0f, 1f)); cursorMat.setBaseColor(Color4(0f, 0f, 0f, 1f)) }
            return
        }
        if (shownPanel != idx) {
            for ((i, e) in compQuads.withIndex()) e.move(if (i == idx) Vector3(0f, 0f, 0f) else PARKED)
            for ((i, e) in specQuads.withIndex()) e.move(if (i == idx) Vector3(0f, 0f, 0f) else PARKED)
            shownPanel = idx
        }
        val f = fwdOf(anchorYaw); val s = sideOf(anchorYaw)
        val cAt = anchor - s * 0.36f + f * 0.15f
        val sAt = anchor + s * 0.36f + f * 0.15f
        compHolder.move(cAt, facing(cAt, anchorEye), 0.9f + 0.1f * panelK)
        specHolder.move(sAt, facing(sAt, anchorEye), 0.9f + 0.1f * panelK)
        if (abs(lvl - lastPanel) > 0.004f) { lastPanel = lvl; compMat.setBaseColor(Color4(lvl, lvl, lvl, 1f)); specMat.setBaseColor(Color4(lvl, lvl, lvl, 1f)) }
        // A cursor sweeps the line spectrum (painted between 20% and 50% of the panel's height, 7% to 93% across).
        val u = (time * 0.22f) % 1f
        cursor.move(Vector3(-SPEC_W / 2 + SPEC_W * (0.07f + 0.86f * u), SPEC_H / 2 - SPEC_H * 0.35f, 0.002f))
        val c = lvl * 0.9f
        cursorMat.setBaseColor(Color4(0.31f * c, 0.89f * c, 0.82f * c, 1f))
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Pulling a world close

    private fun pull(i: Int) {
        if (pulled >= 0 || openT < UNFOLD_S * 0.8f) return
        val w = worlds[i]
        pulled = i; detailIdx = i
        anchorEye = eyeNow()
        anchorYaw = yawNow()
        anchor = anchorEye + fwdOf(anchorYaw) * 0.45f + Vector3(0f, -0.04f, 0f)
        atmo?.set("Color", w.kind.atmo)
        for ((v, e) in variantE.withIndex()) e.move(if (v == w.kind.variant) Vector3(0f, 0f, 0f) else PARKED)
        lastDetail = -1f
        detailYaw = 0f
        Game.outsideSound("lift", 0.45f, 0f, 0.9f + 0.03f * i)
        Log.i(Game.TAG, "orrery: pulled ${w.name} (${w.kind.en})")
    }

    private fun release() {
        if (pulled < 0) return
        val w = worlds[pulled]
        pulled = -1
        Game.outsideSound("hk_close", 0.4f, 0f, 0.9f)
        Log.i(Game.TAG, "orrery: released ${w.name}")
    }

    /** A tap on [e]: a world pulls it close (or, if another is close, sends that one home); the close one goes home. */
    private fun tapped(e: Entity?): Boolean {
        // Owner, 17 Dec: "we don't need to be able to zoom in on planets" (it looked janky). Looking at a world still
        // labels it; a tap does nothing here and goes on to whatever else wants it.
        if (!PULL) return false
        if (e == null || !open || shown < 0.5f || openT < UNFOLD_S * 0.8f) return false
        if (detailDone && e.id == detail.id) {
            if (pulled >= 0 && time - lastTap > 0.45f) { lastTap = time; release() }
            return true
        }
        val i = worlds.indexOfFirst { it.made && it.holder.id == e.id }
        if (i < 0) return false
        if (time - lastTap < 0.45f) return true
        lastTap = time
        if (pulled >= 0) release() else pull(i)
        return true
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Autoplay: after the unfold, swing a world to the front, look at it, pull it, send it home, look at another.

    private fun autoplay() {
        val t = openT - UNFOLD_S
        val step = when { t < 1f -> 0; t < 4f -> 1; t < 12f -> 2; t < 14f -> 3; t < 18f -> 4; else -> 5 }
        if (step == autoStep) return
        autoStep = step
        Log.i(Game.TAG, "orrery: autoplay step $step")
        when (step) {
            1 -> { aimAt(1); autoHover = 1 }
            2 -> if (PULL) { autoHover = -1; pull(1) }
            3 -> if (PULL) { release(); aim = null }
            4 -> { aimAt(4); autoHover = 4 }
            5 -> { autoHover = -1; aim = null }
        }
    }

    private fun aimAt(i: Int) { val l = worlds[i].local; aim = atan2(l.x, -l.z) + yawNow() }

    // ---------------------------------------------------------------------------------------------------------------
    // The text plate: every world's label, composition and spectrum painted into one texture off the main thread.

    private fun plateMat() = UnlitMaterial.create(BlendingMode.ADD).apply {
        setBaseColor(Color4(0f, 0f, 0f, 1f)); setCullingMode(MaterialCullingMode.NONE); setDepthWrite(false); setApplyToneMapping(false)
    }

    private fun applyPlate() {
        val tex = plate ?: return
        if (!basicsDone) return
        for (m in listOf(labelMat, compMat, specMat)) runCatching { m.setBaseColorTexture(tex) }.onFailure { Log.w(Game.TAG, "orrery: plate not applied", it) }
    }

    private fun paintPlate(zh: Boolean) {
        if (painting) return
        painting = true
        val ws = worlds
        PAINTER.execute {
            val t0 = System.nanoTime()
            val tex = runCatching {
                val bmp = paint(ws, zh)
                TextureResource.create(bmp, TextureCreateOption().apply { name = "orrery-plate-${if (zh) "zh" else "en"}"; mipmapMode = TextureMipmapMode.GENERATE_ALL })
                    .apply { toGlobal() }.also { bmp.recycle() }
            }.onFailure { Log.w(Game.TAG, "orrery: no plate", it) }.getOrNull()
            val ms = (System.nanoTime() - t0) / 1e6
            MAIN.post {
                painting = false
                if (tex == null) return@post
                plate = tex; plateZh = zh
                Log.i(Game.TAG, "orrery: plate (${if (zh) "zh" else "en"}) painted in %.0f ms off the main thread".format(ms))
                applyPlate()
                queueQuads()
            }
        }
    }

    /** Cell [i] of kind [kind] (0 label, 1 composition, 2 spectrum) in pixels: x, y, w, h. */
    private fun cellPx(kind: Int, i: Int): IntArray = when (kind) {
        0 -> intArrayOf(PAD + (i % 6) * (LABEL_PX_W + PAD), PAD + (i / 6) * (LABEL_PX_H + PAD), LABEL_PX_W, LABEL_PX_H)
        1 -> intArrayOf(PAD + (i % 7) * (PANEL_PX_W + PAD), COMP_Y0 + (i / 7) * (COMP_PX_H + PAD), PANEL_PX_W, COMP_PX_H)
        else -> intArrayOf(PAD + (i % 7) * (PANEL_PX_W + PAD), SPEC_Y0 + (i / 7) * (SPEC_PX_H + PAD), PANEL_PX_W, SPEC_PX_H)
    }

    /** The same cell as texture coordinates: u0, v0 (bottom left), u1, v1 (top right); v 1 is the bitmap's top row. */
    private fun cell(kind: Int, i: Int): FloatArray {
        val (x, y, w, h) = cellPx(kind, i)
        return floatArrayOf(x.toFloat() / PLATE, 1f - (y + h).toFloat() / PLATE, (x + w).toFloat() / PLATE, 1f - y.toFloat() / PLATE)
    }

    private fun paint(ws: List<World>, zh: Boolean): Bitmap {
        fun t(en: String, cn: String) = if (zh) cn else en
        val bmp = Bitmap.createBitmap(PLATE, PLATE, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.drawColor(Color.BLACK)
        val gold = Color.rgb(255, 210, 122); val teal = Color.rgb(79, 227, 208)
        val ink = Color.rgb(246, 241, 226); val ink2 = Color.rgb(169, 184, 200); val dim = Color.rgb(102, 86, 52)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        fun text(s: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = false, mono: Boolean = false, spacing: Float = 0f, maxW: Float = 0f, right: Boolean = false) {
            paint.reset(); paint.isAntiAlias = true
            paint.color = color; paint.textSize = size; paint.letterSpacing = spacing
            paint.typeface = Typeface.create(if (mono) Typeface.MONOSPACE else Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
            if (maxW > 0f) while (paint.measureText(s) > maxW && paint.textSize > 7f) paint.textSize *= 0.94f
            cv.drawText(s, if (right) x - paint.measureText(s) else x, y, paint)
        }
        fun frame(x: Float, y: Float, w: Float, h: Float, accent: Int) {
            paint.reset(); paint.isAntiAlias = true
            paint.style = Paint.Style.FILL; paint.color = Color.rgb(5, 12, 24)
            cv.drawRoundRect(RectF(x + 1, y + 1, x + w - 1, y + h - 1), 10f, 10f, paint)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f; paint.color = dim
            cv.drawRoundRect(RectF(x + 2, y + 2, x + w - 2, y + h - 2), 10f, 10f, paint)
            // Brighter corner brackets.
            paint.strokeWidth = 3f; paint.color = accent
            val l = 16f; val a = x + 3; val b = y + 3; val c = x + w - 3; val d = y + h - 3
            cv.drawLine(a, b, a + l, b, paint); cv.drawLine(a, b, a, b + l, paint)
            cv.drawLine(c, b, c - l, b, paint); cv.drawLine(c, b, c, b + l, paint)
            cv.drawLine(a, d, a + l, d, paint); cv.drawLine(a, d, a, d - l, paint)
            cv.drawLine(c, d, c - l, d, paint); cv.drawLine(c, d, c, d - l, paint)
        }
        for (w in ws) {
            // The label: code, name, type and distance.
            run {
                val (x0, y0, cw, ch) = cellPx(0, w.idx); val x = x0.toFloat(); val y = y0.toFloat()
                frame(x, y, cw.toFloat(), ch.toFloat(), gold)
                text(w.code, x + 16, y + 26, 13f, teal, mono = true, spacing = 0.2f)
                text(t(w.name, w.zh).uppercase(), x + 16, y + 62, 30f, ink, bold = true, spacing = 0.06f, maxW = cw - 32f)
                text(t(w.kind.en, w.kind.zh), x + 16, y + 98, 18f, gold, maxW = cw * 0.55f)
                text("%.1f ".format(w.ly) + t("ly", "光年"), x + cw - 16, y + 98, 18f, ink2, mono = true, right = true)
            }
            // The composition: the atmosphere's mix in bars, then the facts.
            run {
                val (x0, y0, cw, ch) = cellPx(1, w.idx); val x = x0.toFloat(); val y = y0.toFloat(); val m = 16f
                frame(x, y, cw.toFloat(), ch.toFloat(), teal)
                text(w.code, x + m, y + 26, 12f, teal, mono = true, spacing = 0.2f)
                text(t(w.name, w.zh).uppercase(), x + m, y + 54, 22f, ink, bold = true, spacing = 0.05f, maxW = cw - 2 * m)
                text(t(w.kind.en, w.kind.zh) + " · %.1f ".format(w.ly) + t("ly", "光年"), x + m, y + 76, 13f, ink2, maxW = cw - 2 * m)
                text(t("ATMOSPHERE", "大气成分"), x + m, y + 102, 12f, gold, spacing = 0.2f)
                var by = y + 122
                for ((k, c) in w.comp.withIndex()) {
                    text(t(c.first, c.second), x + m, by, 13f, ink, maxW = cw * 0.6f)
                    text("%.1f%%".format(c.third), x + cw - m, by, 13f, ink2, mono = true, right = true)
                    paint.reset(); paint.isAntiAlias = true; paint.style = Paint.Style.FILL
                    paint.color = Color.rgb(24, 34, 46)
                    cv.drawRect(x + m, by + 5, x + cw - m, by + 12, paint)
                    paint.color = if (k == 0) gold else teal
                    cv.drawRect(x + m, by + 5, x + m + (cw - 2 * m) * sqrt(c.third / 100f).coerceIn(0.02f, 1f), by + 12, paint)
                    by += 34f
                }
                by += 10f
                for ((label, value) in listOf(
                    t("MASS", "质量") to "%.1f M⊕".format(w.mass),
                    t("RADIUS", "半径") to "%,d km".format(w.radiusKm),
                    t("DAY", "日长") to "%.1f h".format(w.dayH),
                    t("SURFACE", "表面温度") to "${w.tempK} K",
                )) {
                    text(label, x + m, by, 12f, ink2, spacing = 0.15f)
                    text(value, x + cw - m, by, 15f, ink, mono = true, right = true)
                    by += 24f
                }
                text(t("Tap the world to send it home", "点击世界将其送回"), x + m, y + ch - 18, 12f, ink2, maxW = cw - 2 * m)
            }
            // The spectrum: a line spectrum (a 3D cursor sweeps it) and the same wrapped into a ring.
            run {
                val (x0, y0, cw, ch) = cellPx(2, w.idx); val x = x0.toFloat(); val y = y0.toFloat(); val m = 16f
                frame(x, y, cw.toFloat(), ch.toFloat(), gold)
                text(t("SPECTRUM", "光谱"), x + m, y + 34, 22f, ink, bold = true, spacing = 0.1f)
                text(t("The primary's light through the air", "主星光穿过大气的吸收谱"), x + m, y + 54, 11f, ink2, maxW = cw - 2 * m)
                val gx0 = x + cw * 0.07f; val gx1 = x + cw * 0.93f; val gy0 = y + ch * 0.20f; val gy1 = y + ch * 0.50f
                paint.reset(); paint.isAntiAlias = true; paint.style = Paint.Style.FILL; paint.color = Color.rgb(14, 22, 34)
                cv.drawRect(gx0, gy0, gx1, gy1, paint)
                paint.color = dim; paint.strokeWidth = 1f
                cv.drawLine(gx0, (gy0 + gy1) / 2, gx1, (gy0 + gy1) / 2, paint)
                paint.color = gold; paint.strokeWidth = 2.5f
                var px = gx0; var py = gy1 - (gy1 - gy0) * w.spectrum(0f)
                for (i in 1..140) {
                    val u = i / 140f
                    val nx = gx0 + (gx1 - gx0) * u; val ny = gy1 - (gy1 - gy0) * w.spectrum(u)
                    cv.drawLine(px, py, nx, ny, paint); px = nx; py = ny
                }
                text(t("EMISSION RING", "发射环"), x + m, y + ch * 0.57f, 12f, gold, spacing = 0.2f)
                val cx = x + cw / 2f; val cy = y + ch * 0.75f; val r0 = ch * 0.055f; val r1 = ch * 0.15f
                paint.color = teal; paint.strokeWidth = 2.5f
                var qx = 0f; var qy = 0f
                for (i in 0..120) {
                    val u = (i % 120) / 120f
                    val a = TAU * u
                    val r = r0 + (r1 - r0) * w.spectrum(u)
                    val nx = cx + cos(a) * r; val ny = cy + sin(a) * r
                    if (i > 0) cv.drawLine(qx, qy, nx, ny, paint)
                    qx = nx; qy = ny
                    if (i % 6 == 0) {
                        paint.color = dim; paint.strokeWidth = 1.5f
                        cv.drawLine(cx + cos(a) * r0 * 0.8f, cy + sin(a) * r0 * 0.8f, cx + cos(a) * r0, cy + sin(a) * r0, paint)
                        paint.color = teal; paint.strokeWidth = 2.5f
                    }
                }
                text(t("LINES", "谱线") + "  ${7 + w.idx % 5}", x + m, y + ch - 16, 13f, ink2, mono = true)
                text("z %.4f".format(0.0003f * w.ly), x + cw - m, y + ch - 16, 13f, ink2, mono = true, right = true)
            }
        }
        return bmp
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Small helpers (kept here: other scene files define their own of the same names).

    private fun Entity.sorted(order: Float): Entity = also { it.components.set(SortAsUIElementComponent(order)) }

    /** Additive unlit light: colour adds to what is behind; black draws nothing. Fade it by darkening its colour. */
    private fun light(color: Color4): UnlitMaterial = UnlitMaterial.create(BlendingMode.ADD).apply {
        setBaseColor(color); setCullingMode(MaterialCullingMode.NONE); setDepthWrite(false); setApplyToneMapping(false)
    }

    private fun Color4.scaled(k: Float) = Color4(red * k, green * k, blue * k, alpha)
    private fun ease(v: Float, to: Float, dt: Float, s: Float) = v + (to - v) * (dt / s).coerceAtMost(1f)
    private fun smooth(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    /** The turn that takes +Y onto [dir]. */
    private fun upTo(dir: Vector3): Quat {
        val d = dir.normalized()
        val axis = UP.cross(d)
        val s = axis.len()
        val c = d.y
        if (s < 1e-5f) return if (c > 0f) Quat.identity() else Quat(X_AXIS, PI.toFloat())
        return Quat(axis * (1f / s), atan2(s, c))
    }

    /** A ring of rods: centre [c], normal [n], radius [r], [w] wide, [seg] segments, from angle [a0] over [arc]. */
    private fun MeshBuilder.ring(c: Vector3, n: Vector3, r: Float, w: Float, seg: Int, a0: Float, arc: Float) {
        val a = if (abs(n.y) < 0.9f) UP else X_AXIS
        val u = a.cross(n).normalized(); val v = n.cross(u).normalized()
        fun p(t: Float) = c + u * (r * cos(t)) + v * (r * sin(t))
        for (i in 0 until seg) rod(p(a0 + arc * i / seg), p(a0 + arc * (i + 1) / seg), w)
    }

    companion object {
        /** The one made by [Ambience], for the screen's tap handler. */
        @Volatile private var live: Orrery? = null

        /** A tap on [e], from the screen's tap handler: true if the orrery took it. */
        fun tap(e: Entity?): Boolean = live?.tapped(e) == true
        /** Tapping a world pulls it close and opens it (off since 17 Dec). */
        const val PULL = false

        private const val TAU = (2 * PI).toFloat()
        private val X_AXIS = Vector3(1f, 0f, 0f)
        private fun hex(rgb: Int) = Color4(((rgb shr 16) and 255) / 255f, ((rgb shr 8) and 255) / 255f, (rgb and 255) / 255f, 1f)
        private fun mix(a: Color4, b: Color4, k: Float) = Color4(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k, 1f)

        const val UNFOLD_S = 4.0f
        const val PULL_S = 1.1f
        const val AUTO_SPIN = 0.04f
        const val PLANET_POINTS = 6000
        const val PLANET_PIECE = 2000
        const val PLANET_R = 0.125f

        // Text quads (metres) and their cells on the plate (pixels).
        const val LABEL_W = 0.30f; const val LABEL_H = 0.11f
        const val COMP_W = 0.20f; const val COMP_H = 0.36f
        const val SPEC_W = 0.20f; const val SPEC_H = 0.30f
        private const val PLATE = 2048
        private const val PAD = 8
        private const val LABEL_PX_W = 320; private const val LABEL_PX_H = 118
        private const val PANEL_PX_W = 248
        private const val COMP_PX_H = 448
        private const val SPEC_PX_H = 372
        private const val COMP_Y0 = PAD + 2 * (LABEL_PX_H + PAD)
        private const val SPEC_Y0 = COMP_Y0 + 2 * (COMP_PX_H + PAD)

        private val PAINTER = Executors.newSingleThreadExecutor { r -> Thread(r, "orrery-plate").apply { isDaemon = true } }
        private val MAIN = Handler(Looper.getMainLooper())
    }
}
