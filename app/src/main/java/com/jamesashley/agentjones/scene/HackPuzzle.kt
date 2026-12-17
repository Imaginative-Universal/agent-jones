package com.jamesashley.agentjones.scene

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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val P_CYAN = Color4(0.35f, 0.95f, 1f, 1f)
private val P_ICE = Color4(0.85f, 0.97f, 1f, 1f)
private val P_GREEN = Color4(0.45f, 1f, 0.7f, 1f)
private val P_RED = Color4(1f, 0.3f, 0.35f, 1f)
private val P_AMBER = Color4(1f, 0.72f, 0.3f, 1f)

/**
 * The hack's puzzles in the room (chapter 6, [Puzzle]): glass rings round a core, a wall of doors three deep, and a
 * holographic globe turned by hand. Whatever the job is, it stands under the console, in reach; it reads its state
 * from [Game.hackPlay] every frame and sends the player's moves to [Game.hackMove].
 *
 * Built when its kind of puzzle comes up and taken down when the hack ends or another kind comes up; the globe is kept
 * from the route job to the decoy job. Lines are rods of [glow]; the globe's far side is hidden by a dark body that
 * writes depth (as [Globe]).
 */
class HackPuzzle(private val root: Entity, private val assets: android.content.res.AssetManager) {
    private sealed interface Target {
        data class Ring(val ring: Int, val notch: Int) : Target
        data object Core : Target
        data class Door(val door: Int) : Target
        data class Spot(val id: String) : Target
        data object Body : Target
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
    private class DoorView(val fill: UnlitMaterial, val edge: UnlitMaterial, val at: Vector3, var label: Entity? = null, var labelOf: Int = -1)
    private val doors = ArrayList<DoorView>()

    // Globe
    private var pivot: Entity? = null
    private var yaw = 0f
    private var yawTo = 0f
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
        return names + (0..8).map { Lexicon.Word("$it", "$it") } + listOf(Lexicon.Word("ADMIN KEY", "管理员钥匙"), Lexicon.Word("GUEST", "访客"))
    }
    private fun routePuzzle(): Puzzle.Route? = Game.hack?.stages?.firstNotNullOfOrNull { it.puzzle as? Puzzle.Route }
    private fun wordIndex(digit: Int) = (routePuzzle()?.places?.size ?: 0) + digit
    private fun keyWord() = wordIndex(9)
    private fun guestWord() = wordIndex(10)

    private fun textMat(color: Color4): UnlitMaterial = glow(color, 1f).apply { setApplyToneMapping(false); wordsTex?.let { t -> runCatching { setBaseColorTexture(t) } } }
        .also { textMats += it; if (!wordsReady) it.setOpacity(0f) }

    private fun tappable(e: Entity, size: Vector3, t: Target) {
        e.components.set(InteractableComponent())
        e.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(size)), physicsMaterial = PhysicsMaterialResource()))
        targets[e.id] = t
    }

    private fun sorted(e: Entity, order: Float): Entity = e.also { it.components.set(SortAsUIElementComponent(order)) }

    private fun takeDown() {
        holder?.let { runCatching { it.removeFromParent() } }
        for (m in owned) runCatching { m.close() }
        chainMesh?.let { runCatching { it.close() } }; previewMesh?.let { runCatching { it.close() } }
        owned.clear(); targets.clear(); ringE.clear(); ringMat.clear(); ringShown.clear(); doors.clear(); spots.clear(); textMats.clear()
        holder = null; mode = null; pivot = null; chainE = null; chainMesh = null; chainKey = ""; previewE = null; previewMesh = null; previewKey = ""
        traceE = null; trailE = null; coreMat = null; slotMat = null; watchMat = null; dragging = null; labelMeshes.clear()
    }

    private fun mesh(name: String, b: MeshBuilder.() -> Unit): MeshResource = MeshBuilder().apply(b).build(name).also { owned += it }

    /** One frame. [up]: the hack is showing. */
    fun update(dt: Float, up: Boolean) {
        val play = Game.hackPlay
        if (!up || Game.hack == null || play == null) { if (holder != null) { takeDown(); Log.i(Game.TAG, "hack puzzle: taken down") }; return }
        time += dt
        // The globe serves both the route and the decoys.
        val kind: Class<*> = when (play.puzzle) { is Puzzle.Route, is Puzzle.Decoys -> Puzzle.Route::class.java; else -> play.puzzle.javaClass }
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
        words.want(Game.chinese)
        // The globe's fixed meshes are made ahead, one piece a frame while an earlier job's sub-agent works, so the
        // route job does not open with a 300 ms stall (emulator, 17 Dec).
        if (kind != Puzzle.Route::class.java && Game.hackWorking) prebuildGlobe()
        // Dimmed while the sub-agent works.
        val dim = if (Game.hackWorking) 0.45f else 1f
        when (val p = play.puzzle) {
            is Puzzle.Rings -> syncRings(play, p, dt, dim)
            is Puzzle.Lattice -> syncDoors(play, p, dim)
            is Puzzle.Route, is Puzzle.Decoys -> syncGlobe(play, dt, dim)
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
        val r = i / p.cols; val c = i % p.cols
        return Vector3((c - (p.cols - 1) / 2f) * 0.085f, Layout.eye - 0.265f + 0.065f * r, -0.82f - 0.07f * r)
    }

    private fun buildDoors(p: Puzzle.Lattice) {
        val h = holder!!
        val w = 0.07f; val ht = 0.052f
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
        for (i in 0 until p.cols * p.rows) {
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
            val inert = p.wayIn >= 0 && !p.back(i) && !opened
            val (tone, fill, edge) = when {
                way -> Triple(P_GREEN, 0.55f, 1f)
                sprung -> Triple(P_RED, 0.4f, 0.9f)
                bait -> Triple(P_AMBER, 0.18f + 0.15f * pulse, 0.85f)
                opened -> Triple(P_GREEN, 0.16f, 0.8f)
                inert -> Triple(P_CYAN, 0.04f, 0.2f)
                else -> Triple(P_CYAN, 0.1f, 0.6f)
            }
            d.fill.setBaseColor(tone); d.fill.setOpacity(fill * dim)
            d.edge.setBaseColor(tone); d.edge.setOpacity(edge * dim)
            val word = when { way -> guestWord(); i == p.bait -> keyWord(); opened -> wordIndex(p.count(i)); else -> -1 }
            if (word != d.labelOf) {
                d.label?.let { runCatching { it.removeFromParent() } }; d.label = null; d.labelOf = word
                if (word >= 0) {
                    val w = if (word == keyWord() || word == guestWord()) 0.075f else 0.13f
                    val mat = textMat(if (i == p.bait) P_AMBER else P_ICE)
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
    private val TILT = 0.35f

    private fun unit(lon: Float, lat: Float): Vector3 {
        val lo = Math.toRadians(lon.toDouble()).toFloat(); val la = Math.toRadians(lat.toDouble()).toFloat()
        return Vector3(cos(la) * sin(lo), sin(la), cos(la) * cos(lo))
    }
    /** A point of the globe's own frame turned as the globe is now, as an offset from its centre. */
    private fun turn(p: Vector3): Vector3 {
        val x1 = p.x * cos(yaw) + p.z * sin(yaw); val z1 = -p.x * sin(yaw) + p.z * cos(yaw)
        return Vector3(x1, p.y * cos(TILT) - z1 * sin(TILT), p.y * sin(TILT) + z1 * cos(TILT))
    }
    private fun spotWorld(id: String): Vector3? = places[id]?.let { globeCentre() + turn(unit(it.lon, it.lat)) * R }
    private fun facing(id: String): Boolean {
        val pl = places[id] ?: return false
        val n = turn(unit(pl.lon, pl.lat))
        val c = globeCentre(); val eye = Gaze.eye ?: Vector3(0f, Layout.eye, 0f)
        val to = (eye - c).normalized()
        return n.x * to.x + n.y * to.y + n.z * to.z > 0.15f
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
    private fun globeReady() = gridMesh != null && capsMesh != null && landMeshes.size == LAND_CHUNKS && namesMesh != null && homeNameMesh != null && haloMesh != null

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
        } else {
            val pls = routePuzzle()?.places?.associateBy { it.id } ?: emptyMap()
            // Watched regions: red rings over the links the route must not take.
            val watched = listOf("you" to "door", "you" to "gru", "you" to "lon", "rek" to "nbo", "gru" to "sin", "nbo" to "door", "lon" to "nbo", "mex" to "gru", "syd" to "sin", "cai" to "sin")
            capsMesh = MeshBuilder().apply {
                for ((a, b) in watched) {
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
            tappable(e, Vector3(0.035f, 0.035f, 0.035f), Target.Spot(pl.id))
            pv.addChild(e)
            spots[pl.id] = e to mat
        }
        // The names: home's in ice white, the rest in one mesh.
        pv.addChild(sorted(ModelEntity(homeNameMesh!!, textMat(P_ICE)), -297f).place(Vector3(0f, 0f, 0f)))
        pv.addChild(sorted(ModelEntity(namesMesh!!, textMat(P_CYAN)), -297f).place(Vector3(0f, 0f, 0f)))
        // A ring round the globe, facing the player, and a slab behind it that takes the drags that turn it.
        val halo = haloMesh!!
        h.addChild(sorted(ModelEntity(halo, glow(P_CYAN, 0.3f)), -302f).place(globeCentre()))
        val slab = Entity().place(globeCentre() + Vector3(0f, 0f, -0.02f))
        tappable(slab, Vector3(2.2f * R, 2.2f * R, 0.02f), Target.Body)
        h.addChild(slab)
        traceE = sorted(ModelEntity(MeshResource.createSphere(0.009f).also { owned += it }, glow(P_RED, 1f)), -296f).place(PARKED).also { pv.addChild(it) }
        // Face the Atlantic: home, Reykjavik and São Paulo in front; Singapore and the door round the back.
        yaw = Math.toRadians(35.0).toFloat(); yawTo = yaw
    }

    private fun rebuildChain(ids: List<String>, partial: Float = 1f) {
        val key = ids.joinToString(",") + "|" + (partial * 20).toInt()
        if (key == chainKey) return
        chainKey = key
        chainE?.let { runCatching { it.removeFromParent() } }; chainMesh?.let { runCatching { it.close() } }
        chainE = null; chainMesh = null
        if (ids.size < 2) return
        val m = MeshBuilder().apply {
            for (k in 0 until ids.size - 1) {
                val a = places[ids[k]] ?: continue; val b = places[ids[k + 1]] ?: continue
                arc(unit(a.lon, a.lat), unit(b.lon, b.lat), 0.0028f)
            }
        }.build("hackChain")
        chainMesh = m
        chainE = sorted(ModelEntity(m, glow(P_GREEN, 0.95f)), -298f).place(Vector3(0f, 0f, 0f)).also { pivot?.addChild(it) }
    }

    private fun rebuildPreview(from: String?, to: String?, safe: Boolean) {
        val key = "$from>$to:$safe"
        if (key == previewKey) return
        previewKey = key
        previewE?.let { runCatching { it.removeFromParent() } }; previewMesh?.let { runCatching { it.close() } }
        previewE = null; previewMesh = null
        val a = places[from ?: return] ?: return; val b = places[to ?: return] ?: return
        val m = MeshBuilder().apply { arc(unit(a.lon, a.lat), unit(b.lon, b.lat), 0.0018f) }.build("hackPreview")
        previewMesh = m
        previewE = sorted(ModelEntity(m, glow(if (safe) P_GREEN else P_RED, 0.55f)), -298f).place(Vector3(0f, 0f, 0f)).also { pivot?.addChild(it) }
    }

    private fun syncGlobe(play: Play, dt: Float, dim: Float) {
        val route = routePuzzle() ?: return
        val decoys = play.puzzle as? Puzzle.Decoys
        val path = if (decoys != null) Play.routePath(route) else play.chain
        rebuildChain(path)
        // Turn toward what matters: the end of the route as it grows, or the relay the trace is heading for.
        if (dragging != Target.Body) {
            if (decoys != null) {
                val id = decoys.relays.getOrNull(play.heading()) ?: route.start
                places[id]?.let { yawTo = -Math.toRadians(it.lon.toDouble()).toFloat() }
            } else if (Game.hackMoves != seenMoves) {
                seenMoves = Game.hackMoves
                places[play.chain.last()]?.let { yawTo = -Math.toRadians(it.lon.toDouble()).toFloat() }
            }
            var d = yawTo - yaw
            while (d > PI) d -= (2 * PI).toFloat(); while (d < -PI) d += (2 * PI).toFloat()
            yaw += d * (dt * 2.5f).coerceAtMost(1f)
        }
        pivot?.move(globeCentre(), Quat(Vector3(1f, 0f, 0f), TILT) * Quat(UP, yaw))
        val pulse = 0.5f + 0.5f * sin(time * 6f)
        watchMat?.setOpacity(dim * (0.25f + 0.2f * pulse))
        val lookedAt = if (decoys == null && !play.solved) {
            val ids = spots.keys.toList()
            Gaze.pick(ids.map { if (facing(it)) spotWorld(it) else null }).takeIf { it >= 0 }?.let { ids[it] }
        } else null
        val end = play.chain.lastOrNull()
        if (lookedAt != null && end != null && lookedAt != end && lookedAt !in play.chain)
            rebuildPreview(end, lookedAt, route.isSafe(end, lookedAt) && !(end == route.start && lookedAt == route.goal))
        else rebuildPreview(null, null, false)
        for ((id, v) in spots) {
            val (_, mat) = v
            val relay = decoys?.relays?.indexOf(id) ?: -1
            val tone = when {
                relay >= 0 && relay in play.burned -> P_RED
                relay >= 0 && relay in play.decoyed -> P_AMBER
                decoys != null && relay == play.heading() -> P_AMBER
                id == route.goal -> if (play.solved) P_GREEN else P_AMBER
                id in path -> P_GREEN
                id == lookedAt -> P_ICE
                else -> P_CYAN
            }
            mat.setBaseColor(tone)
            mat.setOpacity(dim * if (decoys != null && relay == play.heading() && relay !in play.decoyed) 0.5f + 0.5f * pulse else 0.9f)
        }
        // The trace walking home, and the false trail it is chasing.
        val tr = traceE
        if (decoys != null && tr != null) {
            val chainBack = path.asReversed() // door, sin, nbo, gru, rek, you
            val leg = play.heading().coerceAtMost(chainBack.size - 2)
            val a = places[chainBack[leg]]!!; val b = places[chainBack[leg + 1]]!!
            val at = if (play.holdLeft > 0f) 1f else play.legDone()
            tr.move(arcPoint(unit(a.lon, a.lat), unit(b.lon, b.lat), at), null, 1f + 0.4f * pulse)
            tr.fade(dim)
        } else tr?.move(PARKED)
        if (wordsReady) textMats.forEach { it.setOpacity(dim) }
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
            is Target.Spot -> {
                if (!facing(t.id)) return true
                val decoys = Game.hackPlay?.puzzle as? Puzzle.Decoys
                if (decoys != null) decoys.relays.indexOf(t.id).takeIf { it >= 0 }?.let { Game.hackMove(Move.Decoy(it)) }
                else Game.hackMove(Move.Link(t.id))
            }
            Target.Body -> {}
        }
        return true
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
                yaw += d.x / R; yawTo = yaw; turned += abs(d.x)
                if (turned > 0.02f) dragMovedAt = System.currentTimeMillis()
            }
            else -> {}
        }
    }

    fun dragEnd() { if (dragging != null) Log.i(Game.TAG, "hack puzzle: drag let go, ${"%.2f".format(turned)} left over"); dragging = null }

    /** Whether a drag is on the puzzle. */
    val busy: Boolean get() = dragging != null
}
