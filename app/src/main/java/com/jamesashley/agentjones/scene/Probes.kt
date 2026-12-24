package com.jamesashley.agentjones.scene

import android.util.Log
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.core.Look
import com.jamesashley.agentjones.platform.RoomScan
import com.jamesashley.agentjones.platform.WallSpan
import com.pico.spatial.core.ecs.BoundingBox
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.TransformComponent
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Chapter 6's survey of the room, from FUI Lab's Mapping Probes (`fui-lab/apps/probes`), at life size, played as the
 * walls turn to the network's purple ("First, the shape of this room."; the owner asked for it, 17-18 December).
 *
 * What it shows: four small glowing probes (the lab's design: a dark sphere with an orange band of emitter slits, two
 * fins and a cyan lens) come out ahead and to the right of the player and fly through the real room, each sweeping a fan
 * of five red-orange laser lines over the walls, floor and furniture. Where a laser touches, green-cyan points stay on
 * the real surface. Near the end every probe sends a scan pulse (three crossed rings growing to 2.6 m) and the points
 * inside it light at once. Then the probes shrink away, the points turn magenta as the circuits do, brighten a moment
 * and fade, leaving the purple walls. About 8.4 s in all; nothing waits for it.
 *
 * The probes keep 0.6 m from the eye and out of the space between the eye and the chat and caption panels (a capsule
 * round each sight line), and 0.28 m from every surface.
 *
 * The room is the headset's scan mesh ([RoomScan]) when it has one, else the scanned wall planes ([RoomFit.walls], closed
 * with a floor and a ceiling), else the game's virtual walls. It is sampled to [N] surface points when chapter 6 starts
 * (off the main thread), and the meshes are made then, one a frame. The probes' flight, their lasers' aim and what they
 * light are worked out in one go off the main thread when the show starts (the lab's own flight, fans and pulse, run
 * faster); a frame only places the probes and lasers, copies newly lit points into four dynamic meshes (one per quarter
 * round the player: a mesh ringing the player is culled wrongly) and sends at most one to the GPU every [UP_GAP] s.
 * Nothing is ever removed: unused entities are parked, so no material is closed under a later colour change. Every fade
 * is a base colour on an additive material (black adds nothing), never an opacity.
 *
 * [holding] is true until the probes are done and the points start to turn: Room keeps the cyan circuits that long, so
 * the map turns magenta with them.
 */
class Probes(private val root: Entity, private val scan: RoomScan) {
    /** Cue sounds: "boot", "launch", "pulse", "bloom" (the points turn), "land" (they fade), with a volume and a rate. */
    var onSound: ((name: String, volume: Float, rate: Float) -> Unit)? = null

    /** The show is on. */
    var playing = false
        private set

    /** Keep the walls cyan: the show is on and the points have not started to turn yet. */
    val holding: Boolean get() = playing && t < HOLD_UNTIL

    private var cur: Rig? = null
    private val queue = ArrayDeque<() -> Unit>()
    private var preparing = false
    private var generation = 0
    private var prepares = 0
    private var triedRank = -1
    private var readyFor = 0f
    private var staleFor = 0f
    private var redone = 0
    private var fakeMoved = false
    private var lastLook: Look? = null
    private var played = false
    private var inChapter = false
    private var t = 0f
    private var applied = false
    private var waitT = 0f
    private var cues = 0
    private var flight: Flight? = null
    private var upGap = 0f
    private var upNext = 0
    private var upCount = 0
    private var buildMs = 0L
    private var buildWorst = 0L
    private var buildSteps = 0

    // The probes, their lasers and pulse rings: made once (they do not depend on the room), shared by every rig.
    private val bots = ArrayList<Bot>()
    private var bandMat: UnlitMaterial? = null
    private var bodyMats = ArrayList<Pair<UnlitMaterial, Color4>>()
    private var botsBuilt = false

    private class Laser(val core: Entity, val sleeve: Entity, val dot: Entity) {
        var k = 0f
        var end = Vector3(0f, 0f, 0f)
    }

    private class Bot(val i: Int, val holder: Entity, val coreMat: UnlitMaterial, val sleeveMat: UnlitMaterial,
                      val ringCore: Entity, val ringSleeve: Entity, val ringCoreMat: UnlitMaterial, val ringSleeveMat: UnlitMaterial) {
        val lasers = ArrayList<Laser>()
        var yaw = 0f
    }

    /** One room's points. A newer room gets a new rig; the old one stays, parked. */
    private class Rig(val plan: Plan) {
        val holder = Entity()
        val chunks = ArrayList<Chunk>()
        val pointMat = light(Color4(0f, 0f, 0f, 1f))
        var broken = false
    }

    // -----------------------------------------------------------------------------------------------------------------
    // The frame

    /**
     * One frame. [look] the look while playing (null in a blackout, on the title or the menu's other screens);
     * [chapter6] chapter 6 is the one playing; [running] not paused (the show's clock stops under the menu); [eye] the
     * head in the root's frame (null untracked), [yaw] where the player faces.
     */
    fun update(dt: Float, look: Look?, chapter6: Boolean, running: Boolean, eye: Vector3?, yaw: Float, scope: CoroutineScope) {
        val e = eye ?: Vector3(0f, Layout.eye, 0f)
        // Meshes are made one a frame (each costs about 15 ms on the main thread).
        queue.removeFirstOrNull()?.let { step ->
            val t0 = System.nanoTime()
            runCatching(step).onFailure { Log.w(Game.TAG, "probes: a build step failed: $it") }
            val ms = (System.nanoTime() - t0) / 1_000_000
            buildMs += ms; buildWorst = max(buildWorst, ms); buildSteps++
        }

        if (!chapter6) {
            if (inChapter) { inChapter = false; played = false; lastLook = null; if (playing) stop("chapter left") }
            uploads(dt)
            return
        }
        if (!inChapter) { inChapter = true; redone = 0 }
        if (playing && cur?.plan?.frame != Layout.frame) stop("the room was moved")
        readyFor += dt
        if (Game.fakeMove && !fakeMoved && cur != null && readyFor > 3f) { fakeMoved = true; Game.recenter("test") }
        val avail = available()
        if (!preparing && queue.isEmpty() && !playing) {
            val have = cur?.plan?.rank ?: -1
            if (cur == null && prepares < 3 && (prepares == 0 || readyFor > 8f)) prepare(scope, e)
            // A better room turned up after the first one was laid out (the scan mesh after the wall planes, say).
            // The root was put somewhere new, or the floor turned out to be at another height: the survey is out of place.
            else if (stale() && !played && redone < 6) { staleFor += dt; if (staleFor > 1.2f) { redone++; prepare(scope, e) } }
            else if (cur != null && prepares < 3 && readyFor > 8f && avail > max(have, triedRank)) prepare(scope, e)
        }

        if (look != null) {
            if (look == Look.NETWORK && lastLook != null && lastLook != Look.NETWORK && !played) { played = true; start(scope, e, yaw) }
            lastLook = look
        } else if (playing) stop("not playing")

        if (playing) {
            val dtShow = if (running) dt else 0f
            t += dtShow
            if (t > LAUNCH_AT && !applied) {
                // The flight is still being worked out (about 0.1 s): wait for it.
                t = LAUNCH_AT; waitT += dt
                if (waitT > 2.5f) stop("the survey took too long")
            }
            if (playing) cur?.let { render(it, dtShow) }
            if (playing && t >= END) stop("done")
        }
        uploads(dt)
    }

    /** The room laid out no longer fits: the root has moved since, or the floor plane found since is elsewhere. */
    private fun stale(): Boolean {
        val p = cur?.plan ?: return false
        return p.frame != Layout.frame || Layout.floorFound?.let { abs(it - p.room.floorY) > 0.15f } == true
    }

    /** 2 a scan mesh to use, 1 wall planes, 0 neither. */
    private fun available() = when {
        scan.pieces > 0 -> 2
        RoomFit.walls.isNotEmpty() -> 1
        else -> 0
    }

    // -----------------------------------------------------------------------------------------------------------------
    // Preparing (when chapter 6 starts)

    private fun prepare(scope: CoroutineScope, eye: Vector3) {
        val gen = ++generation
        preparing = true
        staleFor = 0f
        prepares++
        readyFor = 0f
        triedRank = available()
        // The mesh's anchors are read on the main thread; everything after that is pure.
        val pieces = if (scan.pieces > 0) runCatching { scan.snapshot(root) }.getOrNull() else null
        val spans = RoomFit.walls
        val floor = Layout.floor; val plane = Layout.floorFound; val frame = Layout.frame
        Log.i(Game.TAG, "probes: preparing (${pieces?.size ?: 0} mesh pieces, ${spans.size} walls)")
        scope.launch {
            val t0 = System.nanoTime()
            val plan = withContext(Dispatchers.Default) {
                runCatching { work(pieces, spans, floor, plane, frame, eye) }.onFailure { Log.w(Game.TAG, "probes: preparing failed: $it") }.getOrNull()
            }
            if (gen != generation) return@launch
            preparing = false
            if (plan == null) return@launch
            val r = plan.room
            Log.i(Game.TAG, "probes: room from ${plan.source}: ${r.triangleCount} triangles, ${r.n} samples, x %.1f..%.1f z %.1f..%.1f y %.1f..%.1f, quarters %s, in %d ms"
                .format(r.loX, r.hiX, r.loZ, r.hiZ, r.floorY, r.ceilY, plan.quads.joinToString("/") { it.size.toString() }, (System.nanoTime() - t0) / 1_000_000))
            queueRig(plan)
        }
    }

    /** Adds a build step: steps run one a frame. */
    private fun later(step: () -> Unit) { queue.addLast(step) }

    /** Queues the probes (once) and [plan]'s point meshes, one a frame; the last step makes the rig the one shown. */
    private fun queueRig(plan: Plan) {
        val rig = Rig(plan)
        buildMs = 0L; buildWorst = 0L; buildSteps = 0
        val o = Vector3(0f, 0f, 0f)
        if (!botsBuilt) {
            botsBuilt = true
            val meshes = HashMap<String, MeshResource>()
            later {
                meshes["body"] = MeshResource.createSphere(0.03f)
                meshes["lens"] = MeshResource.createSphere(0.0065f)
                meshes["halo"] = MeshResource.createSphere(0.055f)
                meshes["dot"] = MeshResource.createSphere(0.007f)
            }
            later {
                meshes["band"] = MeshBuilder().apply {
                    ring(o, UP, 0.0305f, 0.0015f, 40); ring(Vector3(0f, 0.008f, 0f), UP, 0.0292f, 0.001f, 40); ring(Vector3(0f, -0.008f, 0f), UP, 0.0292f, 0.001f, 40)
                    ticks(o, UP, 0.0285f, 0.0345f, 18, 0.0026f)
                }.build("pr-band")
                meshes["fins"] = MeshBuilder().apply {
                    for (s in listOf(1f, -1f)) quad(Vector3(0.027f * s, 0f, 0.004f), Vector3(0.027f * s, 0f, 0.034f), Vector3(0.075f * s, 0f, 0.05f), Vector3(0.066f * s, 0f, 0.026f))
                }.build("pr-fins")
            }
            later {
                // A unit rod along +y: a laser is this, turned and scaled (width, length, width).
                meshes["rod"] = MeshBuilder().apply { rod(o, Vector3(0f, 1f, 0f), 1f) }.build("pr-rod")
                val x = Vector3(1f, 0f, 0f); val z = Vector3(0f, 0f, 1f)
                meshes["ringC"] = MeshBuilder().apply { ring(o, UP, 1f, 0.0035f, 72); ring(o, x, 1f, 0.0035f, 72); ring(o, z, 1f, 0.0035f, 72) }.build("pr-ring-c")
                meshes["ringS"] = MeshBuilder().apply { ring(o, UP, 1f, 0.014f, 72); ring(o, x, 1f, 0.014f, 72); ring(o, z, 1f, 0.014f, 72) }.build("pr-ring-s")
            }
            later {
                val body = light(Color4(0f, 0f, 0f, 1f)); val band = light(Color4(0f, 0f, 0f, 1f))
                val fins = light(Color4(0f, 0f, 0f, 1f)); val lens = light(Color4(0f, 0f, 0f, 1f)); val halo = light(Color4(0f, 0f, 0f, 1f))
                bandMat = band
                bodyMats += body to BODY; bodyMats += fins to FIN; bodyMats += lens to LENS; bodyMats += halo to HALO
                for (i in 0 until PROBES) {
                    val h = Entity().place(PARKED)
                    h.addChild(ModelEntity(meshes.getValue("halo"), halo).sorted(-260f).place(o))
                    h.addChild(ModelEntity(meshes.getValue("body"), body).sorted(-240f).place(o))
                    h.addChild(ModelEntity(meshes.getValue("band"), band).sorted(-230f).place(o))
                    h.addChild(ModelEntity(meshes.getValue("fins"), fins).sorted(-235f).place(o))
                    h.addChild(ModelEntity(meshes.getValue("lens"), lens).sorted(-225f).place(Vector3(0f, 0f, -0.03f)))
                    root.addChild(h)
                    val cm = light(Color4(0f, 0f, 0f, 1f)); val sm = light(Color4(0f, 0f, 0f, 1f))
                    val rc = light(Color4(0f, 0f, 0f, 1f)); val rs = light(Color4(0f, 0f, 0f, 1f))
                    val ringC = ModelEntity(meshes.getValue("ringC"), rc).sorted(-270f).place(PARKED).also { root.addChild(it) }
                    val ringS = ModelEntity(meshes.getValue("ringS"), rs).sorted(-271f).place(PARKED).also { root.addChild(it) }
                    val b = Bot(i, h, cm, sm, ringC, ringS, rc, rs)
                    repeat(LASERS) {
                        val core = ModelEntity(meshes.getValue("rod"), cm).sorted(-280f).place(PARKED).also { root.addChild(it) }
                        val sl = ModelEntity(meshes.getValue("rod"), sm).sorted(-285f).place(PARKED).also { root.addChild(it) }
                        val dot = ModelEntity(meshes.getValue("dot"), cm).sorted(-275f).place(PARKED).also { root.addChild(it) }
                        b.lasers += Laser(core, sl, dot)
                    }
                    bots += b
                }
            }
        }
        later { rig.holder.place(PARKED); root.addChild(rig.holder) }
        // The points: one dynamic mesh per quarter round the player, in the room's own frame (centred on its floor).
        for ((q, ids) in plan.quads.withIndex()) later {
            val (c, h) = plan.boxes[q]
            val ch = Chunk(ids, c, h, "pr-map-$q")
            rig.chunks += ch
            rig.holder.addChild(ModelEntity(ch.mesh, rig.pointMat).sorted(-250f).place(o))
        }
        later {
            if (rig.chunks.size != plan.quads.size || bots.size != PROBES) rig.broken = true
            if (rig.broken) { Log.w(Game.TAG, "probes: rig incomplete, kept the old one"); return@later }
            cur = rig
            readyFor = 0f
            Log.i(Game.TAG, "probes: ready (${plan.source}), $buildSteps steps, $buildMs ms on the main thread, longest $buildWorst ms")
        }
    }

    // -----------------------------------------------------------------------------------------------------------------
    // The show

    private fun start(scope: CoroutineScope, eye: Vector3, yaw: Float) {
        val rig = cur
        if (rig == null) { Log.i(Game.TAG, "probes: the walls turned before the survey was ready; skipped"); return }
        if (rig.plan.frame != Layout.frame) { Log.i(Game.TAG, "probes: the room was moved and is not surveyed again yet; skipped"); return }
        playing = true
        t = 0f; waitT = 0f; cues = 0; applied = false; flight = null
        for (c in rig.chunks) { c.park(); c.shown = 0; c.dirty = true; c.full = FloatArray(0); c.times = FloatArray(0) }
        for (b in bots) for (l in b.lasers) l.k = 0f
        // Where they come out: ahead and to the right, below the eyes (about 0.9 m from them).
        val fx = -sin(yaw); val fz = -cos(yaw); val rx = cos(yaw); val rz = -sin(yaw)
        val home = Vector3(eye.x + fx * 0.6f + rx * 0.45f, eye.y - 0.45f, eye.z + fz * 0.6f + rz * 0.45f)
        // The sight lines to the chat and the caption: no probe flies through them.
        val keepOut = listOf(Layout.chat(Look.NETWORK), Layout.caption(Look.NETWORK)).map { p -> eye to (p + (p - eye).normalized() * 0.1f) }
        cue(0, "boot", 0.5f, 1f)
        Log.i(Game.TAG, "probes: show starts (${rig.plan.source})")
        val gen = generation
        scope.launch {
            val t0 = System.nanoTime()
            val res = withContext(Dispatchers.Default) {
                runCatching { Survey(rig.plan, eye, home, keepOut, yaw).run() }.onFailure { Log.w(Game.TAG, "probes: survey failed: $it") }.getOrNull()
            }
            if (!playing || cur !== rig || gen != generation) return@launch
            if (res == null) { stop("no survey"); return@launch }
            for ((i, c) in rig.chunks.withIndex()) { c.full = res.fulls[i]; c.times = res.times[i] }
            flight = res
            applied = true
            val ys = (1 until res.track.size step 3).map { res.track[it] }.filter { !it.isNaN() }
            Log.i(Game.TAG, "probes: they fly %.2f to %.2f m above the floor".format((ys.minOrNull() ?: 0f) - Layout.floor, (ys.maxOrNull() ?: 0f) - Layout.floor))
            Log.i(Game.TAG, "probes: survey lit %d of %d points (%.0f%%) in %d ms".format(res.lit, rig.plan.room.n, 100f * res.lit / rig.plan.room.n, (System.nanoTime() - t0) / 1_000_000))
        }
    }

    private fun stop(why: String) {
        playing = false
        cur?.let { rig -> rig.holder.move(PARKED); rig.pointMat.setBaseColor(Color4(0f, 0f, 0f, 1f)) }
        for (b in bots) {
            b.holder.move(PARKED); b.ringCore.move(PARKED); b.ringSleeve.move(PARKED)
            for (l in b.lasers) { l.core.move(PARKED); l.sleeve.move(PARKED); l.dot.move(PARKED); l.k = 0f }
        }
        Log.i(Game.TAG, "probes: show ends ($why), $upCount uploads")
        upCount = 0
    }

    private fun cue(bit: Int, name: String, volume: Float, rate: Float) {
        if (cues and (1 shl bit) != 0) return
        cues = cues or (1 shl bit)
        onSound?.invoke(name, volume, rate)
    }

    private fun render(rig: Rig, dt: Float) {
        val p = rig.plan
        val ts = t - LAUNCH_AT
        val settle = ((t - SETTLE_AT) / SETTLE_S).coerceIn(0f, 1f)
        val fade = ((t - SETTLE_AT - SETTLE_S) / FADE_S).coerceIn(0f, 1f)

        // Newly lit points into the meshes (they go to the GPU in [uploads]).
        if (applied && ts >= 0f) for (c in rig.chunks) {
            var k = c.shown
            while (k < c.times.size && c.times[k] <= ts) k++
            if (k > c.shown) {
                System.arraycopy(c.full, c.shown * PV, c.live, c.shown * PV, (k - c.shown) * PV)
                c.shown = k; c.dirty = true
            }
        }
        rig.holder.move(p.centre, Quat.identity(), 1f)
        // Green-cyan while mapped; magenta as the circuits turn; a little brighter, then gone.
        val c = smooth(settle)
        val bright = smooth(t / 0.4f) * (if (fade <= 0f) 1f + 0.3f * c else 1.3f * (1f - smooth(fade)))
        rig.pointMat.setBaseColor(mix(GREEN, MAGENTA, c).scaled(bright))

        if (ts >= 0f) cue(1, "launch", 0.45f, 1f)
        if (ts >= PULSE_AT) cue(2, "pulse", 0.5f, 1f)
        if (t >= SETTLE_AT) cue(3, "bloom", 0.5f, 1f)
        if (fade > 0f) cue(4, "land", 0.45f, 1f)

        // The probes: out of their launch point, flying, then shrinking away as the points turn.
        val f = flight
        val exit = 1f - smooth((t - SETTLE_AT) / EXIT_S)
        val glow = 0.85f + 0.15f * sin(t * 9f)
        bandMat?.setBaseColor(BAND.scaled(glow * exit))
        for ((m, base) in bodyMats) m.setBaseColor(base.scaled(exit))
        for (b in bots) {
            val fl = f
            val at = if (fl != null && ts >= 0f && exit > 0.01f) fl.pos(b.i, ts) else null
            if (fl == null || at == null) { hide(b); continue }
            val bornK = smooth((ts - b.i * LAUNCH_GAP) / 0.3f)
            val bob = Vector3(0.008f * sin(t * 1.3f + b.i), 0.014f * sin(t * 2.1f + b.i * 1.7f), 0.006f * cos(t * 1.7f + b.i))
            val rp = at + bob
            fl.heading(b.i, ts)?.let { h -> if (abs(h.x) + abs(h.z) > 1e-3f) b.yaw = atan2(-h.x, -h.z) }
            b.holder.move(rp, Quat(UP, b.yaw) * Quat(Vector3(0f, 0f, 1f), 0.18f * sin(t * 1.7f + b.i)), max(0.001f, bornK * exit))

            // Lasers: each eases toward the surface its fan last found, and back in when there is none.
            val flick = 0.85f + 0.15f * sin(t * 31f + b.i)
            b.coreMat.setBaseColor(LASER.scaled(exit)); b.sleeveMat.setBaseColor(LASER.scaled(0.22f * exit))
            for ((k, l) in b.lasers.withIndex()) {
                val target = if (exit > 0.5f && bornK > 0.5f) fl.aim(b.i, k, ts) else null
                l.k = ease(l.k, if (target != null) 1f else 0f, dt, 0.12f)
                if (target != null) {
                    if (l.k < 0.06f) l.end = rp
                    l.end = l.end + (target - l.end) * (1f - exp(-dt * 14f))
                }
                if (l.k < 0.03f) { l.core.move(PARKED); l.sleeve.move(PARKED); l.dot.move(PARKED); continue }
                l.core.line(rp, l.end, 0.0016f * l.k * flick)
                l.sleeve.line(rp, l.end, 0.0065f * l.k)
                l.dot.move(l.end, null, 0.5f + 0.7f * l.k)
            }

            // The scan pulse: three crossed rings growing to [PULSE_R] round the probe, fading as they grow.
            val pr = (ts - (PULSE_AT + b.i * 0.05f)) * PULSE_V
            if (pr > 0f && pr < PULSE_R) {
                val k = 1f - pr / PULSE_R
                val rot = Quat(UP, t * 0.8f)
                b.ringCore.move(rp, rot, pr.coerceAtLeast(0.02f)); b.ringSleeve.move(rp, rot, pr.coerceAtLeast(0.02f))
                b.ringCoreMat.setBaseColor(LASER.scaled(1.2f * k)); b.ringSleeveMat.setBaseColor(LASER.scaled(0.3f * k))
            } else { b.ringCore.move(PARKED); b.ringSleeve.move(PARKED) }
        }
    }

    private fun hide(b: Bot) {
        b.holder.move(PARKED); b.ringCore.move(PARKED); b.ringSleeve.move(PARKED)
        for (l in b.lasers) { l.k = 0f; l.core.move(PARKED); l.sleeve.move(PARKED); l.dot.move(PARKED) }
    }

    /** Lays a unit rod from [from] to [to], [width] wide (non-uniform scale on its transform). */
    private fun Entity.line(from: Vector3, to: Vector3, width: Float) {
        val dv = to - from
        val ln = dv.len()
        if (ln < 1e-4f) { move(PARKED); return }
        components[TransformComponent::class.java]?.apply { setPosition(from); quaternion = upTo(dv); setScaleVector(Vector3(width, ln, width)) }
    }

    /** At most one point mesh to the GPU every [UP_GAP] s, in turn. */
    private fun uploads(dt: Float) {
        upGap -= dt
        if (upGap > 0f) return
        val chunks = cur?.chunks ?: return
        if (chunks.isEmpty()) return
        for (tries in chunks.indices) {
            val idx = (upNext + tries) % chunks.size
            val ch = chunks[idx]
            if (!ch.dirty) continue
            ch.dirty = false
            if (!ch.upload()) Log.w(Game.TAG, "probes: point upload refused ($idx)")
            upCount++
            upNext = idx + 1; upGap = UP_GAP
            return
        }
    }

    // -----------------------------------------------------------------------------------------------------------------
    // Point meshes

    /**
     * [ids]' points as one dynamic mesh, a triangle each (the lab's PointChunk, as [BodyMesh] does Kevin): [live] is what
     * is sent; [full] holds every point in the order they are lit ([times]), and the frame copies its lit prefix into
     * [live]. Unlit points are degenerate triangles at [PARK]. [centre], [half]: the culling box, in the room's frame.
     */
    private class Chunk(ids: IntArray, centre: Vector3, half: Vector3, name: String) {
        val n = ids.size
        val live = FloatArray(n * PV)
        var full = FloatArray(0)
        var times = FloatArray(0)
        var shown = 0
        var dirty = false
        val mesh: MeshResource

        init {
            require(n * 3 <= 65535) { "too many points for a 16-bit index" }
            val desc = RawMeshDescriptorBuilder().use { b ->
                b.streamLayout(RawMeshStreamLayout(bufferSlot = 0, stride = STRIDE * 4))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.POSITION, MeshVertexAttributeType.FLOAT3, recordByteOffset = 0))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.COLOR, MeshVertexAttributeType.FLOAT4, recordByteOffset = 12))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.UV0, MeshVertexAttributeType.FLOAT2, recordByteOffset = 28))
                    .streamAttribute(RawMeshStreamAttribute(MeshVertexAttribute.UV1, MeshVertexAttributeType.FLOAT2, recordByteOffset = 36))
                    .vertexCount(n * 3)
                    .indexCount(n * 3)
                    .indexType(MeshIndexSizeType.UNSIGNED_SHORT)
                    .isDynamic(true)
                    .boundingBox(BoundingBox(center = centre, halfExtent = half))
                    .addSubMesh(0, n * 3, 0, name, PrimitiveType.TRIANGLES)
                    .build()
            }
            park()
            mesh = desc.use { d ->
                RawMesh.create(d).use { raw ->
                    check(raw.populateVertexBuffer(0) { bb -> bb.asFloatBuffer().put(live); true }) { "vertex write refused" }
                    check(raw.populateIndicesBuffer { bb -> for (i in 0 until n * 3) bb.putShort(i * 2, i.toShort()); true }) { "index write refused" }
                    MeshResource.createWithRawMesh(raw, name)
                }
            }
        }

        /** Every point back to a degenerate triangle (CPU side only: [upload] sends it). */
        fun park() = parkInto(live, 0, n)

        fun upload(): Boolean = runCatching { mesh.updateRawMeshVertexBuffer(0) { bb -> bb.asFloatBuffer().put(live); true } }.getOrDefault(false)
    }

    // -----------------------------------------------------------------------------------------------------------------
    // The room (pure; off the main thread)

    private class Plan(val room: Samples, val source: String, val rank: Int, val frame: Int, val centre: Vector3,
                       val quads: List<IntArray>, val boxes: List<Pair<Vector3, Vector3>>)

    /**
     * The room's triangles (scan mesh, else wall planes, else the virtual walls), sampled, centred and split into
     * quarters round [eye]. [plane]: the headset's floor plane in the root's frame, if it has one; [hint]: the last one
     * known (the spans' heights are above it). [frame]: the root's place ([Layout.frame]) all this was read in.
     */
    private fun work(pieces: List<RoomScan.Piece>?, spans: List<WallSpan>, hint: Float, plane: Float?, frame: Int, eye: Vector3): Plan {
        var tris: FloatArray? = null
        var source = "virtual walls"; var rank = 0
        var floor = plane ?: hint
        if (!pieces.isNullOrEmpty()) {
            val all = RoomScan.triangles(pieces)
            val under = RoomScan.floorUnder(all, eye, plane)
            val tr = RoomScan.above(all, under)
            if (tr.size / 9 >= 300) { tris = tr; floor = under; source = "scan mesh"; rank = 2 }
        }
        if (tris == null && spans.isNotEmpty()) fromSpans(spans, floor)?.let { tris = it; source = "wall planes"; rank = 1 }
        val room = runCatching { Samples(tris ?: virtual(floor), N, floor) }.getOrElse {
            Log.w(Game.TAG, "probes: $source unusable ($it); the virtual walls instead")
            source = "virtual walls"; rank = 0
            Samples(virtual(floor), N, floor)
        }
        val centre = Vector3((room.loX + room.hiX) / 2, room.floorY, (room.loZ + room.hiZ) / 2)
        // Quarters by bearing round the player, each with its own culling box in the room's frame (point corners and the
        // 4 mm lift included).
        val q = IntArray(room.n)
        val counts = IntArray(4)
        for (i in 0 until room.n) {
            val a = atan2(room.pos[i * 3 + 2] - eye.z, room.pos[i * 3] - eye.x)
            q[i] = ((a + PI.toFloat()) / (PI.toFloat() / 2)).toInt().coerceIn(0, 3)
            counts[q[i]]++
        }
        val quads = ArrayList<IntArray>(); val boxes = ArrayList<Pair<Vector3, Vector3>>()
        for (k in 0 until 4) {
            if (counts[k] == 0) continue
            val ids = IntArray(counts[k]); var m = 0
            var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var z0 = Float.MAX_VALUE
            var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE; var z1 = -Float.MAX_VALUE
            for (i in 0 until room.n) if (q[i] == k) {
                ids[m++] = i
                val x = room.pos[i * 3] - centre.x; val y = room.pos[i * 3 + 1] - centre.y; val z = room.pos[i * 3 + 2] - centre.z
                x0 = min(x0, x); y0 = min(y0, y); z0 = min(z0, z); x1 = max(x1, x); y1 = max(y1, y); z1 = max(z1, z)
            }
            val pad = R_M + 0.05f
            quads += ids
            boxes += Vector3((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2) to Vector3((x1 - x0) / 2 + pad, (y1 - y0) / 2 + pad, (z1 - z0) / 2 + pad)
        }
        return Plan(room, source, rank, frame, centre, quads, boxes)
    }

    /** The game's virtual room, as the circuits draw it: a square [Layout.ROOM_HALF] each way, with a floor and a ceiling. */
    private fun virtual(floor: Float): FloatArray {
        val s = Soup()
        val h = Layout.ROOM_TALL; val r = Layout.ROOM_HALF
        fun p(x: Float, y: Float, z: Float) = Vector3(x, floor + y, z)
        s.quad(p(-r, 0f, -r), p(r, 0f, -r), p(r, 0f, r), p(-r, 0f, r))
        s.quad(p(-r, h, -r), p(r, h, -r), p(r, h, r), p(-r, h, r))
        s.quad(p(-r, 0f, -r), p(r, 0f, -r), p(r, h, -r), p(-r, h, -r))
        s.quad(p(-r, 0f, r), p(r, 0f, r), p(r, h, r), p(-r, h, r))
        s.quad(p(-r, 0f, -r), p(-r, 0f, r), p(-r, h, r), p(-r, h, -r))
        s.quad(p(r, 0f, -r), p(r, 0f, r), p(r, h, r), p(r, h, -r))
        return s.result()
    }

    /** The real walls (heights above the floor) with a floor and a ceiling closed over their footprint; null if too small. */
    private fun fromSpans(spans: List<WallSpan>, floorY: Float): FloatArray? {
        val s = Soup()
        var x0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var z0 = Float.MAX_VALUE; var z1 = -Float.MAX_VALUE
        var top = floorY + 2.2f
        for (w in spans) {
            val hw = w.width / 2
            val ax = w.along.x * hw; val az = w.along.z * hw
            val y0 = w.base.y + floorY
            val a = Vector3(w.base.x - ax, y0, w.base.z - az); val b = Vector3(w.base.x + ax, y0, w.base.z + az)
            s.quad(a, b, Vector3(b.x, y0 + w.height, b.z), Vector3(a.x, y0 + w.height, a.z))
            x0 = min(x0, min(a.x, b.x)); x1 = max(x1, max(a.x, b.x)); z0 = min(z0, min(a.z, b.z)); z1 = max(z1, max(a.z, b.z))
            top = max(top, y0 + w.height)
        }
        if (x1 - x0 < 1.5f || z1 - z0 < 1.5f) return null
        s.quad(Vector3(x0, floorY, z0), Vector3(x1, floorY, z0), Vector3(x1, floorY, z1), Vector3(x0, floorY, z1))
        s.quad(Vector3(x0, top, z0), Vector3(x1, top, z0), Vector3(x1, top, z1), Vector3(x0, top, z1))
        return s.result()
    }

    /** Triangles, nine floats each, in a growable array. */
    private class Soup {
        private var v = FloatArray(9 * 64)
        private var n = 0
        fun tri(a: Vector3, b: Vector3, c: Vector3) {
            if (n + 9 > v.size) v = v.copyOf(v.size * 2)
            v[n] = a.x; v[n + 1] = a.y; v[n + 2] = a.z
            v[n + 3] = b.x; v[n + 4] = b.y; v[n + 5] = b.z
            v[n + 6] = c.x; v[n + 7] = c.y; v[n + 8] = c.z
            n += 9
        }
        fun quad(a: Vector3, b: Vector3, c: Vector3, d: Vector3) { tri(a, b, c); tri(a, c, d) }
        fun result(): FloatArray = v.copyOf(n)
    }

    /**
     * The room as [n] area-weighted surface samples with normals, percentile bounds for the flight volume, and a coarse
     * grid for "what lies near here" (FUI Lab's RoomData). Pure.
     */
    private class Samples(tris: FloatArray, val n: Int, val floorY: Float) {
        val pos = FloatArray(n * 3)
        val nrm = FloatArray(n * 3)
        val triangleCount = tris.size / 9
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        var loX = 0f; var hiX = 0f; var loZ = 0f; var hiZ = 0f
        var ceilY = 2.6f
        var cs = 0.4f
        var nx = 1; var ny = 1; var nz = 1
        var ox = 0f; var oy = 0f; var oz = 0f
        var cellStart = IntArray(0)
        var cellIds = IntArray(0)
        /** The distance [nearest] found. */
        var lastD = 0f

        init { sample(tris); bounds(); grid() }

        private fun sample(t: FloatArray) {
            val count = t.size / 9
            val cum = DoubleArray(count)
            var total = 0.0
            for (i in 0 until count) {
                val o = i * 9
                val ux = t[o + 3] - t[o]; val uy = t[o + 4] - t[o + 1]; val uz = t[o + 5] - t[o + 2]
                val vx = t[o + 6] - t[o]; val vy = t[o + 7] - t[o + 1]; val vz = t[o + 8] - t[o + 2]
                val cx = uy * vz - uz * vy; val cy = uz * vx - ux * vz; val cz = ux * vy - uy * vx
                val a = 0.5 * sqrt((cx * cx + cy * cy + cz * cz).toDouble())
                total += if (a.isFinite()) a else 0.0
                cum[i] = total
            }
            require(count > 0 && total > 0.5) { "no surface" }
            val rnd = Random(11)
            for (i in 0 until n) {
                val r = rnd.nextDouble() * total
                var lo = 0; var hi = count - 1
                while (lo < hi) { val mid = (lo + hi) ushr 1; if (cum[mid] < r) lo = mid + 1 else hi = mid }
                val o = lo * 9
                var a = rnd.nextFloat(); var b = rnd.nextFloat()
                if (a + b > 1f) { a = 1f - a; b = 1f - b }
                val c = 1f - a - b
                pos[i * 3] = t[o] * c + t[o + 3] * a + t[o + 6] * b
                pos[i * 3 + 1] = t[o + 1] * c + t[o + 4] * a + t[o + 7] * b
                pos[i * 3 + 2] = t[o + 2] * c + t[o + 5] * a + t[o + 8] * b
                val ux = t[o + 3] - t[o]; val uy = t[o + 4] - t[o + 1]; val uz = t[o + 5] - t[o + 2]
                val vx = t[o + 6] - t[o]; val vy = t[o + 7] - t[o + 1]; val vz = t[o + 8] - t[o + 2]
                var nx0 = uy * vz - uz * vy; var ny0 = uz * vx - ux * vz; var nz0 = ux * vy - uy * vx
                val l = sqrt(nx0 * nx0 + ny0 * ny0 + nz0 * nz0)
                if (l < 1e-9f) { nx0 = 0f; ny0 = 1f; nz0 = 0f } else { nx0 /= l; ny0 /= l; nz0 /= l }
                nrm[i * 3] = nx0; nrm[i * 3 + 1] = ny0; nrm[i * 3 + 2] = nz0
            }
        }

        private fun bounds() {
            for (i in 0 until n) {
                val x = pos[i * 3]; val y = pos[i * 3 + 1]; val z = pos[i * 3 + 2]
                if (x < minX) minX = x; if (x > maxX) maxX = x
                if (y < minY) minY = y; if (y > maxY) maxY = y
                if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
            }
            fun pct(off: Int, q: Float): Float {
                val a = FloatArray(n) { pos[it * 3 + off] }
                a.sort()
                return a[(q * (n - 1)).toInt().coerceIn(0, n - 1)]
            }
            loX = pct(0, 0.01f); hiX = pct(0, 0.99f); loZ = pct(2, 0.01f); hiZ = pct(2, 0.99f)
            ceilY = pct(1, 0.98f)
            if (ceilY - floorY < 1.6f) ceilY = floorY + 2.4f
        }

        private fun grid() {
            var c = 0.4f
            val w = maxX - minX + 0.02f; val h = maxY - minY + 0.02f; val d = maxZ - minZ + 0.02f
            while ((w / c + 1) * (h / c + 1) * (d / c + 1) > 250_000f) c *= 1.25f
            cs = c
            ox = minX - 0.01f; oy = minY - 0.01f; oz = minZ - 0.01f
            nx = (w / c).toInt() + 1; ny = (h / c).toInt() + 1; nz = (d / c).toInt() + 1
            val cells = nx * ny * nz
            val start = IntArray(cells + 1)
            val of = IntArray(n)
            for (i in 0 until n) {
                val cell = cellOf(pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2])
                of[i] = cell; start[cell + 1]++
            }
            for (k in 0 until cells) start[k + 1] += start[k]
            val fill = start.copyOf(cells)
            val ids = IntArray(n)
            for (i in 0 until n) ids[fill[of[i]]++] = i
            cellStart = start; cellIds = ids
        }

        fun cx(x: Float) = ((x - ox) / cs).toInt().coerceIn(0, nx - 1)
        fun cy(y: Float) = ((y - oy) / cs).toInt().coerceIn(0, ny - 1)
        fun cz(z: Float) = ((z - oz) / cs).toInt().coerceIn(0, nz - 1)
        private fun cellOf(x: Float, y: Float, z: Float) = (cz(z) * ny + cy(y)) * nx + cx(x)

        /** Calls [f] with every sample in the grid cells touching the cube of half-size [r] round the spot. */
        inline fun forNear(x: Float, y: Float, z: Float, r: Float, f: (Int) -> Unit) {
            val x0 = cx(x - r); val x1 = cx(x + r); val y0 = cy(y - r); val y1 = cy(y + r); val z0 = cz(z - r); val z1 = cz(z + r)
            for (iz in z0..z1) for (iy in y0..y1) for (ix in x0..x1) {
                val cell = (iz * ny + iy) * nx + ix
                for (k in cellStart[cell] until cellStart[cell + 1]) f(cellIds[k])
            }
        }

        /** The nearest sample within [r] of the spot (its distance in [lastD]), or -1. */
        fun nearest(x: Float, y: Float, z: Float, r: Float): Int {
            var best = -1; var bd = r * r
            forNear(x, y, z, r) { id ->
                val dx = pos[id * 3] - x; val dy = pos[id * 3 + 1] - y; val dz = pos[id * 3 + 2] - z
                val d = dx * dx + dy * dy + dz * dz
                if (d < bd) { bd = d; best = id }
            }
            lastD = sqrt(bd)
            return best
        }

        fun hasPointWithin(x: Float, y: Float, z: Float, r: Float): Boolean = nearest(x, y, z, r) >= 0

        /** Whether the straight line a to b keeps [r] clear of every sample. */
        fun segmentClear(a: Vector3, b: Vector3, r: Float): Boolean {
            val dx = b.x - a.x; val dy = b.y - a.y; val dz = b.z - a.z
            val len = sqrt(dx * dx + dy * dy + dz * dz)
            val steps = max(2, (len / 0.15f).toInt())
            for (i in 1..steps) {
                val k = i.toFloat() / steps
                if (hasPointWithin(a.x + dx * k, a.y + dy * k, a.z + dz * k, r)) return false
            }
            return true
        }
    }

    // -----------------------------------------------------------------------------------------------------------------
    // The flight (pure; off the main thread): the lab's probes, launch, wander, laser fans and scan pulse, run faster.

    /**
     * A worked-out flight: [track] each probe's position at every step ([SIM_HZ] a second; NaN before it is out),
     * [heads] its heading, [aims] where each of its lasers points (NaN for none); the points per quarter in lit order.
     */
    private class Flight(val track: FloatArray, val heads: FloatArray, val aims: FloatArray, val steps: Int,
                         val fulls: List<FloatArray>, val times: List<FloatArray>, val lit: Int) {
        private fun step(ts: Float) = (ts * SIM_HZ).coerceIn(0f, steps - 1.001f)

        fun pos(i: Int, ts: Float): Vector3? {
            val f = step(ts); val s0 = f.toInt(); val w = f - s0
            val a = (s0 * PROBES + i) * 3; val b = ((s0 + 1) * PROBES + i) * 3
            if (track[a].isNaN()) return null
            if (track[b].isNaN()) return Vector3(track[a], track[a + 1], track[a + 2])
            return Vector3(track[a] + (track[b] - track[a]) * w, track[a + 1] + (track[b + 1] - track[a + 1]) * w, track[a + 2] + (track[b + 2] - track[a + 2]) * w)
        }

        fun heading(i: Int, ts: Float): Vector3? {
            val a = (step(ts).toInt() * PROBES + i) * 3
            return if (heads[a].isNaN()) null else Vector3(heads[a], heads[a + 1], heads[a + 2])
        }

        fun aim(i: Int, k: Int, ts: Float): Vector3? {
            if (ts > MAP_S) return null
            val a = ((step(ts).toInt() * PROBES + i) * LASERS + k) * 3
            return if (aims[a].isNaN()) null else Vector3(aims[a], aims[a + 1], aims[a + 2])
        }
    }

    private class Survey(private val plan: Plan, private val eye: Vector3, private val home: Vector3,
                         private val keepOut: List<Pair<Vector3, Vector3>>, private val yaw: Float) {
        private val r = plan.room
        private val rnd = Random(61)
        private val litAt = FloatArray(r.n) { NEVER }
        private val steps = (MAP_S * SIM_HZ).toInt() + 2
        private val track = FloatArray(steps * PROBES * 3) { Float.NaN }
        private val heads = FloatArray(steps * PROBES * 3) { Float.NaN }
        private val aims = FloatArray(steps * PROBES * LASERS * 3) { Float.NaN }

        private inner class Bot(val i: Int) {
            var state = 0
            var pos = home
            var prev = home
            var heading = Vector3(-sin(yaw), 0f, -cos(yaw))
            val w = arrayOf(home, home, home, home)
            var u = 0f
            var segDur = 2f
            var stateT = 0f
            var from = home; var ctl = home; var to = home
            var fanClock = i * 0.025f
            var pulseR = -1f
            var pulsed = false
            val bestD = FloatArray(LASERS)
            val bestId = IntArray(LASERS)
            /** The lasers' last hits (NaN: none), held between fans. */
            val hit = FloatArray(LASERS * 3) { Float.NaN }
            val dirs = FloatArray(LASERS * 3)
        }

        fun run(): Flight {
            val bots = Array(PROBES) { Bot(it) }
            val dt = 1f / SIM_HZ
            for (s in 0 until steps) {
                val t = s * dt
                for (b in bots) {
                    move(b, t, dt)
                    if (b.state == 2 || (b.state == 1 && b.stateT > 0.25f)) fan(b, t, dt) else b.hit.fill(Float.NaN)
                    pulse(b, t, dt)
                    if (b.state > 0) {
                        val o = (s * PROBES + b.i) * 3
                        track[o] = b.pos.x; track[o + 1] = b.pos.y; track[o + 2] = b.pos.z
                        heads[o] = b.heading.x; heads[o + 1] = b.heading.y; heads[o + 2] = b.heading.z
                        b.hit.copyInto(aims, (s * PROBES + b.i) * LASERS * 3)
                    }
                }
            }
            // Each quarter's points in the order they were lit; the unlit stay degenerate at the end.
            val fulls = ArrayList<FloatArray>(); val times = ArrayList<FloatArray>()
            var lit = 0
            for (ids in plan.quads) {
                val order = ids.sortedBy { litAt[it] }
                val full = FloatArray(ids.size * PV)
                val tm = FloatArray(ids.size)
                for ((slot, id) in order.withIndex()) {
                    tm[slot] = litAt[id]
                    if (litAt[id] == NEVER) parkInto(full, slot, 1) else { write(full, slot, id); lit++ }
                }
                fulls += full; times += tm
            }
            return Flight(track, heads, aims, steps, fulls, times, lit)
        }

        /** Point [id] as a triangle turned to its surface, in the room's frame (centred on its floor). */
        private fun write(out: FloatArray, slot: Int, id: Int) {
            val c = plan.centre
            val px = r.pos[id * 3]; val py = r.pos[id * 3 + 1]; val pz = r.pos[id * 3 + 2]
            val n = Vector3(r.nrm[id * 3], r.nrm[id * 3 + 1], r.nrm[id * 3 + 2])
            val (u, v) = basis(n)
            val h = ((py - r.floorY) / (r.ceilY - r.floorY)).coerceIn(0f, 1f)
            val j = 0.65f + 0.35f * (((id * 40503) ushr 4) and 255) / 255f
            // Near white, so the material's colour sets the hue (green-cyan, then magenta); a little warmer higher up.
            val cr = j * (0.7f + 0.3f * h); val cg = j; val cb = j * (1f - 0.25f * h)
            val mx = px - c.x + n.x * 0.004f; val my = py - c.y + n.y * 0.004f; val mz = pz - c.z + n.z * 0.004f
            for (k in 0..2) {
                val a = PI.toFloat() / 2 + k * TAU / 3
                val ca = cos(a); val sa = sin(a)
                val o = (slot * 3 + k) * STRIDE
                out[o] = mx + (u.x * ca + v.x * sa) * R_M
                out[o + 1] = my + (u.y * ca + v.y * sa) * R_M
                out[o + 2] = mz + (u.z * ca + v.z * sa) * R_M
                out[o + 3] = cr; out[o + 4] = cg; out[o + 5] = cb; out[o + 6] = 1f
                out[o + 7] = 0f; out[o + 8] = 0f; out[o + 9] = 0f; out[o + 10] = 0f
            }
        }

        /** The point of segment a-b nearest [p]. */
        private fun closest(p: Vector3, a: Vector3, b: Vector3): Vector3 {
            val ab = b - a
            val l2 = ab.x * ab.x + ab.y * ab.y + ab.z * ab.z
            if (l2 < 1e-6f) return a
            val k = (((p.x - a.x) * ab.x + (p.y - a.y) * ab.y + (p.z - a.z) * ab.z) / l2).coerceIn(0f, 1f)
            return a + ab * k
        }

        /** Inside a sight line to a panel (with [margin] more). */
        private fun blocked(p: Vector3, margin: Float): Boolean = keepOut.any { (a, b) -> dist(p, closest(p, a, b)) < KEEP_R + margin }

        private fun newWaypoint(from: Vector3): Vector3 {
            val lo = r.floorY + 0.55f
            val hi = min(r.ceilY - 0.4f, r.floorY + 2.2f).coerceAtLeast(lo + 0.2f)
            if (r.hiX - r.loX > 1.4f && r.hiZ - r.loZ > 1.4f) {
                repeat(60) {
                    val x = r.loX + 0.5f + rnd.nextFloat() * (r.hiX - r.loX - 1f)
                    val z = r.loZ + 0.5f + rnd.nextFloat() * (r.hiZ - r.loZ - 1f)
                    val y = lo + rnd.nextFloat() * (hi - lo)
                    val p = Vector3(x, y, z)
                    if (dist(p, eye) < 0.9f) return@repeat
                    if (blocked(p, 0.15f)) return@repeat
                    if (r.hasPointWithin(x, y, z, 0.4f)) return@repeat
                    if (!r.segmentClear(from, p, 0.22f)) return@repeat
                    // The straight way there should not cut through a sight line either.
                    if (blocked((from + p) * 0.5f, 0f)) return@repeat
                    return p
                }
            }
            // A small room: somewhere on a ring round the player, behind or to the side, clear of the sight lines.
            repeat(12) {
                val a = rnd.nextFloat() * TAU
                val p = Vector3(eye.x + cos(a) * 1.1f, (eye.y - 0.1f).coerceIn(lo, hi), eye.z + sin(a) * 1.1f)
                if (!blocked(p, 0.1f)) return p
            }
            return Vector3(eye.x + sin(yaw) * 1.1f, eye.y + 0.2f, eye.z + cos(yaw) * 1.1f)
        }

        private fun catmull(p0: Vector3, p1: Vector3, p2: Vector3, p3: Vector3, u: Float): Vector3 {
            val u2 = u * u; val u3 = u2 * u
            fun c(a: Float, b: Float, cc: Float, d: Float) = 0.5f * (2f * b + (-a + cc) * u + (2f * a - 5f * b + 4f * cc - d) * u2 + (-a + 3f * b - 3f * cc + d) * u3)
            return Vector3(c(p0.x, p1.x, p2.x, p3.x), c(p0.y, p1.y, p2.y, p3.y), c(p0.z, p1.z, p2.z, p3.z))
        }

        /** 0.28 m from every surface, [HEAD_R] from the eye, out of the panels' sight lines: pushed out, never integrated. */
        private fun keepClear(b: Bot) {
            val id = r.nearest(b.pos.x, b.pos.y, b.pos.z, 0.28f)
            if (id >= 0) {
                val d = r.lastD
                val nx = b.pos.x - r.pos[id * 3]; val ny = b.pos.y - r.pos[id * 3 + 1]; val nz = b.pos.z - r.pos[id * 3 + 2]
                val l = sqrt(nx * nx + ny * ny + nz * nz)
                if (l > 1e-4f) { val k = (0.28f - d) / l * 0.6f; b.pos = Vector3(b.pos.x + nx * k, b.pos.y + ny * k, b.pos.z + nz * k) }
            }
            for ((a, e) in keepOut) {
                val q = closest(b.pos, a, e)
                val d = dist(b.pos, q)
                if (d < KEEP_R) b.pos = if (d > 1e-4f) q + (b.pos - q) * (KEEP_R / d) else q + UP * KEEP_R
            }
            val dh = dist(b.pos, eye)
            if (dh < HEAD_R) b.pos = if (dh > 1e-4f) eye + (b.pos - eye) * (HEAD_R / dh) else eye + UP * HEAD_R
        }

        private fun move(b: Bot, t: Float, dt: Float) {
            b.prev = b.pos
            when (b.state) {
                0 -> if (t >= b.i * LAUNCH_GAP) {
                    b.state = 1; b.stateT = 0f
                    b.from = home; b.to = newWaypoint(home)
                    b.ctl = (b.from + b.to) * 0.5f + Vector3(0f, 0.45f, 0f)
                }
                1 -> {
                    b.stateT += dt
                    val k = (b.stateT / LAUNCH_S).coerceIn(0f, 1f)
                    val s = 1f - (1f - k) * (1f - k)
                    val a = (1f - s) * (1f - s); val bb = 2f * (1f - s) * s; val c = s * s
                    b.pos = b.from * a + b.ctl * bb + b.to * c
                    keepClear(b)
                    if (k >= 1f) {
                        b.state = 2
                        b.w[0] = b.pos; b.w[1] = b.pos; b.w[2] = newWaypoint(b.pos); b.w[3] = newWaypoint(b.w[2])
                        b.u = 0f
                        b.segDur = (dist(b.w[1], b.w[2]) / SPEED).coerceIn(0.8f, 6f)
                    }
                }
                else -> {
                    b.u += dt / b.segDur
                    if (b.u >= 1f) {
                        b.u -= 1f
                        b.w[0] = b.w[1]; b.w[1] = b.w[2]; b.w[2] = b.w[3]; b.w[3] = newWaypoint(b.w[2])
                        b.segDur = (dist(b.w[1], b.w[2]) / (SPEED + rnd.nextFloat() * 0.15f)).coerceIn(0.8f, 6f)
                    }
                    b.pos = catmull(b.w[0], b.w[1], b.w[2], b.w[3], b.u.coerceIn(0f, 1f))
                    keepClear(b)
                }
            }
            if (b.state > 0) {
                val v = (b.pos - b.prev) * (1f / dt)
                val l = v.len()
                if (l > 0.08f) b.heading = (b.heading + (v * (1f / l) - b.heading) * (1f - exp(-dt * 4f))).normalized()
            }
        }

        /** Five lasers to the nearest surface in five directions round the heading; every hit lights what is round it. */
        private fun fan(b: Bot, t: Float, dt: Float) {
            b.fanClock -= dt
            if (b.fanClock > 0f) return
            b.fanClock = FAN_DT
            val f = b.heading
            val any = if (abs(f.y) < 0.9f) UP else Vector3(1f, 0f, 0f)
            val rt = f.cross(any).normalized(); val up = rt.cross(f).normalized()
            val d = b.dirs
            d[0] = f.x; d[1] = f.y; d[2] = f.z
            for (k in 1 until LASERS) {
                val a = t * 1.5f + k * TAU / 4f + b.i
                val th = 0.5f + 0.18f * sin(t * 2.8f + k + b.i)
                val ct = cos(th); val st = sin(th)
                val ca = cos(a); val sa = sin(a)
                val dx = f.x * ct + (rt.x * ca + up.x * sa) * st
                val dy = f.y * ct + (rt.y * ca + up.y * sa) * st
                val dz = f.z * ct + (rt.z * ca + up.z * sa) * st
                val l = sqrt(dx * dx + dy * dy + dz * dz)
                d[k * 3] = dx / l; d[k * 3 + 1] = dy / l; d[k * 3 + 2] = dz / l
            }
            b.bestD.fill(FAN_RANGE); b.bestId.fill(-1)
            val px = b.pos.x; val py = b.pos.y; val pz = b.pos.z
            r.forNear(px, py, pz, FAN_RANGE) { id ->
                val dx = r.pos[id * 3] - px; val dy = r.pos[id * 3 + 1] - py; val dz = r.pos[id * 3 + 2] - pz
                val d2 = dx * dx + dy * dy + dz * dz
                if (d2 > 0.09f && d2 < FAN_RANGE * FAN_RANGE) {
                    val dd = sqrt(d2); val inv = 1f / dd
                    for (k in 0 until LASERS) {
                        val c = (dx * d[k * 3] + dy * d[k * 3 + 1] + dz * d[k * 3 + 2]) * inv
                        if (c > COS_TOL && dd < b.bestD[k]) { b.bestD[k] = dd; b.bestId[k] = id }
                    }
                }
            }
            for (k in 0 until LASERS) {
                val id = b.bestId[k]
                if (id < 0) { b.hit[k * 3] = Float.NaN; continue }
                val hx = r.pos[id * 3]; val hy = r.pos[id * 3 + 1]; val hz = r.pos[id * 3 + 2]
                b.hit[k * 3] = hx; b.hit[k * 3 + 1] = hy; b.hit[k * 3 + 2] = hz
                mapAround(hx, hy, hz, MAP_R, MAP_CAP, t)
            }
        }

        private fun mapAround(x: Float, y: Float, z: Float, rad: Float, cap: Int, t: Float) {
            var n = 0
            val r2 = rad * rad
            r.forNear(x, y, z, rad) { id ->
                if (n < cap && litAt[id] == NEVER) {
                    val dx = r.pos[id * 3] - x; val dy = r.pos[id * 3 + 1] - y; val dz = r.pos[id * 3 + 2] - z
                    if (dx * dx + dy * dy + dz * dz < r2) { litAt[id] = t; n++ }
                }
            }
        }

        /** The scan pulse: every probe sends a ring out to [PULSE_R]; whatever it passes lights. */
        private fun pulse(b: Bot, t: Float, dt: Float) {
            if (!b.pulsed && b.state > 0 && t >= PULSE_AT + b.i * 0.05f) { b.pulsed = true; b.pulseR = 0f }
            if (b.pulseR < 0f) return
            val cur = b.pulseR + dt * PULSE_V
            b.pulseR = cur
            var n = 0
            val x = b.pos.x; val y = b.pos.y; val z = b.pos.z
            r.forNear(x, y, z, cur) { id ->
                if (n < 1200 && litAt[id] == NEVER) {
                    val dx = r.pos[id * 3] - x; val dy = r.pos[id * 3 + 1] - y; val dz = r.pos[id * 3 + 2] - z
                    if (dx * dx + dy * dy + dz * dz <= cur * cur) { litAt[id] = t; n++ }
                }
            }
            if (cur >= PULSE_R) b.pulseR = -1f
        }
    }

    // -----------------------------------------------------------------------------------------------------------------
    // Mesh helpers (the lab kit's ring and ticks, on this game's MeshBuilder)

    private fun MeshBuilder.ring(c: Vector3, n: Vector3, r: Float, w: Float, seg: Int = 48) {
        val (u, v) = basis(n)
        fun p(a: Float) = c + u * (r * cos(a)) + v * (r * sin(a))
        for (i in 0 until seg) rod(p(TAU * i / seg), p(TAU * (i + 1) / seg), w)
    }

    private fun MeshBuilder.ticks(c: Vector3, n: Vector3, r0: Float, r1: Float, count: Int, w: Float) {
        val (u, v) = basis(n)
        for (i in 0 until count) {
            val a = TAU * i / count
            val d = u * cos(a) + v * sin(a)
            rod(c + d * r0, c + d * r1, w)
        }
    }

    private fun <E : Entity> E.sorted(s: Float): E { components.set(SortAsUIElementComponent(s)); return this }

    private companion object {
        /** Surface samples of the room; every one can be lit. */
        const val N = 16000
        const val PROBES = 4
        const val LASERS = 5
        /** Floats a vertex (position, colour, uv0, uv1) and a point (three vertices). */
        const val STRIDE = 11
        const val PV = 3 * STRIDE
        const val PARK = -100f
        const val NEVER = Float.MAX_VALUE
        /** A point's corner radius (the lab's room points). */
        const val R_M = 0.012f
        const val TAU = (2 * PI).toFloat()

        // The show's clock (seconds from the walls' change).
        const val LAUNCH_AT = 0.2f
        /** The flight's length (from [LAUNCH_AT]). */
        const val MAP_S = 5.6f
        const val SETTLE_AT = LAUNCH_AT + MAP_S
        /** The points turn magenta over this, then fade over [FADE_S]; the probes shrink away over [EXIT_S]. */
        const val SETTLE_S = 1.0f
        const val FADE_S = 1.6f
        const val EXIT_S = 0.6f
        /** The circuits stay cyan until the points start to turn (plus a little, so the two go together). */
        const val HOLD_UNTIL = SETTLE_AT + 0.4f
        const val END = SETTLE_AT + SETTLE_S + FADE_S
        const val UP_GAP = 0.03f

        // The flight (the lab's, about 1.8 times as fast, the fans 1.6 times as often, the pulse wider).
        const val SIM_HZ = 30f
        const val LAUNCH_GAP = 0.2f
        const val LAUNCH_S = 1.0f
        const val SPEED = 0.62f
        const val FAN_DT = 0.1f
        const val FAN_RANGE = 3.6f
        const val COS_TOL = 0.988f
        const val MAP_R = 0.22f
        const val MAP_CAP = 45
        /** When the pulse goes out (flight time), how fast it grows and how far. */
        const val PULSE_AT = 4.0f
        const val PULSE_V = 2.8f
        const val PULSE_R = 2.6f
        /** Probes keep this far from the eye, and this far from the sight lines to the chat and caption. */
        const val HEAD_R = 0.6f
        const val KEEP_R = 0.25f

        val GREEN = Color4(0.06f, 0.9f, 0.62f, 1f)
        val MAGENTA = Color4(0.85f, 0.22f, 0.95f, 1f)
        val LASER = Color4(1f, 0.30f, 0.10f, 1f)
        val BAND = Color4(1f, 0.42f, 0.14f, 1f)
        val BODY = Color4(0.10f, 0.045f, 0.04f, 1f)
        val FIN = Color4(0.45f, 0.2f, 0.12f, 1f)
        val LENS = Color4(0.5f, 1f, 0.9f, 1f)
        val HALO = Color4(0.26f, 0.08f, 0.03f, 1f)

        /** Additive unlit light: adds to what is behind; black draws nothing. Faded by darkening its colour. */
        fun light(c: Color4): UnlitMaterial = UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(c); setCullingMode(MaterialCullingMode.NONE); setDepthWrite(false)
        }

        fun Color4.scaled(k: Float) = Color4(red * k, green * k, blue * k, alpha)
        fun mix(a: Color4, b: Color4, k: Float) = Color4(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k, 1f)
        fun smooth(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        fun ease(v: Float, to: Float, dt: Float, s: Float) = v + (to - v) * (dt / s).coerceAtMost(1f)

        fun basis(n: Vector3): Pair<Vector3, Vector3> {
            val a = if (abs(n.y) < 0.9f) UP else Vector3(1f, 0f, 0f)
            val u = a.cross(n).normalized()
            return u to n.cross(u).normalized()
        }

        /** The rotation turning +y onto [dir]. */
        fun upTo(dir: Vector3): Quat {
            val d = dir.normalized()
            val axis = UP.cross(d)
            val s = axis.len()
            val c = d.y
            if (s < 1e-5f) return if (c > 0f) Quat.identity() else Quat(Vector3(1f, 0f, 0f), PI.toFloat())
            return Quat(axis * (1f / s), atan2(s, c))
        }

        /** Points [from] until [from] + [count] of [buf] as degenerate triangles parked out of the way. */
        fun parkInto(buf: FloatArray, from: Int, count: Int) {
            for (v in from * 3 until (from + count) * 3) {
                val o = v * STRIDE
                for (k in 0 until STRIDE) buf[o + k] = 0f
                buf[o + 1] = PARK; buf[o + 6] = 1f
            }
        }
    }
}
