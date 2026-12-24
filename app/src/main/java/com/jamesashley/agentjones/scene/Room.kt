package com.jamesashley.agentjones.scene

import android.util.Log
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.core.Look
import com.jamesashley.agentjones.platform.WallSpan
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Where everything stands, in the root's frame: the player at the origin's floor point looking down -Z. */
object Layout {
    /** The eye's height, read at launch. */
    var eye = 1.55f
    /**
     * Metres per dp of an attachment panel, measured at launch (LocalPhysicalLengthConverter). Other PICO projects found
     * 0.7 to 0.81 mm, not the 1 mm once assumed; the board's drop zones on the document follow it.
     */
    var mPerDp = 0.001f
    /** The real floor's height in the root's frame, once the scan finds it (the Stage's y = 0 is not always the floor). */
    var floor = 0f
    /** The scanned floor plane's height in the root's frame as it stands now; null until it is read (again, after the root moves). */
    var floorFound: Float? = null
    /** Counts the times the root was put somewhere new: anything laid out from the scan before that is out of place. */
    var frame = 0
    fun title() = Vector3(0f, eye, -1.25f)
    /**
     * The credits: a little further off than the title, so the Harness can loop round them, and centred at the eyes so
     * the panel's lower edge (about 0.27 m below) clears a table or bed in front: a scanned surface cuts panels off.
     */
    fun credits() = Vector3(0f, eye + 0.02f, -1.4f)
    fun chat() = Vector3(-0.45f, eye - 0.02f, -1.1f)
    /** The chat for [look]: over the factory it stays above the caption, which stays above the robots. */
    fun chat(look: com.jamesashley.agentjones.core.Look): Vector3 = when (look) {
        com.jamesashley.agentjones.core.Look.FACTORY -> Vector3(-0.45f, maxOf(eye - 0.02f, factoryTop() + 0.88f), -1.1f)
        // Kevin's webcam picture fills the middle (62 degrees wide): the chat stands to its left, clear of it.
        com.jamesashley.agentjones.core.Look.WINDOW -> Vector3(-1.02f, eye - 0.02f, -0.9f)
        else -> chat()
    }
    /** Over the chat's reply box (its lower edge), a little in front of the panel. */
    fun slot() = Vector3(-0.45f, eye - 0.268f, -1.085f)
    fun caption() = Vector3(0f, eye - 0.52f, -1.0f)
    /**
     * While the hack's light table is up (chapter 6, the route job on): in the console's empty lower band, just in front
     * of it, above the globe. In its usual place it was inside the table, unseen; over the table it hid the cities
     * there (owner, 18 Dec).
     */
    fun hackCaption() = Vector3(0f, eye + 0.045f, -1.15f)
    /**
     * The caption for [look]. Over the factory's bench it stands clear above the robots and their signs (about 0.95 m
     * up, whatever the eye's height: a seated player's caption would otherwise sink into the bench).
     */
    fun caption(look: com.jamesashley.agentjones.core.Look): Vector3 = when (look) {
        com.jamesashley.agentjones.core.Look.FACTORY -> Vector3(0f, maxOf(eye - 0.52f, factoryTop() + 0.46f), -1.0f)
        // Under the webcam picture's lower edge (a panel over the picture shows as a dark box on it).
        com.jamesashley.agentjones.core.Look.WINDOW -> Vector3(0f, eye - 0.64f, -1.0f)
        // In front of the lectern (the book at 0.92 m, its ledge out to about 0.83 m): at 1 m the ledge and column hid it.
        com.jamesashley.agentjones.core.Look.LIBRARY -> Vector3(0f, eye - 0.56f, -0.74f)
        else -> caption()
    }
    /**
     * The factory table's top (chapter 3): a little above desk height off the floor, kept 0.5 to 0.85 m under the eye
     * so the robots are looked down on whether the player sits or stands, or the floor is not where the headset thinks.
     */
    fun factoryTop() = (floor + 0.72f).coerceIn(eye - 0.85f, eye - 0.5f)
    fun cloud() = Vector3(0.24f, eye, -0.98f)
    /** The database's counter, under the globe. */
    fun hud() = Vector3(0.24f, eye - 0.335f, -0.95f)
    /** The Harness hangs to the left of the chat, a little nearer the player. */
    fun harness() = Vector3(-0.98f, eye + 0.06f, -0.82f)
    /** Mara-7 hangs low on the right, clear of the network's nodes. */
    fun mara() = Vector3(0.78f, eye - 0.34f, -0.72f)
    /** The lapse clock, straight ahead in the dark. */
    fun lapse() = Vector3(0f, eye + 0.02f, -1.3f)
    /** The top of the real table in front, when the room scan found one (height above the floor); see [desk]. */
    var table: Float? = null
    /**
     * The desk of chapters 2 and 5: its top at the real table's height when there is one in reach (kept within
     * comfortable reach of the eye), else at standing-desk height. [Desk] and the noir set lay everything out from here.
     */
    fun desk() = Vector3(0f, table?.let { it + floor }?.coerceIn(eye - 0.95f, eye - 0.3f) ?: (eye - 0.62f), 0f)
    /** The permission card, over the belt. */
    fun ask() = Vector3(0.05f, eye - 0.3f, -0.78f)
    /** The document panel of chapters 4 and 5 (the essay, the dossier): ahead, right of the chat. */
    fun doc() = Vector3(0.16f, eye - 0.1f, -0.92f)
    /** Jones's notes file: to the right, a little low, like a page left open beside the work. */
    // Further right than it was (0.62, -0.95) so the answer cards do not hide it while its first line is chosen.
    fun note() = Vector3(0.80f, eye - 0.12f, -0.90f)
    /**
     * Where the notes come while a new line in them is read: ahead and a little right, clear of the chat on the left.
     * At [note] (about 40 degrees right) a player facing ahead saw only the panel's edge, and missed "Paid Kevin back".
     */
    fun noteRead() = Vector3(0.30f, eye - 0.08f, -1.0f)
    /**
     * Where an answer is dropped: the chat's reply slot, or, while the first line of Jones's notes is chosen
     * ([Game.pickToNotes]), the drop box at the foot of the notes panel where it already stands (its 470 dp height,
     * the box's centre 47 dp up from the foot, a little in front of the panel as the reply slot is).
     */
    fun drop(): Vector3 {
        if (!Game.pickToNotes) return slot()
        val n = note(); val d = kotlin.math.sqrt(n.x * n.x + n.z * n.z)
        return Vector3(n.x - n.x / d * 0.015f, n.y - (470f * 0.5f - 47f) * mPerDp, n.z - n.z / d * 0.015f)
    }
    /** The menu button: fixed in the room, low on the left, outside the desks and boards. */
    fun menuButton() = Vector3(-0.75f, eye - 0.38f, -0.62f)
    /** The toolbelt tags, to the right of the chat. */
    fun tools() = Vector3(0.62f, eye + 0.22f, -1.05f)
    // 0.68 m out: in front of the globe's tilted orbit (0.22 m round its centre at 0.98, so it comes to 0.76), which
    // cut through the lower right card when they stood at 0.78 (14 December).
    fun optionHome(i: Int) = Vector3(if (i % 2 == 0) 0.06f else 0.42f, eye + if (i < 2) 0.13f else -0.15f, -0.68f)
    /** A label floats this far above its orb. */
    val LABEL_UP = Vector3(0f, 0.125f, 0f)
    /** The turn that makes a panel at [p] face the player. */
    fun facing(p: Vector3) = yawQuat(atan2(-p.x, -p.z))

    /** Half the width of the virtual room the circuits are drawn on, and its height. */
    const val ROOM_HALF = 1.9f
    const val ROOM_TALL = 2.5f
    /** A dragged answer is taken if released this close to the reply slot. */
    const val DROP_REACH = 0.16f
    /**
     * True if an answer at [p] is over the reply slot: near it, or held on the line from the eye to it (seen over it,
     * but nearer: the emulator's mouse carries an answer only in its own plane, 40 cm in front of the slot).
     */
    fun overDrop(p: Vector3): Boolean {
        val d = drop()
        if ((p - d).len() < DROP_REACH) return true
        val e = Vector3(0f, eye, 0f); val r = p - e; val rr = r.x * r.x + r.y * r.y + r.z * r.z
        if (rr < 1e-6f) return false
        val t = ((d.x - e.x) * r.x + (d.y - e.y) * r.y + (d.z - e.z) * r.z) / rr
        return t > 1f && (d - (e + r * t)).len() < DROP_REACH
    }
    const val OPTIONS = 4
}

private val CYAN = Color4(0.25f, 0.95f, 1f, 1f)
private val CYAN_HOT = Color4(0.75f, 1f, 1f, 1f)
private val RED = Color4(1f, 0.3f, 0.3f, 1f)
private val MAGENTA = Color4(0.9f, 0.25f, 1f, 1f)
private val MAGENTA_HOT = Color4(1f, 0.75f, 1f, 1f)

/**
 * The room Jones wakes in: the dark dome, circuits on four virtual walls around the player, the vector database's
 * globe ([Globe]), the answers that come out of it and the slot they are dropped into. All under [root].
 *
 * The circuits start on four virtual walls (a square room 3.8 m across); once the room scan finds the real walls
 * ([com.jamesashley.agentjones.platform.Walls]) [prepareWalls] and [applyWalls] redraw them there. The virtual room stays when the scan finds
 * nothing or is not allowed.
 */
class Room(private val root: Entity) {
    private lateinit var dome: Entity
    private lateinit var domeMat: UnlitMaterial
    private val traces = ArrayList<Entity>()
    private val lit = ArrayList<Entity>()
    private lateinit var litMat: UnlitMaterial
    private lateinit var traceMat: UnlitMaterial
    /** The lit signals as lines of light with current running along them (the Tube graph); null: flat [litMat]. */
    private var litTube: Params? = null
    /** How wide the lit signals are drawn: lines of light fade to their edges, so they are drawn wider. */
    @Volatile private var hotWidth = 0.009f
    /** The walls drawn now are the scanned ones. */
    var realWalls = false
        private set
    private lateinit var globe: Globe
    private val harness = Harness(root)
    /** Pulses running along the wall traces now and then. */
    private val sparks = WallSparks(root)
    /** Where the player is being shown (a side of the room), or null; the Harness flies there, or a light does. */
    var perch: Vector3? = null
    /** Chapter 6's survey (Probes) keeps the circuits cyan until its map reaches the walls. */
    var holdNeon = false
    private lateinit var beacon: Entity
    private lateinit var beaconMat: UnlitMaterial
    private var beaconGlow = 0f
    private var beaconAt = PARKED
    private val mara = Mara(root)
    private lateinit var sky: WordSky
    private val words = WordAtlas("globe") { com.jamesashley.agentjones.core.Queries.globe(it) }
    /** The walls' words: the same cells, painted with the scene's own words (two in three) and its neighbours'. */
    private val wallWords = WordAtlas("walls") { com.jamesashley.agentjones.core.Queries.walls(it) }
    // The sky's small filler words: one list, painted once per language (the key is always null).
    private val fillerWords = WordAtlas("filler", WordAtlas.Grid.FILLER) { com.jamesashley.agentjones.core.Filler.words }
    private var wordsKey: String? = null
    private var wordsKeyAt = 0f
    private lateinit var slot: Entity
    private lateinit var slotMat: UnlitMaterial
    private val orbs = ArrayList<Orb>()
    /** Which of the four places each answer takes: shuffled whenever answers come out, so the right one has no fixed spot. */
    private var seats = intArrayOf(0, 1, 2, 3)
    private var wasPicking = false

    var labels: List<Entity?> = emptyList()
    /** The answers as glass slabs riding over their orbs (the refresh); the label panels stand in until built. */
    private val answers by lazy { Slabs(root, "answer") }

    private var darkness = 0f
    private var tinted: Look? = null
    private var alarmed = false
    private var circuits = 0f
    private var time = 0f
    /** The scans that run over the room as the circuits come on. */
    private val scans by lazy { Scans(root) }
    /** A scan has started since the circuits were last off. */
    private var circuitsOffT = 100f
    private var scanning = false

    private class Orb(val entity: Entity, val material: UnlitMaterial, val index: Int) {
        var pos = PARKED
        var out = 0f
        var dragging = false
        var flash = 0f
        var taken = false
        /** When and where it was taken up, and the furthest it has been from there. */
        var grabNs = 0L
        var grabFrom = PARKED
        var far = 0f
    }

    fun build() {
        domeMat = UnlitMaterial.create(com.pico.spatial.core.ecs.resource.BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.0f, 0.004f, 0.012f, 1f))
            setOpacity(0f)
            setDepthWrite(false)
            setCullingMode(com.pico.spatial.core.ecs.resource.MaterialCullingMode.NONE)
        }
        // Hindsight: a 3 m dome drew on the emulator where an 8 m one did not; a negative sort bias draws it first.
        dome = ModelEntity(MeshResource.createSphere(2.8f), domeMat).place(Vector3(0f, Layout.eye, 0f))
        dome.components.set(SortAsUIElementComponent(-1000f))
        root.addChild(dome)

        traceMat = glow(CYAN, 0.22f)
        litMat = glow(CYAN_HOT, 0f)
        litTube = Shaders.params("Tube") { set("Color", CYAN_HOT); set("Gain", 0f); set("Pulse", 1f); set("Density", 1.6f); set("Speed", 0.35f) }
        if (litTube != null) hotWidth = 0.02f
        sparks.build()
        kotlinx.coroutines.runBlocking { applyWalls(prepareWalls(emptyList())) }

        words.want(Game.chinese)
        wallWords.want(Game.chinese)
        fillerWords.want(Game.chinese, null)
        sky = WordSky(root, wallWords, fillerWords, com.jamesashley.agentjones.core.Filler.words.size).also { it.build() }
        globe = Globe(root, words).also { it.build() }
        harness.build()
        beaconMat = glow(CYAN, 0f)
        beacon = ModelEntity(MeshResource.createSphere(0.03f), beaconMat).place(PARKED)
        beacon.components.set(SortAsUIElementComponent(-300f))
        root.addChild(beacon)
        mara.build()

        slotMat = glow(CYAN, 0.5f)
        slot = meshEntity("slot", slotMat) {
            // One rounded band (not four crossing strips, whose overlaps showed as bright, stepped corners).
            outline(Vector3(0f, 0f, 0f), Vector3(1f, 0f, 0f), Vector3(0f, 1f, 0f), 0.283f, 0.033f, 0.006f, 0.02f)
        }.place(PARKED)
        root.addChild(slot)

        val sphere = MeshResource.createSphere(0.02f)
        for (i in 0 until Layout.OPTIONS) {
            val m = glow(CYAN_HOT, 0.85f)
            val e = ModelEntity(sphere, m).place(PARKED)
            e.components.set(InteractableComponent())
            e.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3(0.11f, 0.11f, 0.11f))), physicsMaterial = PhysicsMaterialResource()))
            e.components.set(HoverEffectComponent())
            root.addChild(e)
            orbs += Orb(e, m, i)
        }
        Log.i(Game.TAG, "room built")
    }

    private fun virtualWall(wall: Int): WallSpan {
        val angle = -wall * (Math.PI / 2).toFloat()
        val n = Vector3(sin(angle), 0f, -cos(angle)) * -1f
        val base = Vector3(sin(angle) * -Layout.ROOM_HALF, 0f, -cos(angle) * Layout.ROOM_HALF)
        return WallSpan(base, UP.cross(n).normalized(), n, 2 * Layout.ROOM_HALF, Layout.ROOM_TALL)
    }

    /** Circuit meshes for a set of walls, filled in (off the main thread) but not yet made into entities. */
    class WallMeshes(val dim: List<MeshBuilder>, val hot: List<MeshBuilder>, val real: Boolean, val paths: List<List<Vector3>> = emptyList(),
                     val scan: MeshBuilder = MeshBuilder(), val tall: Float = Layout.ROOM_TALL, val spans: List<WallSpan> = emptyList())

    /** Lays out the circuits for [spans] (the virtual room if empty). Pure: safe on a background thread. */
    fun prepareWalls(spans: List<WallSpan>): WallMeshes {
        val use = spans.ifEmpty { (0 until 4).map(::virtualWall) }
        val rnd = Random(7)
        val dim = ArrayList<MeshBuilder>(); val hot = ArrayList<MeshBuilder>(); val paths = ArrayList<List<Vector3>>()
        for ((i, span) in use.withIndex()) {
            val (d, h, p) = circuitWall(span, i, rnd, use)
            dim += MeshBuilder().apply(d); hot += MeshBuilder().apply(h); paths += p
        }
        // The scan line: a line of light along the foot of every wall, with a wide soft band round it; [update] lifts it
        // up the walls when the circuits come on.
        val scan = MeshBuilder()
        for (span in use) {
            val hw = span.width / 2; val o = span.normal * 0.014f
            val a = span.base - span.along * hw + o; val b = span.base + span.along * hw + o
            scan.strip(a, b, 0.022f, span.normal)
            scan.strip(a, b, 0.16f, span.normal)
        }
        return WallMeshes(dim, hot, spans.isNotEmpty(), paths, scan, use.maxOf { it.height }, use)
    }

    /**
     * Swaps the drawn circuits for [m]. Main thread; [pause] runs between walls, so a frame loop can let one wall's
     * meshes be made per frame instead of stalling for all of them (13 walls took 450 ms on the emulator).
     */
    suspend fun applyWalls(m: WallMeshes, pause: suspend () -> Unit = {}) {
        val newTraces = ArrayList<Entity>(); val newLit = ArrayList<Entity>()
        for (i in m.dim.indices) {
            if (m.dim[i].isEmpty) continue
            newTraces += meshEntity("traces$i", traceMat, m.dim[i]).place(PARKED)
            val hot = m.hot[i].takeUnless { it.isEmpty } ?: MeshBuilder().apply { square(PARKED, 0.001f, Vector3(1f, 0f, 0f), UP) }
            newLit += meshEntity("lit$i", litTube?.material ?: litMat, hot).place(PARKED)
            pause()
        }
        scans.setRoom(m.spans, m.scan, m.tall)
        (traces + lit).forEach { runCatching { it.removeFromParent() } }
        traces.clear(); lit.clear(); traces += newTraces; lit += newLit
        // Drawn after the dome and before everything else, so the panels are never crossed by a trace.
        (traces + lit).forEach { it.components.set(SortAsUIElementComponent(-500f)); root.addChild(it) }
        realWalls = m.real
        sparks.setPaths(m.paths)
        Log.i(Game.TAG, "room: circuits on ${traces.size} ${if (m.real) "scanned" else "virtual"} walls")
    }

    /** The answer orb [entity] is, if it is one. */
    /** The answer orb a hand pinching at [p] would take, or null. */
    fun orbNear(p: Vector3, reach: Float): Int? =
        orbs.filter { !it.taken && it.pos.y > -50f && dist(it.pos, p) < reach }.minByOrNull { dist(it.pos, p) }?.index
    fun orbOf(entity: Entity?): Int? = entity?.let { e -> orbs.firstOrNull { it.entity.id == e.id }?.index }

    fun dragStart(i: Int) { orbs.getOrNull(i)?.let { it.dragging = true; it.grabNs = System.nanoTime(); it.grabFrom = it.pos; it.far = 0f } }

    fun dragBy(i: Int, delta: Vector3) {
        val o = orbs.getOrNull(i) ?: return
        o.pos = o.pos + delta
        o.far = maxOf(o.far, (o.pos - o.grabFrom).len())
    }

    /** The drag ended. True if the orb was let go over the reply slot, or was only tapped (a short pinch that hardly moved it). */
    fun dragEnd(i: Int): Boolean {
        val o = orbs.getOrNull(i) ?: return false
        o.dragging = false
        val over = Layout.overDrop(o.pos)
        val tap = o.far < Board.TAP_M && (System.nanoTime() - o.grabNs) / 1e9f < Board.TAP_S
        val d = Layout.drop()
        Log.i(Game.TAG, "drag: answer $i let go at (%.2f, %.2f, %.2f), slot (%.2f, %.2f, %.2f), over $over, tap $tap".format(o.pos.x, o.pos.y, o.pos.z, d.x, d.y, d.z))
        return over || tap
    }

    /** The answer was taken: it flies into the slot. */
    fun taken(i: Int) { orbs.getOrNull(i)?.taken = true }

    /** The answer was refused: it flashes and goes home. */
    fun refused(i: Int) { orbs.getOrNull(i)?.flash = 1f }

    /**
     * One frame. [title] the title is up; [blackout] a session has ended; [options] how many answers the open pick has
     * (0 when none is open); [harnessHere] the Harness figure is up, [harnessLevel] how loud it is speaking (0..1).
     */
    fun update(dt: Float, look: Look, title: Boolean, blackout: Boolean, options: Int, harnessHere: Boolean, harnessLevel: Float,
               maraHere: Boolean = false, maraLevel: Float = 0f, credits: Boolean = false, alarm: Float = 0f, outsideDark: Float? = null) {
        @Suppress("NAME_SHADOWING") val look = if (look == Look.NETWORK && holdNeon) Look.CIRCUITS else look
        time += dt
        // In the credits the Harness loops slowly round the rolling names, a little in front of them, pulsing.
        harness.perch = when {
            credits -> {
                val a = time * (2f * Math.PI.toFloat() / 26f)
                Layout.credits() + Vector3(0.5f * kotlin.math.cos(a), 0.4f * sin(a), 0.15f)
            }
            harnessHere -> perch
            else -> null
        }
        harness.update(dt, credits || (harnessHere && !title && !blackout), if (credits) 0.12f + 0.1f * sin(time * 2.3f) else harnessLevel, leftOnly = maraHere)
        // Without the Harness, a light goes where the player should look.
        val light = perch?.takeIf { !harnessHere && !blackout }
        beaconGlow = (beaconGlow + dt * (if (light != null) 3f else -3f)).coerceIn(0f, 1f)
        light?.let { beaconAt = if (beaconAt.y < -50f) it else lerp(beaconAt, it, (dt * 4f).coerceAtMost(1f)) }
        if (beaconGlow > 0f) {
            beacon.move(beaconAt, null, 1f + 0.25f * sin(time * 5f))
            beaconMat.setOpacity(beaconGlow * (0.7f + 0.3f * sin(time * 5f)))
        } else { beacon.move(PARKED); beaconAt = PARKED }
        mara.update(dt, maraHere && !title && !blackout, maraLevel)
        val wantDark = when {
            blackout -> 1f
            // The credits dim the room like a cinema, and the circuits come back on every wall.
            credits -> 0.82f
            title -> 0.75f
            // "Outside" sets its own: dark for the picture and the lifted cloud, thin once it has landed on the room.
            // (Also the holodeck, chapter 5's end: a place of its own, the real room gone entirely.)
            outsideDark != null -> outsideDark
            look == Look.DARK -> 0.97f
            // The prop worlds and the network are places of their own: the real room goes away entirely.
            look == Look.FACTORY || look == Look.LIBRARY || look == Look.NOIR || look == Look.NETWORK -> 1f
            look == Look.DESK -> 0.9f
            look == Look.LIT -> 0f
            else -> 0.95f
        }
        if (look != tinted) {
            tinted = look
            domeMat.setBaseColor(when (look) {
                Look.LIBRARY -> Color4(0.035f, 0.03f, 0.028f, 1f)
                Look.NOIR -> Color4(0.012f, 0.012f, 0.012f, 1f)
                Look.NETWORK -> Color4(0.006f, 0f, 0.014f, 1f)
                else -> Color4(0.0f, 0.004f, 0.012f, 1f)
            })
            val neon = look == Look.NETWORK
            traceMat.setBaseColor(if (neon) MAGENTA else CYAN)
            litMat.setBaseColor(if (neon) MAGENTA_HOT else CYAN_HOT)
            litTube?.set("Color", if (neon) MAGENTA_HOT else CYAN_HOT)
        }
        // An alarm floods the dark red in pulses and turns the circuits red; once it fades the look's colours return.
        if (alarm > 0.001f) {
            alarmed = true
            domeMat.setBaseColor(Color4(0.006f + 0.28f * alarm, 0f, 0.014f * (1f - alarm), 1f))
            traceMat.setBaseColor(mix(if (look == Look.NETWORK) MAGENTA else CYAN, RED, alarm))
            litMat.setBaseColor(mix(if (look == Look.NETWORK) MAGENTA_HOT else CYAN_HOT, RED, alarm))
            litTube?.set("Color", mix(if (look == Look.NETWORK) MAGENTA_HOT else CYAN_HOT, RED, alarm))
        } else if (alarmed) { alarmed = false; tinted = null }
        darkness = ease(darkness, wantDark, dt, if (wantDark > darkness) 0.25f else 1.2f)
        domeMat.setOpacity(darkness)

        // Half strength while the database is up, so the words lead.
        val wantCircuits = when {
            credits -> 1f
            blackout || title -> 0f
            look == Look.DARK || look == Look.LIBRARY || look == Look.NOIR || look == Look.LIT -> 0f
            look == Look.WINDOW || look == Look.LIFTED || look == Look.OUTSIDE -> 0f
            look == Look.CLOUD -> 0.45f
            look == Look.DESK || look == Look.FACTORY -> 0.3f
            look == Look.NETWORK -> 0.5f
            else -> 1f
        }
        // Coming on from dark, the circuits are scanned in: a line of light runs up every wall as they appear.
        // Never the same scan twice (owner, 17 Dec): see [Scans].
        // Not after a short break (chapter 4 goes back and forth between the library and the database: the scan each
        // time made the switch jumpy, owner 17 Dec); only once they have been off for a while.
        circuitsOffT = if (circuits < 0.02f) circuitsOffT + dt else 0f
        if (circuits < 0.02f && wantCircuits >= 0.25f && !scanning && circuitsOffT > 6f) { scanning = true; scans.start() }
        if (circuits >= 0.02f) scanning = false
        scans.update(dt)
        circuits = if (wantCircuits < circuits) ease(circuits, wantCircuits, dt, if (blackout) 0.15f else 0.5f) else ease(circuits, wantCircuits, dt, 1.4f)
        val wallsOn = circuits > 0.01f
        for (i in traces.indices) {
            val at = if (wallsOn) Vector3(0f, 0f, 0f) else PARKED
            traces[i].move(at); lit[i].move(at)
            traces[i].fade(circuits * flicker(i))
        }
        litMat.setOpacity(circuits * (0.15f + 0.55f * (0.5f + 0.5f * sin(time * 1.7f))))
        litTube?.set("Gain", circuits * (0.45f + 0.35f * (0.5f + 0.5f * sin(time * 1.7f))), 0.01f)
        sparks.update(dt, circuits, look == Look.NETWORK, busy = credits)

        val picking = options > 0 && !blackout
        if (picking && !wasPicking) {
            seats = (0..3).shuffled().toIntArray()
            Log.i(Game.TAG, "pick: answers at places ${seats.take(options).joinToString()}")
        }
        wasPicking = picking
        val emerging = orbs.any { it.index < options && !it.taken && it.out < 1f }
        val database = !blackout && !title && look == Look.CLOUD
        // The words are those of the question that is coming. Painted ahead of it; if the database is up when the
        // question changes (the last answer has just gone out), the change waits until it has had time to fade.
        val nextKey = Game.director?.nextPickId
        if (nextKey != null && nextKey != wordsKey) { wordsKey = nextKey; wordsKeyAt = time }
        val settle = !database || time - wordsKeyAt > 2.5f
        if (settle) { words.want(Game.chinese, wordsKey); wallWords.want(Game.chinese, wordsKey) }
        else { words.want(Game.chinese); wallWords.want(Game.chinese) }
        fillerWords.want(Game.chinese, null)
        globe.update(dt, database, picking, emerging)
        sky.update(dt, database)
        // The notes are narrower than the chat: the slot's ring narrows to their drop box while a note line is chosen.
        slot.move(if (picking) Layout.drop() else PARKED, Layout.facing(Layout.drop()))
        slot.components[com.pico.spatial.core.ecs.TransformComponent::class.java]?.setScaleVector(Vector3(if (Game.pickToNotes) 0.8f else 1f, 1f, 1f))
        val near = orbs.any { it.dragging && Layout.overDrop(it.pos) }
        Game.dropNear = picking && near
        slotMat.setBaseColor(if (near) CYAN_HOT else CYAN)
        slotMat.setOpacity(if (near) 1f else 0.35f + 0.25f * sin(time * 3f))

        for (o in orbs) {
            val active = picking && o.index < options && !o.taken
            if (!picking) { o.taken = false; o.out = 0f; o.dragging = false }
            if (o.taken) {
                o.pos = lerp(o.pos, Layout.drop(), (dt * 8f).coerceAtMost(1f))
                if ((o.pos - Layout.drop()).len() < 0.01f) o.out = 0f
            } else if (active) {
                if (globe.aligned || o.out > 0f) o.out = (o.out + dt / 0.7f).coerceAtMost(1f)
                if (!o.dragging) {
                    val home = Layout.optionHome(seats.getOrElse(o.index) { o.index })
                    o.pos = if (o.out < 1f) lerp(globe.front(), home, smooth(o.out)) else lerp(o.pos, home, (dt * 6f).coerceAtMost(1f))
                }
            }
            o.flash = (o.flash - dt * 1.5f).coerceAtLeast(0f)
            o.material.setBaseColor(if (o.flash > 0f) RED else if (o.dragging) CYAN else CYAN_HOT)
            val shown = o.out > 0f && (active || o.taken)
            o.entity.move(if (shown) o.pos else PARKED, null, 0.4f + 0.6f * smooth(o.out))
            val at = o.pos + Layout.LABEL_UP
            if (answers.ready(o.index)) {
                // The answer's slab: out of the globe with its orb, lit green over the port, and as it is taken it
                // follows the orb into the port, shrinking into the chat.
                labels.getOrNull(o.index)?.move(PARKED)
                val into = if (o.taken) ((o.pos - Layout.drop()).len() / 0.25f).coerceIn(0f, 1f) else 1f
                val on = (active && o.out > 0.3f) || (o.taken && into > 0.05f)
                val look = when {
                    o.flash > 0f -> Slabs.Look(hot = o.flash, edge = Slabs.CORAL, scale = smooth(o.out))
                    o.dragging && near -> Slabs.Look(hot = 1f, edge = Slabs.GREEN, scale = 1.08f)
                    o.dragging -> Slabs.Look(hot = 0.55f, scale = 1f)
                    o.taken -> Slabs.Look(hot = 1f, edge = Slabs.GREEN, scale = 0.2f + 0.8f * into)
                    else -> Slabs.Look(hot = 0.15f, scale = 0.3f + 0.7f * smooth(((o.out - 0.3f) / 0.7f).coerceIn(0f, 1f)))
                }
                answers.put(o.index, if (on) at else PARKED, Layout.facing(at), look)
            } else labels.getOrNull(o.index)?.let { label ->
                label.move(if (active && o.out > 0.6f) at else PARKED, Layout.facing(at))
            }
        }
        // The answers' text, painted when a pick opens (and again if the language changes).
        val pick = Game.pick
        if (picking && pick != null) {
            val zh = Game.chinese
            answers.show("${pick.id}-$zh", pick.options.map { op ->
                val len = op.line.text(zh).length * (if (zh) 2 else 1)
                TextPlate.Card(op.line.text(zh), 0.18f, 0.075f + 0.05f * ((len - 40) / 100f).coerceIn(0f, 1f), chinese = zh)
            }, listOf(TextPlate.Page.PLAIN))
            answers.update()
        } else if (!picking && orbs.none { it.taken }) {
            // Hidden, not cleared: a pick that comes back after a rebuke keeps its painted text (a repaint leaks a texture).
            for (i in 0 until Layout.OPTIONS) answers.hide(i)
        }
    }

    /** True if wall [w] stands between [eye] and [p] (a point on some other wall). */
    private fun hides(w: WallSpan, eye: Vector3, p: Vector3): Boolean {
        val d = p - eye
        val n = w.normal
        val den = d.x * n.x + d.y * n.y + d.z * n.z
        if (kotlin.math.abs(den) < 1e-5f) return false
        val o = w.base - eye
        val t = (o.x * n.x + o.y * n.y + o.z * n.z) / den
        if (t <= 0.02f || t >= 0.97f) return false
        val h = eye + d * t - w.base
        val u = h.x * w.along.x + h.z * w.along.z
        return kotlin.math.abs(u) <= w.width / 2 && h.y >= 0f && h.y <= w.height
    }

    private fun flicker(wall: Int): Float {
        // Now and then a wall stutters, like a bad contact.
        val t = time * 0.9f + wall * 2.3f
        return if (sin(t * 3.1f) > 0.97f) 0.4f else 1f
    }

    private fun ease(now: Float, target: Float, dt: Float, tau: Float): Float {
        val next = target + (now - target) * exp(-dt / tau)
        return if (kotlin.math.abs(next - target) < 0.002f) target else next
    }

    private fun smooth(t: Float) = t * t * (3 - 2 * t)

    /**
     * The traces for [span] (the [wall]th), as two builders: the dim board and the lit signals. Random walks on a 5 cm
     * grid, turning at right angles or 45 degrees, each ending in a pad; as many walks as the wall's area calls for,
     * and a faint frame round its edge, so a scanned wall reads as the real one.
     */
    private fun circuitWall(span: WallSpan, wall: Int, rnd: Random, all: List<WallSpan>): Triple<(MeshBuilder) -> Unit, (MeshBuilder) -> Unit, List<List<Vector3>>> {
        val n = span.normal
        val along = span.along
        val g = 0.05f
        val cols = ((span.width / g).toInt() - 2).coerceAtLeast(4)
        val rows = ((span.height / g).toInt() - 3).coerceAtLeast(4)
        fun at(c: Int, r: Int) = span.base + along * ((c - cols / 2) * g) + UP * (0.1f + r * g) + n * 0.01f
        val walks = (70f * span.width * span.height / (2 * Layout.ROOM_HALF * Layout.ROOM_TALL)).toInt().coerceIn(12, 140)
        val used = HashSet<Int>()
        // Cells another wall hides from the eye are taken up front, so no trace runs through them: with the dome dark
        // and the traces drawn over it, a wall in the next room would otherwise shine through this one.
        val eyeAt = Vector3(0f, Layout.eye, 0f)
        val others = all.filter { it !== span }
        fun seen(p: Vector3) = others.none { hides(it, eyeAt, p) }
        var hidden = 0
        if (others.isNotEmpty()) for (c in 0 until cols) for (r in 0 until rows) if (!seen(at(c, r))) { used.add(c * 1000 + r); hidden++ }
        if (hidden == cols * rows) return Triple({ _ -> }, { _ -> }, emptyList())
        val paths = ArrayList<List<Pair<Int, Int>>>()
        val dirs = listOf(0 to 1, 1 to 0, -1 to 0, 1 to 1, -1 to 1, 0 to -1)
        repeat(walks) {
            var c = rnd.nextInt(cols); var r = rnd.nextInt(rows)
            if (!used.add(c * 1000 + r)) return@repeat
            val path = arrayListOf(c to r)
            var d = dirs[rnd.nextInt(dirs.size)]
            for (step in 0 until 6 + rnd.nextInt(14)) {
                if (rnd.nextFloat() < 0.35f) d = dirs[rnd.nextInt(dirs.size)]
                val len = 1 + rnd.nextInt(4)
                var moved = false
                for (k in 0 until len) {
                    val nc = c + d.first; val nr = r + d.second
                    if (nc !in 0 until cols || nr !in 0 until rows || !used.add(nc * 1000 + nr)) break
                    c = nc; r = nr; moved = true
                }
                if (moved) path += c to r
            }
            if (path.size > 2) paths += path
        }
        fun draw(b: MeshBuilder, subset: List<List<Pair<Int, Int>>>, width: Float) {
            for (p in subset) {
                // u runs on round the corners, so the current in a line of light flows down the whole path.
                var u = 0f
                for (k in 0 until p.size - 1) {
                    val a = at(p[k].first, p[k].second); val e = at(p[k + 1].first, p[k + 1].second)
                    b.strip(a, e, width, n, u0 = u); u += (e - a).len()
                }
                b.square(at(p.first().first, p.first().second), 0.022f, along, UP)
                b.square(at(p.last().first, p.last().second), 0.03f, along, UP)
            }
        }
        fun frame(b: MeshBuilder) {
            val hw = span.width / 2; val o = n * 0.008f
            val a = span.base - along * hw + o; val bb = span.base + along * hw + o
            val top = UP * span.height
            // In 10 cm pieces, each drawn only where it can be seen.
            for ((p, q) in listOf(a to bb, a + top to bb + top, a to a + top, bb to bb + top)) {
                val k = ((q - p).len() / 0.1f).toInt().coerceAtLeast(1)
                for (j in 0 until k) {
                    val u = p + (q - p) * (j.toFloat() / k); val v = p + (q - p) * ((j + 1f) / k)
                    if (seen(lerp(u, v, 0.5f))) b.strip(u, v, 0.004f, n)
                }
            }
        }
        val hot = paths.filterIndexed { i, _ -> i % 4 == wall % 4 }
        // The traces as points too, for the pulses that run along them (WallSparks), just off the wall.
        val lines = paths.map { p -> p.map { (c, r) -> at(c, r) + n * 0.004f } }
        return Triple({ b -> draw(b, paths, 0.007f); frame(b) }, { b -> draw(b, hot, hotWidth) }, lines)
    }
}

private fun mix(a: Color4, b: Color4, k: Float) = Color4(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k, 1f)

