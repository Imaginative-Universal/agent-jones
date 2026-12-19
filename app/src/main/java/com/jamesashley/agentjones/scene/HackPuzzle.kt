package com.jamesashley.agentjones.scene

import android.graphics.Typeface
import android.util.Log
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.core.Lexicon
import com.jamesashley.agentjones.core.Move
import com.jamesashley.agentjones.core.Play
import com.jamesashley.agentjones.core.Puzzle
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private val P_CYAN = Color4(0.35f, 0.95f, 1f, 1f)
private val P_ICE = Color4(0.85f, 0.97f, 1f, 1f)
private val P_GREEN = Color4(0.45f, 1f, 0.7f, 1f)
private val P_RED = Color4(1f, 0.3f, 0.35f, 1f)
private val P_AMBER = Color4(1f, 0.72f, 0.3f, 1f)
/** The ghosts: their own colour, so a false trail is never taken for the route (green), the trace (red) or a relay (amber). */
private val P_GHOST = Color4(0.80f, 0.58f, 1f, 1f)
/** The password's locked letters: neon green, a near-white core and a saturated halo. */
private val NEON_CORE = Color4(0.78f, 1f, 0.62f, 1f)
private val NEON_HALO = Color4(0.22f, 1f, 0.08f, 1f)

/**
 * The hack's puzzles in the room (chapter 6, [Puzzle]): glass rings round a core, a wall of doors three deep, and a
 * holographic globe turned by hand. Whatever the job is, it stands under the console, in reach; it reads its state
 * from [Game.hackPlay] every frame and sends the player's moves to [Game.hackMove].
 *
 * Built when its kind of puzzle comes up and taken down when the hack ends or another kind comes up; the globe is kept
 * from the route job to the decoy job. Lines are rods of [glow]; the globe's far side is hidden by a dark body that
 * writes depth (as [Globe]).
 */
/** The honeypot doors: each one's size, and the step between them in the row. */
private const val DOOR_W = 0.115f
private const val DOOR_H = 0.075f
private const val DOOR_STEP = 0.135f
private const val TILT0 = 0.35f

class HackPuzzle(private val root: Entity, private val assets: android.content.res.AssetManager) {
    private sealed interface Target {
        data class Ring(val ring: Int, val notch: Int) : Target
        data object Core : Target
        data class Door(val door: Int) : Target
        data class Spot(val id: String) : Target
        /** A place's marker on the light table: always tappable, nothing hides it (owner, 18 Dec). */
        data class TableSpot(val id: String) : Target
        data object Body : Target
        /** The light table's SEND GHOSTS button. */
        data object Ghosts : Target
        /** A letter of the password (the brute force). */
        data class Letter(val pos: Int) : Target
    }

    private var holder: Entity? = null
    private var mode: Class<*>? = null
    private val owned = ArrayList<MeshResource>()
    private val targets = HashMap<Any, Target>()
    private var time = 0f
    private var seenMoves = -1

    // Rings
    private val ringE = ArrayList<Entity>()
    private val ringMat = ArrayList<UnlitMaterial>()
    private val ringShown = ArrayList<Float>()
    private var coreMat: UnlitMaterial? = null
    private var slotMat: UnlitMaterial? = null

    // Doors
    private class DoorView(val fill: UnlitMaterial, val edge: UnlitMaterial, val at: Vector3, var label: Entity? = null, var labelOf: Int = -1, var labelMat: UnlitMaterial? = null)
    private val doors = ArrayList<DoorView>()

    // Globe
    private var pivot: Entity? = null
    private var yaw = 0f
    private var yawTo = 0f
    /** The globe's tilt toward the player: dragged up and down as well as round (owner, 18 Dec: far north and south
     *  were out of reach), and turned to the latitude of the place the route reaches. */
    private var tilt = TILT0
    private var tiltTo = TILT0
    /** The place looked at last (the globe's preview line): a tap on the globe's body, or on a pin too near its edge, goes there. */
    private var lookedLast: String? = null
    private val spots = LinkedHashMap<String, Pair<Entity, UnlitMaterial>>()
    private var places: Map<String, com.jamesashley.agentjones.core.Place> = emptyMap()
    private var chainE: Entity? = null
    private var chainMesh: MeshResource? = null
    private var chainKey = ""
    private var previewE: Entity? = null
    private var previewMesh: MeshResource? = null
    private var previewKey = ""
    private var traceE: Entity? = null
    private var trailE: Entity? = null
    private var watchMat: UnlitMaterial? = null
    // The terrain table under the globe (see [buildTable]).
    private var tablePv: Entity? = null
    private var tableT = 0f
    private var tableChainE: Entity? = null
    private var tableChainMesh: MeshResource? = null
    private var tableTraceE: Entity? = null
    /** One material for every rebuild of the table's route (a new one each time piled up closed materials in [tableMats]: a crash). */
    private var tableChainMat: UnlitMaterial? = null
    private val tableMats = ArrayList<Pair<UnlitMaterial, Float>>()
    /** Each place's marker on the table: its own material, toned with the globe pin's state every frame. */
    private val tableMarks = HashMap<String, UnlitMaterial>()
    private var tableNamesMat: UnlitMaterial? = null
    private var tableSheenE: Entity? = null
    private var tableSheenMat: UnlitMaterial? = null

    // The table's side sections (see [buildPanels]).
    private var tableK = 0f
    private class RelayRow(val id: String, val fill: Entity, val fillMat: UnlitMaterial, val mark: UnlitMaterial)
    private val relayRows = ArrayList<RelayRow>()
    private var sweepE: Entity? = null
    private val blips = ArrayList<Pair<UnlitMaterial, Float>>()
    private val etaSegs = ArrayList<List<Entity>>()
    private val etaAt = ArrayList<Vector3>()
    private var etaMat: UnlitMaterial? = null
    private var etaDot: Entity? = null
    private var etaFrozen = -1f
    private var buttonFill: UnlitMaterial? = null
    private var buttonEdge: UnlitMaterial? = null
    /** The press's confirmation: a frame that ripples out from the button, and when it began (-1: not yet). */
    private var rippleE: Entity? = null
    private var rippleMat: UnlitMaterial? = null
    private var rippleAt = Vector3(0f, 0f, 0f)
    private var pressT = -1f
    private var ghostsOutE: Entity? = null
    private val lampMats = ArrayList<UnlitMaterial>()
    private val meterBars = ArrayList<Entity>()
    private var meterMat: UnlitMaterial? = null
    private val panelMats = ArrayList<Pair<UnlitMaterial, Float>>()

    // The password (the brute force)
    private class LetterView(val at: Vector3, val shapes: Map<Char, Entity>, val lit: UnlitMaterial, val halo: UnlitMaterial, val bracket: UnlitMaterial,
                             var shown: Char = ' ', var next: Float = 0f, var lockedAt: Float = -1f) {
        val chars = shapes.keys.toList()
    }
    /** The password's pane and its edge, with the opacity each fades in to. */
    private val panes = ArrayList<Pair<UnlitMaterial, Float>>()
    private val letters = ArrayList<LetterView>()
    private var tapLabel: Entity? = null
    private var tapLabelMat: UnlitMaterial? = null
    private val spin = kotlin.random.Random(System.nanoTime())
    /** Pieces built one a frame after their puzzle opens (the password's letters took 0.9 s in one go). */
    private val later = ArrayDeque<() -> Unit>()
    private var bruteQueued = false
    private var haloE: Entity? = null
    private var slabE: Entity? = null

    // Drags
    private var dragging: Target? = null
    private var grab = Vector3(0f, 0f, 0f)
    private var grabAngle = 0f
    private var turned = 0f
    private var dragMovedAt = 0L

    /** Labels: place names, the door counts 0 to 8, and the two door names. */
    private val words = WordAtlas("hack", WordAtlas.Grid(1024, 512, 4, 64)) { _ -> labelWords() }
    private val textMats = ArrayList<UnlitMaterial>()
    private var wordsReady = false
    private var wordsTex: com.pico.spatial.core.ecs.resource.TextureResource? = null

    init {
        words.onTexture { tex -> wordsTex = tex; textMats.forEach { runCatching { it.setBaseColorTexture(tex) } }; wordsReady = true }
    }

    private fun labelWords(): List<Lexicon.Word> {
        val names = routePuzzle()?.places?.map { Lexicon.Word(it.name.en, it.name.zh) } ?: emptyList()
        // Each door's traffic, as a scout reads it (the honeypot doors: owner, 17 Dec).
        val traffic = doorPuzzle()?.traffic?.map { (i, o) -> Lexicon.Word("IN $i · OUT $o", "进 $i · 出 $o") } ?: emptyList()
        return names + traffic + listOf(Lexicon.Word("ADMIN KEY", "管理员钥匙"), Lexicon.Word("GUEST", "访客")) + EXTRA
    }
    /** The table's and the password's own words, after [guestWord]. */
    private val EXTRA = listOf(
        Lexicon.Word("RELAYS", "中继"), Lexicon.Word("TRACE ETA", "追踪到达"), Lexicon.Word("SEND GHOSTS", "放出幽灵"),
        Lexicon.Word("GHOSTS OUT", "幽灵已放出"), Lexicon.Word("TAP TO LOCK", "点击锁定"), Lexicon.Word("guest@eval-api · PASSWORD", "guest@eval-api · 密码"),
        Lexicon.Word("SIGNAL", "信号"))
    private fun extraWord(k: Int) = guestWord() + 1 + k
    private fun placeWord(id: String) = routePuzzle()?.places?.indexOfFirst { it.id == id } ?: -1
    private fun doorPuzzle(): Puzzle.Lattice? = Game.hack?.stages?.firstNotNullOfOrNull { it.puzzle as? Puzzle.Lattice }
    private fun routePuzzle(): Puzzle.Route? = Game.hack?.stages?.firstNotNullOfOrNull { it.puzzle as? Puzzle.Route }
    private fun trafficWord(door: Int) = (routePuzzle()?.places?.size ?: 0) + door
    private fun keyWord() = trafficWord(doorPuzzle()?.size ?: 0)
    private fun guestWord() = keyWord() + 1

    private fun textMat(color: Color4): UnlitMaterial = glow(color, 1f).apply { setApplyToneMapping(false); wordsTex?.let { t -> runCatching { setBaseColorTexture(t) } } }
        .also { textMats += it; if (!wordsReady) it.setOpacity(0f) }

    private fun tappable(e: Entity, size: Vector3, t: Target) {
        e.components.set(InteractableComponent())
        e.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(size)), physicsMaterial = PhysicsMaterialResource()))
        targets[e.id] = t
    }

    private fun sorted(e: Entity, order: Float): Entity = e.also { it.components.set(SortAsUIElementComponent(order)) }

    /**
     * What was taken down, let go two seconds later: the puzzle's entities parked (removing them closes their
     * materials), then removed, and its meshes closed. Removed in the same frame, the engine still ran that frame's
     * setOpacity calls on the closed materials afterwards and the app crashed ("closed UnlitMaterial"): on the headset,
     * when the route was caught and the hack hid for the restart line (owner, 18 Dec).
     */
    private val dying = ArrayList<Pair<Long, () -> Unit>>()

    private fun closeDying(all: Boolean = false) {
        if (dying.isEmpty()) return
        val now = System.nanoTime()
        val it = dying.iterator()
        while (it.hasNext()) { val (at, r) = it.next(); if (all || now - at > 2_000_000_000L) { runCatching { r() }; it.remove() } }
    }

    /** An entity and its mesh replaced: parked now, removed and closed later (see [dying]). */
    private fun retire(e: Entity?, m: MeshResource?) {
        val now = System.nanoTime()
        e?.let { it.move(PARKED); dying += now to { it.removeFromParent() } }
        m?.let { dying += now to { it.close() } }
    }

    private fun takeDown() {
        val now = System.nanoTime()
        holder?.let { h -> h.move(PARKED); dying += now to { h.removeFromParent() } }
        for (m in owned.toList()) dying += now to { m.close() }
        listOfNotNull(chainMesh, previewMesh, tableChainMesh).forEach { m -> dying += now to { m.close() } }
        tablePv = null; tableChainE = null; tableChainMesh = null; tableTraceE = null; tableChainMat = null; tableMats.clear(); tableT = 0f
        tableMarks.clear(); tableNamesMat = null; tableSheenE = null; tableSheenMat = null
        owned.clear(); targets.clear(); ringE.clear(); ringMat.clear(); ringShown.clear(); doors.clear(); spots.clear(); textMats.clear()
        holder = null; mode = null; pivot = null; chainE = null; chainMesh = null; chainKey = ""; previewE = null; previewMesh = null; previewKey = ""
        traceE = null; trailE = null; coreMat = null; slotMat = null; watchMat = null; dragging = null; labelMeshes.clear()
        tableK = 0f; relayRows.clear(); sweepE = null; blips.clear(); etaSegs.clear(); etaAt.clear(); etaMat = null; etaDot = null; etaFrozen = -1f
        buttonFill = null; buttonEdge = null; rippleE = null; rippleMat = null; pressT = -1f; ghostsOutE = null; lampMats.clear(); ghostViews.clear(); burstE = null; tableBurstE = null; burstMats.clear(); ghostT0 = -1f; ghostFrom = null; meterBars.clear(); meterMat = null; panelMats.clear()
        letters.clear(); panes.clear(); tapLabel = null; tapLabelMat = null; later.clear(); bruteQueued = false; haloE = null; slabE = null
    }

    private fun mesh(name: String, b: MeshBuilder.() -> Unit): MeshResource = MeshBuilder().apply(b).build(name).also { owned += it }

    /** One frame. [up]: the hack is showing. */
    private var dtLast = 0f

    fun update(dt: Float, up: Boolean) {
        dtLast = dt
        closeDying()
        val play = Game.hackPlay
        if (!up || Game.hack == null || play == null) { if (holder != null) { takeDown(); Log.i(Game.TAG, "hack puzzle: taken down") }; return }
        time += dt
        // The globe serves both the route and the decoys.
        // The globe and its table serve the route, the trace and the password (the table's countdown runs on through it).
        val kind: Class<*> = when (play.puzzle) { is Puzzle.Route, is Puzzle.Decoys, is Puzzle.Ghosts, is Puzzle.Brute -> Puzzle.Route::class.java; else -> play.puzzle.javaClass }
        if (kind != mode) {
            takeDown()
            val h = Entity().place(Vector3(0f, 0f, 0f)); root.addChild(h); holder = h; mode = kind
            val t0 = System.nanoTime()
            runCatching {
                when (play.puzzle) {
                    is Puzzle.Rings -> buildRings(play.puzzle as Puzzle.Rings)
                    is Puzzle.Lattice -> buildDoors(play.puzzle as Puzzle.Lattice)
                    else -> buildGlobe()
                }
            }.onFailure { Log.w(Game.TAG, "hack puzzle: did not build", it) }
            if (!wordsReady) textMats.forEach { it.setOpacity(0f) }
            Log.i(Game.TAG, "hack puzzle: built ${kind.simpleName} in ${(System.nanoTime() - t0) / 1_000_000} ms")
        }
        later.removeFirstOrNull()?.let { job -> val t1 = System.nanoTime(); runCatching { job() }.onFailure { Log.w(Game.TAG, "hack puzzle: a later piece did not build", it) }
            val ms = (System.nanoTime() - t1) / 1_000_000; if (ms > 20) Log.i(Game.TAG, "hack puzzle: later piece in $ms ms") }
        (play.puzzle as? Puzzle.Brute)?.let { if (letters.isEmpty() && !bruteQueued) { bruteQueued = true; buildBrute(it) } }
        words.want(Game.chinese)
        glyphs.want(false)
        // The globe's fixed meshes are made ahead, one piece a frame while an earlier job's sub-agent works, so the
        // route job does not open with a 300 ms stall (emulator, 17 Dec).
        if (kind != Puzzle.Route::class.java && Game.hackWorking) prebuildGlobe()
        // Dimmed while the sub-agent works.
        val dim = if (Game.hackWorking) 0.45f else 1f
        when (val p = play.puzzle) {
            is Puzzle.Rings -> syncRings(play, p, dt, dim)
            is Puzzle.Lattice -> syncDoors(play, p, dim)
            is Puzzle.Route, is Puzzle.Decoys, is Puzzle.Ghosts -> syncGlobe(play, dt, dim)
            is Puzzle.Brute -> { syncGlobe(play, dt, dim); syncBrute(play, p, dim) }
        }
    }

    // ---------------------------------------------------------------- rings

    private fun ringsCentre() = Vector3(0f, Layout.eye - 0.14f, -0.85f)
    private fun ringR(i: Int) = 0.05f + 0.03f * i
    private val notchRad = (2 * PI / 12).toFloat()

    private fun buildRings(p: Puzzle.Rings) {
        val h = holder!!
        val c = ringsCentre()
        val gapHalf = notchRad * 0.42f
        for (i in p.start.indices) {
            val r = ringR(i)
            val m = mesh("hackRing$i") {
                val seg = 48
                val a0 = gapHalf; val a1 = (2 * PI).toFloat() - gapHalf
                for (k in 0 until seg) {
                    val u0 = a0 + (a1 - a0) * k / seg; val u1 = a0 + (a1 - a0) * (k + 1) / seg
                    rod(Vector3(r * sin(u0), r * cos(u0), 0f), Vector3(r * sin(u1), r * cos(u1), 0f), 0.0045f)
                }
                // Notches outward, and the lips of the gap.
                for (k in 1 until 12) { val u = k * notchRad; rod(Vector3(r * sin(u), r * cos(u), 0f), Vector3((r + 0.007f) * sin(u), (r + 0.007f) * cos(u), 0f), 0.002f) }
                for (s in listOf(-1f, 1f)) { val u = s * gapHalf; rod(Vector3((r - 0.008f) * sin(u), (r - 0.008f) * cos(u), 0f), Vector3((r + 0.008f) * sin(u), (r + 0.008f) * cos(u), 0f), 0.003f) }
            }
            val mat = glow(P_CYAN, 0.85f)
            val e = sorted(ModelEntity(m, mat), -300f).place(c)
            h.addChild(e)
            for (k in 0 until 12) {
                val u = k * notchRad
                val box = Entity().place(Vector3(r * sin(u), r * cos(u), 0f))
                tappable(box, Vector3(0.03f, 0.03f, 0.03f), Target.Ring(i, k))
                e.addChild(box)
            }
            ringE += e; ringMat += mat; ringShown += p.start[i].toFloat()
        }
        val core = ModelEntity(MeshResource.createSphere(0.022f).also { owned += it }, glow(P_ICE, 0.7f).also { coreMat = it }).place(c)
        tappable(core, Vector3(0.05f, 0.05f, 0.05f), Target.Core)
        h.addChild(sorted(core, -300f))
        // The reading slot: a line from the core up through every gap, bright once they all line up.
        val slot = mesh("hackSlot") { rod(Vector3(0f, 0.03f, 0f), Vector3(0f, ringR(p.start.size - 1) + 0.03f, 0f), 0.003f) }
        h.addChild(sorted(ModelEntity(slot, glow(P_GREEN, 0.2f).also { slotMat = it }), -299f).place(c))
    }

    private fun syncRings(play: Play, p: Puzzle.Rings, dt: Float, dim: Float) {
        val aligned = play.aligned()
        for (i in ringE.indices) {
            val target = play.rings[i].toFloat()
            val t = target + p.steps * ((ringShown[i] - target) / p.steps).roundToInt()
            ringShown[i] += (t - ringShown[i]) * (dt * 12f).coerceAtMost(1f)
            // Positive notches turn the gap clockwise, as the player sees it.
            ringE[i].move(ringsCentre(), Quat(Vector3(0f, 0f, 1f), -ringShown[i] * notchRad))
            val home = play.rings[i] == 0
            ringMat[i].setBaseColor(if (aligned) P_GREEN else if (home) P_ICE else P_CYAN)
            ringMat[i].setOpacity(dim * (if (home) 0.95f else 0.7f))
        }
        val pulse = 0.5f + 0.5f * sin(time * 5f)
        coreMat?.setBaseColor(if (aligned) P_GREEN else P_ICE)
        coreMat?.setOpacity(dim * if (aligned) 0.75f + 0.25f * pulse else 0.45f)
        slotMat?.setOpacity(dim * if (aligned) 0.9f else 0.12f)
    }

    // ---------------------------------------------------------------- doors

    private fun doorAt(p: Puzzle.Lattice, i: Int): Vector3 {
        // One row, wide enough apart for each door's counts.
        return Vector3((i - (p.size - 1) / 2f) * DOOR_STEP, Layout.eye - 0.255f, -0.82f)
    }

    private fun buildDoors(p: Puzzle.Lattice) {
        val h = holder!!
        val w = DOOR_W; val ht = DOOR_H
        val fillMesh = mesh("hackDoorFill") { quad(Vector3(-w / 2, -ht / 2, 0f), Vector3(w / 2, -ht / 2, 0f), Vector3(w / 2, ht / 2, 0f), Vector3(-w / 2, ht / 2, 0f)) }
        val edgeMesh = mesh("hackDoorEdge") {
            val a = Vector3(-w / 2, -ht / 2, 0f); val b = Vector3(w / 2, -ht / 2, 0f); val c = Vector3(w / 2, ht / 2, 0f); val d = Vector3(-w / 2, ht / 2, 0f)
            rod(a, b, 0.0025f); rod(b, c, 0.0025f); rod(c, d, 0.0025f); rod(d, a, 0.0025f)
            // Registration marks at the corners, a touch outside.
            for ((q, sx, sy) in listOf(Triple(a, -1f, -1f), Triple(b, 1f, -1f), Triple(c, 1f, 1f), Triple(d, -1f, 1f))) {
                val o = q + Vector3(sx * 0.005f, sy * 0.005f, 0f)
                rod(o, o + Vector3(-sx * 0.012f, 0f, 0f), 0.0015f); rod(o, o + Vector3(0f, -sy * 0.012f, 0f), 0.0015f)
            }
        }
        for (i in 0 until p.size) {
            val at = doorAt(p, i)
            val fill = glow(P_CYAN, 0.1f); val edge = glow(P_CYAN, 0.6f)
            val f = sorted(ModelEntity(fillMesh, fill), -310f).place(at)
            tappable(f, Vector3(w, ht, 0.02f), Target.Door(i))
            h.addChild(f)
            h.addChild(sorted(ModelEntity(edgeMesh, edge), -305f).place(at))
            doors += DoorView(fill, edge, at)
        }
    }

    private val labelMeshes = HashMap<Int, MeshResource>()
    private fun labelMesh(word: Int, w: Float): MeshResource = labelMeshes.getOrPut(word * 1000 + (w * 1000).toInt()) {
        mesh("hackLabel$word") { label(Vector3(0f, 0f, 0f), Vector3(1f, 0f, 0f), UP, w, words.heightFor(w), words.uv(word)) }
    }

    private fun syncDoors(play: Play, p: Puzzle.Lattice, dim: Float) {
        val pulse = 0.5f + 0.5f * sin(time * 4f)
        for ((i, d) in doors.withIndex()) {
            val opened = i in play.opened
            val sprung = i in play.sprung
            val bait = i == p.bait && !sprung
            val way = play.solved && i == p.wayIn
            val (tone, fill, edge) = when {
                way -> Triple(P_GREEN, 0.55f, 1f)
                sprung -> Triple(P_RED, 0.4f, 0.9f)
                bait -> Triple(P_AMBER, 0.18f + 0.15f * pulse, 0.85f)
                opened -> Triple(P_GREEN, 0.16f, 0.8f)
                else -> Triple(P_CYAN, 0.1f, 0.6f)
            }
            d.fill.setBaseColor(tone); d.fill.setOpacity(fill * dim)
            d.edge.setBaseColor(tone); d.edge.setOpacity(edge * dim)
            // Scouted: its counts (IN = OUT, people come back out; OUT 0, a trap). The key glows its name till scouted.
            val word = when { way -> guestWord(); opened -> trafficWord(i); i == p.bait -> keyWord(); else -> -1 }
            if (word != d.labelOf) {
                // Taking the label down releases its material: it leaves the fade list with it (owner, 17 Dec: the
                // door puzzle crashed on "setOpacity with a closed UnlitMaterial" after a restart cleared the doors).
                d.label?.let { runCatching { it.removeFromParent() } }; d.label = null; d.labelOf = word
                d.labelMat?.let { textMats.remove(it) }; d.labelMat = null
                if (word >= 0) {
                    val w = if (word == keyWord() || word == guestWord()) 0.075f else DOOR_W * 0.92f
                    val mat = textMat(if (i == p.bait) P_AMBER else P_ICE)
                    d.labelMat = mat
                    d.label = sorted(ModelEntity(labelMesh(word, w), mat), -300f).place(d.at + Vector3(0f, 0f, 0.004f)).also { holder?.addChild(it) }
                }
            }
        }
        if (wordsReady) textMats.forEach { it.setOpacity(dim) }
    }

    // ---------------------------------------------------------------- globe

    private fun globeCentre() = Vector3(0f, Layout.eye - 0.16f, -0.9f)
    private val R = 0.15f
    /** The land dots are made in this many meshes, one a frame (see [prebuildGlobe]). */
    private val LAND_CHUNKS = 4

    /** The tilt that brings latitude [lat] to the front, a little below the eye. */
    private fun tiltFor(lat: Float) = (Math.toRadians(lat.toDouble()).toFloat() - 0.12f).coerceIn(-1.15f, 1.25f)

    private fun unit(lon: Float, lat: Float): Vector3 {
        val lo = Math.toRadians(lon.toDouble()).toFloat(); val la = Math.toRadians(lat.toDouble()).toFloat()
        return Vector3(cos(la) * sin(lo), sin(la), cos(la) * cos(lo))
    }
    /** A point of the globe's own frame turned as the globe is now, as an offset from its centre. */
    private fun turn(p: Vector3): Vector3 {
        val x1 = p.x * cos(yaw) + p.z * sin(yaw); val z1 = -p.x * sin(yaw) + p.z * cos(yaw)
        return Vector3(x1, p.y * cos(tilt) - z1 * sin(tilt), p.y * sin(tilt) + z1 * cos(tilt))
    }
    private fun spotWorld(id: String): Vector3? = places[id]?.let { globeCentre() + turn(unit(it.lon, it.lat)) * R }
    private fun facing(id: String, min: Float = 0.15f): Boolean {
        val pl = places[id] ?: return false
        val n = turn(unit(pl.lon, pl.lat))
        val c = globeCentre(); val eye = Gaze.eye ?: Vector3(0f, Layout.eye, 0f)
        val to = (eye - c).normalized()
        return n.x * to.x + n.y * to.y + n.z * to.z > min
    }

    private fun slerp(a: Vector3, b: Vector3, t: Float): Vector3 {
        val d = (a.x * b.x + a.y * b.y + a.z * b.z).coerceIn(-1f, 1f)
        val w = acos(d)
        if (w < 1e-4f) return a
        val s = sin(w)
        return a * (sin((1 - t) * w) / s) + b * (sin(t * w) / s)
    }
    /** The arc from [a] to [b] (unit vectors), lifted off the surface by an arch that grows with the distance. */
    private fun arcPoint(a: Vector3, b: Vector3, t: Float): Vector3 {
        val w = acos((a.x * b.x + a.y * b.y + a.z * b.z).coerceIn(-1f, 1f))
        return slerp(a, b, t) * (R * (1.012f + 0.16f * sin(PI.toFloat() * t) * w / PI.toFloat()))
    }
    private fun MeshBuilder.arc(a: Vector3, b: Vector3, width: Float, from: Float = 0f, to: Float = 1f) {
        val n = 28
        var prev = arcPoint(a, b, from)
        for (k in 1..n) { val p = arcPoint(a, b, from + (to - from) * k / n); rod(prev, p, width); prev = p }
    }

    private fun loadLand(): List<Pair<Float, Float>> = runCatching {
        val bytes = assets.open("cloud/land.bin").use { it.readBytes() }
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = ByteArray(4).also { bb.get(it) }
        require(String(magic) == "LAND")
        val n = bb.int
        List(n) { bb.short / 100f to bb.short / 100f }
    }.onFailure { Log.w(Game.TAG, "hack globe: no land dots: $it") }.getOrDefault(emptyList())

    // The globe's fixed meshes, made once and kept (not in [owned], so taking the puzzle down does not close them).
    private val landMeshes = ArrayList<MeshResource>()
    private var land: List<Pair<Float, Float>>? = null
    private var gridMesh: MeshResource? = null
    private var capsMesh: MeshResource? = null
    private var homeNameMesh: MeshResource? = null
    private var namesMesh: MeshResource? = null
    private var haloMesh: MeshResource? = null
    private fun globeReady() = gridMesh != null && capsMesh != null && landMeshes.size == LAND_CHUNKS && namesMesh != null && homeNameMesh != null && haloMesh != null &&
        tableCoast != null && tableMajor != null && tableMinor != null && tableGrid != null && tableGlass != null && tableWatch != null &&
        markMesh != null && tableNames != null

    /** Makes the next missing piece of the globe: the land dots in [LAND_CHUNKS] pieces, then the grid, then the watch rings. */
    private fun prebuildGlobe() {
        if (globeReady()) return
        val t0 = System.nanoTime()
        val what: String
        if (landMeshes.size < LAND_CHUNKS) {
            val all = land ?: loadLand().also { land = it }
            val k = landMeshes.size
            val part = all.subList(all.size * k / LAND_CHUNKS, all.size * (k + 1) / LAND_CHUNKS)
            landMeshes += MeshBuilder().apply {
                for ((lon, lat) in part) {
                    val u = unit(lon, lat)
                    val lo = Math.toRadians(lon.toDouble()).toFloat(); val la = Math.toRadians(lat.toDouble()).toFloat()
                    val east = Vector3(cos(lo), 0f, -sin(lo)); val north = Vector3(-sin(la) * sin(lo), cos(la), -sin(la) * cos(lo))
                    square(u * (R * 1.002f), 0.0032f, east, north)
                }
            }.build("hackLand$k")
            what = "land ${k + 1}/$LAND_CHUNKS (${part.size} dots)"
        } else if (gridMesh == null) {
            gridMesh = MeshBuilder().apply {
                for (lon in -180 until 180 step 30) for (k in 0 until 36) {
                    rod(unit(lon.toFloat(), -90f + 5f * k) * (R * 1.004f), unit(lon.toFloat(), -90f + 5f * (k + 1)) * (R * 1.004f), 0.0009f)
                }
                for (lat in listOf(-60, -30, 0, 30, 60)) for (k in 0 until 72) {
                    rod(unit(5f * k, lat.toFloat()) * (R * 1.004f), unit(5f * (k + 1), lat.toFloat()) * (R * 1.004f), 0.0009f)
                }
            }.build("hackGrid")
            what = "grid"
        } else if (namesMesh == null || homeNameMesh == null) {
            // The places' names beside their pins: home's on its own (another colour), the others together.
            val route = routePuzzle()
            fun names(home: Boolean) = MeshBuilder().apply {
                for ((idx, pl) in (route?.places ?: emptyList()).withIndex()) {
                    if ((pl.id == route?.start) != home) continue
                    val u = unit(pl.lon, pl.lat)
                    val lo = Math.toRadians(pl.lon.toDouble()).toFloat(); val la = Math.toRadians(pl.lat.toDouble()).toFloat()
                    val east = Vector3(cos(lo), 0f, -sin(lo)); val north = Vector3(-sin(la) * sin(lo), cos(la), -sin(la) * cos(lo))
                    val w = 0.06f
                    label(u * (R * 1.012f) + north * 0.012f + east * (w / 2 + 0.006f), east, north, w, words.heightFor(w), words.uv(idx))
                }
            }
            if (namesMesh == null) { namesMesh = names(false).build("hackNames"); what = "names" }
            else { homeNameMesh = names(true).build("hackHome"); what = "home's name" }
        } else if (haloMesh == null) {
            // A ring round the globe, facing the player, with tick marks.
            haloMesh = MeshBuilder().apply {
                for (k in 0 until 72) { val a = k * 2 * PI.toFloat() / 72; val b = (k + 1) * 2 * PI.toFloat() / 72; rod(Vector3(sin(a), cos(a), 0f) * (R * 1.08f), Vector3(sin(b), cos(b), 0f) * (R * 1.08f), 0.0012f) }
                for (k in 0 until 24) { val a = k * 2 * PI.toFloat() / 24; val l = if (k % 6 == 0) 0.016f else 0.007f; rod(Vector3(sin(a), cos(a), 0f) * (R * 1.1f), Vector3(sin(a), cos(a), 0f) * (R * 1.1f + l), 0.0015f) }
            }.build("hackHalo")
            what = "halo"
        } else if (tableCoast == null) {
            // The light table's coastline: one bright contour of the land dots' density (see [coastField]).
            tableCoast = MeshBuilder().apply { contours(coastField(), COAST_LEVEL, 0.0018f) }.build("hackTableCoast")
            what = "table coast"
        } else if (tableMajor == null) {
            tableMajor = MeshBuilder().apply { for (l in MAJOR_LEVELS) contours(reliefField(), l, 0.0011f) }.build("hackTableMajor")
            what = "table major contours"
        } else if (tableMinor == null) {
            tableMinor = MeshBuilder().apply { for (l in MINOR_LEVELS) contours(reliefField(), l, 0.0007f) }.build("hackTableMinor")
            what = "table minor contours"
        } else if (tableGrid == null) {
            // The grid, dim blue: graticule lines every 30 degrees, small crosses at every other 10 degrees.
            tableGrid = MeshBuilder().apply {
                for (lon in -150..150 step 30) { val x = mapAt(lon.toFloat(), 0f, 0f).x; fseg(x, -TD / 2, x, TD / 2, 0.0006f) }
                for (lat in -60..60 step 30) { val z = mapAt(0f, lat.toFloat(), 0f).z; fseg(-TW / 2, z, TW / 2, z, 0.0006f) }
                for (lon in -170..170 step 10) for (lat in -80..80 step 10) {
                    if (lon % 30 == 0 || lat % 30 == 0) continue
                    val c = mapAt(lon.toFloat(), lat.toFloat(), 0f)
                    fseg(c.x - 0.0025f, c.z, c.x + 0.0025f, c.z, 0.0005f); fseg(c.x, c.z - 0.0025f, c.x, c.z + 0.0025f, 0.0005f)
                }
            }.build("hackTableGrid")
            what = "table grid"
        } else if (tableGlass == null) {
            // The glass slab (top at y = 0, 2.5 cm thick), two sheen streaks, the edge and the map's frame (white),
            // and their wide pale-blue sleeves.
            val t = 0.025f; val hw = GHW; val hd = GHD
            fun p(x: Float, y: Float, z: Float) = Vector3(x, y, z)
            tableSheen = MeshBuilder().apply {
                // The lab's two streaks (on its 1.4 m desk), scaled across to this glass.
                val sx = hw / 0.70f
                quad(p(-0.50f * sx, 0f, hd), p(-0.38f * sx, 0f, hd), p(0.12f * sx, 0f, -hd), p(0.00f * sx, 0f, -hd))
                quad(p(-0.22f * sx, 0f, hd), p(-0.17f * sx, 0f, hd), p(0.33f * sx, 0f, -hd), p(0.28f * sx, 0f, -hd))
            }.build("hackTableSheen")
            val x0 = -TW / 2 - 0.004f; val x1 = TW / 2 + 0.004f; val z0 = -TD / 2 - 0.004f; val z1 = TD / 2 + 0.004f
            val edge = 0.006f
            tableFrame = MeshBuilder().apply {
                frect(-hw + edge, -hd + edge, hw - edge, hd - edge, 0.0016f)
                for (sx in listOf(-1f, 1f)) for (sz in listOf(-1f, 1f)) fcorner(sx * (hw - 0.010f), sz * (hd - 0.010f), -sx, -sz, 0.045f, 0.0020f)
                frect(x0, z0, x1, z1, 0.0007f)
                for (sx in listOf(-1f, 1f)) for (sz in listOf(-1f, 1f))
                    fcorner(if (sx < 0) x0 - 0.006f else x1 + 0.006f, if (sz < 0) z0 - 0.006f else z1 + 0.006f, -sx, -sz, 0.016f, 0.0018f)
                // The side sections and the near strip: thin frames with corner brackets.
                for (sec in sections()) {
                    frect(sec[0], sec[1], sec[2], sec[3], 0.0006f)
                    for (sx in listOf(-1f, 1f)) for (sz in listOf(-1f, 1f))
                        fcorner(if (sx < 0) sec[0] else sec[2], if (sz < 0) sec[1] else sec[3], -sx, -sz, 0.012f, 0.0014f)
                }
                // A ruler inside the frame: every 10 degrees along the far edge and down the left, longer every 30.
                for (lon in -170..170 step 10) { val x = mapAt(lon.toFloat(), 0f, 0f).x; fseg(x, -TD / 2, x, -TD / 2 + if (lon % 30 == 0) 0.008f else 0.0042f, 0.0006f) }
                for (lat in -80..80 step 10) { val z = mapAt(0f, lat.toFloat(), 0f).z; fseg(-TW / 2, z, -TW / 2 + if (lat % 30 == 0) 0.008f else 0.0042f, z, 0.0006f) }
                // The compass in the right-hand margin, north away from the player.
                val cx = GHW - 0.05f; val cz = -GHD + 0.045f
                fring(cx, cz, 0.012f, 0.0008f, 40)
                farrow(cx, cz + 0.008f, cx, cz - 0.017f, 0.0010f, 0.0045f)
            }.build("hackTableFrame")
            tableFrameSleeve = MeshBuilder().apply {
                frect(-hw + edge, -hd + edge, hw - edge, hd - edge, 0.0062f)
                for (sx in listOf(-1f, 1f)) for (sz in listOf(-1f, 1f))
                    fcorner(if (sx < 0) x0 - 0.006f else x1 + 0.006f, if (sz < 0) z0 - 0.006f else z1 + 0.006f, -sx, -sz, 0.016f, 0.0060f)
            }.build("hackTableFrameSleeve")
            tableGlass = MeshBuilder().apply {
                quad(p(-hw, 0f, hd), p(hw, 0f, hd), p(hw, 0f, -hd), p(-hw, 0f, -hd))
                quad(p(-hw, -t, hd), p(hw, -t, hd), p(hw, 0f, hd), p(-hw, 0f, hd))
                quad(p(hw, -t, -hd), p(-hw, -t, -hd), p(-hw, 0f, -hd), p(hw, 0f, -hd))
                quad(p(hw, -t, hd), p(hw, -t, -hd), p(hw, 0f, -hd), p(hw, 0f, hd))
                quad(p(-hw, -t, -hd), p(-hw, -t, hd), p(-hw, 0f, hd), p(-hw, 0f, -hd))
                quad(p(-hw, -t, -hd), p(hw, -t, -hd), p(hw, -t, hd), p(-hw, -t, hd))
            }.build("hackTableGlass")
            what = "table glass and frame"
        } else if (tableWatch == null) {
            // The watched links as red circles flat on the glass, at their midpoints: a ring, a dashed outer ring, a cross.
            val pls = routePuzzle()?.places?.associateBy { it.id } ?: emptyMap()
            tableWatch = MeshBuilder().apply {
                for ((a, b) in WATCHED) {
                    val pa = pls[a] ?: continue; val pb = pls[b] ?: continue
                    val m = slerp(unit(pa.lon, pa.lat), unit(pb.lon, pb.lat), 0.5f).normalized()
                    val (lon, lat) = lonLat(m)
                    val c = mapAt(lon, lat, 0f)
                    // As large as the globe's red rings (0.11 rad); at 3 cm they covered safe hops.
                    val rad = 0.0112f
                    fring(c.x, c.z, rad, 0.0013f, 40)
                    fdashes(c.x, c.z, rad + 0.003f, 0.0008f, 18, 0.5f)
                    fseg(c.x - rad * 0.5f, c.z, c.x + rad * 0.5f, c.z, 0.0009f)
                    fseg(c.x, c.z - rad * 0.5f, c.x, c.z + rad * 0.5f, 0.0009f)
                }
            }.build("hackTableWatch")
            what = "table watch"
        } else if (markMesh == null) {
            // The places' markers (the lab's drone ring and diamond; home is the chevron of the player's own unit), the
            // pale sleeve under them, and the trace's red marker.
            markMesh = MeshBuilder().apply { fring(0f, 0f, 0.0085f, 0.0011f, 32); fdiamond(0f, 0f, 0.0034f, 0.0010f) }.build("hackTableMark")
            homeMarkMesh = MeshBuilder().apply {
                fring(0f, 0f, 0.0095f, 0.0011f, 32)
                fseg(0f, -0.0062f, 0.0046f, 0.0036f, 0.0011f); fseg(0.0046f, 0.0036f, 0f, 0.0016f, 0.0011f)
                fseg(0f, 0.0016f, -0.0046f, 0.0036f, 0.0011f); fseg(-0.0046f, 0.0036f, 0f, -0.0062f, 0.0011f)
                for (k in 0 until 4) { val a = k * PI.toFloat() / 2f; fseg(0.0125f * cos(a), 0.0125f * sin(a), 0.0165f * cos(a), 0.0165f * sin(a), 0.0009f) }
            }.build("hackTableHome")
            markSleeveMesh = MeshBuilder().apply { fring(0f, 0f, 0.009f, 0.0044f, 32) }.build("hackTableMarkSleeve")
            traceMarkMesh = MeshBuilder().apply {
                fring(0f, 0f, 0.0075f, 0.0013f, 32); fdiamond(0f, 0f, 0.0034f, 0.0012f)
                for (k in 0 until 4) { val a = k * PI.toFloat() / 2f + PI.toFloat() / 4f; fseg(0.010f * cos(a), 0.010f * sin(a), 0.0135f * cos(a), 0.0135f * sin(a), 0.0010f) }
            }.build("hackTableTrace")
            what = "table markers"
        } else if (tableNames == null) {
            // The places' names flat on the glass, to the right of their markers, reading away from the player.
            val route = routePuzzle()
            tableNames = MeshBuilder().apply {
                for ((idx, pl) in (route?.places ?: emptyList()).withIndex()) {
                    val w = 0.042f
                    label(mapAt(pl.lon, pl.lat, 0f) + Vector3(w / 2 + 0.012f, 0f, 0f), Vector3(1f, 0f, 0f), Vector3(0f, 0f, -1f), w, words.heightFor(w), words.uv(idx))
                }
            }.build("hackTableNames")
            what = "table names"
        } else {
            val pls = routePuzzle()?.places?.associateBy { it.id } ?: emptyMap()
            // Watched regions: red rings over the links the route must not take.
            capsMesh = MeshBuilder().apply {
                for ((a, b) in WATCHED) {
                    val pa = pls[a] ?: continue; val pb = pls[b] ?: continue
                    val m = slerp(unit(pa.lon, pa.lat), unit(pb.lon, pb.lat), 0.5f).normalized()
                    val any = if (abs(m.y) < 0.9f) UP else Vector3(1f, 0f, 0f)
                    val e1 = m.cross(any).normalized(); val e2 = m.cross(e1).normalized()
                    val rad = 0.11f
                    for (k in 0 until 24) {
                        fun at(j: Int): Vector3 { val u = j * 2 * PI.toFloat() / 24; return (m * cos(rad) + (e1 * cos(u) + e2 * sin(u)) * sin(rad)) * (R * 1.006f) }
                        rod(at(k), at(k + 1), 0.0018f)
                        if (k % 2 == 0) rod(at(k) * 0.999f, m * (R * 1.006f) + (at(k) - m * (R * 1.006f)) * 0.55f, 0.0009f)
                    }
                }
            }.build("hackWatch")
            what = "watch rings"
        }
        Log.i(Game.TAG, "hack globe: made $what in ${(System.nanoTime() - t0) / 1_000_000} ms")
    }

    /** The links the route must not take; each is a red ring on the globe and a red circle on the table. */
    private val WATCHED = listOf("you" to "door", "you" to "gru", "you" to "lon", "rek" to "nbo", "gru" to "sin", "nbo" to "door", "lon" to "nbo", "mex" to "gru", "syd" to "sin", "cai" to "sin")

    // ---------------------------------------------------------------- the light table

    /**
     * Under the globe, the same world laid flat on a light table (the look of the FUI Lab's Light Table, ported in
     * scene/LightTable.kt): a slab of black glossy glass with thin lines of light flat on it. The coast is one bright
     * white contour of the land dots' density, the land's relief (a blurred land count, so interiors rise) is drawn as
     * fainter white contour lines, inside a dim blue grid with crosses, a white map frame with corner brackets, a ruler,
     * a compass and a white edge round the glass; two faint sheen streaks drift on it. Each place is a flat marker (a
     * ring and diamond; home a chevron) toned with its globe pin, with its name beside it; the watched links are red
     * circles; the route is drawn flat on the glass as the player draws it on the globe, and the trace walks home on it
     * in the decoy job. A view only: every tap is on the globe. It opens out of the globe when the route job starts.
     * (The owner asked for both, globe and table, 17 Dec; for the light table's look the same evening.)
     */
    private fun tableCentre() = Vector3(0f, Layout.eye - 0.46f, -0.76f)
    private val TW = 0.64f
    private val TD = 0.32f
    /**
     * The glass's half-sizes: the map in the middle section, a side section either side ([SIDE] wide: the relays and a
     * scope on the left, the trace's countdown and the ghosts on the right) and a strip nearest the player (the signal
     * meter), like the lab's table (owner, 18 Dec: "the world map in a section in the middle").
     */
    private val SIDE = 0.22f
    private val GHW = TW / 2 + SIDE + 0.04f
    private val GHD = TD / 2 + 0.09f
    private val TABLE_TILT = 0.22f
    // Heights of the layers above the glass (the lab's sit 1.5 to 6 mm up).
    private val Y_SHEEN = 0.0012f
    private val Y_GRID = 0.0018f
    private val Y_MINOR = 0.0021f
    private val Y_MAJOR = 0.0023f
    private val Y_COAST = 0.0026f
    private val Y_FRAME = 0.0032f
    private val Y_WATCH = 0.0036f
    private val Y_CHAIN = 0.0042f
    private val Y_MARK = 0.0048f
    private val Y_NAME = 0.0054f
    private val Y_TRACE = 0.0060f
    /** Contour levels: the coast on [coastField], the relief's on [reliefField] (0 to 1). */
    private val COAST_LEVEL = 0.5f
    private val MAJOR_LEVELS = listOf(0.54f, 0.9f)
    private val MINOR_LEVELS = listOf(0.3f, 0.42f, 0.66f, 0.78f)
    // The table's fixed meshes, made ahead with the globe's and kept (see [prebuildGlobe]).
    private var tableGlass: MeshResource? = null
    private var tableSheen: MeshResource? = null
    private var tableGrid: MeshResource? = null
    private var tableFrame: MeshResource? = null
    private var tableFrameSleeve: MeshResource? = null
    private var tableCoast: MeshResource? = null
    private var tableMajor: MeshResource? = null
    private var tableMinor: MeshResource? = null
    private var tableWatch: MeshResource? = null
    private var markMesh: MeshResource? = null
    private var homeMarkMesh: MeshResource? = null
    private var markSleeveMesh: MeshResource? = null
    private var traceMarkMesh: MeshResource? = null
    private var tableNames: MeshResource? = null
    private var landCount: FloatArray? = null
    private var relief: FloatArray? = null
    private var coast: FloatArray? = null

    private fun mapAt(lon: Float, lat: Float, y: Float) = Vector3(lon / 180f * TW / 2, y, -lat / 90f * TD / 2)
    private fun lonLat(u: Vector3): Pair<Float, Float> =
        Math.toDegrees(atan2(u.x.toDouble(), u.z.toDouble())).toFloat() to Math.toDegrees(asin(u.y.coerceIn(-1f, 1f).toDouble())).toFloat()

    // The land fields, on a 2-degree grid (180 x 90 cells; a cell's sample is at its centre).
    private val FW = 180
    private val FH = 90
    private fun fieldLon(x: Float) = -180f + 2f * x + 1f
    private fun fieldLat(y: Float) = -90f + 2f * y + 1f

    /** How many land dots fall in each cell. */
    private fun landCounts(): FloatArray = landCount ?: FloatArray(FW * FH).also { a ->
        for ((lo, la) in land ?: loadLand().also { land = it }) {
            val x = ((lo + 180f) / 2f).toInt().coerceIn(0, FW - 1); val y = ((la + 90f) / 2f).toInt().coerceIn(0, FH - 1)
            a[y * FW + x] += 1f
        }
        landCount = a
    }

    /** A box blur of radius [r] cells (wrapping east to west). */
    private fun blurField(a: FloatArray, r: Int): FloatArray {
        val b = FloatArray(FW * FH)
        for (y in 0 until FH) for (x in 0 until FW) {
            var s = 0f; var n = 0
            for (dy in -r..r) { val yy = y + dy; if (yy < 0 || yy >= FH) continue; for (dx in -r..r) { s += a[yy * FW + (x + dx + FW) % FW]; n++ } }
            b[y * FW + x] = s / n
        }
        return b
    }

    /** The land's relief, 0 to 1: how much land is round a point (a wide blur of the count), so the interiors rise. */
    private fun reliefField(): FloatArray = relief ?: run {
        var a = landCounts()
        repeat(3) { a = blurField(a, 2) }
        val top = a.maxOrNull()?.takeIf { it > 0f } ?: 1f
        FloatArray(a.size) { sqrt(a[it] / top) }.also { relief = it }
    }

    /** Land or sea: a light blur of the count, evened out for the cells' shrinking area toward the poles; land is above [COAST_LEVEL]. */
    private fun coastField(): FloatArray = coast ?: run {
        val a = blurField(landCounts(), 1)
        FloatArray(a.size) { i ->
            val la = Math.toRadians(fieldLat((i / FW).toFloat()).toDouble())
            a[i] / maxOf(0.3f, cos(la).toFloat())
        }.also { coast = it }
    }

    /** The [level] contour of field [f], flat strips [w] wide on the map (no wrap at the date line). */
    private fun MeshBuilder.contours(f: FloatArray, level: Float, w: Float) {
        ltContour(f, FW, FH, level) { x0, y0, x1, y1 ->
            val a = mapAt(fieldLon(x0), fieldLat(y0), 0f); val b = mapAt(fieldLon(x1), fieldLat(y1), 0f)
            fseg(a.x, a.z, b.x, b.z, w)
        }
    }

    private fun buildTable(h: Entity, route: com.jamesashley.agentjones.core.Puzzle.Route) {
        val tp = Entity().place(globeCentre(), Quat.identity(), 0.1f); h.addChild(tp); tablePv = tp
        fun mat(c: Color4, o: Float) = ltGlow(c, o).also { tableMats += it to o }
        fun lay(m: MeshResource, mt: Material, order: Float, y: Float): Entity =
            sorted(ModelEntity(m, mt), order).place(Vector3(0f, y, 0f)).also { tp.addChild(it) }
        // The glass: opaque, so it is not faded; it grows out of the globe with the rest.
        tp.addChild(ModelEntity(tableGlass!!, ltGlass()).place(Vector3(0f, 0f, 0f)))
        val sheen = ltGlow(Color4(0.55f, 0.75f, 1f, 1f), 0f).also { tableSheenMat = it }
        tableSheenE = lay(tableSheen!!, sheen, -330f, Y_SHEEN)
        lay(tableGrid!!, mat(LtInk.DIM, 0.42f), -325f, Y_GRID)
        lay(tableMinor!!, mat(LtInk.WHITE, 0.34f), -324f, Y_MINOR)
        lay(tableMajor!!, mat(LtInk.WHITE, 0.62f), -323f, Y_MAJOR)
        lay(tableCoast!!, mat(LtInk.WHITE, 0.97f), -322f, Y_COAST)
        lay(tableFrameSleeve!!, mat(LtInk.BLUE, 0.20f), -321f, Y_FRAME - 0.0002f)
        lay(tableFrame!!, mat(LtInk.WHITE, 0.85f), -320f, Y_FRAME)
        lay(tableWatch!!, watchMat ?: mat(LtInk.RED, 0.4f), -299.5f, Y_WATCH)
        // The places: a pale sleeve and a marker each; the marker's own material is toned with the globe pin (syncGlobe).
        val sleeve = mat(LtInk.BLUE, 0.28f)
        for (pl in route.places) {
            val at = mapAt(pl.lon, pl.lat, Y_MARK)
            tp.addChild(sorted(ModelEntity(markSleeveMesh!!, sleeve), -299.2f).place(at - Vector3(0f, 0.0003f, 0f), Quat.identity(), 1.25f))
            val m = ltGlow(LtInk.WHITE, 0f).also { tableMarks[pl.id] = it }
            tp.addChild(sorted(ModelEntity(if (pl.id == route.start) homeMarkMesh!! else markMesh!!, m), -298f).place(at, Quat.identity(), 1.25f))
            // Its hit box: the cities can be tapped on the table as well as on the globe (owner, 18 Dec).
            Entity().place(at + Vector3(0f, 0.006f, 0f)).also { tappable(it, Vector3(0.03f, 0.016f, 0.024f), Target.TableSpot(pl.id)); tp.addChild(it) }
        }
        tableNamesMat = textMat(LtInk.WHITE).also { lay(tableNames!!, it, -297f, Y_NAME) }
        tableTraceE = sorted(ModelEntity(traceMarkMesh!!, ltGlow(LtInk.RED, 1f)), -296f).place(PARKED).also { tp.addChild(it) }
        tableChainMat = mat(P_GREEN, 0.9f)
        // A keeper: a parked speck that holds the route's material for as long as the table is up. With the route back to
        // one place (stepped home, or caught) no line used it, the engine released it, and the table's fade crashed
        // the app ("setOpacity with a closed UnlitMaterial", headset, 18 Dec).
        tableChainMat?.let { cm -> tp.addChild(ModelEntity(MeshResource.createSphere(0.0005f).also { owned += it }, cm).place(PARKED)) }
        tableT = 0f
        // The side sections a frame later: the table takes 1.5 s to open, and the route job opened with a 1 s stall.
        later += { val t1 = System.nanoTime(); runCatching { buildPanels(tp, route) }.onFailure { Log.w(Game.TAG, "hack table: panels did not build", it) }
            Log.i(Game.TAG, "hack table: panels in ${(System.nanoTime() - t1) / 1_000_000} ms") }
    }

    /**
     * The point [t] of the way from [a] to [b] on the table, on the same great circle as the globe's arc: drawn as straight
     * lines of the map, the last hop ran up to 6 cm from the globe's and the first through a watched circle (owner, 19 Dec).
     */
    private fun tablePoint(a: com.jamesashley.agentjones.core.Place, b: com.jamesashley.agentjones.core.Place, t: Float, y: Float): Vector3 {
        val (lon, lat) = lonLat(slerp(unit(a.lon, a.lat), unit(b.lon, b.lat), t).normalized())
        return mapAt(lon, lat, y)
    }

    /** The route on the table: the globe's arcs laid flat on the glass (split where they cross the map's edge). */
    private fun rebuildTableChain(ids: List<String>) {
        retire(tableChainE, tableChainMesh)
        tableChainE = null; tableChainMesh = null
        if (ids.size < 2) return
        val m = MeshBuilder().apply {
            for (k in 0 until ids.size - 1) {
                val a = places[ids[k]] ?: continue; val b = places[ids[k + 1]] ?: continue
                var prev: Vector3? = null
                val n = 48
                for (i in 0..n) {
                    val p = tablePoint(a, b, i / n.toFloat(), 0f)
                    val q = prev
                    if (q != null && abs(p.x - q.x) < TW / 2) fseg(q.x, q.z, p.x, p.z, 0.0024f)
                    prev = p
                }
            }
        }.build("hackTableChain")
        tableChainMesh = m
        val cm = tableChainMat ?: return
        tableChainE = sorted(ModelEntity(m, cm), -299f).place(Vector3(0f, Y_CHAIN, 0f)).also { tablePv?.addChild(it) }
    }

    private fun buildGlobe() {
        val h = holder!!
        val route = routePuzzle() ?: return
        places = route.places.associateBy { it.id }
        val pv = Entity().place(globeCentre()); h.addChild(pv); pivot = pv
        // The body: dark and nearly opaque, writing depth, so the far side is hidden.
        val body = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.02f, 0.08f, 0.12f, 1f)); setOpacity(0.9f); setDepthWrite(true); setCullingMode(MaterialCullingMode.NONE)
        }
        pv.addChild(sorted(ModelEntity(MeshResource.createSphere(R * 0.985f).also { owned += it }, body), -450f).place(Vector3(0f, 0f, 0f)))
        while (!globeReady()) prebuildGlobe()
        val dotMat = glow(P_CYAN, 0.6f)
        for (m in landMeshes) pv.addChild(sorted(ModelEntity(m, dotMat), -300f).place(Vector3(0f, 0f, 0f)))
        pv.addChild(sorted(ModelEntity(gridMesh!!, glow(P_CYAN, 0.12f)), -301f).place(Vector3(0f, 0f, 0f)))
        val caps = capsMesh!!
        pv.addChild(sorted(ModelEntity(caps, glow(P_RED, 0.4f).also { watchMat = it }), -299f).place(Vector3(0f, 0f, 0f)))
        // The places: a pin and a name each.
        val pin = MeshResource.createSphere(0.0065f).also { owned += it }
        for ((idx, pl) in route.places.withIndex()) {
            val u = unit(pl.lon, pl.lat)
            val mat = glow(P_CYAN, 0.9f)
            val e = sorted(ModelEntity(pin, mat), -298f).place(u * (R * 1.01f))
            tappable(e, Vector3(0.045f, 0.045f, 0.045f), Target.Spot(pl.id))
            pv.addChild(e)
            spots[pl.id] = e to mat
        }
        // The names: home's in ice white, the rest in one mesh.
        pv.addChild(sorted(ModelEntity(homeNameMesh!!, textMat(P_ICE)), -297f).place(Vector3(0f, 0f, 0f)))
        pv.addChild(sorted(ModelEntity(namesMesh!!, textMat(P_CYAN)), -297f).place(Vector3(0f, 0f, 0f)))
        // A ring round the globe, facing the player, and a slab behind it that takes the drags that turn it.
        val halo = haloMesh!!
        haloE = sorted(ModelEntity(halo, glow(P_CYAN, 0.3f)), -302f).place(globeCentre()).also { h.addChild(it) }
        val slab = Entity().place(globeCentre() + Vector3(0f, 0f, -0.02f)).also { slabE = it }
        tappable(slab, Vector3(2.2f * R, 2.2f * R, 0.02f), Target.Body)
        h.addChild(slab)
        traceE = sorted(ModelEntity(MeshResource.createSphere(0.009f).also { owned += it }, glow(P_RED, 1f)), -296f).place(PARKED).also { pv.addChild(it) }
        buildGhosts(pv)
        runCatching { buildTable(h, route) }.onFailure { Log.w(Game.TAG, "hack table: did not build", it) }
        // Face the Atlantic: home, Reykjavik and São Paulo in front; Singapore and the door round the back.
        yaw = Math.toRadians(35.0).toFloat(); yawTo = yaw; tilt = TILT0; tiltTo = TILT0; lookedLast = null
    }

    private fun rebuildChain(ids: List<String>, partial: Float = 1f) {
        val key = ids.joinToString(",") + "|" + (partial * 20).toInt()
        if (key == chainKey) return
        chainKey = key
        retire(chainE, chainMesh)
        chainE = null; chainMesh = null
        if (ids.size < 2) { rebuildTableChain(ids); return }
        val m = MeshBuilder().apply {
            for (k in 0 until ids.size - 1) {
                val a = places[ids[k]] ?: continue; val b = places[ids[k + 1]] ?: continue
                arc(unit(a.lon, a.lat), unit(b.lon, b.lat), 0.0028f)
            }
        }.build("hackChain")
        chainMesh = m
        chainE = sorted(ModelEntity(m, glow(P_GREEN, 0.95f)), -298f).place(Vector3(0f, 0f, 0f)).also { pivot?.addChild(it) }
        rebuildTableChain(ids)
    }

    private fun rebuildPreview(from: String?, to: String?, safe: Boolean) {
        val key = "$from>$to:$safe"
        if (key == previewKey) return
        previewKey = key
        retire(previewE, previewMesh)
        previewE = null; previewMesh = null
        val a = places[from ?: return] ?: return; val b = places[to ?: return] ?: return
        val m = MeshBuilder().apply { arc(unit(a.lon, a.lat), unit(b.lon, b.lat), 0.0018f) }.build("hackPreview")
        previewMesh = m
        previewE = sorted(ModelEntity(m, glow(if (safe) P_GREEN else P_RED, 0.55f)), -298f).place(Vector3(0f, 0f, 0f)).also { pivot?.addChild(it) }
    }

    private fun syncGlobe(play: Play, dt: Float, dim: Float) {
        val route = routePuzzle() ?: return
        // The trace walks home in the decoy job and the ghosts' (owner, 18 Dec): the relays it walks back along.
        val brute = play.puzzle as? Puzzle.Brute
        val tracing: List<String>? = (play.puzzle as? Puzzle.Decoys)?.relays ?: (play.puzzle as? Puzzle.Ghosts)?.relays
            ?: brute?.relays?.takeIf { it.isNotEmpty() }
        // Walking without decoys: each relay it has passed is burned red.
        val ghosts = play.puzzle is Puzzle.Ghosts || brute != null
        val path = if (tracing != null) Play.routePath(route) else play.chain
        rebuildChain(path)
        // Turn toward what matters: the end of the route as it grows, or the relay the trace is heading for.
        if (dragging != Target.Body) {
            if (tracing != null) {
                val id = tracing.getOrNull(play.heading()) ?: route.start
                places[id]?.let { yawTo = -Math.toRadians(it.lon.toDouble()).toFloat(); tiltTo = tiltFor(it.lat) }
            } else if (Game.hackMoves != seenMoves) {
                seenMoves = Game.hackMoves
                places[play.chain.last()]?.let { yawTo = -Math.toRadians(it.lon.toDouble()).toFloat(); tiltTo = tiltFor(it.lat) }
            }
            var d = yawTo - yaw
            while (d > PI) d -= (2 * PI).toFloat(); while (d < -PI) d += (2 * PI).toFloat()
            yaw += d * (dt * 2.5f).coerceAtMost(1f)
            tilt += (tiltTo - tilt) * (dt * 2.5f).coerceAtMost(1f)
        }
        pivot?.move(globeCentre(), Quat(Vector3(1f, 0f, 0f), tilt) * Quat(UP, yaw))
        // The password stands where the globe was: the globe folds away, the table and its countdown stay.
        if (brute != null) { pivot?.move(PARKED); haloE?.move(PARKED); slabE?.move(PARKED) }
        else { haloE?.move(globeCentre()); slabE?.move(globeCentre() + Vector3(0f, 0f, -0.02f)) }
        val pulse = 0.5f + 0.5f * sin(time * 6f)
        watchMat?.setOpacity(dim * (0.25f + 0.2f * pulse))
        val lookedAt = if (tracing == null && !play.solved) {
            val ids = spots.keys.toList()
            Gaze.pick(ids.map { if (facing(it)) spotWorld(it) else null }).takeIf { it >= 0 }?.let { ids[it] }
        } else null
        if (lookedAt != null) lookedLast = lookedAt else if (tracing != null || play.solved) lookedLast = null
        val end = play.chain.lastOrNull()
        if (lookedAt != null && end != null && lookedAt != end && lookedAt !in play.chain)
            rebuildPreview(end, lookedAt, route.isSafe(end, lookedAt) && !(end == route.start && lookedAt == route.goal))
        else rebuildPreview(null, null, false)
        // The table opens out of the globe over a second and a half (its markers fade in with it).
        val tk = if (tablePv != null) { tableT += dt; (tableT / 1.5f).coerceIn(0f, 1f).let { 1 - (1 - it) * (1 - it) * (1 - it) } } else 0f
        for ((id, v) in spots) {
            val (_, mat) = v
            val relay = tracing?.indexOf(id) ?: -1
            val tone = when {
                relay >= 0 && (relay in play.burned || (ghosts && relay < play.heading())) -> P_RED
                relay >= 0 && relay in play.decoyed -> P_AMBER
                tracing != null && relay == play.heading() -> P_AMBER
                id == route.goal -> if (play.solved) P_GREEN else P_AMBER
                id in path -> P_GREEN
                id == lookedAt -> P_ICE
                else -> P_CYAN
            }
            mat.setBaseColor(tone)
            val o = dim * if (tracing != null && relay == play.heading() && relay !in play.decoyed) 0.5f + 0.5f * pulse else 0.9f
            mat.setOpacity(o)
            // The table's marker: white at rest (the light table's ink), full white when looked at, the pin's colour otherwise.
            tableMarks[id]?.let { tm ->
                tm.setBaseColor(when { tone == P_CYAN || tone == P_ICE -> LtInk.WHITE; tone == P_RED -> LtInk.RED; else -> tone })
                tm.setOpacity(o * tk * if (tone == P_CYAN) 0.8f else 1f)
            }
        }
        // The trace walking home, and the false trail it is chasing.
        val tr = traceE
        syncGhosts(play, dim, tk, pulse)
        val split = ghostT0 >= 0f && brute == null && time - ghostT0 > SPLIT_S
        if (tracing != null && tr != null && !split) {
            val chainBack = path.asReversed() // door, sin, nbo, gru, rek, you
            val leg = play.heading().coerceAtMost(chainBack.size - 2)
            val a = places[chainBack[leg]]!!; val b = places[chainBack[leg + 1]]!!
            val at = if (play.holdLeft > 0f) 1f else if (ghostT0 >= 0f && brute == null) tracerAt else play.legDone()
            tr.move(arcPoint(unit(a.lon, a.lat), unit(b.lon, b.lat), at), null, 1f + 0.4f * pulse)
            tr.fade(if (ghostT0 >= 0f && brute == null) 1f else dim)
        } else tr?.move(PARKED)
        if (wordsReady) textMats.forEach { it.setOpacity(dim) }
        // The table follows its opening ([tk]), and keeps the trace in step with the globe's.
        tablePv?.let { tp ->
            val k = tk
            val c0 = globeCentre(); val c1 = tableCentre()
            tp.move(c0 + (c1 - c0) * k, Quat(Vector3(1f, 0f, 0f), TABLE_TILT * k), 0.1f + 0.9f * k)
            for ((m, o) in tableMats) m.setOpacity(o * dim * k)
            if (wordsReady) tableNamesMat?.setOpacity(dim * k)
            // The sheen on the glass breathes and drifts, as if the room's windows were reflected in it.
            tableSheenMat?.setOpacity(0.05f * (0.6f + 0.4f * sin(time * 0.23f)) * dim * k)
            tableSheenE?.move(Vector3(0.03f * sin(time * 0.11f), Y_SHEEN, 0f))
            val tt = tableTraceE
            if (tracing != null && tt != null && tr != null && !split) {
                val chainBack = path.asReversed()
                val leg = play.heading().coerceAtMost(chainBack.size - 2)
                val a = places[chainBack[leg]]!!; val b = places[chainBack[leg + 1]]!!
                val at = if (play.holdLeft > 0f) 1f else if (ghostT0 >= 0f && brute == null) tracerAt else play.legDone()
                tt.move(tablePoint(a, b, at, Y_TRACE), null, 1f + 0.4f * pulse)
                tt.fade((if (ghostT0 >= 0f && brute == null) 1f else dim) * k)
            } else tt?.move(PARKED)
            tableK = k
            syncPanels(play, dim, k, pulse)
        }
    }

    // ---------------------------------------------------------------- the ghosts

    /**
     * A ghost: its marker on the globe and on the table, the crumbs it leaves on its first leg, and the copy of the trace
     * that goes after it. Crumbs are one small mesh each shared by all, moved into place as the ghost passes.
     */
    private class GhostView(var stops: List<com.jamesashley.agentjones.core.Place>, val globe: Entity, val table: Entity, val globeRed: Entity, val tableRed: Entity,
                            val crumbs: List<Entity>, val tableCrumbs: List<Entity>, val crumbMat: UnlitMaterial, val tableCrumbMat: UnlitMaterial) { var laid = 0; var sounded = false }
    private val ghostViews = ArrayList<GhostView>()
    private var burstE: Entity? = null
    private var tableBurstE: Entity? = null
    private val burstMats = ArrayList<UnlitMaterial>()
    /** When the ghosts went ([time]; below 0: not yet), from which relay, and how far along its leg the trace was. */
    private var ghostT0 = -1f
    private var ghostFrom: String? = null
    private var ghostLeg0 = 0f
    /** The trace on its last leg, to the relay the ghosts left from. */
    private var tracerAt = 0f
    private val GHOST_STEP = 0.3f
    private val GHOST_LEG_S = 2.4f
    private val TRACER_S = 1.5f
    /** The trace stands at the empty relay a moment, then splits in three. */
    private val SPLIT_S = 2f
    private val CRUMBS = 24

    /** Crumbs evenly spaced, whatever the leg's length (about one every 6 degrees). */
    private fun crumbsTo(a: com.jamesashley.agentjones.core.Place, b: com.jamesashley.agentjones.core.Place): Int {
        val p = unit(a.lon, a.lat); val q = unit(b.lon, b.lat)
        return (acos((p.x * q.x + p.y * q.y + p.z * q.z).coerceIn(-1f, 1f)) / 0.105f).toInt().coerceIn(3, CRUMBS)
    }

    /**
     * Where ghost [g] runs: first to a place the route never went (Mexico City, but Cape Town from Reykjavik: that way
     * lies over home), then round Sydney, Cairo and Cape Town. No hop passes near home, as the trace goes after them.
     */
    private fun ghostStops(g: Int, from: String): List<com.jamesashley.agentjones.core.Place> {
        val syd = places["syd"]!!; val cai = places["cai"]!!; val cape = syd.copy(id = "cape", lon = 18.4f, lat = -33.9f)
        val loop = listOf(syd, cai, cape)
        val round = List(3) { loop[(g + it) % 3] }
        return if (g == 2 && from != "rek") listOf(places["mex"]!!) + loop else round
    }

    private fun ghostSent(g: Int) = ghostT0 >= 0f && time - ghostT0 >= g * GHOST_STEP

    /** The globe's half at once, the table's with it ([tablePv] is made next), a ghost a frame. */
    private fun buildGhosts(pv: Entity) {
        val ball = MeshResource.createSphere(0.0075f).also { owned += it }
        val crumb = MeshResource.createSphere(0.0024f).also { owned += it }
        val red = MeshResource.createSphere(0.0075f).also { owned += it }
        later += {
            val bm = glow(P_GHOST, 0f); val tm = ltGlow(P_GHOST, 0f); burstMats += bm; burstMats += tm
            burstE = sorted(ModelEntity(ball, bm), -295f).place(PARKED).also { pv.addChild(it) }
            tableBurstE = sorted(ModelEntity(markSleeveMesh!!, tm), -295f).place(PARKED).also { tablePv?.addChild(it) }
        }
        for (g in 0 until 3) later += {
            val tp = tablePv
            if (tp != null) {
                fun onGlobe(m: MeshResource, c: Color4, o: Float) = sorted(ModelEntity(m, glow(c, o)), -296f).place(PARKED).also { pv.addChild(it) }
                fun onTable(m: MeshResource, c: Color4) = sorted(ModelEntity(m, ltGlow(c, 1f)), -295.5f).place(PARKED).also { tp.addChild(it) }
                val cm = glow(P_GHOST, 0.9f); val tcm = ltGlow(P_GHOST, 0.95f)
                val dot = mesh("hackCrumb$g") { fdiamond(0f, 0f, 0.0018f, 0.0020f) }
                ghostViews += GhostView(emptyList(),
                    onGlobe(ball, P_GHOST, 1f), onTable(markMesh!!, P_GHOST), onGlobe(red, P_RED, 1f), onTable(traceMarkMesh!!, LtInk.RED),
                    List(CRUMBS) { sorted(ModelEntity(crumb, cm), -297f).place(PARKED).also { pv.addChild(it) } },
                    List(CRUMBS) { sorted(ModelEntity(dot, tcm), -296.5f).place(PARKED).also { tp.addChild(it) } }, cm, tcm)
            }
        }
    }

    /**
     * The ghosts on both maps (owner, 19 Dec: they must be seen to go, and from the relay the trace is about to reach). A
     * burst there; three violet ghosts fly out one after another to places the route never went, leaving crumbs; the
     * trace arrives, finds nobody, splits in three and goes after them, and the green way home is left alone. They keep
     * running through the password, the chasers gone (the trace is back on the route by then).
     */
    private fun syncGhosts(play: Play, dim: Float, k: Float, pulse: Float) {
        val g = play.puzzle as? Puzzle.Ghosts
        val brute = play.puzzle as? Puzzle.Brute
        if (g != null && play.solved && ghostT0 < 0f) {
            ghostT0 = time; ghostFrom = g.relays[play.heading().coerceAtMost(g.relays.lastIndex)]
            ghostLeg0 = if (play.heading() > g.relays.lastIndex) 1f else play.legDone()
            Log.i(Game.TAG, "hack ghosts: sent from $ghostFrom, the trace ${(ghostLeg0 * 100).toInt()}% of the way to it")
        }
        // The password reached without the ghosts' job (a test's skip): they have long gone.
        if (brute != null && ghostT0 < 0f) { ghostT0 = time - 60f; ghostFrom = brute.relays.getOrNull(1) }
        val from = places[ghostFrom ?: return] ?: return
        val since = time - ghostT0
        tracerAt = (ghostLeg0 + (1f - ghostLeg0) * (since / TRACER_S).coerceIn(0f, 1f)).coerceIn(0f, 1f)
        // Bright while the sub-agent works, when the rest is dimmed: this is what there is to see.
        val bright = if (brute != null) dim * 0.55f else 1f
        val u0 = unit(from.lon, from.lat)
        val b = since / 1.1f
        if (b < 1f) {
            burstE?.move(u0 * (R * 1.01f), null, 1f + 3.5f * b); burstMats.getOrNull(0)?.setOpacity(0.7f * (1f - b))
            tableBurstE?.move(mapAt(from.lon, from.lat, Y_TRACE), null, 1f + 3.5f * b); burstMats.getOrNull(1)?.setOpacity(0.95f * (1f - b) * k)
        } else { burstE?.move(PARKED); tableBurstE?.move(PARKED) }
        for ((i, v) in ghostViews.withIndex()) {
            val t = since - i * GHOST_STEP
            if (t < 0f) continue
            if (!v.sounded) { v.sounded = true; if (brute == null) Game.outsideSound("pass", 0.4f, (i - 1) * 0.5f, 0.9f + 0.25f * i) }
            val done = (t / GHOST_LEG_S).coerceAtMost(1f)
            if (v.stops.isEmpty()) v.stops = ghostStops(i, from.id)
            val first = v.stops[0]
            // The crumbs of the first leg, laid as it passes; they stay.
            val n = crumbsTo(from, first)
            while (v.laid < n && (v.laid + 1f) / (n + 1) <= done) {
                val at = (v.laid + 1f) / (n + 1)
                v.crumbs[v.laid].move(arcPoint(u0, unit(first.lon, first.lat), at))
                v.tableCrumbs[v.laid].move(tablePoint(from, first, at, Y_CHAIN + 0.0003f))
                v.laid++
            }
            fun walk(time: Float, globe: Entity, table: Entity, size: Float, o: Float) {
                // The first leg from the relay, then on from place to place, slower.
                val a: com.jamesashley.agentjones.core.Place; val c: com.jamesashley.agentjones.core.Place; val at: Float
                if (time < GHOST_LEG_S) { a = from; c = first; at = time / GHOST_LEG_S }
                else {
                    val legs = (time - GHOST_LEG_S) / (GHOST_LEG_S * 2f); val n = legs.toInt()
                    // The first stop only once when the round does not come back to it.
                    val s = v.stops; val skip = s.size - 3
                    fun stop(j: Int) = if (j < s.size) s[j] else s[skip + (j - skip) % 3]
                    a = stop(n); c = stop(n + 1); at = legs - n
                }
                globe.move(arcPoint(unit(a.lon, a.lat), unit(c.lon, c.lat), at), null, size); globe.fade(o)
                table.move(tablePoint(a, c, at, Y_TRACE + 0.0004f), null, size); table.fade(o * k)
            }
            walk(t, v.globe, v.table, 1.15f + 0.25f * pulse, bright)
            v.crumbMat.setOpacity(0.9f * bright); v.tableCrumbMat.setOpacity(0.95f * bright * k)
            if (brute == null && since > SPLIT_S) walk(since - SPLIT_S, v.globeRed, v.tableRed, 0.9f + 0.3f * pulse, 1f)
            else { v.globeRed.move(PARKED); v.tableRed.move(PARKED) }
        }
    }

    // ---------------------------------------------------------------- the table's side sections

    /** The side sections and the near strip, as x0, z0, x1, z1 on the glass: left, right, near. */
    private fun sections(): List<FloatArray> = listOf(
        floatArrayOf(-GHW + 0.03f, -TD / 2, -TW / 2 - 0.03f, TD / 2),
        floatArrayOf(TW / 2 + 0.03f, -TD / 2, GHW - 0.03f, TD / 2),
        floatArrayOf(-TW / 2, TD / 2 + 0.025f, TW / 2, GHD - 0.02f),
    )
    private val Y_PANEL = 0.0040f
    private val ETA_W = 0.026f
    private fun ghostsPuzzle(): Puzzle.Ghosts? = Game.hack?.stages?.firstNotNullOfOrNull { it.puzzle as? Puzzle.Ghosts }

    /**
     * What is tracked round the map (owner, 18 Dec): on the left the relays, each with a bar the trace fills as it
     * walks back through it, and a scope sweeping; on the right the trace's countdown in seven segments, the SEND
     * GHOSTS button and three lamps for the ghosts; nearest the player a signal meter. Built once with the table.
     */
    private fun buildPanels(tp: Entity, route: Puzzle.Route) {
        fun pm(c: Color4, o: Float) = ltGlow(c, o).also { panelMats += it to o }
        fun put(m: MeshResource, mt: Material, at: Vector3, order: Float = -295f): Entity = sorted(ModelEntity(m, mt), order).place(at).also { tp.addChild(it) }
        val (left, right, near) = sections()
        val flatU = Vector3(1f, 0f, 0f); val flatV = Vector3(0f, 0f, -1f)
        val y = Y_PANEL
        // The words: one mesh for the fixed ones.
        val relays = ghostsPuzzle()?.relays ?: listOf("sin", "nbo", "gru", "rek")
        // In the route's order, home's end at the top: the hops light down the list, the trace burns up it.
        val rowZ = { k: Int -> -TD / 2 + 0.055f + (relays.size - 1 - k) * 0.04f }
        val bx0 = left[0] + 0.105f; val bx1 = left[2] - 0.01f
        val text = mesh("hackPanelText") {
            fun word(i: Int, w: Float, cx: Float, cz: Float) { if (i >= 0) label(Vector3(cx, 0f, cz), flatU, flatV, w, words.heightFor(w), words.uv(i)) }
            word(extraWord(0), 0.07f, left[0] + 0.045f, -TD / 2 + 0.018f)
            for ((k, id) in relays.withIndex()) word(placeWord(id), 0.05f, left[0] + 0.05f, rowZ(k))
            word(extraWord(1), 0.08f, right[0] + 0.05f, -TD / 2 + 0.018f)
            word(extraWord(2), 0.11f, (right[0] + right[2]) / 2, 0.045f)
            word(extraWord(6), 0.05f, near[0] + 0.03f, (near[1] + near[3]) / 2)
        }
        put(text, textMat(LtInk.WHITE), Vector3(0f, y + 0.0004f, 0f), -294f)
        later += {
        // The relays' rows: a diamond, the name (above), a bar frame and its fill.
        val barFrame = mesh("hackRelayBars") { for (k in relays.indices) frect(bx0, rowZ(k) - 0.005f, bx1, rowZ(k) + 0.005f, 0.0007f) }
        put(barFrame, pm(LtInk.DIM, 0.7f), Vector3(0f, y, 0f))
        val fillMesh = mesh("hackRelayFill") { quad(Vector3(0f, 0f, 0.0035f), Vector3(1f, 0f, 0.0035f), Vector3(1f, 0f, -0.0035f), Vector3(0f, 0f, -0.0035f)) }
        val diamond = mesh("hackRelayMark") { fdiamond(0f, 0f, 0.004f, 0.0011f) }
        for ((k, id) in relays.withIndex()) {
            val fm = ltGlow(LtInk.RED, 0f)
            val fill = put(fillMesh, fm, Vector3(bx0, y + 0.0002f, rowZ(k)))
            fill.components[com.pico.spatial.core.ecs.TransformComponent::class.java]?.setScaleVector(Vector3(0.0001f, 1f, 1f))
            val mm = ltGlow(LtInk.WHITE, 0f)
            put(diamond, mm, Vector3(left[0] + 0.012f, y, rowZ(k) + 0.012f))
            relayRows += RelayRow(id, fill, fm, mm)
        }
        }
        later += {
        // The scope: rings, ticks, a sweep and three blips.
        val sc = Vector3((left[0] + left[2]) / 2, y, TD / 2 - 0.065f); val sr = 0.055f
        put(mesh("hackScope") {
            fring(0f, 0f, sr, 0.0009f, 56); fring(0f, 0f, sr * 0.55f, 0.0006f, 40); fdashes(0f, 0f, sr + 0.006f, 0.0008f, 36, 0.4f)
            fseg(-sr, 0f, sr, 0f, 0.0005f); fseg(0f, -sr, 0f, sr, 0.0005f)
        }, pm(LtInk.BLUE, 0.6f), sc)
        sweepE = put(mesh("hackSweep") { fseg(0f, 0f, sr, 0f, 0.0016f); fseg(0f, 0f, sr * 0.97f, -sr * 0.12f, 0.0008f) }, pm(LtInk.WHITE, 0.8f), sc)
        val blip = mesh("hackBlip") { fdiamond(0f, 0f, 0.0028f, 0.0012f) }
        for ((a, d) in listOf(0.7f to 0.6f, 2.6f to 0.35f, 4.4f to 0.8f)) {
            val m = ltGlow(LtInk.RED, 0f)
            put(blip, m, sc + Vector3(cos(a) * sr * d, 0f, sin(a) * sr * d))
            blips += m to a
        }
        }
        later += {
        // The countdown: three digits and a point, each digit seven segments over their own dim ghosts.
        val segMeshes = Seg7.SEGS.mapIndexed { i, sg -> mesh("hackEta$i") { cellSeg(Vector3(0f, 0f, 0f), Vector3(ETA_W, 0f, 0f), Vector3(0f, 0f, -ETA_W), sg[0], sg[1], sg[2], sg[3], 0.16f) } }
        val ghostMesh = mesh("hackEtaGhost") { for (sg in Seg7.SEGS) cellSeg(Vector3(0f, 0f, 0f), Vector3(ETA_W, 0f, 0f), Vector3(0f, 0f, -ETA_W), sg[0], sg[1], sg[2], sg[3], 0.16f) }
        val em = ltGlow(LtInk.RED, 0f).also { etaMat = it }
        val ghostMat = pm(LtInk.RED, 0.08f)
        val ex0 = right[0] + 0.03f; val ez = -TD / 2 + 0.09f
        for (dgt in 0 until 3) {
            val at = Vector3(ex0 + dgt * (ETA_W * 1.5f) + (if (dgt == 2) ETA_W * 0.6f else 0f), y, ez)
            put(ghostMesh, ghostMat, at)
            etaAt += at
            etaSegs += segMeshes.map { put(it, em, PARKED) }
        }
        etaDot = put(mesh("hackEtaDot") { fdiamond(0f, 0f, 0.0022f, 0.0022f) }, em, Vector3(ex0 + 2 * ETA_W * 1.5f - ETA_W * 0.05f, y, ez))
        }
        later += {
        // The button: a frame with brackets, a fill that breathes while it can be pressed, and a hit box.
        val bz0 = 0.02f; val bz1 = 0.07f; val bx = (right[0] + right[2]) / 2; val bw = right[2] - right[0] - 0.03f
        buttonEdge = ltGlow(LtInk.WHITE, 0f)
        put(mesh("hackButtonEdge") {
            frect(bx - bw / 2, bz0, bx + bw / 2, bz1, 0.0011f)
            for (sx in listOf(-1f, 1f)) for (sz in listOf(-1f, 1f)) fcorner(bx + sx * (bw / 2 + 0.006f), (if (sz < 0) bz0 - 0.006f else bz1 + 0.006f), -sx, -sz, 0.012f, 0.0014f)
        }, buttonEdge!!, Vector3(0f, y, 0f))
        buttonFill = ltGlow(LtInk.BLUE, 0f)
        put(mesh("hackButtonFill") { quad(Vector3(bx - bw / 2, 0f, bz1), Vector3(bx + bw / 2, 0f, bz1), Vector3(bx + bw / 2, 0f, bz0), Vector3(bx - bw / 2, 0f, bz0)) }, buttonFill!!, Vector3(0f, y - 0.0003f, 0f), -296f)
        rippleAt = Vector3(bx, y + 0.0006f, (bz0 + bz1) / 2)
        rippleE = put(mesh("hackButtonRipple") { frect(-bw / 2, -(bz1 - bz0) / 2, bw / 2, (bz1 - bz0) / 2, 0.0016f) }, ltGlow(LtInk.WHITE, 0f).also { rippleMat = it }, PARKED, -293f)
        val hit = Entity().place(Vector3(bx, y + 0.01f, (bz0 + bz1) / 2)); tp.addChild(hit)
        tappable(hit, Vector3(bw + 0.02f, 0.03f, bz1 - bz0 + 0.02f), Target.Ghosts)
        // Three lamps for the ghosts, and the words once they are out.
        val lamp = mesh("hackLamp") { fdiamond(0f, 0f, 0.007f, 0.0016f); fdiamond(0f, 0f, 0.003f, 0.003f) }
        for (g in 0 until 3) {
            val m = ltGlow(P_GHOST, 0f).also { lampMats += it }
            put(lamp, m, Vector3(bx + (g - 1) * 0.04f, y, 0.105f))
        }
        val outWord = extraWord(3)
        ghostsOutE = put(mesh("hackGhostsOut") { label(Vector3(0f, 0f, 0f), flatU, flatV, 0.1f, words.heightFor(0.1f), words.uv(outWord)) }, textMat(P_GHOST), PARKED, -294f)
        }
        later += {
        // The signal meter: a row of bars nearest the player, growing away from them.
        val bar = mesh("hackMeterBar") { quad(Vector3(-0.0028f, 0f, 0f), Vector3(0.0028f, 0f, 0f), Vector3(0.0028f, 0f, -1f), Vector3(-0.0028f, 0f, -1f)) }
        val mm = ltGlow(LtInk.BLUE, 0f).also { meterMat = it }
        val mx0 = near[0] + 0.07f; val mx1 = near[2] - 0.01f; val nBars = 44
        for (i in 0 until nBars) {
            val e = put(bar, mm, Vector3(mx0 + (mx1 - mx0) * i / (nBars - 1), y, near[3] - 0.006f))
            meterBars += e
        }
        }
        later += { Log.i(Game.TAG, "hack table: panels built (${relays.size} relays, ${meterBars.size} bars)") }
    }

    /** One frame of the side sections. [k]: how far the table has opened. */
    private fun syncPanels(play: Play, dim: Float, k: Float, pulse: Float) {
        val ghosts = play.puzzle as? Puzzle.Ghosts
        val bruteTrace = (play.puzzle as? Puzzle.Brute)?.takeIf { it.relays.isNotEmpty() }
        val timed = ghosts != null || bruteTrace != null
        val tracing = timed || play.puzzle is Puzzle.Decoys
        val f = dim * k
        for ((m, o) in panelMats) m.setOpacity(o * f)
        // The relays: in the route job lit as the chain takes them; against the trace, filled as it walks through them.
        for ((j, row) in relayRows.withIndex()) {
            val chased = if (ghosts != null && play.solved && j == play.heading()) tracerAt else 0f
            val through = if (tracing) maxOf(play.tracePos - j, chased).coerceIn(0f, 1f) else 0f
            row.fill.components[com.pico.spatial.core.ecs.TransformComponent::class.java]?.setScaleVector(Vector3(maxOf(0.0001f, through * (sections()[0][2] - 0.01f - (sections()[0][0] + 0.105f))), 1f, 1f))
            row.fillMat.setBaseColor(if (through >= 1f) LtInk.RED else P_AMBER)
            row.fillMat.setOpacity(f * if (through >= 1f) 0.85f else 0.6f + 0.4f * pulse)
            val inChain = row.id in play.chain || tracing
            row.mark.setBaseColor(if (through >= 1f) LtInk.RED else if (tracing && through > 0f) P_AMBER else if (inChain) P_GREEN else LtInk.WHITE)
            row.mark.setOpacity(f * if (inChain) 1f else 0.4f)
        }
        // The scope sweeps; a blip flares as the sweep passes it, brighter while the trace runs.
        val sweep = time * 1.6f
        sweepE?.let { e -> e.components[com.pico.spatial.core.ecs.TransformComponent::class.java]?.quaternion = Quat(UP, -sweep) }
        for ((m, a) in blips) {
            var d = (sweep - a) % (2 * PI.toFloat()); if (d < 0) d += 2 * PI.toFloat()
            m.setOpacity(f * (if (tracing) 1f else 0.4f) * (1f - d / (2 * PI.toFloat())).coerceIn(0f, 1f).let { it * it })
        }
        // The countdown: seconds left in the ghosts' job; held, blinking, once the ghosts are out; dark before.
        val secs = when {
            !timed -> -1f
            play.solved -> { if (etaFrozen < 0f) etaFrozen = play.secondsLeft(); etaFrozen }
            else -> { etaFrozen = -1f; play.secondsLeft() }
        }
        val blinkOff = timed && play.solved && sin(time * 7f) < 0f
        val tenths = if (secs < 0f) -1 else (secs * 10).toInt().coerceIn(0, 999)
        val dgts = if (tenths < 0) intArrayOf(-1, -1, -1) else intArrayOf(tenths / 100, tenths / 10 % 10, tenths % 10)
        for ((d, segs) in etaSegs.withIndex()) {
            val v = dgts[d]
            val bits = if (v < 0 || (d == 0 && v == 0)) 0 else Seg7.DIGITS[v]
            for ((i, e) in segs.withIndex()) e.move(if (bits and (1 shl i) != 0) etaAt[d] else PARKED)
        }
        etaDot?.move(if (tenths >= 0) etaAt[2] + Vector3(-ETA_W * 0.55f, 0f, 0f) else PARKED)
        etaMat?.setOpacity(if (tenths < 0 || blinkOff) 0f else f * if (secs in 0f..10f) 0.6f + 0.4f * pulse else 1f)
        // The button: lit and breathing while the ghosts can be sent; dim otherwise.
        val ready = ghosts != null && !play.solved
        // Pressed (by the player, or by Jones at the last moment): the fill flashes white and fades back to blue, and a
        // frame ripples out from the button and fades (owner, 18 Dec: a confirmation to see as well as hear).
        if (ghosts != null && play.solved && pressT < 0f) pressT = time
        val since = if (pressT >= 0f) time - pressT else -1f
        val flash = if (since in 0f..0.6f) 1f - since / 0.6f else 0f
        buttonFill?.setBaseColor(if (flash > 0f) LtInk.WHITE else LtInk.BLUE)
        buttonEdge?.setOpacity(f * if (ready || flash > 0f) 0.95f else 0.3f)
        buttonFill?.setOpacity(f * if (ready) 0.10f + 0.16f * pulse else if (flash > 0f) 0.15f + 0.7f * flash else if (since >= 0f) 0.12f else 0.03f)
        if (since in 0f..0.8f) {
            val g = since / 0.8f
            rippleE?.move(rippleAt, null, 1f + 0.9f * g)
            rippleMat?.setOpacity(f * (1f - g) * 0.9f)
        } else { rippleE?.move(PARKED); rippleMat?.setOpacity(0f) }
        val out = (ghosts != null && play.solved) || bruteTrace != null
        lampMats.forEachIndexed { g, m -> m.setOpacity(f * if (out && ghostSent(g)) 0.75f + 0.25f * sin(time * 5f + g * 2f) else 0.12f) }
        ghostsOutE?.move(if (out) Vector3((sections()[1][0] + sections()[1][2]) / 2, Y_PANEL + 0.0004f, 0.135f) else PARKED)
        // The signal: restless while the trace runs, quiet otherwise.
        meterMat?.setOpacity(f * 0.75f)
        val loud = if (tracing && !play.solved) 1f else 0.35f
        for ((i, e) in meterBars.withIndex()) {
            val n = abs(sin(i * 1.7f + time * (3f + i % 5))) * 0.6f + abs(sin(i * 0.37f - time * 1.3f)) * 0.4f
            e.components[com.pico.spatial.core.ecs.TransformComponent::class.java]?.setScaleVector(Vector3(1f, 1f, 0.004f + 0.032f * n * loud))
        }
    }

    // ---------------------------------------------------------------- the password

    private val LETTER_W = 0.05f
    private val LETTER_STEP = 0.07f
    /** A capital's height, and the height and width of its cell's quad (the capital is 0.444 of the cell). */
    private val CAP_H = 0.075f
    private val GLYPH_H = CAP_H * 250f / 113.7f
    private val GLYPH_W = 0.09f
    private fun letterAt(i: Int, n: Int) = Vector3((i - (n - 1) / 2f) * LETTER_STEP, Layout.eye - 0.17f, -0.8f)

    /** The password, letter by letter, then the others a spinning place runs through (none like another: no 0, I or 1). */
    private val pwWord = com.jamesashley.agentjones.core.Chapters.all.flatMap { it.beats }.filterIsInstance<com.jamesashley.agentjones.core.Beat.Hack>()
        .flatMap { it.stages }.firstNotNullOf { it.puzzle as? Puzzle.Brute }.word
    private val glyphChars: List<Char> = (pwWord + "R7XB5EZ2PS4W").toList().distinct()
    private val pwChars: List<Char> = pwWord.toList().distinct()
    /** The glyphs, crisp, then the password's glows on their own. */
    private val glyphs = WordAtlas("password", WordAtlas.Grid(2048, 1024, 12, 256), Typeface.create("sans-serif-condensed", Typeface.BOLD),
        ink = { if (it < glyphChars.size) WordAtlas.Ink.CRISP else WordAtlas.Ink.GLOW }) { _ -> (glyphChars + pwChars).map { Lexicon.Word("$it", "$it") } }
    private var glyphTex: com.pico.spatial.core.ecs.resource.TextureResource? = null

    init {
        glyphs.onTexture { tex -> glyphTex = tex; letters.forEach { v -> runCatching { v.lit.setBaseColorTexture(tex); v.halo.setBaseColorTexture(tex) } } }
    }

    private fun glyphMat(color: Color4) = glow(color, 0f).apply { setApplyToneMapping(false); glyphTex?.let { t -> runCatching { setBaseColorTexture(t) } } }

    /**
     * The brute force (owner, 18 Dec): the password's places in a row, each a letter spinning through others. A found
     * letter turns amber and pulses, its bracket lights and TAP TO LOCK shows under it; locked, it is neon green.
     * Solid letters on a dark pane since 19 December (the owner wanted them easier to read): the segment letters had
     * gaps, unlit strokes and the walls' circuits all showing through them.
     */
    private fun buildBrute(p: Puzzle.Brute) {
        val h = holder!!
        val n = p.word.length
        val hw = LETTER_W / 2 + 0.008f; val hh = CAP_H / 2 + 0.014f
        val paneW = n * LETTER_STEP + 0.05f; val top = hh + 0.075f; val bottom = -hh - 0.05f
        val mid = letterAt(0, 1)
        val pane = glow(Color4(0.004f, 0.016f, 0.028f, 1f), 0f); val edge = glow(P_CYAN, 0f)
        panes.add(pane to 0.9f); panes.add(edge to 0.45f)
        h.addChild(sorted(ModelEntity(mesh("hackPwPane") {
            quad(Vector3(-paneW / 2, bottom, 0f), Vector3(paneW / 2, bottom, 0f), Vector3(paneW / 2, top, 0f), Vector3(-paneW / 2, top, 0f))
        }, pane), -307f).place(mid + Vector3(0f, 0f, -0.006f)))
        h.addChild(sorted(ModelEntity(mesh("hackPwEdge") {
            val z = Vector3(0f, 0f, 1f)
            for (y in listOf(top, bottom)) strip(Vector3(-paneW / 2, y, 0f), Vector3(paneW / 2, y, 0f), 0.0016f, z)
            for (x in listOf(-paneW / 2, paneW / 2)) strip(Vector3(x, bottom, 0f), Vector3(x, top, 0f), 0.0016f, z)
        }, edge), -306f).place(mid + Vector3(0f, 0f, -0.005f)))
        val bracket = mesh("hackLetterBracket") {
            for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) {
                val x = sx * hw; val yy = sy * hh
                strip(Vector3(x, yy, 0f), Vector3(x - sx * 0.012f, yy, 0f), 0.0022f, Vector3(0f, 0f, 1f))
                strip(Vector3(x, yy, 0f), Vector3(x, yy - sy * 0.012f, 0f), 0.0022f, Vector3(0f, 0f, 1f))
            }
        }
        // One mesh a glyph, made one a frame; a place shows one of its own few at a time, the others parked.
        val meshes = HashMap<Int, MeshResource>()
        for (g in 0 until glyphChars.size + pwChars.size) later += {
            meshes[g] = mesh("hackGlyph$g") { label(Vector3(0f, 0f, 0f), Vector3(1f, 0f, 0f), UP, GLYPH_W, GLYPH_H, glyphs.uv(g)) }
        }
        for (i in 0 until n) later += {
            val at = letterAt(i, n)
            val lit = glyphMat(P_CYAN); val halo = glyphMat(NEON_HALO)
            val mine = (listOf(p.word[i]) + glyphChars.filter { it != p.word[i] }.shuffled(spin).take(7))
            val shapes = mine.associateWith { c -> sorted(ModelEntity(meshes[glyphChars.indexOf(c)]!!, lit), -305f).place(PARKED).also { h.addChild(it) } }
            h.addChild(sorted(ModelEntity(meshes[glyphChars.size + pwChars.indexOf(p.word[i])]!!, halo), -305.5f).place(at + Vector3(0f, 0f, -0.001f)))
            val br = glow(P_AMBER, 0f)
            h.addChild(sorted(ModelEntity(bracket, br), -304f).place(at))
            val hit = Entity().place(at); h.addChild(hit)
            tappable(hit, Vector3(LETTER_STEP * 0.95f, 2 * hh, 0.04f), Target.Letter(i))
            letters += LetterView(at, shapes, lit, halo, br)
        }
        val tw = 0.3f
        val title = extraWord(5)
        h.addChild(sorted(ModelEntity(mesh("hackPwTitle") { label(Vector3(0f, 0f, 0f), Vector3(1f, 0f, 0f), UP, tw, words.heightFor(tw), words.uv(title)) }, textMat(P_ICE)), -303f)
            .place(mid + Vector3(0f, hh + 0.04f, 0f)))
        val tapW = 0.12f; val tapWord = extraWord(4)
        val tm = textMat(P_AMBER).also { tapLabelMat = it }
        tapLabel = sorted(ModelEntity(mesh("hackTapLock") { label(Vector3(0f, 0f, 0f), Vector3(1f, 0f, 0f), UP, tapW, words.heightFor(tapW), words.uv(tapWord)) }, tm), -303f)
            .place(PARKED).also { h.addChild(it) }
    }

    private var flipT = 0f

    private fun syncBrute(play: Play, p: Puzzle.Brute, dim: Float) {
        val pulse = 0.5f + 0.5f * sin(time * 9f)
        // The letters flipping (owner, 18 Dec): soft fast clicks, panned toward a spinning letter, fewer as they lock.
        val spinning = letters.indices.filter { it !in play.locked && it != play.found }
        if (!play.solved && spinning.isNotEmpty() && !Game.hackWorking && !Game.paused) {
            flipT -= dtLast
            if (flipT <= 0f) {
                flipT = 0.045f + 0.5f / (spinning.size + 2)
                val i = spinning[spin.nextInt(spinning.size)]
                val pan = ((i - (letters.size - 1) / 2f) / letters.size * 1.4f).coerceIn(-0.8f, 0.8f)
                Game.outsideSound("zoom", 0.07f + 0.05f * spin.nextFloat(), pan, 1.5f + 0.4f * spin.nextFloat())
            }
        }
        for ((i, v) in letters.withIndex()) {
            val locked = i in play.locked
            val found = play.found == i
            val want = when {
                locked || found || play.solved -> p.word[i]
                time >= v.next -> { v.next = time + 0.05f + spin.nextFloat() * 0.05f; v.chars[spin.nextInt(v.chars.size)] }
                else -> v.shown
            }
            if (want != v.shown) {
                v.shapes[v.shown]?.move(PARKED)
                v.shown = want
                v.shapes[want]?.move(v.at)
            }
            // Locked: neon (owner, 18 Dec): a bright solid letter, not tone-mapped, over a soft green glow of itself that
            // flares as it locks and settles to a hum. Spinning ones stay well back, so the locked ones read as a word.
            val neon = locked || play.solved
            if (neon && v.lockedAt < 0f) v.lockedAt = time
            val on = if (glyphTex != null) dim else 0f
            v.lit.setBaseColor(when { neon -> NEON_CORE; found -> P_AMBER; else -> P_CYAN })
            v.lit.setOpacity(on * when { neon -> 1f; found -> 0.85f + 0.15f * pulse; else -> 0.28f })
            val since = time - v.lockedAt
            val flare = if (neon && since < 0.5f) 1f - since / 0.5f else 0f
            v.halo.setOpacity(if (neon) on * (0.5f + 0.04f * sin(time * 11f + i) + 0.46f * flare) else 0f)
            v.bracket.setBaseColor(if (found) P_AMBER else NEON_HALO)
            v.bracket.setOpacity(dim * when { found -> 0.6f + 0.4f * pulse; else -> 0f })
        }
        for ((m, o) in panes) m.setOpacity(dim * o)
        val f = play.found
        tapLabel?.move(if (f >= 0 && f < letters.size) letters[f].at + Vector3(0f, -CAP_H / 2 - 0.037f, 0f) else PARKED)
        if (wordsReady) { textMats.forEach { it.setOpacity(dim) }; tapLabelMat?.setOpacity(dim * (0.6f + 0.4f * pulse)) }
    }

    // ---------------------------------------------------------------- input

    private fun targetOf(e: Entity?): Target? = e?.let { targets[it.id] }

    /** A tap: true if it was on the puzzle. */
    fun tap(e: Entity?): Boolean {
        val t = targetOf(e) ?: return false
        if (System.currentTimeMillis() - dragMovedAt < 350) return true
        when (t) {
            is Target.Ring -> Game.hackMove(Move.Turn(t.ring, 1))
            Target.Core -> Game.hackMove(Move.Read)
            is Target.Door -> Game.hackMove(Move.Open(t.door))
            Target.Ghosts -> {
                // A discrete acknowledge on the press itself (owner, 18 Dec); the send's own sound follows.
                if (Game.hackPlay?.let { it.puzzle is Puzzle.Ghosts && !it.solved } == true) Game.outsideSound("identify", 0.55f)
                Game.hackMove(Move.SendGhosts)
            }
            is Target.Letter -> Game.hackMove(Move.Lock(t.pos))
            is Target.Spot -> {
                // A pin at the globe's edge: whatever the player is looking at, if anything (taps there went nowhere).
                val id = if (facing(t.id, 0f)) t.id else lookedLast ?: return true
                Log.i(Game.TAG, "hack puzzle: globe tap on $id")
                spotMove(id)
            }
            is Target.TableSpot -> { Log.i(Game.TAG, "hack puzzle: table tap on ${t.id}"); spotMove(t.id) }
            Target.Body -> lookedLast?.let { Log.i(Game.TAG, "hack puzzle: globe tap near $it"); spotMove(it) }
        }
        return true
    }

    private fun spotMove(id: String) {
        val decoys = Game.hackPlay?.puzzle as? Puzzle.Decoys
        if (decoys != null) decoys.relays.indexOf(id).takeIf { it >= 0 }?.let { Game.hackMove(Move.Decoy(it)) }
        else if (Game.hackPlay?.puzzle is Puzzle.Route) Game.hackMove(Move.Link(id))
    }

    /** A drag starts: true if it was on the puzzle (a ring to turn, or the globe). */
    fun dragStart(e: Entity?): Boolean {
        val t = targetOf(e) ?: return false
        Log.i(Game.TAG, "hack puzzle: drag on $t")
        when (t) {
            is Target.Ring -> {
                val i = t.ring
                val u = (t.notch + ringShown[i]) * notchRad
                grab = ringsCentre() + Vector3(ringR(i) * sin(u), ringR(i) * cos(u), 0f)
                grabAngle = u; turned = 0f
                dragging = t
            }
            Target.Body, is Target.Spot -> { dragging = Target.Body; turned = 0f }
            else -> return true
        }
        return true
    }

    fun dragBy(d: Vector3) {
        when (val t = dragging) {
            is Target.Ring -> {
                grab = grab + d
                val c = ringsCentre()
                val u = atan2(grab.x - c.x, grab.y - c.y)
                var du = u - grabAngle
                while (du > PI) du -= (2 * PI).toFloat(); while (du < -PI) du += (2 * PI).toFloat()
                grabAngle = u; turned += du
                while (turned > notchRad / 2) { turned -= notchRad; Game.hackMove(Move.Turn(t.ring, 1)); dragMovedAt = System.currentTimeMillis() }
                while (turned < -notchRad / 2) { turned += notchRad; Game.hackMove(Move.Turn(t.ring, -1)); dragMovedAt = System.currentTimeMillis() }
            }
            Target.Body -> {
                // Round with a sideways drag, tipped toward or away with an up-and-down one.
                yaw += d.x / R; yawTo = yaw
                tilt = (tilt - d.y / R).coerceIn(-1.15f, 1.25f); tiltTo = tilt
                turned += abs(d.x) + abs(d.y)
                // A tap's small wobble is not a turn (taps were lost to it).
                if (turned > 0.035f) dragMovedAt = System.currentTimeMillis()
            }
            else -> {}
        }
    }

    fun dragEnd() { if (dragging != null) Log.i(Game.TAG, "hack puzzle: drag let go, ${"%.2f".format(turned)} left over"); dragging = null }

    /** Whether a drag is on the puzzle. */
    val busy: Boolean get() = dragging != null
}
