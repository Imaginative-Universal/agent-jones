package com.jamesashley.agentjones.scene

import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.TagStyle
import com.jamesashley.agentjones.TagView
import com.jamesashley.agentjones.core.Beat
import com.jamesashley.agentjones.core.Look
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.DynamicShadowComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EnvironmentLightingSettingsComponent
import com.pico.spatial.core.ecs.SpotLightComponent
import com.pico.spatial.core.ecs.PointLightComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The boards of chapters 3 to 6: pieces dragged onto slots ([Beat.Place]). One class, four looks:
 * - [Look.FACTORY]: a low toy-factory table on the floor, wooden crates along the front, a robot worker for each station
 *   along the back. Drop a crate on a worker.
 * - [Look.LIBRARY]: quotation cards (parchment leaves) on a ring all round the player, in front of bookshelves that gain
 *   colour as the essay fills; the essay is the document panel ahead, lying back on [Study]'s lectern as an open book.
 *   Drop a card on its paragraph.
 * - [Look.NOIR]: scraps lying on a grey desk under one lamp; the dossier is the document panel. Drop a scrap on its field.
 * - anything else (the network's rumours): cards floating ahead, glowing bins under them.
 *
 * Like the desk, everything is hand-moved (no physics bodies). Each piece has an invisible grab box; its face is a tag
 * panel (Game.tags) the screen hands in as [tags]. Slots that are not on the document get the tags after the pieces'.
 */
class Board(private val root: Entity) {
    var tags: List<Entity?> = emptyList()
    /** The document panel (essay or dossier). */
    var doc: Entity? = null

    private class PieceView(val grab: Entity) {
        var id: String? = null
        var pos = PARKED
        /** Where the hand has carried it; [pos] follows but never sinks into the table or behind the document. */
        var hand = PARKED
        var home = PARKED
        var dragging = false
        /** Let go over a slot while a line plays: it waits there until the board takes drops again. */
        var held = false
        var placing: String? = null
        var placeT = 0f
        var flash = 0f
        var gone = false
        /** Sorted and still in view (the slop, rumour and cut boards): the slot it went to, and for how long. */
        var kept: String? = null
        var keptT = 0f
        /** Its place in its slot's column. */
        var rank = 0
        var fellFrom = PARKED
        /** Flicked: it flies to this pane, and waits there or comes back if refused (see [Board.dragEnd]). */
        var flyTo: Vector3? = null
        var flyT = 0f
    }

    private val pieces = ArrayList<PieceView>()
    private var shownId: String? = null
    private var style = Look.FACTORY
    private var time = 0f
    /** 0..1: how much of the board is done; the library's colour follows it. */
    var progress = 0f
        private set

    // Factory.
    private val factory = ArrayList<Entity>()
    private val robots = ArrayList<Entity>()
    private val leds = ArrayList<UnlitMaterial>()
    private val busy = FloatArray(MAX_SLOTS)
    private val crates = ArrayList<Entity>()
    /** Code-drawn stand-ins, removed once the scripted models (assets/props, tools/models/props.py) have loaded. */
    private val factoryCode = ArrayList<Entity>()
    private val robotCode = ArrayList<List<Entity>>()
    private val crateCode = ArrayList<Entity>()
    private val noirCode = ArrayList<Entity>()
    // Library.
    private val shelves = ArrayList<Entity>()
    private var shelvesUp = false
    /** A card waiting on the right-hand shelves (chapter 4): set each frame by the screen. */
    var shelfCard = false
    private lateinit var card: Entity
    private lateinit var cardMat: UnlitMaterial
    /** Where the card sits on the shelf, and where the note window it becomes settles, in front of the shelf. */
    var shelfCardAt = PARKED; private set
    var shelfLanding = PARKED; private set
    private val spineMats = ArrayList<UnlitMaterial>()
    private lateinit var inkMat: UnlitMaterial
    /** The library as lit solids: book blocks (one PBR material per spine colour) and wooden boards. */
    private val spinePbr = ArrayList<PhysicallyBasedMaterial>()
    /** The titles on the spines, gilt ([Spines]): brighter as the essay fills. */
    private var titleMat: UnlitMaterial? = null
    /** The reading room's warm light overhead, in the scene only while the shelves are up. */
    private var readingLight: Entity? = null
    // Noir.
    private val noir = ArrayList<Entity>()
    /** The flat pools of lamplight on the code-drawn desk; they go once the real lamp ([lamp]) is in. */
    private val noirPools = ArrayList<Entity>()
    /**
     * The banker's lamp's real light: a spot light in the bulb that casts shadows on the desk model, in a holder at the
     * desk's origin. Only in the scene while the noir set is up: a shadow-casting light makes the runtime draw every
     * model into a shadow pass (eyrie-pico).
     */
    private var lamp: Entity? = null
    private var lampIn = false
    // Floating bins.
    private val bins = ArrayList<Entity>()
    private val binMats = ArrayList<UnlitMaterial>()
    private val sparks = Sparks(root)
    /** Soft shadows on the noir desk under the scraps (panels cast none); built once the scraps are counted. */
    private val shades = ArrayList<Shade>()
    private lateinit var puddle: Entity
    /** The floating boards' cards and the noir scraps as glass slabs (the design refresh); tags stand in until built. */
    private val slabs = Slabs(root, "card")
    /** The floating boards' slots as glass vessels, one material each so each lights on its own. */
    private val vessels = ArrayList<Entity>()
    private val vesselMats = ArrayList<Params?>()

    /**
     * The slop board as panes (owner, 17 Dec): the sentences laid out on one pane ahead, SLOP and A PERSON on a pane
     * each side, and a card flicked toward a side pane flies to it (a slow drag over a pane still counts). Index 0 is
     * the source pane, 1 and 2 the slots'.
     */
    private val panes = ArrayList<Entity>()
    private val paneFills = ArrayList<Entity>()
    private val paneMats = ArrayList<UnlitMaterial>()
    /** The carried card's velocity, m/s, smoothed, and when it last moved. */
    private var flickV = Vector3(0f, 0f, 0f)
    private var flickNs = 0L
    private lateinit var puddleMat: UnlitMaterial
    /** The words on the card being carried on the cut board (0 none). */
    var carriedWords = 0
        private set

    fun build() {
        // Factory: the table, five robots, seven crates.
        val wood = glow(WOOD, 1f); val woodDark = glow(WOOD_DARK, 1f)
        factory += meshEntity("table", wood) {
            quad(Vector3(-0.64f, TABLE_Y, -0.6f), Vector3(0.64f, TABLE_Y, -0.6f), Vector3(0.64f, TABLE_Y, -1.18f), Vector3(-0.64f, TABLE_Y, -1.18f))
        }.sorted(-450f).also { factoryCode += it }
        factory += meshEntity("tableEdge", woodDark) {
            quad(Vector3(-0.64f, TABLE_Y - 0.04f, -0.6f), Vector3(0.64f, TABLE_Y - 0.04f, -0.6f), Vector3(0.64f, TABLE_Y, -0.6f), Vector3(-0.64f, TABLE_Y, -0.6f))
            for (x in listOf(-0.6f, 0.56f)) quad(Vector3(x, 0f, -0.62f), Vector3(x + 0.04f, 0f, -0.62f), Vector3(x + 0.04f, TABLE_Y - 0.04f, -0.62f), Vector3(x, TABLE_Y - 0.04f, -0.62f))
            // A painted track loop round the table, like a toy railway.
            val n = Vector3(0f, 1f, 0f)
            strip(Vector3(-0.58f, TABLE_Y + 0.001f, -0.66f), Vector3(0.58f, TABLE_Y + 0.001f, -0.66f), 0.008f, n)
            strip(Vector3(-0.58f, TABLE_Y + 0.001f, -0.92f), Vector3(0.58f, TABLE_Y + 0.001f, -0.92f), 0.008f, n)
        }.sorted(-449f).also { factoryCode += it }
        for (i in 0 until MAX_SLOTS) {
            val body = glow(TOY[i % TOY.size], 1f)
            val led = glow(LED_OFF, 1f).also { leds += it }
            val r = Entity().place(PARKED)
            val bodyCode = meshEntity("robotBody$i", body) {
                cube(Vector3(0f, 0.04f, 0f), 0.075f)
                cube(Vector3(0f, 0.11f, 0f), 0.05f)
            }.place(Vector3(0f, 0f, 0f)).sorted(-440f)
            r.addChild(bodyCode)
            val trimCode = meshEntity("robotTrim$i", glow(TRIM, 1f)) {
                rod(Vector3(0f, 0.135f, 0f), Vector3(0f, 0.17f, 0f), 0.006f)
                // Eyes.
                square(Vector3(-0.012f, 0.115f, 0.0255f), 0.01f, Vector3(1f, 0f, 0f), UP)
                square(Vector3(0.012f, 0.115f, 0.0255f), 0.01f, Vector3(1f, 0f, 0f), UP)
            }.place(Vector3(0f, 0f, 0f)).sorted(-439f)
            r.addChild(trimCode)
            robotCode += listOf(bodyCode, trimCode)
            r.addChild(ModelEntity(MeshResource.createSphere(0.012f), led).place(Vector3(0f, 0.178f, 0f)).sorted(-438f))
            robots += r
        }
        val kraft = glow(KRAFT, 1f)
        for (i in 0 until MAX_PIECES) {
            val c = Entity()
            val cube = meshEntity("crate$i", kraft) { cube(Vector3(0f, 0f, 0f), 0.06f) }.sorted(-437f).place(Vector3(0f, 0f, 0f))
            c.addChild(cube)
            crateCode += cube
            crates += c
        }

        // Library: ink bookshelves on a ring behind the cards, five colours of spine.
        inkMat = glow(INK, 0.95f)
        for (c in SPINE_RGB.indices) spineMats += glow(GREY, 0.9f)
        // Lit solids: cloth-bound books, a little sheen, and dark wood.
        for (c in SPINE_RGB.indices) spinePbr += PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(GREY); setRoughness(0.62f); setMetallic(0f)
        }
        val woodPbr = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.09f, 0.06f, 0.045f, 1f)); setRoughness(0.5f); setMetallic(0f)
        }
        readingLight = Entity().place(PARKED).apply { components.set(PointLightComponent(Color4(1f, 0.82f, 0.58f, 1f), READING_LUX, 3f)) }
        /**
         * A box whose front face is centred on [c] facing [inward], [w] along, [h] high, [d] deep away from the viewer:
         * the front, top, bottom and sides (the back is never seen). Wound so each face's normal points out.
         */
        fun block(b: MeshBuilder, c: Vector3, along: Vector3, inward: Vector3, w: Float, h: Float, d: Float, bottom: Boolean = false) {
            fun face(m: Vector3, u: Vector3, v: Vector3) = b.quad(m - u - v, m + u - v, m + u + v, m - u + v)
            val hw = along * (w / 2); val hh = UP * (h / 2); val hd = inward * (d / 2)
            face(c, hw, hh)
            face(c + hh - hd, hd, hw)
            face(c + hw - hd, hh, hd)
            face(c - hw - hd, hd, hh)
            if (bottom) face(c - hh - hd, hw, hd)
        }
        val rnd = Random(11)
        // Real titles on the spines, gilt, in no order a neighbour would repeat.
        val gilt = glow(GILT, 0.55f).apply { setApplyToneMapping(false) }
        titleMat = gilt
        Spines.onTexture { tex -> runCatching { gilt.setBaseColorTexture(tex) } }
        val order = Spines.TITLES.indices.shuffled(Random(23))
        var titleNo = 0
        val r = 1.32f
        val from = Math.toRadians(30.0).toFloat(); val to = Math.toRadians(330.0).toFloat()
        fun at(a: Float, y: Float) = Vector3(sin(a) * r, y, -cos(a) * r)
        fun inward(a: Float) = Vector3(-sin(a), 0f, cos(a))
        // Bookcases: an upright every 0.7 m of arc, six shelves each, the boards' front edges facing in.
        val caseArc = 0.7f / r
        var c0 = from
        var case = 0
        while (c0 < to - 0.05f) {
            val c1 = minOf(c0 + caseArc, to)
            // A mesh set per bookcase: one mesh round the whole ring vanished when the player faced the right or the
            // back (the emulator drew nothing there), as if culled by a wrong bounding box.
            val books = List(SPINE_RGB.size) { MeshBuilder() }
            val wood = MeshBuilder()
            val titles = MeshBuilder()
            val tall = SHELF_ROWS * 0.36f + 0.2f
            for (edge in listOf(c0, c1)) {
                val along = UP.cross(inward(edge)).normalized()
                block(wood, at(edge, tall / 2 - 0.02f), along, inward(edge), 0.035f, tall, 0.24f)
            }
            // The case's back, behind the books, in pieces round the arc.
            run {
                var a = c0
                while (a < c1 - 1e-3f) {
                    val a1 = minOf(a + 0.08f, c1); val mid = (a + a1) / 2
                    val along = UP.cross(inward(mid)).normalized()
                    val back = at(mid, tall / 2 - 0.02f) - inward(mid) * 0.22f
                    wood.quad(back - along * ((at(a1, 0f) - at(a, 0f)).len() / 2 + 0.002f) - UP * (tall / 2), back + along * ((at(a1, 0f) - at(a, 0f)).len() / 2 + 0.002f) - UP * (tall / 2),
                        back + along * ((at(a1, 0f) - at(a, 0f)).len() / 2 + 0.002f) + UP * (tall / 2), back - along * ((at(a1, 0f) - at(a, 0f)).len() / 2 + 0.002f) + UP * (tall / 2))
                    a = a1
                }
            }
            for (row in 0 until SHELF_ROWS) {
                val y0 = 0.16f + row * 0.36f
                // The board's front edge, in short straight pieces round the arc.
                var a = c0
                while (a < c1 - 1e-3f) {
                    val a1 = minOf(a + 0.08f, c1)
                    val mid = (a + a1) / 2
                    val along = UP.cross(inward(mid)).normalized()
                    block(wood, at(mid, y0 - 0.012f), along, inward(mid), (at(a1, 0f) - at(a, 0f)).len() + 0.002f, 0.024f, 0.22f, bottom = true)
                    a = a1
                }
                // The books on it: thin spines of different heights, now and then a gap or a short run.
                a = c0 + 0.03f / r
                while (a < c1 - 0.04f / r) {
                    val w = 0.012f + rnd.nextFloat() * 0.02f
                    val h = 0.17f + rnd.nextFloat() * 0.13f
                    val da = w / r
                    val mid = a + da / 2
                    val along = UP.cross(inward(mid)).normalized()
                    val k = rnd.nextInt(books.size)
                    // Set back a little from the board's edge, some further than others, as books stand.
                    val front = at(mid, y0 + h / 2) - inward(mid) * (0.008f + rnd.nextFloat() * 0.02f)
                    block(books[k], front, along, inward(mid), w * 0.9f, h, 0.15f + rnd.nextFloat() * 0.04f)
                    // Its title down the spine, read with the head tipped right; a little above the middle, as gilt is.
                    val across = w * 0.62f
                    val length = minOf(across * Spines.ASPECT, h * 0.78f)
                    titles.label(front + inward(mid) * 0.0012f + UP * (h * 0.04f), UP * -1f, along, length, across,
                        Spines.uv(order[titleNo++ % order.size]))
                    a += da * if (rnd.nextFloat() < 0.04f) 6f else 1.04f
                }
            }
            for ((i, b) in books.withIndex()) if (!b.isEmpty) shelves += meshEntity("case${case}books$i", spinePbr[i], b).sorted(-445f)
            shelves += meshEntity("case${case}wood", woodPbr, wood).sorted(-446f)
            if (!titles.isEmpty) shelves += meshEntity("case${case}titles", gilt, titles).sorted(-444f)
            case++
            c0 = c1
        }
        // The card on the right-hand shelf, leaning on the books of the row just above the eyes.
        val ca = Math.toRadians(78.0).toFloat()
        val rowY = (0 until 6).map { 0.16f + it * 0.36f }.minByOrNull { kotlin.math.abs(it - (Layout.eye + 0.15f)) } ?: 1.6f
        shelfCardAt = at(ca, rowY + 0.075f) + inward(ca) * 0.04f
        cardMat = glow(PAPER, 0f)
        card = meshEntity("shelfCard", cardMat) {
            label(Vector3(0f, 0f, 0f), Vector3(1f, 0f, 0f), UP, 0.1f, 0.13f, floatArrayOf(0f, 0f, 1f, 1f))
        }.sorted(-440f)
        root.addChild(card.place(PARKED))
        val la = Math.toRadians(80.0).toFloat()
        shelfLanding = Vector3(sin(la) * 0.85f, Layout.eye - 0.1f, -cos(la) * 0.85f)

        // Noir: a grey desk and one lamp with its cone of light.
        noir += meshEntity("noirDesk", glow(NOIR_DESK, 1f)) {
            quad(Vector3(-0.62f, 0f, -0.4f), Vector3(0.62f, 0f, -0.4f), Vector3(0.62f, 0f, -0.86f), Vector3(-0.62f, 0f, -0.86f))
        }.sorted(-450f).also { noirCode += it }
        noir += meshEntity("noirEdge", glow(NOIR_EDGE, 1f)) {
            quad(Vector3(-0.62f, -0.05f, -0.4f), Vector3(0.62f, -0.05f, -0.4f), Vector3(0.62f, 0f, -0.4f), Vector3(-0.62f, 0f, -0.4f))
            rod(Vector3(-0.5f, 0f, -0.8f), Vector3(-0.5f, 0.42f, -0.8f), 0.012f)
            rod(Vector3(-0.5f, 0.42f, -0.8f), Vector3(-0.36f, 0.46f, -0.72f), 0.012f)
            // The shade.
            quad(Vector3(-0.42f, 0.47f, -0.78f), Vector3(-0.28f, 0.47f, -0.78f), Vector3(-0.25f, 0.4f, -0.66f), Vector3(-0.45f, 0.4f, -0.66f))
        }.sorted(-449f).also { noirCode += it }
        // The lamp's light: a pool on the desk, brighter at its heart (three discs).
        for ((k, rr) in listOf(0.2f, 0.14f, 0.08f).withIndex()) {
            noir += meshEntity("noirPool$k", glow(LAMP, 0.09f)) {
                val c = Vector3(-0.3f, 0.006f + k * 0.0005f, -0.64f); val seg = 36
                for (i in 0 until seg) {
                    val a0 = i * 2 * Math.PI.toFloat() / seg; val a1 = (i + 1) * 2 * Math.PI.toFloat() / seg
                    quad(c, c, c + Vector3(cos(a1) * rr * 1.5f, 0f, sin(a1) * rr), c + Vector3(cos(a0) * rr * 1.5f, 0f, sin(a0) * rr))
                }
            }.sorted(-448f + k).also { noirPools += it }
        }
        // The bulb, glowing under the shade.
        noir += meshEntity("noirBulb", glow(LAMP, 0.9f)) { cube(Vector3(-0.35f, 0.405f, -0.7f), 0.03f) }.sorted(-444f).also { noirCode += it }
        // The light table (the refresh): a pane of frosted glass let into the desk in front of the lamp, lit from below,
        // with a faint ruled grid, its edge a line of silver light. The scraps, silver glass plates, are laid out on it.
        Shaders.params("Slab")?.let { m ->
            val w = LIGHT_X1 - LIGHT_X0; val d = LIGHT_Z0 - LIGHT_Z1
            m.set("HW", w / 2); m.set("HH", d / 2); m.set("Glass", Color4(0.22f, 0.22f, 0.23f, 1f)); m.set("Rough", 0.5f)
            m.set("Edge", Slabs.SILVER); m.set("EdgeGain", 0.9f)
            val c = Vector3((LIGHT_X0 + LIGHT_X1) / 2, 0.005f, (LIGHT_Z0 + LIGHT_Z1) / 2)
            val pane = Entity()
            pane.addChild(ModelEntity(TextPlate.slab("lightTable", w, d, 0.01f, floatArrayOf(0f, 0f, 0f, 0f)), m.material)
                .place(c, Quat(Vector3(1f, 0f, 0f), -HALF_PI)))
            noir += pane
        }
        noir += meshEntity("lightGlow", glow(Color4(0.92f, 0.94f, 0.96f, 1f), 0.2f)) {
            val y = 0.0108f; val i = 0.006f
            quad(Vector3(LIGHT_X0 + i, y, LIGHT_Z0 - i), Vector3(LIGHT_X1 - i, y, LIGHT_Z0 - i), Vector3(LIGHT_X1 - i, y, LIGHT_Z1 + i), Vector3(LIGHT_X0 + i, y, LIGHT_Z1 + i))
        }.sorted(-447f)
        noir += meshEntity("lightGrid", glow(Color4(1f, 1f, 1f, 1f), 0.16f)) {
            val y = 0.0112f; val n = Vector3(0f, 1f, 0f)
            var x = LIGHT_X0 + 0.05f
            while (x < LIGHT_X1 - 0.02f) { strip(Vector3(x, y, LIGHT_Z0 - 0.01f), Vector3(x, y, LIGHT_Z1 + 0.01f), 0.0015f, n); x += 0.05f }
            var z = LIGHT_Z0 - 0.05f
            while (z > LIGHT_Z1 + 0.02f) { strip(Vector3(LIGHT_X0 + 0.01f, y, z), Vector3(LIGHT_X1 - 0.01f, y, z), 0.0015f, n); z -= 0.05f }
        }.sorted(-446.5f)

        // Floating bins: a ring for each slot.
        for (i in 0 until MAX_SLOTS) {
            val m = glow(NEON, 0.8f).also { binMats += it }
            bins += meshEntity("bin$i", m) {
                val seg = 32; val rr = 0.09f
                for (k in 0 until seg) {
                    val a0 = k * 2 * Math.PI.toFloat() / seg; val a1 = (k + 1) * 2 * Math.PI.toFloat() / seg
                    strip(Vector3(cos(a0) * rr, sin(a0) * rr, 0f), Vector3(cos(a1) * rr, sin(a1) * rr, 0f), 0.008f, Vector3(0f, 0f, 1f))
                }
            }.sorted(-440f)
        }

        // Glass vessels for the same slots (the refresh): built here, shown in the bins' place once the Slab graph loads.
        for (i in 0 until MAX_SLOTS) {
            val m = Shaders.params("Slab")
            vesselMats += m
            if (m == null) continue
            m.set("HW", 1f); m.set("HH", VESSEL_H / 2); m.set("Glass", Slabs.GLASS); m.set("Rough", 0.3f)
            vessels += ModelEntity(Slabs.vessel("vessel$i", VESSEL_R, VESSEL_H), m.material).also { root.addChild(it.place(PARKED)) }
        }

        // The slop board's puddle: a grey pool in the SLOP ring that grows as the slop runs into it.
        puddleMat = glow(PUDDLE, 0.85f)
        puddle = meshEntity("puddle", puddleMat) {
            val seg = 28; val rr = 0.085f; val c = Vector3(0f, 0f, 0f)
            for (k in 0 until seg) {
                val a0 = k * 2 * Math.PI.toFloat() / seg; val a1 = (k + 1) * 2 * Math.PI.toFloat() / seg
                // A rough edge, as where something ran.
                val w0 = 1f + 0.12f * sin(a0 * 5f); val w1 = 1f + 0.12f * sin(a1 * 5f)
                quad(c, c, Vector3(cos(a1) * rr * w1, sin(a1) * rr * w1, 0f), Vector3(cos(a0) * rr * w0, sin(a0) * rr * w0, 0f))
            }
        }.sorted(-441f)
        root.addChild(puddle.place(PARKED))

        // The slop board's panes: a fine frame with bright corners, over a faint sheet of glass.
        for (i in 0 until 3) {
            val w = if (i == 0) SRC_W else PANE_W; val h = if (i == 0) SRC_H else PANE_H
            val hw = w / 2; val hh = h / 2
            val m = glow(Color4(0.7f, 0.93f, 1f, 1f), 0.5f).also { paneMats += it }
            panes += meshEntity("pane$i", m) {
                val c = listOf(Vector3(-hw, -hh, 0f), Vector3(hw, -hh, 0f), Vector3(hw, hh, 0f), Vector3(-hw, hh, 0f))
                for (k in 0 until 4) rod(c[k], c[(k + 1) % 4], 0.0015f)
                for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) {
                    val o = Vector3(sx * hw, sy * hh, 0.002f)
                    rod(o, Vector3(o.x - sx * 0.06f, o.y, o.z), 0.004f); rod(o, Vector3(o.x, o.y - sy * 0.06f, o.z), 0.004f)
                }
            }.sorted(-445f).also { root.addChild(it.place(PARKED)) }
            paneFills += meshEntity("paneFill$i", glow(Color4(0.35f, 0.7f, 0.85f, 1f), 0.09f)) {
                quad(Vector3(-hw, -hh, 0f), Vector3(hw, -hh, 0f), Vector3(hw, hh, 0f), Vector3(-hw, hh, 0f))
            }.sorted(-471f).also { root.addChild(it.place(PARKED)) }
        }

        (factory + robots + crates + shelves + noir + bins).forEach { root.addChild(it.place(PARKED)) }
        sparks.build()
        repeat(MAX_PIECES) { shades += Shade(root).also { it.build() } }

        for (i in 0 until MAX_PIECES) {
            val g = ModelEntity(MeshResource.createBox(Vector3(0.001f, 0.001f, 0.001f)), glow(KRAFT, 0f)).place(PARKED)
            g.components.set(InteractableComponent())
            g.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3(0.16f, 0.12f, 0.05f))), physicsMaterial = PhysicsMaterialResource()))
            root.addChild(g)
            pieces += PieceView(g)
        }
    }

    /**
     * Swaps the code-drawn table, robots, crates and noir desk for the scripted models. Anything that fails to load
     * keeps its stand-in.
     */
    suspend fun loadModels() {
        suspend fun load(name: String): Entity? = withContext(Dispatchers.IO) {
            runCatching { Entity.load(uriString = "asset://props/$name.glb") }.onFailure { Log.w(Game.TAG, "props: $name failed", it) }.getOrNull()
        }
        load("bench")?.let { bench ->
            factoryCode.forEach { factory.remove(it); root.removeChild(it) }
            root.addChild(bench.place(PARKED)); factory += bench
        }
        for ((i, r) in robots.withIndex()) {
            val m = load("robot_${i % 6}") ?: continue
            robotCode[i].forEach { r.removeChild(it) }
            r.addChild(m.place(Vector3(0f, 0f, 0f)))
        }
        load("crate")?.let { crate ->
            for ((i, c) in crates.withIndex()) {
                val m = if (i == 0) crate else crate.clone(Entity.CloneOptions(recursive = true)) ?: continue
                c.removeChild(crateCode[i])
                c.addChild(m.place(Vector3(0f, 0f, 0f)))
            }
        }
        load("noir_desk")?.let { desk ->
            noirCode.forEach { noir.remove(it); root.removeChild(it) }
            root.addChild(desk.place(PARKED)); noir += desk
            // The lamp's glow, under its shade.
            noir += meshEntity("noirBulb", glow(LAMP, 0.95f)) { cube(Vector3(-0.36f, 0.33f, -0.68f), 0.018f) }.sorted(-444f).also { root.addChild(it.place(PARKED)) }
            // Lit by the lamp, not the room: every part casts and takes shadows, and the room's reflected light (the
            // system IBL, from the real room the dark hides) is cut to a fifth, so the lamp makes the picture.
            fun dress(e: Entity) {
                e.components.set(DynamicShadowComponent(true, true, false))
                e.components.set(EnvironmentLightingSettingsComponent(0.2f))
                e.getChildren().forEach { dress(it) }
            }
            dress(desk)
            lamp = Entity().place(PARKED).also { holder ->
                val bulb = Vector3(-0.36f, 0.31f, -0.68f)
                // Aimed from the bulb toward the blotter. This is the only aim seen to light the desk on the emulator
                // (16 Dec): the pool lands round the lamp with a hard shadow edge, which suits the scene. Straight down
                // (-Z turned by a quarter turn about X, or -X about Z, or unturned) lit nothing; why is not known.
                holder.addChild(Entity().apply {
                    components.set(TransformComponent(bulb, turnMinusZTo(Vector3(0.0f, 0f, -0.6f) - bulb), Vector3(1f, 1f, 1f)))
                    components.set(SpotLightComponent(Color4(1f, 0.95f, 0.85f, 1f), LAMP_LUX, 1.6f, 55f, 110f, true))
                })
            }
            noirPools.forEach { noir.remove(it); root.removeChild(it) }
        }
        Log.i(Game.TAG, "props: loaded")
    }

    /** A turn taking -Z to [d]. */
    private fun turnMinusZTo(d: Vector3): Quat {
        val n = d.normalized()
        val axis = Vector3(0f, 0f, -1f).cross(n)
        val angle = kotlin.math.acos((-n.z).coerceIn(-1f, 1f))
        return if (axis.len() < 1e-5f) Quat.identity() else Quat(axis.normalized(), angle)
    }

    private fun Entity.sorted(order: Float): Entity = also { it.components.set(SortAsUIElementComponent(order)) }

    /** The piece a hand pinching at [p] would take (within [reach] m of its centre), as [pieceOf] would allow, or null. */
    fun pieceNear(p: Vector3, reach: Float): Int? {
        var best: Int? = null; var bd = reach
        for ((i, v) in pieces.withIndex()) {
            if (v.id == null || v.gone || v.placing != null || v.kept != null) continue
            val d = dist(v.pos, p); if (d < bd) { bd = d; best = i }
        }
        return best
    }

    /** Which piece [e] is (index into the board's pieces), if it is one that can be picked up now. */
    fun pieceOf(e: Entity?): Int? {
        if (e == null) return null
        val i = pieces.indexOfFirst { it.grab.id == e.id }
        val p = pieces.getOrNull(i) ?: return null
        return if (p.id != null && !p.gone && p.placing == null && p.kept == null) i else null
    }

    fun dragStart(i: Int) {
        pieces.getOrNull(i)?.let { it.dragging = true; it.held = false; it.hand = it.pos; it.flyTo = null }
        flickV = Vector3(0f, 0f, 0f); flickNs = System.nanoTime()
    }

    /** Piece [i] was let go over a slot while a line plays: it waits where it is (see [PieceView.held]). */
    fun hold(i: Int) { pieces.getOrNull(i)?.held = true }
    fun dragBy(i: Int, d: Vector3) {
        pieces.getOrNull(i)?.let { if (it.dragging) { it.hand = it.hand + d; it.pos = clamp(it.hand) } }
        val now = System.nanoTime()
        val s = ((now - flickNs) / 1e9f).coerceIn(0.008f, 0.1f)
        flickV = flickV * 0.55f + d * (0.45f / s)
        if (d.len() > 1e-5f) flickNs = now
    }

    /** A carried piece stays above the table or desk and in front of the document, so it is never cut off by them. */
    private fun clamp(p: Vector3): Vector3 {
        var y = p.y; var z = p.z
        when (style) {
            Look.FACTORY -> if (z < -0.58f && z > -1.2f && kotlin.math.abs(p.x) < 0.66f) y = maxOf(y, tableY + 0.04f)
            Look.NOIR -> if (z < -0.38f && kotlin.math.abs(p.x) < 0.64f) y = maxOf(y, Layout.desk().y + 0.05f)
            else -> {}
        }
        if (style == Look.LIBRARY || style == Look.NOIR) {
            // Kept in front of the document's face (it lies back on the lectern in the library).
            val l = docLocal(Vector3(p.x, y, z))
            if (kotlin.math.abs(l.x) < docW() / 2 + 0.12f && l.y > -docH() / 2 - 0.1f && l.y < docH() / 2 + 0.1f && l.z < 0.04f)
                return docWorld(Vector3(l.x, l.y, 0.04f))
        }
        return Vector3(p.x, y, z)
    }

    /** The slot under the piece being carried, if any: the screen lights it, so the player knows to let go. */
    var hover: String? = null
        private set

    /** The drag ended: the slot it was let go over, if any. */
    fun dragEnd(i: Int): String? {
        val p = pieces.getOrNull(i) ?: return null
        p.dragging = false
        slotAt(p.pos)?.let { return it }
        return if (board?.id == SLOP) flick(p) else null
    }

    /**
     * A flick: let go while moving fast, toward a pane. The card flies there, and the slot is judged as if it had been
     * let go over it. A hand that stopped before it opened (no movement in the last 0.12 s) is no flick.
     */
    private fun flick(p: PieceView): String? {
        val b = board ?: return null
        if ((System.nanoTime() - flickNs) / 1e9f > 0.12f) return null
        val v = flickV
        val speed = v.len()
        if (speed < FLICK_SPEED) return null
        var best: String? = null; var bestCos = FLICK_COS
        for ((i, sl) in b.slots.withIndex()) {
            val to = binPoint(i, b.slots.size) - p.pos
            val l = to.len(); if (l < 1e-3f) continue
            val c = (v.x * to.x + v.y * to.y + v.z * to.z) / (speed * l)
            if (c > bestCos) { bestCos = c; best = sl.id }
        }
        if (best != null) {
            p.flyTo = slotPoint(best); p.flyT = 0f
            Log.i(Game.TAG, "board: flick at %.1f m/s to $best (cos %.2f)".format(speed, bestCos))
        } else Log.i(Game.TAG, "board: let go at %.1f m/s toward no pane".format(speed))
        return best
    }

    /** The piece was taken by [slot]: it flies in. */
    fun placed(i: Int, slot: String) {
        pieces.getOrNull(i)?.let { it.placing = slot; it.placeT = 0f; it.held = false; it.flyTo = null }
        slotPoint(slot)?.let { at ->
            sparks.burst(at, when (style) {
                Look.FACTORY -> Color4(1f, 0.82f, 0.35f, 1f)
                Look.LIBRARY -> Color4(1f, 0.9f, 0.7f, 1f)
                Look.NOIR -> Color4(0.95f, 0.95f, 0.95f, 1f)
                else -> Color4(1f, 0.4f, 0.9f, 1f)
            })
        }
    }

    /** The slot refused it: it flashes and goes home. */
    fun refused(i: Int) { pieces.getOrNull(i)?.let { it.flash = 1f; it.held = false } }

    /** Autoplay: carries piece [i] over [slot] as a hand would. */
    fun carry(i: Int, slot: String) { pieces.getOrNull(i)?.let { p -> slotPoint(slot)?.let { p.pos = it } } }

    /** The slop board's panes while it is up (centre, width, height; the Harness keeps clear of them). */
    fun panesUp(): List<Triple<Vector3, Float, Float>> = if (board?.id == SLOP && style == Look.NETWORK && shownId == SLOP)
        listOf(Triple(paneAt(0), SRC_W, SRC_H), Triple(paneAt(1), PANE_W, PANE_H), Triple(paneAt(2), PANE_W, PANE_H)) else emptyList()

    /** Testing: where slot [id] takes drops, and where piece [i] is. */
    fun slotWhere(id: String): Vector3? = slotPoint(id)
    fun posOf(i: Int): Vector3? = pieces.getOrNull(i)?.pos

    /** Index of the piece with id [id] on the board showing. */
    fun indexOf(id: String): Int = pieces.indexOfFirst { it.id == id }

    private var board: Beat.Place? = null

    private fun slotIds() = board?.slots?.map { it.id } ?: emptyList()

    /** Where slot [id] takes drops. */
    private fun slotPoint(id: String): Vector3? {
        val i = slotIds().indexOf(id)
        if (i < 0) return null
        val n = slotIds().size
        return when (style) {
            Look.FACTORY -> Vector3(stationX(i, n), tableY + 0.08f, STATION_Z)
            Look.LIBRARY, Look.NOIR -> docRow(i)
            else -> binPoint(i, n)
        }
    }

    private fun slotAt(p: Vector3): String? {
        val ids = slotIds()
        val n = ids.size
        return when (style) {
            Look.FACTORY -> ids.withIndex().filter { (i, _) -> hypot(p.x - stationX(i, n), p.z - STATION_Z) < 0.14f && p.y < tableY + 0.4f }
                .minByOrNull { (i, _) -> hypot(p.x - stationX(i, n), p.z - STATION_Z) }?.value
            Look.LIBRARY, Look.NOIR -> {
                val l = docLocal(p)
                if (kotlin.math.abs(l.x) > docW() / 2 + 0.04f || kotlin.math.abs(l.z) > 0.3f) null
                else ids.withIndex().firstOrNull { (i, _) -> kotlin.math.abs(l.y - rowY(i)) < rowH() / 2 }?.value
            }
            else -> ids.withIndex().filter { (i, _) -> (p - binPoint(i, n)).len() < (if (board?.id == SLOP) 0.3f else 0.17f) }.minByOrNull { (i, _) -> (p - binPoint(i, n)).len() }?.value
        }
    }

    /** Boards whose cards stay in view once sorted. */
    private fun keeps(b: Beat.Place) = b.id == SLOP || b.id == RUMOURS || b.id == CUT
    private var puddleK = 0f

    /**
     * Where a sorted card goes ([PieceView.kept]), or null once it has gone. Slop runs into its ring and is gone; a
     * person's sentence pins up in a column on the right; a rumour is stamped at its bin, then pinned under it; a cut
     * passage drops away; a kept one pins up in a column on the left.
     */
    private fun keptPoint(b: Beat.Place, p: PieceView): Vector3? {
        val slot = p.kept ?: return null
        val n = b.slots.size
        val si = b.slots.indexOfFirst { it.id == slot }.coerceAtLeast(0)
        val bin = binPoint(si, n)
        return when {
            // On its pane: slop runs down it and is gone; a person's sentence pins up on it.
            b.id == SLOP && slot == "slop" -> if (p.keptT > MELT_S) null
                else bin + Layout.facing(bin).rotateVector(Vector3(0f, 0.06f - 0.12f * (p.keptT / MELT_S).let { it * it }, 0.02f))
            b.id == SLOP -> bin + Layout.facing(bin).rotateVector(Vector3(0f, PANE_H / 2 - 0.08f - p.rank * 0.09f, 0.02f))
            b.id == CUT && slot == "cut" -> if (p.keptT > 1.8f) null else if (p.keptT < 0.6f) bin else
                Vector3(bin.x, bin.y - 0.5f * ((p.keptT - 0.6f) / 1.2f).let { it * it }, bin.z + 0.02f)
            b.id == RUMOURS -> if (p.keptT < 0.7f) bin + Vector3(0f, 0f, 0.02f) else bin + Vector3(0f, -0.15f - p.rank * 0.075f, 0.01f)
            else -> Vector3(if (si == 0) -0.6f else 0.6f, Layout.eye + 0.08f - p.rank * 0.075f, -0.95f)
        }
    }

    private fun stationX(i: Int, n: Int) = (i - (n - 1) / 2f) * 0.25f
    private fun binPoint(i: Int, n: Int) = if (board?.id == SLOP) paneAt(i + 1) else Vector3((i - (n - 1) / 2f) * 0.36f, Layout.eye - 0.14f, -0.85f)

    /** The slop board's panes: 0 ahead (the sentences), 1 to the left (SLOP), 2 to the right (A PERSON). */
    private fun paneAt(i: Int): Vector3 = if (i == 0) Vector3(0f, Layout.eye - 0.04f, -0.9f)
        else Vector3(if (i == 1) -0.95f else 0.95f, Layout.eye - 0.06f, -0.62f)
    /** The middle of document row [i]: under a header, rows of [ROW_H]. */
    fun docRow(i: Int): Vector3 = docWorld(Vector3(0f, rowY(i), 0.01f))
    /** Row [i]'s middle, up the document's face from its centre. */
    private fun rowY(i: Int) = docH() / 2 - DOC_HEADER * Layout.mPerDp - rowH() / 2 - i * rowH()
    // The document's sizes in metres, from its dp sizes and the measured scale (see Layout.mPerDp).
    fun docW() = DOC_W * Layout.mPerDp
    fun docH() = DOC_H * Layout.mPerDp

    /**
     * The document's turn: facing the player, and in the library lying back [BOOK_TILT] on the lectern (the wizard's
     * study, Phase 6) like a great open book; the noir dossier stands upright.
     */
    fun docTurn(library: Boolean = style == Look.LIBRARY): Quat =
        if (library) Layout.facing(Layout.doc()) * Quat(Vector3(1f, 0f, 0f), -BOOK_TILT) else Layout.facing(Layout.doc())
    /** [p] in the document's frame: x along it, y up its face, z out of it toward the reader. */
    private fun docLocal(p: Vector3): Vector3 = docTurn().conjugate().rotateVector(p - Layout.doc())
    private fun docWorld(l: Vector3): Vector3 = Layout.doc() + docTurn().rotateVector(l)
    private fun rowH() = ROW_H * Layout.mPerDp

    /**
     * Where each piece of [b] is laid out (piece index -> place index). The script lists pieces in slot order, which
     * put every factory crate in front of its own robot: shuffled, the same way each time (seeded by the board's id),
     * and no piece at the place of its own slot.
     */
    private fun mixed(b: Beat.Place): IntArray {
        val n = b.pieces.size
        val slotOf = b.pieces.map { pc -> b.slots.indexOfFirst { it.id == pc.slot } }
        val rnd = Random(b.id.hashCode())
        var best = (0 until n).toList()
        for (attempt in 0 until 50) {
            val o = (0 until n).shuffled(rnd)
            if (o.indices.none { o[it] == slotOf[it] || o[it] == it }) { best = o; break }
            if (attempt == 49) best = o
        }
        return best.toIntArray()
    }

    private fun homeOf(i: Int, n: Int): Vector3 = if (board?.id == SLOP && style == Look.NETWORK) {
        // Three by three on the pane ahead.
        val c = paneAt(0); val cols = 3; val rows = (n + cols - 1) / cols
        val row = i / cols; val col = i % cols; val inRow = minOf(cols, n - row * cols)
        c + Layout.facing(c).rotateVector(Vector3((col - (inRow - 1) / 2f) * 0.27f, ((rows - 1) / 2f - row) * 0.2f, 0.03f))
    } else when (style) {
        Look.FACTORY -> Vector3((i - (n - 1) / 2f) * (1.1f / maxOf(n, 5)), tableY + 0.03f, CRATE_Z)
        Look.LIBRARY -> {
            val a = Math.toRadians(if (n == 1) 180.0 else 48.0 + i * (264.0 / (n - 1))).toFloat()
            Vector3(sin(a) * CARD_R, Layout.eye + 0.04f + if (i % 2 == 0) 0.07f else -0.09f, -cos(a) * CARD_R)
        }
        Look.NOIR -> Vector3((i - (n - 1) / 2f) * 0.17f, Layout.desk().y + 0.1f, -0.56f + if (i % 2 == 0) 0f else -0.05f)
        else -> if (n <= 5) Vector3((i - (n - 1) / 2f) * 0.3f, Layout.eye + 0.24f + if (i % 2 == 0) 0.05f else -0.03f, -1.0f) else {
            // Two rows, so a long board does not spread past the edges of sight.
            val cols = (n + 1) / 2; val row = i / cols; val col = i % cols; val inRow = if (row == 0) cols else n - cols
            Vector3((col - (inRow - 1) / 2f) * 0.3f + if (row == 1) 0.08f else 0f, Layout.eye + 0.34f - row * 0.17f, -1.0f)
        }
    }

    /**
     * One frame. [b] the board up (null: none), [look] the room's look, [placed] the ids placed so far, [open] the board
     * takes drops now. Writes the tags it uses (pieces first, then slot signs) and parks the rest.
     */
    /** The factory table's top and the floor it stands on this board (see [Layout.factoryTop]). */
    private var tableY = TABLE_Y
    private var tableFloor = 0f

    /** A sorting board stays up a moment after its last card, so that card's melt, pin or fall is seen. */
    private var lingerT = 0f
    private var lingered = false
    val lingering get() = lingerT > 0f

    fun update(dt: Float, bNow: Beat.Place?, look: Look, placed: Set<String>, open: Boolean) {
        var b = bNow
        val last = board
        if (bNow != null) lingered = false
        else if (last != null && shownId != null && keeps(last)) {
            if (!lingered) { lingered = true; lingerT = LINGER_S }
            if (lingerT > 0f) { lingerT = (lingerT - dt).coerceAtLeast(0f); b = last }
        }
        time += dt
        sparks.update(dt)
        // The library's shelves stand all through its scenes, not only while a board is up, so "turn around" shows them.
        val wantShelves = look == Look.LIBRARY
        if (wantShelves != shelvesUp) {
            shelvesUp = wantShelves; showSet(shelves, wantShelves, Vector3(0f, 0f, 0f))
            readingLight?.let { l -> if (wantShelves) { root.addChild(l); l.move(Vector3(0f, Layout.eye + 0.7f, 0f)) } else root.removeChild(l) }
            Log.i(Game.TAG, "library: shelves ${if (wantShelves) "up" else "down"}")
        }
        if (shelvesUp && shelfCard) {
            // Facing the player, glowing softly so it is found.
            card.move(shelfCardAt, yawQuat(atan2(-shelfCardAt.x, -shelfCardAt.z)))
            cardMat.setOpacity(0.75f + 0.25f * sin(time * 3f))
        } else { card.move(PARKED); cardMat.setOpacity(0f) }
        val on = b != null
        if (b?.id != shownId) {
            shownId = b?.id
            board = b
            if (b != null) {
                style = when (look) { Look.FACTORY, Look.LIBRARY, Look.NOIR -> look; else -> Look.NETWORK }
                busy.fill(0f)
                tableY = Layout.factoryTop()
                tableFloor = minOf(Layout.floor, tableY - 0.3f)
                val n = b.pieces.size
                val order = mixed(b)
                for ((i, p) in pieces.withIndex()) {
                    val piece = b.pieces.getOrNull(i)
                    p.id = piece?.id; p.dragging = false; p.held = false; p.placing = null; p.flash = 0f; p.kept = null; p.keptT = 0f
                    p.gone = piece == null || piece.id in placed
                    p.home = if (piece != null) homeOf(order[i], n) else PARKED
                    p.pos = p.home
                }
            }
            // The table is made with its top at TABLE_Y over y 0: stood on the floor and stretched up (or squashed) so
            // its top meets [tableY] and its legs still reach the floor.
            showSet(factory, on && style == Look.FACTORY, Vector3(0f, tableFloor, 0f))
            if (on && style == Look.FACTORY) factory.forEach {
                it.components[com.pico.spatial.core.ecs.TransformComponent::class.java]?.setScaleVector(Vector3(1f, (tableY - tableFloor) / TABLE_Y, 1f))
            }
            Log.i(Game.TAG, "board: ${b?.id} table top %.2f, floor %.2f, eye %.2f".format(tableY, tableFloor, Layout.eye))
            showSet(noir, on && style == Look.NOIR, Layout.desk())
            val wantLamp = on && style == Look.NOIR
            lamp?.let { l ->
                if (wantLamp && !lampIn) { root.addChild(l); l.move(Layout.desk(), Quat.identity()); lampIn = true }
                else if (!wantLamp && lampIn) { root.removeChild(l); lampIn = false }
            }
            if (!on) {
                hover = null
                robots.forEach { it.move(PARKED) }; crates.forEach { it.move(PARKED) }; bins.forEach { it.move(PARKED) }; puddle.move(PARKED)
                vessels.forEach { it.move(PARKED) }; slabs.clear()
                (panes + paneFills).forEach { it.move(PARKED) }
                carriedWords = 0
                pieces.forEach { it.grab.move(PARKED); it.id = null }
                doc?.move(PARKED)
                shades.forEach { it.hide() }
                progress = 0f
                return
            }
        }
        if (b == null) return
        val nSlots = b.slots.size
        if (style == Look.NETWORK || style == Look.NOIR) showSlabs(b)
        slabs.update()
        val real = b.pieces.count { it.slot != null }
        val target = if (real == 0) 1f else b.pieces.count { it.slot != null && it.id in placed } / real.toFloat()
        progress += (target - progress) * (dt * 1.5f).coerceAtMost(1f)

        // The library's spines take colour as the essay fills.
        if (style == Look.LIBRARY) {
            for ((i, m) in spineMats.withIndex()) m.setBaseColor(mix(GREYS[i], SPINE_RGB[i], progress))
            // Cloth colours are darker than the flat drawing's, which glowed: lit, the full colour reads too bright.
            for ((i, m) in spinePbr.withIndex()) m.setBaseColor(mix(GREYS[i], SPINE_RGB[i], progress).let { Color4(it.red * 0.7f, it.green * 0.7f, it.blue * 0.7f, 1f) })
            titleMat?.setOpacity(0.55f + 0.4f * progress)
        }

        // The slot under the piece being carried lights up, with a tick as it lights.
        val carried = pieces.firstOrNull { (it.dragging || it.held) && it.id != null && !it.gone }
        val over = if (carried != null) slotAt(carried.pos) else null
        carriedWords = carried?.let { c -> b.pieces.getOrNull(pieces.indexOf(c))?.words } ?: 0
        if (over != hover) { hover = over; if (over != null) Game.tickSoft() }
        // Slots.
        for (i in 0 until MAX_SLOTS) {
            val used = i < nSlots
            val robot = robots[i]; val bin = bins[i]
            if (style == Look.FACTORY && used) {
                busy[i] = (busy[i] - dt).coerceAtLeast(0f)
                val waiting = hover == b.slots[i].id
                val bob = if (busy[i] > 0f) 0.012f * kotlin.math.abs(sin(time * 14f)) else if (waiting) 0.02f * kotlin.math.abs(sin(time * 7f)) else 0f
                val at = Vector3(stationX(i, nSlots), tableY + bob, STATION_Z)
                robot.move(at, Layout.facing(at), ROBOT_SCALE * if (waiting) 1.08f else 1f)
                val done = b.pieces.any { it.slot == b.slots[i].id && it.id in placed }
                leds[i].setBaseColor(if (busy[i] > 0f) LED_BUSY else if (waiting) LED_READY else if (done) LED_DONE else LED_OFF)
            } else robot.move(PARKED)
            val vessel = vessels.getOrNull(i)
            if (b.id == SLOP && style == Look.NETWORK && used && i + 1 < panes.size) {
                bin.move(PARKED); vessel?.move(PARKED)
                val at = binPoint(i, nSlots)
                val waiting = hover == b.slots[i].id
                val q = Layout.facing(at)
                panes[i + 1].move(at, q, if (waiting) 1.04f else 1f)
                paneFills[i + 1].move(at + q.rotateVector(Vector3(0f, 0f, -0.02f)), q)
                paneMats[i + 1].setBaseColor(if (waiting) Color4(0.6f, 1f, 0.7f, 1f) else slotColour(b.slots[i].id))
                paneMats[i + 1].setOpacity(if (waiting) 1f else 0.55f + 0.15f * sin(time * 2.5f + i))
            } else if (style == Look.NETWORK && used && vessel != null) {
                // A glass vessel, its mouth turned toward the player, rims lit in the slot's colour; it brightens and
                // swells while a card is carried over it.
                bin.move(PARKED)
                val at = binPoint(i, nSlots)
                val waiting = hover == b.slots[i].id
                vessel.move(at, vesselTurn(at), if (waiting) 1.12f else 1f)
                vesselMats[i]?.let { m ->
                    m.set("Edge", slotColour(b.slots[i].id)); m.set("Hot", if (waiting) 1f else 0.25f + 0.15f * sin(time * 2.5f + i))
                    m.set("EdgeGain", if (waiting) 1.6f else 1f)
                }
            } else if (style == Look.NETWORK && used) {
                vessel?.move(PARKED)
                val at = binPoint(i, nSlots)
                val waiting = hover == b.slots[i].id
                bin.move(at, Layout.facing(at), if (waiting) 1.25f else 1f)
                binMats[i].setBaseColor(if (waiting) NEON_HOT else NEON)
                binMats[i].setOpacity(if (waiting) 1f else 0.5f + 0.3f * sin(time * 2.5f + i))
            } else { bin.move(PARKED); vessel?.move(PARKED) }
        }
        // The pane the sentences lie on (slop board only); the side panes are parked when not in use.
        if (b.id == SLOP && style == Look.NETWORK && panes.isNotEmpty()) {
            val c = paneAt(0); val q = Layout.facing(c)
            panes[0].move(c, q); paneFills[0].move(c + q.rotateVector(Vector3(0f, 0f, -0.02f)), q)
            paneMats[0].setOpacity(0.45f)
        } else (panes + paneFills).forEach { it.move(PARKED) }

        // The slop's puddle grows with each card that has run into it.
        val slopAt = b.slots.indexOfFirst { it.id == "slop" }
        if (b.id == SLOP && slopAt >= 0) {
            val ran = pieces.count { it.kept == "slop" && it.keptT > MELT_S * 0.5f } + pieces.count { it.kept == null && it.gone && it.id != null && b.pieces.firstOrNull { pc -> pc.id == it.id }?.slot == "slop" }
            puddleK += ((ran / 7f).coerceAtMost(1f) - puddleK) * (dt * 2f).coerceAtMost(1f)
            val bin = binPoint(slopAt, nSlots)
            if (panes.isNotEmpty() && style == Look.NETWORK) {
                // A grey pool gathering at the foot of the SLOP pane.
                val q = Layout.facing(bin)
                val at = bin + q.rotateVector(Vector3(0f, -PANE_H / 2 + 0.07f, 0.01f))
                puddle.move(if (puddleK > 0.01f) at else PARKED, q, 0.3f + 0.9f * puddleK)
            } else if (vessels.isNotEmpty()) {
                // A grey level rising inside the vessel.
                val q = vesselTurn(bin)
                val at = bin + q.rotateVector(Vector3(0f, -VESSEL_H / 2 + 0.006f + puddleK * VESSEL_H * 0.6f, 0f))
                puddle.move(if (puddleK > 0.01f) at else PARKED, q * Quat(Vector3(1f, 0f, 0f), -HALF_PI), 0.5f + 0.38f * puddleK)
            } else {
                val at = bin + Vector3(0f, 0f, -0.004f)
                puddle.move(if (puddleK > 0.01f) at else PARKED, Layout.facing(at), 0.25f + 0.75f * puddleK)
            }
        } else puddle.move(PARKED)

        // Pieces.
        for ((i, p) in pieces.withIndex()) {
            val piece = b.pieces.getOrNull(i)
            if (piece == null || p.id == null || (p.gone && p.placing == null)) {
                p.grab.move(PARKED); crates.getOrNull(i)?.move(PARKED); continue
            }
            p.flash = (p.flash - dt * 1.5f).coerceAtLeast(0f)
            val slot = p.placing
            var scale = 1f
            if (slot != null) {
                p.placeT += dt
                slotPoint(slot)?.let { p.pos = lerp(p.pos, it, (dt * 9f).coerceAtMost(1f)) }
                scale = (1f - p.placeT / 0.45f).coerceAtLeast(0f)
                if (p.placeT > 0.45f) {
                    p.placing = null
                    if (keeps(b)) { p.rank = pieces.count { it.kept == slot }; p.kept = slot; p.keptT = 0f; p.fellFrom = p.pos }
                    else p.gone = true
                    val si = b.slots.indexOfFirst { it.id == slot }
                    if (si >= 0) busy[si] = 2.5f
                }
            } else if (p.kept != null) {
                p.keptT += dt
                keptPoint(b, p)?.let { p.pos = lerp(p.pos, it, (dt * 4f).coerceAtMost(1f)) } ?: run { p.gone = true }
            } else if (p.flyTo != null && !p.dragging) {
                // Flicked: across to the pane; it waits there while a line plays, or comes back if refused.
                p.flyT += dt
                p.pos = lerp(p.pos, p.flyTo!!, (dt * 11f).coerceAtMost(1f))
                if (!p.held && p.flyT > 0.3f) p.flyTo = null
            } else if (!p.dragging && !p.held) {
                p.pos = lerp(p.pos, p.home, (dt * 6f).coerceAtMost(1f))
            }
            if (piece.id in placed && slot == null && p.kept == null && !p.gone) p.gone = true
            val rot = face(p.pos)
            p.grab.move(if (p.gone) PARKED else p.pos, rot)
            if (style == Look.FACTORY) crates[i].move(if (p.gone) PARKED else p.pos, Layout.facing(p.pos), 0.0001f + scale)
            else crates.getOrNull(i)?.move(PARKED)
        }

        // Tags: each piece's face, then the station signs (factory) or bin labels (rumours).
        val zh = Game.chinese
        val pieceStyle = when (style) {
            Look.FACTORY -> TagStyle.CRATE; Look.LIBRARY -> TagStyle.QUOTE; Look.NOIR -> TagStyle.SCRAP
            else -> when (b.id) { SLOP -> TagStyle.PAGE; RUMOURS -> TagStyle.POST; CUT -> TagStyle.PASSAGE; else -> TagStyle.RUMOUR }
        }
        var used = 0
        // The card being looked at lights up (none while one is being carried).
        val looked = if (pieces.any { it.dragging }) -1 else Gaze.pick(pieces.mapIndexed { i, p -> if (p.gone || b.pieces.getOrNull(i) == null) null else p.pos })
        Gaze.note(b.pieces.getOrNull(looked)?.id ?: "-")
        for ((i, p) in pieces.withIndex()) {
            val piece = b.pieces.getOrNull(i) ?: continue
            if (p.gone || used >= tags.size) continue
            val ready = (p.dragging || p.held) && hover != null
            val k = p.kept
            val slotName = k?.let { id -> b.slots.firstOrNull { it.id == id }?.label?.text(zh) }
            val melt = if (b.id == SLOP && k == "slop") (p.keptT / MELT_S).coerceIn(0f, 1f) else 0f
            val falling = if (b.id == CUT && k == "cut") ((p.keptT - 0.6f) / 1.2f).coerceIn(0f, 1f) else 0f
            if (slabs.ready(i) && (style == Look.NETWORK || style == Look.NOIR)) {
                val rot = face(p.pos)
                val at = p.pos + rot.rotateVector(Vector3(0f, 0f, -0.016f))
                val keptScale = if (k == null) 1f else if (melt > 0f) 0.85f else if (b.id == CUT && k == "cut") 0.9f else 0.62f
                slabs.put(i, at, rot, slabLook(b, piece, p, ready, looked == i && !ready && k == null, melt, keptScale * if (ready) 1.1f else 1f))
                if (style == Look.NOIR && k == null) shades.getOrNull(i)?.show(at, Layout.desk().y, 0.16f * keptScale, 0.1f * keptScale, kotlin.math.atan2(-at.x, -at.z))
                else shades.getOrNull(i)?.hide()
                continue
            }
            Game.setTag(used, TagView(piece.label.text(zh), pieceStyle, hot = ready, warn = p.flash > 0f, looked = looked == i && !ready && k == null,
                tells = piece.tell?.text(zh)?.split("|") ?: emptyList(), melt = melt,
                pinned = k != null && melt == 0f && !(b.id == CUT && k == "cut"),
                stamp = if (b.id == RUMOURS && k != null) slotName else null,
                byline = piece.byline?.text(zh), words = piece.words,
                struck = b.id == CUT && k == "cut", alpha = 1f - falling))
            val rot = face(p.pos)
            val at = if (style == Look.FACTORY) p.pos + Vector3(0f, 0.085f, 0f) else p.pos + rot.rotateVector(Vector3(0f, 0f, -0.016f))
            val keptScale = if (k == null) 1f else if (melt > 0f) 0.85f else if (b.id == CUT && k == "cut") 0.9f else 0.62f
            tags[used]?.move(at, if (style == Look.FACTORY) face(at) else rot, keptScale * if (ready) 1.1f else 1f)
            // On the noir desk each scrap throws a soft shadow, sharper as it is brought down to the wood.
            if (style == Look.NOIR && k == null) shades.getOrNull(i)?.show(at, Layout.desk().y, 0.16f * keptScale, 0.1f * keptScale, kotlin.math.atan2(-at.x, -at.z))
            else shades.getOrNull(i)?.hide()
            used++
        }
        for (i in pieces.indices) if (i >= b.pieces.size || pieces[i].gone) { shades.getOrNull(i)?.hide(); slabs.hide(i) }
        if (style == Look.FACTORY || style == Look.NETWORK) {
            for ((i, sl) in b.slots.withIndex()) {
                if (used >= tags.size) break
                val at = if (style == Look.FACTORY) Vector3(stationX(i, nSlots), tableY + 0.27f, STATION_Z)
                    else binPoint(i, nSlots) + Vector3(0f, if (b.id == SLOP) PANE_H / 2 + 0.05f else 0.125f, 0f)
                Game.setTag(used, TagView(sl.label.text(zh), if (style == Look.FACTORY) TagStyle.SIGN else TagStyle.BIN, hot = hover == sl.id))
                tags[used]?.move(at, face(at))
                used++
            }
        }
        for (k in used until tags.size) { Game.setTag(k, null); tags[k]?.move(PARKED) }
        val d = Layout.doc()
        doc?.move(if (style == Look.LIBRARY || style == Look.NOIR) d else PARKED, docTurn())
    }

    /** The cards of [b] as slabs: their text, and a page for each state they can show (see [slabLook]). */
    private fun showSlabs(b: Beat.Place) {
        val zh = Game.chinese
        val noir = style == Look.NOIR
        val w = if (noir) 0.17f else 0.24f
        val cards = b.pieces.map { pc ->
            // Taller for a long text, so it is never set small (a Chinese character counts as two letters).
            val len = pc.label.text(zh).length * (if (zh) 2 else 1) + (if (pc.byline != null) 20 else 0)
            val h = (if (noir) 0.1f else 0.12f) + 0.06f * ((len - 50) / 90f).coerceIn(0f, 1f)
            TextPlate.Card(pc.label.text(zh), w, h, title = pc.byline?.text(zh), chinese = zh,
                tells = pc.tell?.text(zh)?.split("|") ?: emptyList(), words = pc.words)
        }
        val pages = when (b.id) {
            SLOP -> listOf(TextPlate.Page.PLAIN, TextPlate.Page.TELLS)
            CUT -> listOf(TextPlate.Page.PLAIN, TextPlate.Page.STRUCK)
            RUMOURS -> listOf(TextPlate.Page.PLAIN) + b.slots.map { TextPlate.Page.Stamp(it.label.text(zh), slotArgb(it.id)) }
            else -> listOf(TextPlate.Page.PLAIN)
        }
        slabs.show("${b.id}-$zh", cards, pages, mono = noir, depth = if (noir) 0.006f else 0.012f)
    }

    /** How card [p] of [b] looks as a slab this frame. */
    private fun slabLook(b: Beat.Place, piece: com.jamesashley.agentjones.core.Piece, p: PieceView, ready: Boolean, looked: Boolean, melt: Float, scale: Float): Slabs.Look {
        val k = p.kept
        val rest = if (style == Look.NOIR) Slabs.SILVER else Slabs.AQUA
        return when {
            p.flash > 0f -> Slabs.Look(hot = p.flash, edge = Slabs.CORAL, scale = scale)
            ready -> Slabs.Look(hot = 1f, edge = Slabs.GREEN, scale = scale)
            melt > 0f -> {
                val run = ((melt - 0.35f) / 0.65f).coerceIn(0f, 1f)
                Slabs.Look(page = 1, hot = 0.2f * (1f - run), edge = Slabs.CORAL, gain = 1f - 0.75f * run,
                    glass = Color4(0.035f + 0.17f * run, 0.07f + 0.13f * run, 0.09f + 0.12f * run, 1f),
                    stretch = Vector3(1f + 0.15f * run, 1f - 0.75f * run, 1f), scale = scale)
            }
            b.id == CUT && k == "cut" -> Slabs.Look(page = 1, hot = 0.4f, edge = Slabs.CORAL, gain = 0.8f, scale = scale)
            b.id == RUMOURS && k != null -> {
                val si = b.slots.indexOfFirst { it.id == k }
                Slabs.Look(page = 1 + si.coerceAtLeast(0), hot = 0.5f, edge = slotColour(k), scale = scale)
            }
            k != null -> Slabs.Look(hot = 0.35f, edge = Slabs.GREEN, scale = scale)
            looked -> Slabs.Look(hot = 0.5f, edge = rest, scale = scale)
            else -> Slabs.Look(hot = 0f, edge = rest, scale = scale)
        }
    }

    /** A slot's colour: green for the good bins, coral for slop and cuts, amber for "partly", aqua otherwise. */
    private fun slotColour(id: String) = when (id) {
        "true", "person", "keep" -> Slabs.GREEN
        "false", "slop", "cut" -> Slabs.CORAL
        "partly" -> Slabs.AMBER
        else -> Slabs.AQUA
    }
    private fun slotArgb(id: String): Int = slotColour(id).let { c -> android.graphics.Color.rgb((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt()) }

    /** A vessel at [at]: facing the player, its mouth tipped toward the eyes. */
    private fun vesselTurn(at: Vector3): Quat = Layout.facing(at) * Quat(Vector3(1f, 0f, 0f), VESSEL_TILT)

    private fun showSet(set: List<Entity>, on: Boolean, at: Vector3) = set.forEach { it.move(if (on) at else PARKED, Quat.identity()) }

    /** Faces the eye from [p], tipped to look at it. */
    private fun face(p: Vector3): Quat {
        val d = Vector3(0f, Layout.eye, 0f) - p
        val pitch = atan2(d.y, hypot(d.x, d.z))
        return yawQuat(atan2(-p.x, -p.z)) * Quat(Vector3(1f, 0f, 0f), -pitch)
    }

    private fun mix(a: FloatArray, b: FloatArray, t: Float) = Color4(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, 1f)

    companion object {
        const val SLOP = "c1_slop"
        const val RUMOURS = "c6_rumours"
        const val CUT = "c4_cut"
        /** How long a slop card takes to run into its puddle, s. */
        const val MELT_S = 2.2f
        /** How long a sorting board stays up after its last card, s. */
        const val LINGER_S = 1.8f
        /** Shelves per bookcase: they rise past a room's ceiling. */
        const val SHELF_ROWS = 9
        private val PUDDLE = Color4(0.42f, 0.42f, 0.44f, 1f)
        /** The spines' gold lettering. */
        private val GILT = Color4(0.93f, 0.78f, 0.47f, 1f)
        const val MAX_PIECES = 10
        /** The noir light table's ends (x) and its front and back edges (z), m from the desk's origin. */
        const val LIGHT_X0 = -0.58f
        const val LIGHT_X1 = 0.58f
        const val LIGHT_Z0 = -0.43f
        const val LIGHT_Z1 = -0.63f
        /** The glass vessels' radius and height, m, and how far their mouths tip toward the player, radians. */
        const val VESSEL_R = 0.085f
        const val VESSEL_H = 0.11f
        const val VESSEL_TILT = 0.75f
        /** The slop board's panes, m: the sentences' pane ahead, and the two side panes. */
        const val SRC_W = 0.92f
        const val SRC_H = 0.68f
        const val PANE_W = 0.42f
        const val PANE_H = 0.5f
        /** A flick: let go moving at least this fast, m/s, within about 45 degrees of a pane. */
        const val FLICK_SPEED = 0.8f
        const val FLICK_COS = 0.7f
        private const val HALF_PI = (Math.PI / 2).toFloat()
        const val MAX_SLOTS = 6
        /** The factory table's height: a low table on the floor, low enough to look down on. */
        const val TABLE_Y = 0.6f
        const val STATION_Z = -1.06f
        const val ROBOT_SCALE = 1.35f
        const val CRATE_Z = -0.74f
        /** The library cards' ring radius. */
        const val CARD_R = 0.95f
        /** The document panel, in dp (as DocPanel lays it out); turned into metres with [Layout.mPerDp]. */
        const val DOC_W = 600f
        const val DOC_H = 640f
        const val DOC_HEADER = 120f
        /** How far the library's essay lies back from upright on its lectern, radians (30 degrees). */
        const val BOOK_TILT = 0.52f
        const val ROW_H = 100f

        private val WOOD = Color4(0.66f, 0.52f, 0.36f, 1f)
        private val WOOD_DARK = Color4(0.40f, 0.30f, 0.20f, 1f)
        private val KRAFT = Color4(0.62f, 0.47f, 0.30f, 1f)
        private val TRIM = Color4(0.12f, 0.12f, 0.13f, 1f)
        private val TOY = listOf(Color4(0.85f, 0.25f, 0.2f, 1f), Color4(0.2f, 0.45f, 0.85f, 1f), Color4(0.25f, 0.7f, 0.35f, 1f),
            Color4(0.95f, 0.75f, 0.2f, 1f), Color4(0.6f, 0.35f, 0.8f, 1f), Color4(0.95f, 0.5f, 0.2f, 1f))
        private val LED_OFF = Color4(0.2f, 0.2f, 0.2f, 1f)
        private val LED_BUSY = Color4(1f, 0.75f, 0.2f, 1f)
        private val LED_DONE = Color4(0.3f, 1f, 0.45f, 1f)
        private val LED_READY = Color4(0.4f, 0.95f, 1f, 1f)
        private val INK = Color4(0.16f, 0.13f, 0.11f, 1f)
        private val PAPER = Color4(1f, 0.93f, 0.72f, 1f)
        private val GREY = Color4(0.32f, 0.32f, 0.34f, 1f)
        /** Ink-wash greys the spines start in, one per spine colour. */
        private val GREYS = listOf(floatArrayOf(0.30f, 0.30f, 0.32f), floatArrayOf(0.20f, 0.20f, 0.22f), floatArrayOf(0.40f, 0.40f, 0.41f),
            floatArrayOf(0.25f, 0.25f, 0.26f), floatArrayOf(0.35f, 0.34f, 0.36f))
        /** Watercolour: muted madder, indigo, sap green, ochre and violet. */
        private val SPINE_RGB = listOf(floatArrayOf(0.70f, 0.38f, 0.33f), floatArrayOf(0.36f, 0.48f, 0.64f), floatArrayOf(0.46f, 0.58f, 0.42f),
            floatArrayOf(0.78f, 0.65f, 0.42f), floatArrayOf(0.55f, 0.44f, 0.60f))
        private val NOIR_DESK = Color4(0.17f, 0.17f, 0.17f, 1f)
        private val NOIR_EDGE = Color4(0.09f, 0.09f, 0.09f, 1f)
        private val LAMP = Color4(1f, 0.98f, 0.9f, 1f)
        /** The banker's lamp's spot light, lux: the lab's 6000 lit a slab 0.4 m off brightly (emulator, 16 Dec). */
        private const val LAMP_LUX = 4500f
        /** The library's overhead light, lux, 3 m reach; the shelves stand 1.3 m round the player. Not yet judged on a headset. */
        private const val READING_LUX = 5000f
        private val NEON = Color4(1f, 0.3f, 0.85f, 1f)
        private val NEON_HOT = Color4(1f, 0.85f, 1f, 1f)
    }
}
