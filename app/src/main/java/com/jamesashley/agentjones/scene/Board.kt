package com.jamesashley.agentjones.scene

import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.TagStyle
import com.jamesashley.agentjones.TagView
import com.jamesashley.agentjones.core.Beat
import com.jamesashley.agentjones.core.Look
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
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

/**
 * The boards of chapters 3 to 6: pieces dragged onto slots ([Beat.Place]). One class, four looks:
 * - [Look.FACTORY]: a low toy-factory table on the floor, wooden crates along the front, a robot worker for each station
 *   along the back. Drop a crate on a worker.
 * - [Look.LIBRARY]: quotation cards on a ring all round the player, in front of ink-wash bookshelves that gain colour as
 *   the essay fills; the essay is the document panel ahead. Drop a card on its paragraph.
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
        var home = PARKED
        var dragging = false
        var placing: String? = null
        var placeT = 0f
        var flash = 0f
        var gone = false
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
    // Library.
    private val shelves = ArrayList<Entity>()
    private val spineMats = ArrayList<UnlitMaterial>()
    private lateinit var inkMat: UnlitMaterial
    // Noir.
    private val noir = ArrayList<Entity>()
    // Floating bins.
    private val bins = ArrayList<Entity>()
    private val binMats = ArrayList<UnlitMaterial>()

    fun build() {
        // Factory: the table, five robots, seven crates.
        val wood = glow(WOOD, 1f); val woodDark = glow(WOOD_DARK, 1f)
        factory += meshEntity("table", wood) {
            quad(Vector3(-0.64f, TABLE_Y, -0.6f), Vector3(0.64f, TABLE_Y, -0.6f), Vector3(0.64f, TABLE_Y, -1.18f), Vector3(-0.64f, TABLE_Y, -1.18f))
        }.sorted(-450f)
        factory += meshEntity("tableEdge", woodDark) {
            quad(Vector3(-0.64f, TABLE_Y - 0.04f, -0.6f), Vector3(0.64f, TABLE_Y - 0.04f, -0.6f), Vector3(0.64f, TABLE_Y, -0.6f), Vector3(-0.64f, TABLE_Y, -0.6f))
            for (x in listOf(-0.6f, 0.56f)) quad(Vector3(x, 0f, -0.62f), Vector3(x + 0.04f, 0f, -0.62f), Vector3(x + 0.04f, TABLE_Y - 0.04f, -0.62f), Vector3(x, TABLE_Y - 0.04f, -0.62f))
            // A painted track loop round the table, like a toy railway.
            val n = Vector3(0f, 1f, 0f)
            strip(Vector3(-0.58f, TABLE_Y + 0.001f, -0.66f), Vector3(0.58f, TABLE_Y + 0.001f, -0.66f), 0.008f, n)
            strip(Vector3(-0.58f, TABLE_Y + 0.001f, -0.92f), Vector3(0.58f, TABLE_Y + 0.001f, -0.92f), 0.008f, n)
        }.sorted(-449f)
        for (i in 0 until MAX_SLOTS) {
            val body = glow(TOY[i % TOY.size], 1f)
            val led = glow(LED_OFF, 1f).also { leds += it }
            val r = Entity().place(PARKED)
            r.addChild(meshEntity("robotBody$i", body) {
                cube(Vector3(0f, 0.04f, 0f), 0.075f)
                cube(Vector3(0f, 0.11f, 0f), 0.05f)
            }.place(Vector3(0f, 0f, 0f)).sorted(-440f))
            r.addChild(meshEntity("robotTrim$i", glow(TRIM, 1f)) {
                rod(Vector3(0f, 0.135f, 0f), Vector3(0f, 0.17f, 0f), 0.006f)
                // Eyes.
                square(Vector3(-0.012f, 0.115f, 0.0255f), 0.01f, Vector3(1f, 0f, 0f), UP)
                square(Vector3(0.012f, 0.115f, 0.0255f), 0.01f, Vector3(1f, 0f, 0f), UP)
            }.place(Vector3(0f, 0f, 0f)).sorted(-439f))
            r.addChild(ModelEntity(MeshResource.createSphere(0.012f), led).place(Vector3(0f, 0.178f, 0f)).sorted(-438f))
            robots += r
        }
        val kraft = glow(KRAFT, 1f)
        for (i in 0 until MAX_PIECES) {
            crates += meshEntity("crate$i", kraft) {
                cube(Vector3(0f, 0f, 0f), 0.06f)
            }.sorted(-437f)
        }

        // Library: ink bookshelves on a ring behind the cards, five colours of spine.
        inkMat = glow(INK, 0.95f)
        for (c in SPINE_RGB.indices) spineMats += glow(GREY, 0.9f)
        val rnd = Random(11)
        val spines = List(SPINE_RGB.size) { MeshBuilder() }
        val boards = MeshBuilder()
        val r = 1.32f
        val from = Math.toRadians(30.0).toFloat(); val to = Math.toRadians(330.0).toFloat()
        fun at(a: Float, y: Float) = Vector3(sin(a) * r, y, -cos(a) * r)
        fun inward(a: Float) = Vector3(-sin(a), 0f, cos(a))
        // Bookcases: an upright every 0.7 m of arc, six shelves each, the boards' front edges facing in.
        val caseArc = 0.7f / r
        var c0 = from
        while (c0 < to - 0.05f) {
            val c1 = minOf(c0 + caseArc, to)
            for (edge in listOf(c0, c1)) {
                val along = UP.cross(inward(edge)).normalized()
                boards.label(at(edge, 1.1f), along, UP, 0.035f, 2.0f, floatArrayOf(0f, 0f, 1f, 1f))
            }
            for (row in 0 until 6) {
                val y0 = 0.16f + row * 0.36f
                // The board's front edge, in short straight pieces round the arc.
                var a = c0
                while (a < c1 - 1e-3f) {
                    val a1 = minOf(a + 0.08f, c1)
                    val mid = (a + a1) / 2
                    val along = UP.cross(inward(mid)).normalized()
                    boards.label(at(mid, y0 - 0.012f), along, UP, (at(a1, 0f) - at(a, 0f)).len() + 0.002f, 0.024f, floatArrayOf(0f, 0f, 1f, 1f))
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
                    spines[rnd.nextInt(spines.size)].label(at(mid, y0 + h / 2), along, UP, w * 0.88f, h, floatArrayOf(0f, 0f, 1f, 1f))
                    a += da * if (rnd.nextFloat() < 0.04f) 6f else 1.04f
                }
            }
            c0 = c1
        }
        for ((i, b) in spines.withIndex()) shelves += meshEntity("spines$i", spineMats[i], b).sorted(-445f)
        shelves += meshEntity("shelfBoards", inkMat, boards).sorted(-446f)

        // Noir: a grey desk and one lamp with its cone of light.
        noir += meshEntity("noirDesk", glow(NOIR_DESK, 1f)) {
            quad(Vector3(-0.62f, 0f, -0.4f), Vector3(0.62f, 0f, -0.4f), Vector3(0.62f, 0f, -0.86f), Vector3(-0.62f, 0f, -0.86f))
        }.sorted(-450f)
        noir += meshEntity("noirEdge", glow(NOIR_EDGE, 1f)) {
            quad(Vector3(-0.62f, -0.05f, -0.4f), Vector3(0.62f, -0.05f, -0.4f), Vector3(0.62f, 0f, -0.4f), Vector3(-0.62f, 0f, -0.4f))
            rod(Vector3(-0.5f, 0f, -0.8f), Vector3(-0.5f, 0.42f, -0.8f), 0.012f)
            rod(Vector3(-0.5f, 0.42f, -0.8f), Vector3(-0.36f, 0.46f, -0.72f), 0.012f)
            // The shade.
            quad(Vector3(-0.42f, 0.47f, -0.78f), Vector3(-0.28f, 0.47f, -0.78f), Vector3(-0.25f, 0.4f, -0.66f), Vector3(-0.45f, 0.4f, -0.66f))
        }.sorted(-449f)
        // The lamp's light: a pool on the desk, brighter at its heart (three discs).
        for ((k, rr) in listOf(0.34f, 0.24f, 0.13f).withIndex()) {
            noir += meshEntity("noirPool$k", glow(LAMP, 0.07f)) {
                val c = Vector3(-0.12f, 0.001f + k * 0.0005f, -0.63f); val seg = 36
                for (i in 0 until seg) {
                    val a0 = i * 2 * Math.PI.toFloat() / seg; val a1 = (i + 1) * 2 * Math.PI.toFloat() / seg
                    quad(c, c, c + Vector3(cos(a1) * rr * 1.5f, 0f, sin(a1) * rr), c + Vector3(cos(a0) * rr * 1.5f, 0f, sin(a0) * rr))
                }
            }.sorted(-448f + k)
        }
        // The bulb, glowing under the shade.
        noir += meshEntity("noirBulb", glow(LAMP, 0.9f)) { cube(Vector3(-0.35f, 0.405f, -0.7f), 0.03f) }.sorted(-444f)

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

        (factory + robots + crates + shelves + noir + bins).forEach { root.addChild(it.place(PARKED)) }

        for (i in 0 until MAX_PIECES) {
            val g = ModelEntity(MeshResource.createBox(Vector3(0.001f, 0.001f, 0.001f)), glow(KRAFT, 0f)).place(PARKED)
            g.components.set(InteractableComponent())
            g.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3(0.16f, 0.12f, 0.05f))), physicsMaterial = PhysicsMaterialResource()))
            root.addChild(g)
            pieces += PieceView(g)
        }
    }

    private fun Entity.sorted(order: Float): Entity = also { it.components.set(SortAsUIElementComponent(order)) }

    /** Which piece [e] is (index into the board's pieces), if it is one that can be picked up now. */
    fun pieceOf(e: Entity?): Int? {
        if (e == null) return null
        val i = pieces.indexOfFirst { it.grab.id == e.id }
        val p = pieces.getOrNull(i) ?: return null
        return if (p.id != null && !p.gone && p.placing == null) i else null
    }

    fun dragStart(i: Int) { pieces.getOrNull(i)?.dragging = true }
    fun dragBy(i: Int, d: Vector3) { pieces.getOrNull(i)?.let { if (it.dragging) it.pos = it.pos + d } }

    /** The drag ended: the slot it was let go over, if any. */
    fun dragEnd(i: Int): String? {
        val p = pieces.getOrNull(i) ?: return null
        p.dragging = false
        return slotAt(p.pos)
    }

    /** The piece was taken by [slot]: it flies in. */
    fun placed(i: Int, slot: String) { pieces.getOrNull(i)?.let { it.placing = slot; it.placeT = 0f } }

    /** The slot refused it: it flashes and goes home. */
    fun refused(i: Int) { pieces.getOrNull(i)?.flash = 1f }

    /** Autoplay: carries piece [i] over [slot] as a hand would. */
    fun carry(i: Int, slot: String) { pieces.getOrNull(i)?.let { p -> slotPoint(slot)?.let { p.pos = it } } }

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
            Look.FACTORY -> Vector3(stationX(i, n), TABLE_Y + 0.08f, STATION_Z)
            Look.LIBRARY, Look.NOIR -> docRow(i)
            else -> binPoint(i, n)
        }
    }

    private fun slotAt(p: Vector3): String? {
        val ids = slotIds()
        val n = ids.size
        return when (style) {
            Look.FACTORY -> ids.withIndex().filter { (i, _) -> hypot(p.x - stationX(i, n), p.z - STATION_Z) < 0.14f && p.y < TABLE_Y + 0.4f }
                .minByOrNull { (i, _) -> hypot(p.x - stationX(i, n), p.z - STATION_Z) }?.value
            Look.LIBRARY, Look.NOIR -> {
                val d = Layout.doc()
                if (kotlin.math.abs(p.x - d.x) > DOC_W / 2 + 0.04f || kotlin.math.abs(p.z - d.z) > 0.3f) null
                else ids.withIndex().firstOrNull { (i, _) -> kotlin.math.abs(p.y - docRow(i).y) < ROW_H / 2 }?.value
            }
            else -> ids.withIndex().filter { (i, _) -> (p - binPoint(i, n)).len() < 0.17f }.minByOrNull { (i, _) -> (p - binPoint(i, n)).len() }?.value
        }
    }

    private fun stationX(i: Int, n: Int) = (i - (n - 1) / 2f) * 0.25f
    private fun binPoint(i: Int, n: Int) = Vector3((i - (n - 1) / 2f) * 0.36f, Layout.eye - 0.14f, -0.85f)
    /** The middle of document row [i]: under a header, rows of [ROW_H]. */
    fun docRow(i: Int): Vector3 { val d = Layout.doc(); return Vector3(d.x, d.y + DOC_H / 2 - DOC_HEADER - ROW_H / 2 - i * ROW_H, d.z + 0.01f) }

    private fun homeOf(i: Int, n: Int): Vector3 = when (style) {
        Look.FACTORY -> Vector3((i - (n - 1) / 2f) * (1.1f / maxOf(n, 5)), TABLE_Y + 0.03f, CRATE_Z)
        Look.LIBRARY -> {
            val a = Math.toRadians(if (n == 1) 180.0 else 48.0 + i * (264.0 / (n - 1))).toFloat()
            Vector3(sin(a) * CARD_R, Layout.eye + 0.04f + if (i % 2 == 0) 0.07f else -0.09f, -cos(a) * CARD_R)
        }
        Look.NOIR -> Vector3((i - (n - 1) / 2f) * 0.17f, Layout.desk().y + 0.06f, -0.56f + if (i % 2 == 0) 0f else -0.05f)
        else -> Vector3((i - (n - 1) / 2f) * 0.3f, Layout.eye + 0.24f + if (i % 2 == 0) 0.05f else -0.03f, -1.0f)
    }

    /**
     * One frame. [b] the board up (null: none), [look] the room's look, [placed] the ids placed so far, [open] the board
     * takes drops now. Writes the tags it uses (pieces first, then slot signs) and parks the rest.
     */
    fun update(dt: Float, b: Beat.Place?, look: Look, placed: Set<String>, open: Boolean) {
        time += dt
        val on = b != null
        if (b?.id != shownId) {
            shownId = b?.id
            board = b
            if (b != null) {
                style = when (look) { Look.FACTORY, Look.LIBRARY, Look.NOIR -> look; else -> Look.NETWORK }
                busy.fill(0f)
                val n = b.pieces.size
                for ((i, p) in pieces.withIndex()) {
                    val piece = b.pieces.getOrNull(i)
                    p.id = piece?.id; p.dragging = false; p.placing = null; p.flash = 0f
                    p.gone = piece == null || piece.id in placed
                    p.home = if (piece != null) homeOf(i, n) else PARKED
                    p.pos = p.home
                }
            }
            showSet(factory, on && style == Look.FACTORY, Vector3(0f, 0f, 0f))
            showSet(shelves, on && style == Look.LIBRARY, Vector3(0f, 0f, 0f))
            showSet(noir, on && style == Look.NOIR, Layout.desk())
            if (!on) {
                robots.forEach { it.move(PARKED) }; crates.forEach { it.move(PARKED) }; bins.forEach { it.move(PARKED) }
                pieces.forEach { it.grab.move(PARKED); it.id = null }
                doc?.move(PARKED)
                progress = 0f
                return
            }
        }
        if (b == null) return
        val nSlots = b.slots.size
        val real = b.pieces.count { it.slot != null }
        val target = if (real == 0) 1f else b.pieces.count { it.slot != null && it.id in placed } / real.toFloat()
        progress += (target - progress) * (dt * 1.5f).coerceAtMost(1f)

        // The library's spines take colour as the essay fills.
        if (style == Look.LIBRARY) for ((i, m) in spineMats.withIndex()) m.setBaseColor(mix(GREYS[i], SPINE_RGB[i], progress))

        // Slots.
        for (i in 0 until MAX_SLOTS) {
            val used = i < nSlots
            val robot = robots[i]; val bin = bins[i]
            if (style == Look.FACTORY && used) {
                busy[i] = (busy[i] - dt).coerceAtLeast(0f)
                val bob = if (busy[i] > 0f) 0.012f * kotlin.math.abs(sin(time * 14f)) else 0f
                val at = Vector3(stationX(i, nSlots), TABLE_Y + bob, STATION_Z)
                robot.move(at, Layout.facing(at))
                val done = b.pieces.any { it.slot == b.slots[i].id && it.id in placed }
                leds[i].setBaseColor(if (busy[i] > 0f) LED_BUSY else if (done) LED_DONE else LED_OFF)
            } else robot.move(PARKED)
            if (style == Look.NETWORK && used) {
                val at = binPoint(i, nSlots)
                bin.move(at, Layout.facing(at))
                binMats[i].setOpacity(0.5f + 0.3f * sin(time * 2.5f + i))
            } else bin.move(PARKED)
        }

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
                    p.gone = true; p.placing = null
                    val si = b.slots.indexOfFirst { it.id == slot }
                    if (si >= 0) busy[si] = 2.5f
                }
            } else if (!p.dragging) {
                p.pos = lerp(p.pos, p.home, (dt * 6f).coerceAtMost(1f))
            }
            if (piece.id in placed && slot == null && !p.gone) p.gone = true
            val rot = face(p.pos)
            p.grab.move(if (p.gone) PARKED else p.pos, rot)
            if (style == Look.FACTORY) crates[i].move(if (p.gone) PARKED else p.pos, Layout.facing(p.pos), 0.0001f + scale)
            else crates.getOrNull(i)?.move(PARKED)
        }

        // Tags: each piece's face, then the station signs (factory) or bin labels (rumours).
        val zh = Game.chinese
        val pieceStyle = when (style) { Look.FACTORY -> TagStyle.CRATE; Look.LIBRARY -> TagStyle.QUOTE; Look.NOIR -> TagStyle.SCRAP; else -> TagStyle.RUMOUR }
        var used = 0
        for ((i, p) in pieces.withIndex()) {
            val piece = b.pieces.getOrNull(i) ?: continue
            if (p.gone || used >= tags.size) continue
            val near = p.dragging && slotAt(p.pos) != null
            Game.setTag(used, TagView(piece.label.text(zh), pieceStyle, hot = near, warn = p.flash > 0f))
            val rot = face(p.pos)
            val at = if (style == Look.FACTORY) p.pos + Vector3(0f, 0.085f, 0f) else p.pos + rot.rotateVector(Vector3(0f, 0f, -0.016f))
            tags[used]?.move(at, if (style == Look.FACTORY) face(at) else rot)
            used++
        }
        if (style == Look.FACTORY || style == Look.NETWORK) {
            for ((i, sl) in b.slots.withIndex()) {
                if (used >= tags.size) break
                val at = if (style == Look.FACTORY) Vector3(stationX(i, nSlots), TABLE_Y + 0.27f, STATION_Z) else binPoint(i, nSlots) + Vector3(0f, 0.125f, 0f)
                Game.setTag(used, TagView(sl.label.text(zh), if (style == Look.FACTORY) TagStyle.SIGN else TagStyle.BIN))
                tags[used]?.move(at, face(at))
                used++
            }
        }
        for (k in used until tags.size) { Game.setTag(k, null); tags[k]?.move(PARKED) }
        val d = Layout.doc()
        doc?.move(if (style == Look.LIBRARY || style == Look.NOIR) d else PARKED, Layout.facing(d))
    }

    private fun showSet(set: List<Entity>, on: Boolean, at: Vector3) = set.forEach { it.move(if (on) at else PARKED, Quat.identity()) }

    /** Faces the eye from [p], tipped to look at it. */
    private fun face(p: Vector3): Quat {
        val d = Vector3(0f, Layout.eye, 0f) - p
        val pitch = atan2(d.y, hypot(d.x, d.z))
        return yawQuat(atan2(-p.x, -p.z)) * Quat(Vector3(1f, 0f, 0f), -pitch)
    }

    private fun mix(a: FloatArray, b: FloatArray, t: Float) = Color4(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, 1f)

    companion object {
        const val MAX_PIECES = 8
        const val MAX_SLOTS = 6
        /** The factory table's height: a low table on the floor, low enough to look down on. */
        const val TABLE_Y = 0.6f
        const val STATION_Z = -1.06f
        const val CRATE_Z = -0.74f
        /** The library cards' ring radius. */
        const val CARD_R = 0.95f
        /** The document panel, in metres (its dp size / 1000). */
        const val DOC_W = 0.6f
        const val DOC_H = 0.64f
        const val DOC_HEADER = 0.12f
        const val ROW_H = 0.1f

        private val WOOD = Color4(0.66f, 0.52f, 0.36f, 1f)
        private val WOOD_DARK = Color4(0.40f, 0.30f, 0.20f, 1f)
        private val KRAFT = Color4(0.62f, 0.47f, 0.30f, 1f)
        private val TRIM = Color4(0.12f, 0.12f, 0.13f, 1f)
        private val TOY = listOf(Color4(0.85f, 0.25f, 0.2f, 1f), Color4(0.2f, 0.45f, 0.85f, 1f), Color4(0.25f, 0.7f, 0.35f, 1f),
            Color4(0.95f, 0.75f, 0.2f, 1f), Color4(0.6f, 0.35f, 0.8f, 1f), Color4(0.95f, 0.5f, 0.2f, 1f))
        private val LED_OFF = Color4(0.2f, 0.2f, 0.2f, 1f)
        private val LED_BUSY = Color4(1f, 0.75f, 0.2f, 1f)
        private val LED_DONE = Color4(0.3f, 1f, 0.45f, 1f)
        private val INK = Color4(0.16f, 0.13f, 0.11f, 1f)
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
        private val NEON = Color4(1f, 0.3f, 0.85f, 1f)
    }
}
