package com.jamesashley.agentjones.scene

import android.util.Log
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.core.Look
import com.jamesashley.agentjones.platform.RoomScan
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * "Outside" (end of chapter 2): Kevin's camera, lifted into points, swung onto the player's own room.
 *
 * The cloud is the headset's mesh of the real room ([RoomScan]) sampled into points, plus Kevin at a desk placed
 * against the side of the room with more space, facing the wall, his webcam on the far edge of the desk looking back
 * at him. Every point is built where it really is (the root's frame) under one [swing] entity. Shown "lifted", the
 * swing carries the webcam's pose W onto the head's pose H (yaw θ and a shift): Kevin sits ahead facing the player,
 * the room behind him. Undoing that is one turn about one point on the floor (the pivot C, where (I - R(θ)) C = t),
 * so the swing eases from s = 1 to 0 and every point lands on the wall it came from. The dome then thins so the real
 * room shows under the points, and the room's points fade, leaving Kevin typing off to one side.
 *
 * [update] follows [Game.look]: WINDOW (built, hidden), LIFTED (revealed from Kevin outward), OUTSIDE (the swing,
 * then the landing), anything else (faded out and taken down).
 */
class Outside(private val root: Entity, private val scan: RoomScan, private val context: android.content.Context) {
    private enum class Kind { ROOM, KEVIN, LATE, ARM_L, ARM_R, HEAD }
    private class ChunkData(val kind: Kind, val points: PointCloud.Points, val from: Int, val to: Int, val centre: Vector3, val radius: Float)
    private class Chunk(val data: ChunkData, val entity: Entity, val mesh: MeshResource, var revealAt: Float = 0f)

    /** Everything worked out off the main thread before the meshes are made. */
    private class Plan(val chunks: List<ChunkData>, val webcam: Vector3, val webcamYaw: Float, val head: Vector3, val eye: Vector3,
                       val yaw: Float, val right: Vector3, val forward: Vector3, val seat: Vector3, val floor: Float,
                       val kevin: KevinCloud?, val kevinRgb: FloatArray?, val panelAt: Vector3, val panelTurn: Quat, val panelW: Float, val panelH: Float) {
        fun real(l: Vector3) = seat + right * l.x + UP * l.y + forward * l.z
    }
    private val cam = CamPanel(context)
    private var bodyTried = false
    private var body: BodyMesh? = null
    private var bodyEntity: Entity? = null
    private var bodyXyz = FloatArray(0)
    private var bodyClock = 0f

    private var state = State.IDLE
    private enum class State { IDLE, PREPARING, BUILDING, READY }
    private var plan: Plan? = null
    private val chunks = ArrayList<Chunk>()
    private var swing: Entity? = null
    private var material: UnlitMaterial? = null
    private var built = 0
    private var generation = 0

    // The lifted pose: the turn θ, the pivot C and the lift dy (captured when the cloud is first shown).
    private var theta = 0f
    private var pivot = Vector3(0f, 0f, 0f)
    private var shift = Vector3(0f, 0f, 0f)
    private var slide = false
    private var dy = 0f
    private var posed = false

    private var time = 0f
    private var liftedAt = -1f
    private var outsideAt = -1f
    private var leaving = -1f
    private var roomLevel = 1f
    /** How far the swing has got back to the real room: 1 lifted, 0 landed. */
    var s = 1f
        private set

    /** The dome's darkness this scene wants, or null when it is not up. */
    var darkness: Float? = null
        private set
    /** Where the Harness waits once the room has landed (beside Kevin), or null. */
    var perch: Vector3? = null
        private set
    /** Called with lift, swing and land as they happen (the sounds). */
    var onCue: ((String) -> Unit)? = null
    /** True once the cloud has landed on the real room (for the sounds and the log). */
    var landed = false
        private set

    private fun active(look: Look) = look == Look.WINDOW || look == Look.LIFTED || look == Look.OUTSIDE

    /** One frame. [eye] and [yaw]: the head in the root's frame now (null when not tracked). */
    fun update(dt: Float, look: Look, blackout: Boolean, eye: Vector3?, yaw: Float, scope: CoroutineScope) {
        time += dt
        if (blackout && state != State.IDLE) { takeDown("blackout"); return }
        if (active(look)) {
            leaving = -1f
            if (state == State.IDLE) prepare(eye ?: Vector3(0f, Layout.eye, 0f), if (eye != null) yaw else 0f, scope)
        } else if (state != State.IDLE) {
            if (leaving < 0f) leaving = time
            if (time - leaving > LEAVE_S || state != State.READY) { takeDown("look $look"); return }
        }
        if (state == State.BUILDING) buildOne()
        darkness = when {
            !active(look) -> null
            look == Look.WINDOW -> 0.97f
            look == Look.LIFTED -> 1f
            else -> if (landed) LANDED_DARK else 1f
        }
        if (state != State.READY) return
        val p = plan ?: return

        // The lifted pose is the head's when the scene began: the webcam's picture hangs there, and the points replace it.
        if (!posed) pose(p, p.eye, p.yaw)
        if (look == Look.WINDOW && !cam.up && liftedAt < 0f) swing?.let { cam.show(it, p.panelAt, p.panelTurn, p.panelW, p.panelH) }
        if (look == Look.LIFTED || look == Look.OUTSIDE) { if (liftedAt < 0f) { liftedAt = time; Log.i(Game.TAG, "outside: lifted"); onCue?.invoke("lift") } }
        // The picture gives way to the points: it fades as they come in, then comes down.
        if (liftedAt >= 0f && cam.up) {
            val k = ((time - liftedAt) / PANEL_FADE_S).coerceIn(0f, 1f)
            cam.fade(1f - k)
            if (k >= 1f) cam.stop()
        }
        if (leaving >= 0f) cam.stop()
        if (look == Look.OUTSIDE && outsideAt < 0f) { outsideAt = time; Log.i(Game.TAG, "outside: the swing begins"); onCue?.invoke("swing") }

        // The swing: held a moment, then eased home over SWING_S.
        val ts = if (outsideAt < 0f) -1f else time - outsideAt
        s = if (ts < 0f) 1f else 1f - smooth(((ts - SWING_HOLD) / SWING_S).coerceIn(0f, 1f))
        if (!landed && ts > SWING_HOLD + SWING_S) { landed = true; Log.i(Game.TAG, "outside: landed on the room"); onCue?.invoke("land") }
        place(s)

        // The room's points thin once landed, so Kevin stands out in the real room.
        roomLevel += ((if (landed) ROOM_LANDED else 1f) - roomLevel) * (dt / 2.5f).coerceAtMost(1f)
        val out = if (leaving >= 0f) 1f - ((time - leaving) / LEAVE_S).coerceIn(0f, 1f) else 1f
        val tl = if (liftedAt < 0f) -1f else time - liftedAt
        for (c in chunks) {
            val reveal = if (tl < 0f) 0f else ((tl - c.revealAt) / REVEAL_S).coerceIn(0f, 1f)
            val level = when (c.data.kind) {
                Kind.ROOM -> reveal * roomLevel
                // Points that were in front of the face (around the webcam) come in once the room has swung away.
                Kind.LATE -> (1f - s / 0.3f).coerceIn(0f, 1f) * roomLevel
                else -> reveal
            }
            c.entity.fade((level * out).coerceIn(0.001f, 1f))
        }
        // Kevin's body from the flipbook, in step with his video (once that is down, on its own clock).
        val k = p.kevin; val bm = body
        if (k != null && bm != null) {
            bodyEntity?.fade(((if (tl < 0f) 0f else (tl / REVEAL_S).coerceIn(0f, 1f)) * out).coerceIn(0.001f, 1f))
            bodyClock += dt
            if (bodyClock >= 1f / 30f && tl >= 0f) {
                bodyClock = 0f
                val t = cam.seconds() ?: time
                val l = FloatArray(3)
                val r = p.right; val f = p.forward; val o = p.seat
                for (i in 0 until k.n) {
                    k.at(i, t, l, 0)
                    bodyXyz[i * 3] = o.x + r.x * l[0] + f.x * l[2]
                    bodyXyz[i * 3 + 1] = o.y + l[1]
                    bodyXyz[i * 3 + 2] = o.z + r.z * l[0] + f.z * l[2]
                }
                val face = ((p.eye - p.head).normalized() + (p.webcam - p.head).normalized()).let { if (it.len() < 0.2f) (p.eye - p.head).normalized() else it.normalized() }
                bm.update(bodyXyz, face)
            }
        }
        // Kevin types: forearms tapping, the head dipping to the keys now and then.
        val t = time
        chunks.forEach { c ->
            val off = when (c.data.kind) {
                Kind.ARM_L -> UP * (0.012f * maxOf(0f, sin(t * 11f)) + 0.004f * sin(t * 2.3f))
                Kind.ARM_R -> UP * (0.012f * maxOf(0f, sin(t * 11f + 2.1f)) + 0.004f * sin(t * 2.9f))
                Kind.HEAD -> UP * (-0.012f * maxOf(0f, sin(t * 0.9f))) + p.forward * (0.012f * maxOf(0f, sin(t * 0.9f)))
                else -> null
            }
            off?.let { c.entity.move(it) }
        }
        perch = if (look == Look.OUTSIDE && ts > SWING_HOLD + SWING_S * 0.8f) p.head + p.right * 0.5f + UP * 0.1f else null
    }

    private fun prepare(eye: Vector3, yaw: Float, scope: CoroutineScope) {
        state = State.PREPARING
        val gen = ++generation
        val pieces = scan.snapshot(root)
        val walls = RoomFit.walls
        val floorHint = Layout.floor
        Log.i(Game.TAG, "outside: preparing from ${pieces.size} mesh pieces, ${walls.size} walls; eye (%.2f, %.2f, %.2f) yaw %.0f"
            .format(eye.x, eye.y, eye.z, Math.toDegrees(yaw.toDouble())))
        scope.launch {
            val t0 = System.nanoTime()
            val p = withContext(Dispatchers.Default) { runCatching { work(pieces, walls, floorHint, eye, yaw) }.onFailure { Log.w(Game.TAG, "outside: preparing failed: $it") }.getOrNull() }
            if (gen != generation || state != State.PREPARING) return@launch
            if (p == null) { state = State.IDLE; return@launch }
            Log.i(Game.TAG, "outside: prepared ${p.chunks.size} chunks, ${p.chunks.sumOf { it.to - it.from }} points in ${(System.nanoTime() - t0) / 1_000_000} ms")
            plan = p
            material = UnlitMaterial.create(BlendingMode.ADD).apply {
                setBaseColor(Color4(1f, 1f, 1f, 1f))
                setCullingMode(MaterialCullingMode.NONE)
                setDepthWrite(false)
            }
            swing = Entity().apply { components.set(TransformComponent(Vector3(0f, 0f, 0f), Quat.identity(), Vector3(1f, 1f, 1f))) }.also { root.addChild(it) }
            built = 0
            state = State.BUILDING
        }
    }

    /** One chunk's mesh a frame (a big mesh at once held the main thread for 125-520 ms in monsters-pico). */
    private fun buildOne() {
        val p = plan ?: return
        val sw = swing ?: return
        val m = material ?: return
        if (built >= p.chunks.size && p.kevin != null && !bodyTried) {
            bodyTried = true
            val k = p.kevin
            runCatching {
                bodyXyz = FloatArray(k.n * 3)
                val bm = BodyMesh(k.n, p.kevinRgb!!, p.real(Vector3(0f, 0.8f, 0.3f)), KEVIN_POINT)
                val e = ModelEntity(bm.mesh, m).place(Vector3(0f, 0f, 0f))
                e.fade(0.001f)
                sw.addChild(e)
                body = bm; bodyEntity = e
            }.onFailure { Log.w(Game.TAG, "outside: Kevin's body did not build: $it") }
            return
        }
        if (built >= p.chunks.size) {
            // Revealed from Kevin outward when lifted.
            val far = chunks.maxOfOrNull { (it.data.centre - p.head).len() } ?: 1f
            for (c in chunks) c.revealAt = if (c.data.kind == Kind.ROOM) 0.4f + REVEAL_SPREAD * ((c.data.centre - p.head).len() / far) else 0f
            state = State.READY
            Log.i(Game.TAG, "outside: ${chunks.size} chunks built")
            return
        }
        if (built >= p.chunks.size) return
        val d = p.chunks[built++]
        val t0 = System.nanoTime()
        val r = if (d.kind == Kind.ROOM || d.kind == Kind.LATE) ROOM_POINT else KEVIN_POINT
        // Each point faces between the eye now and the webcam: the two places it is seen from (landed and lifted).
        val mesh = runCatching {
            PointCloud.mesh("${d.kind}$built", d.points, d.from, d.to, r) { c ->
                val a = (p.eye - c).normalized(); val b = (p.webcam - c).normalized()
                val s = a + b
                if (s.len() < 0.2f) a else s.normalized()
            }
        }.onFailure { Log.w(Game.TAG, "outside: chunk $built did not build: $it") }.getOrNull() ?: return
        val e = ModelEntity(mesh, m).place(Vector3(0f, 0f, 0f))
        e.fade(0.001f)
        sw.addChild(e)
        chunks += Chunk(d, e, mesh)
        val ms = (System.nanoTime() - t0) / 1_000_000
        if (ms > 30) Log.i(Game.TAG, "outside: chunk ${d.kind} of ${d.to - d.from} points took $ms ms")
    }

    /** Works out the lifted pose from the head [e], [yaw]: the turn and shift that carry the webcam onto the eye. */
    private fun pose(p: Plan, e: Vector3, yaw: Float) {
        posed = true
        theta = wrap(yaw - p.webcamYaw)
        val rot = yawQuat(theta)
        val rw = rot.rotateVector(p.webcam)
        shift = Vector3(e.x - rw.x, 0f, e.z - rw.z)
        dy = e.y - p.webcam.y
        // (I - R) C = t on the floor plan.
        val ex = rot.rotateVector(Vector3(1f, 0f, 0f)); val ez = rot.rotateVector(Vector3(0f, 0f, 1f))
        val m00 = 1f - ex.x; val m01 = -ez.x; val m10 = -ex.z; val m11 = 1f - ez.z
        val det = m00 * m11 - m01 * m10
        slide = abs(theta) < Math.toRadians(5.0) || abs(det) < 1e-4f
        if (!slide) pivot = Vector3((m11 * shift.x - m01 * shift.z) / det, 0f, (-m10 * shift.x + m00 * shift.z) / det)
        Log.i(Game.TAG, "outside: lifted pose: turn %.0f deg, shift (%.2f, %.2f), lift %.2f, %s".format(
            Math.toDegrees(theta.toDouble()), shift.x, shift.z, dy,
            if (slide) "a slide" else "pivot (%.2f, %.2f)".format(pivot.x, pivot.z)))
    }

    /** The swing at [s] (1 lifted, 0 the real room). */
    private fun place(s: Float) {
        val sw = swing ?: return
        val q = yawQuat(theta * s)
        val at = if (slide) shift * s + UP * (dy * s) else pivot - q.rotateVector(pivot) + UP * (dy * s)
        sw.move(at, q)
    }

    private fun takeDown(why: String) {
        generation++
        for (c in chunks) { runCatching { c.entity.removeFromParent() }; runCatching { c.mesh.close() } }
        chunks.clear()
        cam.stop()
        bodyEntity?.let { runCatching { it.removeFromParent() } }
        body?.let { runCatching { it.mesh.close() } }
        body = null; bodyEntity = null; bodyTried = false
        swing?.let { runCatching { it.removeFromParent() } }
        swing = null; material = null; plan = null
        state = State.IDLE; posed = false; landed = false; s = 1f
        liftedAt = -1f; outsideAt = -1f; leaving = -1f; roomLevel = 1f; perch = null; darkness = null
        Log.i(Game.TAG, "outside: taken down ($why)")
    }

    // ------------------------------------------------------------------ off the main thread

    private fun work(pieces: List<RoomScan.Piece>, walls: List<com.jamesashley.agentjones.platform.WallSpan>, floorHint: Float, eye: Vector3, yaw: Float): Plan {
        val rnd = Random(11)
        var tris = RoomScan.triangles(pieces)
        val fromMesh = tris.isNotEmpty()
        if (!fromMesh) tris = standIn(walls, floorHint)
        val bag = PointCloud.sample(tris, ROOM_POINTS, rnd)
        val floor = if (fromMesh) floorOf(bag) ?: floorHint else floorHint
        Log.i(Game.TAG, "outside: room from ${if (fromMesh) "the mesh" else if (walls.isNotEmpty()) "the walls" else "the virtual room"}: ${tris.size / 9} triangles, floor %.2f".format(floor))

        // The desk: off to one side, on clear floor, pushed back as far as it goes.
        val (bearing, dist) = placeDesk(bag, floor, eye, yaw, walls)
        val f = Vector3(-sin(bearing), 0f, -cos(bearing))
        val right = Vector3(-f.z, 0f, f.x)
        val seat = Vector3(eye.x + f.x * dist, floor, eye.z + f.z * dist)
        fun real(l: Vector3) = seat + right * l.x + UP * l.y + f * l.z
        val kevin = KevinCloud.load(context)
        val webcam = real(kevin?.webcam ?: Vector3(0f, 1.24f, 1.2f))
        // The webcam looks back along -f.
        val webcamYaw = atan2(f.x, f.z)
        val head = real(kevin?.head() ?: Vector3(0f, 1.18f, 0.02f))
        Log.i(Game.TAG, "outside: desk on the %s at %.0f deg, seat %.2f m out at (%.2f, %.2f)".format(
            if (wrap(bearing - yaw) > 0f) "left" else "right", Math.toDegrees(wrap(bearing - yaw).toDouble()), dist, seat.x, seat.z))

        // Kevin's set, drawn in his own frame (x right, y up, z toward the wall) and moved into the room.
        fun set(count: Int, build: PointCloud.Shapes.() -> Unit): PointCloud.Bag {
            val local = PointCloud.sample(PointCloud.Shapes().apply(build).tris, count, rnd)
            val out = PointCloud.Bag()
            for (i in 0 until local.n) out.add(real(local.at(i)), local.normal(i))
            return out
        }
        val stand = kevin == null
        val body = if (!stand) PointCloud.Bag() else set(6500) {
            for (sx in listOf(-0.1f, 0.1f)) {
                capsule(Vector3(sx, 0.5f, -0.06f), Vector3(sx, 0.5f, 0.36f), 0.075f)
                capsule(Vector3(sx, 0.5f, 0.38f), Vector3(sx, 0.08f, 0.42f), 0.055f)
                box(Vector3(sx, 0.04f, 0.47f), Vector3(0.1f, 0.07f, 0.24f))
                capsule(Vector3(sx * 2f, 0.97f, -0.04f), Vector3(sx * 2.2f, 0.73f, 0.1f), 0.047f)
            }
            ellipsoid(Vector3(0f, 0.76f, -0.05f), Vector3(0.19f, 0.27f, 0.12f), 14)
            capsule(Vector3(0f, 1.0f, -0.03f), Vector3(0f, 1.08f, 0f), 0.05f)
        }
        val headPts = if (!stand) PointCloud.Bag() else set(1600) {
            ellipsoid(Vector3(0f, 1.18f, 0.02f), Vector3(0.085f, 0.11f, 0.1f), 14)
            ellipsoid(Vector3(0f, 1.23f, -0.01f), Vector3(0.09f, 0.07f, 0.1f), 10)
        }
        fun arm(sx: Float) = if (!stand) PointCloud.Bag() else set(1000) {
            capsule(Vector3(sx * 2.2f, 0.73f, 0.1f), Vector3(sx * 1.3f, 0.78f, 0.42f), 0.038f)
            ellipsoid(Vector3(sx * 1.2f, 0.785f, 0.48f), Vector3(0.045f, 0.02f, 0.07f), 8)
        }
        val armL = arm(-0.1f); val armR = arm(0.1f)
        val furniture = if (!stand) PointCloud.Bag() else set(4500) {
            // Chair.
            box(Vector3(0f, 0.44f, -0.02f), Vector3(0.46f, 0.05f, 0.44f))
            box(Vector3(0f, 0.78f, -0.26f), Vector3(0.44f, 0.5f, 0.04f))
            cylinder(Vector3(0f, 0.23f, -0.02f), 0.03f, 0.4f, 8)
            for (k in 0 until 5) { val a = k * 2 * Math.PI / 5; box(Vector3(0.22f * cos(a).toFloat(), 0.04f, -0.02f + 0.22f * sin(a).toFloat()), Vector3(0.05f, 0.04f, 0.05f)) }
            // Desk, keyboard, mug, the basil seedlings he has not planted.
            box(Vector3(0f, 0.74f, 0.85f), Vector3(1.3f, 0.03f, 0.8f))
            for (sx in listOf(-0.6f, 0.6f)) for (sz in listOf(0.5f, 1.21f)) box(Vector3(sx, 0.37f, sz), Vector3(0.04f, 0.72f, 0.04f))
            box(Vector3(0f, 0.765f, 0.55f), Vector3(0.44f, 0.02f, 0.15f))
            cylinder(Vector3(0.42f, 0.8f, 0.62f), 0.04f, 0.1f, 10)
            box(Vector3(-0.45f, 0.78f, 0.8f), Vector3(0.3f, 0.05f, 0.2f))
            for (k in 0 until 6) ellipsoid(Vector3(-0.55f + 0.1f * (k % 3), 0.84f, 0.74f + 0.1f * (k / 3)), Vector3(0.035f, 0.04f, 0.035f), 6)
        }
        // The monitor and the webcam on it: where the player's eye is when lifted, so shown only once swung away.
        val monitor = if (!stand) PointCloud.Bag() else set(700) {
            box(Vector3(0f, 1.02f, 1.2f), Vector3(0.6f, 0.36f, 0.03f))
            box(Vector3(0f, 0.8f, 1.22f), Vector3(0.06f, 0.1f, 0.06f))
        }

        // The flipbook's set: the monitor with the near points, the rest with Kevin.
        val setShade = ArrayList<Float>()
        if (kevin != null) for (i in 0 until kevin.setFlag.size) {
            val q = real(Vector3(kevin.setXyz[i * 3], kevin.setXyz[i * 3 + 1], kevin.setXyz[i * 3 + 2]))
            if (kevin.setFlag[i].toInt() == 1) monitor.add(q, UP) else { furniture.add(q, UP); setShade += kevin.setShade[i] }
        }

        // Colours: the lidar ramp by height above the floor; Kevin's set brighter, toward white.
        fun colour(b: PointCloud.Bag, white: Float, gain: Float): PointCloud.Points {
            val rgb = FloatArray(b.n * 3)
            for (i in 0 until b.n) {
                val (r, g, bl) = PointCloud.turbo((b.xyz[i * 3 + 1] - floor) / RAMP_H)
                val k = gain * (0.7f + 0.35f * rnd.nextFloat())
                rgb[i * 3] = (r + (1f - r) * white) * k; rgb[i * 3 + 1] = (g + (1f - g) * white) * k; rgb[i * 3 + 2] = (bl + (1f - bl) * white) * k
            }
            return PointCloud.Points(b.xyz.copyOf(b.n * 3), rgb)
        }

        // The room: points near the webcam would be in the player's face when lifted (LATE); the rest by bearing.
        val near = PointCloud.Bag(); val far = PointCloud.Bag()
        for (i in 0 until bag.n) { val q = bag.at(i); if ((q - webcam).len() < NEAR_WEBCAM) near.add(q, bag.normal(i)) else far.add(q, bag.normal(i)) }
        for (i in 0 until monitor.n) near.add(monitor.at(i), monitor.normal(i))
        val chunks = ArrayList<ChunkData>()
        fun split(kind: Kind, pts: PointCloud.Points) {
            if (pts.size == 0) return
            // Sorted by bearing from the eye: each chunk a wedge, never a ring (a ring-wide mesh was culled here).
            val order = (0 until pts.size).sortedBy { val q = pts.at(it); atan2(q.x - eye.x, q.z - eye.z) }
            val xyz = FloatArray(pts.size * 3); val rgb = FloatArray(pts.size * 3)
            for ((k, i) in order.withIndex()) for (c in 0 until 3) { xyz[k * 3 + c] = pts.xyz[i * 3 + c]; rgb[k * 3 + c] = pts.rgb[i * 3 + c] }
            val sorted = PointCloud.Points(xyz, rgb)
            var from = 0
            while (from < sorted.size) {
                val to = minOf(sorted.size, from + CHUNK)
                var c = Vector3(0f, 0f, 0f)
                for (i in from until to) c = c + sorted.at(i)
                c = c * (1f / (to - from))
                var rad = 0f
                for (i in from until to) rad = maxOf(rad, (sorted.at(i) - c).len())
                chunks += ChunkData(kind, sorted, from, to, c, rad)
                from = to
            }
        }
        split(Kind.KEVIN, colour(body, KEVIN_WHITE, 1f))
        split(Kind.HEAD, colour(headPts, KEVIN_WHITE, 1f))
        split(Kind.ARM_L, colour(armL, KEVIN_WHITE, 1f))
        split(Kind.ARM_R, colour(armR, KEVIN_WHITE, 1f))
        split(Kind.KEVIN, colour(furniture, 0.15f, 0.9f).also { pts ->
            // The flipbook's furniture keeps a little of its own light and dark.
            for (i in setShade.indices) for (c in 0 until 3) pts.rgb[i * 3 + c] *= 0.55f + 0.7f * setShade[i]
        })
        split(Kind.ROOM, colour(far, 0f, ROOM_GAIN))
        split(Kind.LATE, colour(near, 0f, ROOM_GAIN))
        // Kevin's own points: the ramp by height, toward white, lit by his texture (so a face, hair, a shirt read).
        val kevinRgb = kevin?.let { k ->
            FloatArray(k.n * 3).also { c ->
                for (i in 0 until k.n) {
                    val (r, g, bl) = PointCloud.turbo((k.pos[0][i * 3 + 1]) / RAMP_H)
                    val lit = (0.35f + 1.1f * k.shade[i]) * (0.85f + 0.3f * rnd.nextFloat())
                    c[i * 3] = (r + (1f - r) * KEVIN_WHITE) * lit; c[i * 3 + 1] = (g + (1f - g) * KEVIN_WHITE) * lit; c[i * 3 + 2] = (bl + (1f - bl) * KEVIN_WHITE) * lit
                }
            }
        }
        // The webcam's picture: square to its view, as far out as his face, as wide as its field of view there.
        val tilt = Math.toRadians((kevin?.tilt ?: 9f).toDouble()).toFloat()
        val faceDist = (head - webcam).len()
        val look = (f * -cos(tilt) + UP * -sin(tilt))
        val panelW = 2f * faceDist * kotlin.math.tan(Math.toRadians((kevin?.hfov ?: 62f) / 2.0)).toFloat()
        val panelH = panelW / (kevin?.aspect ?: (16f / 9f))
        val panelTurn = qmul(yawQuat(webcamYaw), Quat(Vector3(1f, 0f, 0f), -tilt))
        if (kevin != null) Log.i(Game.TAG, "outside: Kevin from the flipbook, the picture %.2f x %.2f m at %.2f m".format(panelW, panelH, faceDist))
        return Plan(chunks, webcam, webcamYaw, head, eye, yaw, right, f, seat, floor, kevin, kevinRgb, webcam + look * faceDist, panelTurn, panelW, panelH)
    }

    /** The floor: the lowest height where many points face up (5 cm bins), or null. */
    private fun floorOf(b: PointCloud.Bag): Float? {
        val bins = IntArray(60)
        for (i in 0 until b.n) {
            if (b.nrm[i * 3 + 1] < 0.85f && b.nrm[i * 3 + 1] > -0.85f) continue
            if (b.nrm[i * 3 + 1] < 0f) continue
            val k = ((b.xyz[i * 3 + 1] + 2f) / 0.05f).toInt()
            if (k in bins.indices) bins[k]++
        }
        val top = bins.max()
        if (top < 50) return null
        // The lowest well-filled height: the floor round a raised bed platform has fewer points than the platform.
        val k = bins.indexOfFirst { it >= maxOf(40f, top * 0.06f) }
        return -2f + (k + 0.5f) * 0.05f
    }

    /** How far the floor is clear from [eye] toward heading [bearing] (metres, up to 3), from the points and the walls. */
    /**
     * Where Kevin's set goes: a bearing off to one side of the heading [yaw] and the seat's distance from [eye]. Every
     * candidate's footprint (chair and desk, [FOOT_X] either side, [FOOT_BACK] behind the seat to [FOOT_FRONT] ahead of
     * it) is tested against the scan's points from [FOOT_LOW] above the floor up (a bed, a sofa, a table all count)
     * and kept [FOOT_WALL] inside the known walls. Along each bearing the seat moves out from [SEAT_MIN] while the
     * footprint stays clear, so the desk ends up against whatever stops it. Clear spots win; among them, the one
     * pushed furthest back, then the one nearest square to the side. With nowhere clear, the least-crowded spot.
     */
    private fun placeDesk(b: PointCloud.Bag, floor: Float, eye: Vector3, yaw: Float, walls: List<com.jamesashley.agentjones.platform.WallSpan>): Pair<Float, Float> {
        // The points that block, relative to the eye.
        val ox = ArrayList<Float>(); val oz = ArrayList<Float>()
        for (i in 0 until b.n) {
            val y = b.xyz[i * 3 + 1] - floor
            if (y < FOOT_LOW || y > 1.9f) continue
            val rx = b.xyz[i * 3] - eye.x; val rz = b.xyz[i * 3 + 2] - eye.z
            if (rx * rx + rz * rz > 16f) continue
            ox += rx; oz += rz
        }
        fun hits(bearing: Float, d: Float): Int {
            val fx = -sin(bearing); val fz = -cos(bearing)
            var n = 0
            for (i in ox.indices) {
                val along = ox[i] * fx + oz[i] * fz - d
                if (along < -FOOT_BACK || along > FOOT_FRONT) continue
                if (abs(ox[i] * fz - oz[i] * fx) < FOOT_X) n++
            }
            // Past a known wall counts as blocked (nothing is scanned beyond it).
            if (walls.isNotEmpty()) for (sx in listOf(-FOOT_X, FOOT_X)) for (sz in listOf(-FOOT_BACK, FOOT_FRONT)) {
                val c = RoomFit.clearance(Vector3(eye.x + fx * (d + sz) - fz * sx, eye.y, eye.z + fz * (d + sz) + fx * sx), walls)
                if (c != null && c < FOOT_WALL) n += 1000
            }
            return n
        }
        class Spot(val bearing: Float, val d: Float, val hits: Int, val off: Float)
        val spots = ArrayList<Spot>()
        for (side in listOf(1f, -1f)) for (deg in SIDE_DEGREES) {
            val bearing = yaw + side * Math.toRadians(deg.toDouble()).toFloat()
            val off = abs(deg - 100f)
            var d = SEAT_MIN
            var lastClear = -1f
            while (d <= SEAT_MAX + 1e-3f) {
                val h = hits(bearing, d)
                if (h > FOOT_ALLOW) { if (lastClear < 0f) spots += Spot(bearing, d, h, off); break }
                lastClear = d
                d += 0.05f
            }
            if (lastClear >= 0f) spots += Spot(bearing, lastClear, 0, off)
        }
        val clear = spots.filter { it.hits == 0 }
        val pick = if (clear.isNotEmpty()) clear.maxBy { it.d - it.off * 0.01f } else spots.minBy { it.hits }
        Log.i(Game.TAG, "outside: desk spot: %d of %d bearings clear, seat %.2f m out%s".format(
            clear.size, spots.size, pick.d, if (pick.hits > 0) ", NOT clear (${pick.hits} points in the way)" else ""))
        return pick.bearing to pick.d
    }

    /** Triangles for a room with no mesh: the scanned walls, else the virtual room, and a floor. */
    private fun standIn(walls: List<com.jamesashley.agentjones.platform.WallSpan>, floor: Float): FloatArray {
        val s = PointCloud.Shapes()
        val h = Layout.ROOM_HALF; val tall = Layout.ROOM_TALL
        if (walls.isNotEmpty()) for (w in walls) {
            val a = w.base - w.along * (w.width / 2); val b = w.base + w.along * (w.width / 2)
            s.tri(a, b, b + UP * w.height); s.tri(a, b + UP * w.height, a + UP * w.height)
        } else {
            s.box(Vector3(0f, floor + tall / 2, 0f), Vector3(2 * h, tall, 2 * h))
            // Something in the room besides walls: a bed-sized block and a cupboard.
            s.box(Vector3(-0.9f, floor + 0.25f, -1.2f), Vector3(1.4f, 0.5f, 1.0f))
            s.box(Vector3(1.6f, floor + 0.9f, 0.6f), Vector3(0.5f, 1.8f, 0.9f))
        }
        s.box(Vector3(0f, floor - 0.01f, 0f), Vector3(2 * h, 0.02f, 2 * h))
        return s.tris
    }

    private fun smooth(t: Float) = t * t * (3 - 2 * t)
    private fun wrap(a: Float): Float { var x = a; while (x > Math.PI) x -= (2 * Math.PI).toFloat(); while (x < -Math.PI) x += (2 * Math.PI).toFloat(); return x }

    /** The product a·b (b first, then a). */
    private fun qmul(a: Quat, b: Quat) = Quat(
        a.w * b.x + a.x * b.w + a.y * b.z - a.z * b.y,
        a.w * b.y - a.x * b.z + a.y * b.w + a.z * b.x,
        a.w * b.z + a.x * b.y - a.y * b.x + a.z * b.w,
        a.w * b.w - a.x * b.x - a.y * b.y - a.z * b.z)

    private companion object {
        const val PANEL_FADE_S = 1.6f
        const val ROOM_POINTS = 40_000
        /** How far Kevin's colours lean toward white, so he stands out a little from the room. */
        const val KEVIN_WHITE = 0.12f
        const val CHUNK = 5_000
        const val ROOM_POINT = 0.0075f
        const val KEVIN_POINT = 0.0042f
        const val ROOM_GAIN = 0.85f
        /** The ramp runs from the floor to this height. */
        const val RAMP_H = 2.4f
        /** Room points within this of the webcam are held back until the swing has moved them away from the face. */
        const val NEAR_WEBCAM = 0.45f
        /** The desk goes 100 degrees off the heading, a little behind the player's shoulder. */
        /** From the seat to the far side of the desk, and a little to spare. */
        // Kevin's chair and desk, round the seat (his frame: x right, z toward the screen), with a little room spare.
        const val FOOT_X = 0.75f
        const val FOOT_BACK = 0.42f
        const val FOOT_FRONT = 1.3f
        const val FOOT_LOW = 0.1f
        const val FOOT_WALL = 0.05f
        /** Scan points a footprint may hold and still count as clear (stray samples). */
        const val FOOT_ALLOW = 4
        const val SEAT_MIN = 0.75f
        const val SEAT_MAX = 1.7f
        val SIDE_DEGREES = listOf(70f, 80f, 90f, 100f, 110f, 120f, 130f)
        const val SWING_HOLD = 0.6f
        const val SWING_S = 7f
        const val REVEAL_S = 0.7f
        const val REVEAL_SPREAD = 2.2f
        const val LEAVE_S = 1.5f
        const val ROOM_LANDED = 0.18f
        const val LANDED_DARK = 0.3f
    }
}
