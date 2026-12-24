package com.jamesashley.agentjones.scene

import android.util.Log
import com.jamesashley.agentjones.Game
import android.net.Uri
import com.jamesashley.agentjones.FindStage
import com.jamesashley.agentjones.core.Look
import com.jamesashley.agentjones.core.Thing
import com.jamesashley.agentjones.core.Ui
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ObjectAudioComponent
import com.pico.spatial.core.ecs.audio.AudioPlayerController
import com.pico.spatial.core.ecs.audio.Directivity
import com.pico.spatial.core.ecs.resource.AudioResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import java.io.File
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
import kotlin.math.exp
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
 * The search ([Game.finding], the script's `Beat.Find`, three times): Kevin's wallet, his copy of Tom Jones, then his
 * keys, each in points on something real behind him ([spots]). One at a time: a red ring pings where it lies (the sound
 * comes from there), a sweep runs round the room's points, and if the player faces away a bearing scale round
 * where they stand runs toward it. A tap on the ping opens the viewer ([Enhance]), which pulls in on the thing; a tap
 * on the viewer prints its outline and names it ([onFound]).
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
                       val kevin: KevinCloud?, val kevinRgb: FloatArray?, val panelAt: Vector3, val panelTurn: Quat, val panelW: Float, val panelH: Float,
                       val things: List<ThingPlan>, val halo: PointCloud.Points, val beam: PointCloud.Points) {
        fun real(l: Vector3) = seat + right * l.x + UP * l.y + forward * l.z
    }
    /** A thing to find: where it lies, its points (lying flat, y up), its longest half-side, its outline from above (x, z pairs), a point's size. */
    private class ThingPlan(val thing: Thing, val at: Vector3, val pts: PointCloud.Points, val half: Float, val lines: List<FloatArray>, val r: Float)
    private class ThingView(val plan: ThingPlan, val entity: Entity, val viewMesh: MeshResource) { var level = 0f; var foundAt = -1f }
    private val cam = CamPanel(context)
    private var bodyTried = false
    private var body: BodyMesh? = null
    private var bodyEntity: Entity? = null
    private var bodyXyz = FloatArray(0)
    private var bodyClock = 0f
    /**
     * Both hands this frame in the root's frame, as points (fingertips and palms; null: not tracked). A hand passed through Kevin once the
     * room has landed scatters the points it touches the way it moves and changes their colours; they drift, then
     * slowly come back ([stir]).
     */
    var hands: List<Vector3?> = emptyList()
    /** Kevin's head where it really is, once planned (for the emulator's make-believe hand). */
    val kevinHead: Vector3? get() = plan?.head
    private var stirOff = FloatArray(0)
    private var stirVel = FloatArray(0)
    private var stirHeat = FloatArray(0)
    private var stirRgb = FloatArray(0)
    private val handWas = arrayOfNulls<Vector3>(2 * com.jamesashley.agentjones.platform.Hands.WHOLE)
    private var stirred = 0
    private var stirSaid = 0f

    // The search: the three things, the ping's ring and its tap target, the column of light on the keys, the chevrons.
    private val things = ArrayList<ThingView>()
    private val thingMeshes = ArrayList<MeshResource>()
    private var thingsBuilt = 0
    private var thingsReady = false
    private var haloEntity: Entity? = null
    private var beamEntity: Entity? = null
    private var tapEntity: Entity? = null
    private val chevrons = ArrayList<Entity>()
    private var chevronsOut = false
    private var bearingMark: Entity? = null
    private var cur: ThingView? = null
    private var asked: Thing? = null
    private var pingAt = -1f
    private var nextPing = 0f
    private var arrowLevel = 0f
    private var ring = Vector3(0f, 0f, 0f)
    private var lastEye = Vector3(0f, 0f, 0f)
    private var lastYaw = 0f
    private val enhance = Enhance(root).apply {
        assets = context.assets
        cue = { name, volume, rate -> onSound?.invoke(name, volume, 0f, rate) }
        onDone = { cur?.let { it.foundAt = time; Log.i(Game.TAG, "outside: ${it.plan.thing} named after %.1f s".format(time - pingAt)) }; onFound?.invoke() }
    }
    // The ping's sound from where the thing lies: one spatial source, made once and replayed (see Neck).
    private var pingSource: Entity? = null
    private var pingPlayer: AudioPlayerController? = null
    private var pingTried = false
    /** Called once the thing looked for has been named. */
    var onFound: (() -> Unit)? = null
    /** A sound of the search: name, volume, pan (-1 left .. 1 right), pitch. */
    var onSound: ((String, Float, Float, Float) -> Unit)? = null
    /** Where the viewer hangs and its turn, while it is open (the read-out panel goes beside it). */
    val viewer: Pair<Vector3, Float>? get() = enhance.place

    /** A tap on [e]: the ping opens the viewer, the viewer extracts. True if it was one of ours. */
    fun tap(e: Entity?): Boolean {
        if (e == null) return false
        if (enhance.owns(e)) { enhance.tap(); return true }
        val c = cur ?: return false
        if (tapEntity?.id == e.id && asked != null && c.foundAt < 0f && !enhance.open) { openViewer(c); return true }
        return false
    }

    /**
     * A pinch made at [pt] with nothing in the hand: it counts as a tap if the hand is right at the ping or the
     * viewer, or if the player is looking at it (within about 14 degrees). The second is a safety net for the far
     * pinch, whose ray has to hit a small target across the room.
     */
    fun poke(pt: Vector3): Boolean {
        val c = cur ?: return false
        if (asked == null || c.foundAt >= 0f) return false
        fun lookedAt(q: Vector3): Boolean {
            val e = Gaze.eye ?: return false; val d = Gaze.dir ?: return false
            val v = q - e; val l = v.len()
            return l > 0.05f && (v.x * d.x + v.y * d.y + v.z * d.z) / l > 0.97f
        }
        if (enhance.open) return (enhance.near(pt) || enhance.place?.let { lookedAt(it.first) } == true) && enhance.tap()
        if ((c.plan.at - pt).len() < 0.2f || lookedAt(c.plan.at)) { openViewer(c); return true }
        return false
    }

    /** The viewer goes up between the player and the ping, a little past arm's length, facing them. */
    private fun openViewer(c: ThingView) {
        val m = material ?: return
        val v = c.plan.at - lastEye
        val l = v.len().coerceAtLeast(0.01f)
        val bearing = atan2(-v.x, -v.z)
        val at = Vector3(lastEye.x - sin(bearing) * VIEWER_DIST, lastEye.y + (v.y / l * VIEWER_DIST).coerceIn(-0.4f, 0.05f), lastEye.z - cos(bearing) * VIEWER_DIST)
        val text = when (c.plan.thing) { Thing.WALLET -> Ui.ENH_WALLET; Thing.BOOK -> Ui.ENH_BOOK; Thing.KEYS -> Ui.ENH_KEYS }.text(Game.chinese)
        Log.i(Game.TAG, "outside: ${c.plan.thing} tapped after %.1f s".format(time - pingAt))
        runCatching { pingPlayer?.let { if (it.isPlaying()) it.stop() } }     // the scan stops as the pass begins
        enhance.open(Enhance.Subject(c.plan.thing, c.viewMesh, m, c.plan.half, c.plan.lines, text.length), at, bearing)
    }

    private fun ping(c: ThingView) {
        val v = c.plan.at - lastEye
        val off = wrap(atan2(-v.x, -v.z) - lastYaw)
        val spatial = pingPlayer?.let { pl -> runCatching { pingSource?.move(c.plan.at); if (pl.isPlaying()) pl.stop(); pl.seekTo(0); pl.play() }.getOrDefault(false) } ?: false
        // A quiet flat copy panned toward it as well: the spatial one may be faint from across the room.
        onSound?.invoke("ping", if (spatial) 0.14f else 0.5f, -sin(off), 1f)
    }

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
    fun update(dt: Float, look: Look, blackout: Boolean, eye: Vector3?, yaw: Float, scope: CoroutineScope, finding: Thing? = null) {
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
        cam.update(dt)
        if (look == Look.LIFTED || look == Look.OUTSIDE) { if (liftedAt < 0f) { liftedAt = time; Log.i(Game.TAG, "outside: lifted"); onCue?.invoke("lift") } }
        // The picture gives way to the points: it fades as they come in, then comes down.
        if (liftedAt >= 0f && cam.up) {
            val k = ((time - liftedAt) / PANEL_FADE_S).coerceIn(0f, if (Game.fadeHold) 0.6f else 1f)
            // As it gives way it comes in to his face's distance, shrinking to fill the same angle: unseen from where it
            // was set up, but the points then take its place at their own depth, so a head that has moved still sees
            // them meet.
            val far = (p.panelAt - p.webcam).len()
            val near = (p.head - p.webcam).len().coerceIn(0.5f, far)
            val d = far + (near - far) * smooth((k / 0.6f).coerceIn(0f, 1f))
            cam.put(p.webcam + (p.panelAt - p.webcam) * (d / far), d / far)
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

        // The search: one thing at a time, as the script asks. A ping, a tap, the viewer, a name.
        lastEye = eye ?: p.eye; lastYaw = yaw
        if (finding == null) asked = null
        else if (finding != asked && landed && thingsReady) {
            things.firstOrNull { it.plan.thing == finding }?.let { v ->
                asked = finding; cur = v; v.foundAt = -1f
                pingAt = time; nextPing = time + PING_LEAD
                Game.findStage = FindStage.PING
                val b = wrap(atan2(-(v.plan.at.x - lastEye.x), -(v.plan.at.z - lastEye.z)) - lastYaw)
                Log.i(Game.TAG, "outside: ping for $finding at (%.2f, %.2f, %.2f), %.0f deg off the facing".format(v.plan.at.x, v.plan.at.y, v.plan.at.z, Math.toDegrees(b.toDouble())))
            }
        }
        val c = cur
        val hunting = c != null && asked != null && c.foundAt < 0f
        if (hunting && !enhance.open) {
            if (Game.findTap) { Game.findTap = false; openViewer(c!!) }
            else if (time >= nextPing) { nextPing = time + PING_S; ping(c!!) }
        } else if (hunting && Game.findTap) { Game.findTap = false; enhance.tap() }
        if (asked == null && enhance.open) enhance.close()
        enhance.update(dt)
        val viewing = enhance.open
        val searching = hunting && !viewing
        val searched = if (searching) time - pingAt else 0f

        // The room's points thin once landed, so Kevin stands out in the real room (less so while it is searched).
        roomLevel += ((if (viewing) ROOM_VIEWING else if (searching) ROOM_SEARCH else if (landed) ROOM_LANDED else 1f) - roomLevel) * (dt / 2.5f).coerceAtMost(1f)
        val out = if (leaving >= 0f) 1f - ((time - leaving) / LEAVE_S).coerceIn(0f, 1f) else 1f
        val tl = if (liftedAt < 0f) -1f else time - liftedAt
        for (c in chunks) {
            val reveal = if (tl < 0f) 0f else ((tl - c.revealAt) / REVEAL_S).coerceIn(0f, 1f)
            // The sweep: a bright spoke that goes round the room while the keys are looked for.
            val sweep = if (!searching) 0f else {
                val a = wrap(atan2(c.data.centre.x - p.eye.x, c.data.centre.z - p.eye.z) - searched * SWEEP_RATE)
                0.6f * kotlin.math.exp(-(a * a) / (SWEEP_WIDTH * SWEEP_WIDTH))
            }
            val level = when (c.data.kind) {
                Kind.ROOM -> reveal * (roomLevel + sweep)
                // Points that were in front of the face (around the webcam) come in once the room has swung away.
                Kind.LATE -> (1f - s / 0.3f).coerceIn(0f, 1f) * roomLevel
                else -> reveal
            }
            c.entity.fade((level * out).coerceIn(0.001f, 1f))
        }
        // The things: faint under the ping, bright once named; all dimmed while the viewer is up.
        for (v in things) {
            val target = when {
                v.foundAt >= 0f -> if (viewing) 0.3f else 1f
                v === c && asked != null -> if (viewing) 0.12f else 0.45f
                else -> 0f
            }
            v.level += (target - v.level) * (dt / 0.6f).coerceAtMost(1f)
            v.entity.fade((v.level * out).coerceIn(0.001f, 1f))
        }
        // The ping: a red ring that opens out from the spot with each blip (wider the longer it takes), a red dot at
        // its middle to tap; a burst when the thing is named.
        val since = c?.foundAt?.takeIf { it >= 0f }?.let { time - it } ?: -1f
        val beat = if (searching && time >= pingAt + PING_LEAD) ((time - pingAt - PING_LEAD) % PING_S) / PING_S else -1f
        haloEntity?.let { h ->
            val urge = (searched / 20f).coerceIn(0f, 1f)
            val level = when {
                c == null -> 0f
                since >= 0f -> (1f - since / 1.4f).coerceIn(0f, 1f)
                beat >= 0f -> (1f - beat) * (1f - beat) * (0.75f + 0.25f * urge)
                else -> 0f
            }
            val size = if (since >= 0f) 1f + 2.2f * smooth((since / 0.7f).coerceIn(0f, 1f)) else 0.4f + (2.2f + 1.2f * urge) * maxOf(0f, beat)
            if (c != null) h.move(c.plan.at, yawQuat(time * 0.5f), size)
            h.fade((level * out).coerceIn(0.001f, 1f))
        }
        tapEntity?.let { d ->
            if (searching) {
                d.move(c!!.plan.at + UP * 0.03f, null, 1f + 0.5f * maxOf(0f, 1f - maxOf(0f, beat) * 4f))
                d.fade((out * (0.55f + 0.45f * sin(time * 6f))).coerceIn(0.001f, 1f))
            } else d.move(PARKED)
        }
        // The column of light is for the keys alone.
        val keysFound = things.firstOrNull { it.plan.thing == Thing.KEYS }?.foundAt ?: -1f
        beamEntity?.fade((if (keysFound >= 0f && !viewing) smooth(((time - keysFound) / 0.6f).coerceIn(0f, 1f)) * 0.8f * out else 0f).coerceIn(0.001f, 1f))
        // The bearing ring: an instrument's scale of fine marks round where the player stands (it follows their place,
        // not their head). A pulse runs along it, the shorter way round, from where they face to the ping's bearing,
        // the marks standing taller as it passes; a red bracket on the ring holds the bearing itself.
        val off = if (searching) wrap(atan2(-(c!!.plan.at.x - lastEye.x), -(c.plan.at.z - lastEye.z)) - yaw) else 0f
        val nudge = searching && abs(off) > ARROW_OFF && searched > 1.5f
        arrowLevel += ((if (nudge) 1f else 0f) - arrowLevel) * (dt / 0.3f).coerceAtMost(1f)
        val under = Vector3(lastEye.x, lastEye.y - ARROW_DROP, lastEye.z)
        ring = if (arrowLevel < 0.02f) under else lerp(ring, under, (dt * 2f).coerceAtMost(1f))
        if (arrowLevel > 0.01f || nudge) {
            chevronsOut = true
            for ((i, ch) in chevrons.withIndex()) {
                val a = wrap((i * 2 * Math.PI / chevrons.size).toFloat())
                val rel = wrap(a - yaw)
                val between = rel * off > 0f && abs(rel) < abs(off) + 0.05f
                // One pulse, a little over a second from the facing to the bearing, then again.
                val at = (time * 0.85f % 1f) * abs(off)
                val pulse = if (between) exp(-((abs(rel) - at) / 0.3f).let { it * it }) else 0f
                // Every fifth mark is a long one, as on a scale.
                ch.move(ring + Vector3(-sin(a) * ARROW_R, 0f, -cos(a) * ARROW_R), yawQuat(a), (if (i % 5 == 0) 1.5f else 1f) * (1f + 2.6f * pulse))
                ch.fade((arrowLevel * (0.1f + (if (between) 0.14f else 0f) + 0.76f * pulse) * out).coerceIn(0.001f, 1f))
            }
            val b = wrap(yaw + off)
            bearingMark?.move(ring + Vector3(-sin(b) * ARROW_R, 0f, -cos(b) * ARROW_R), yawQuat(b), 1f + 0.12f * sin(time * 6f))
            bearingMark?.fade((arrowLevel * out).coerceIn(0.001f, 1f))
        } else if (chevronsOut) { chevronsOut = false; for (ch in chevrons) ch.move(PARKED); bearingMark?.move(PARKED) }

        // Kevin's body from the flipbook, in step with his video (once that is down, on its own clock).
        val k = p.kevin; val bm = body
        if (k != null && bm != null) {
            bodyEntity?.fade(((if (tl < 0f) 0f else (tl / REVEAL_S).coerceIn(0f, 1f)) * out).coerceIn(0.001f, 1f))
            bodyClock += dt
            // 30 times a second as a rule; every frame while a hand is near him or points are adrift, so the scatter
            // answers the hand at once.
            val live = stirred > 0 || (s < 0.02f && hands.any { it != null && (it - p.head).len() < STIR_NEAR })
            if ((live || bodyClock >= 1f / 30f) && tl >= 0f) {
                val step = bodyClock.coerceIn(0.004f, 0.05f)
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
                val coloured = stir(k.n, p.kevinRgb!!, step)
                bm.update(bodyXyz, face, if (coloured) stirRgb else null)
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
        // The Harness waits beside Kevin; if a ping takes a long time to find, he goes and waits over it.
        perch = when {
            look != Look.OUTSIDE || ts <= SWING_HOLD + SWING_S * 0.8f -> null
            searching && searched > HARNESS_HELP_S -> c!!.plan.at + UP * 0.3f
            else -> p.head + p.right * 0.5f + UP * 0.1f
        }
    }

    private fun prepare(eye: Vector3, yaw: Float, scope: CoroutineScope) {
        state = State.PREPARING
        val gen = ++generation
        val pieces = scan.snapshot(root)
        val walls = RoomFit.walls
        val floorHint = Layout.floor; val floorPlane = Layout.floorFound
        Log.i(Game.TAG, "outside: preparing from ${pieces.size} mesh pieces, ${walls.size} walls; eye (%.2f, %.2f, %.2f) yaw %.0f"
            .format(eye.x, eye.y, eye.z, Math.toDegrees(yaw.toDouble())))
        scope.launch {
            val t0 = System.nanoTime()
            val p = withContext(Dispatchers.Default) { runCatching { work(pieces, walls, floorHint, floorPlane, eye, yaw) }.onFailure { Log.w(Game.TAG, "outside: preparing failed: $it") }.getOrNull() }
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
        if (built >= p.chunks.size && thingsBuilt <= p.things.size) {
            // The things to find, one a frame (two meshes each: in the room, and for the viewer), then the rest.
            val i = thingsBuilt++
            runCatching {
                if (i < p.things.size) {
                    val tp = p.things[i]
                    val up = (p.eye - tp.at).normalized().let { (it + UP).normalized() }
                    val room = PointCloud.mesh("thing$i", tp.pts, 0, tp.pts.size, tp.r) { up } ?: error("no points")
                    thingMeshes += room
                    val view = PointCloud.mesh("thingView$i", tp.pts, 0, tp.pts.size, tp.r) { UP } ?: error("no points")
                    thingMeshes += view
                    things += ThingView(tp, ModelEntity(room, m).place(tp.at).also { it.fade(0.001f); sw.addChild(it) }, view)
                } else {
                    fun piece(name: String, pts: PointCloud.Points, r: Float, at: Vector3): Entity? {
                        val mesh = PointCloud.mesh(name, pts, 0, pts.size, r) { UP } ?: return null
                        thingMeshes += mesh
                        return ModelEntity(mesh, m).place(at).also { it.fade(0.001f); sw.addChild(it) }
                    }
                    haloEntity = piece("pingRing", p.halo, 0.0046f, p.things[0].at)
                    beamEntity = piece("keysBeam", p.beam, 0.0046f, p.things.first { it.thing == Thing.KEYS }.at)
                    val red = glow(Color4(1f, 0.16f, 0.12f, 1f), 0.95f)
                    val dot = MeshResource.createSphere(0.02f)
                    thingMeshes += dot
                    tapEntity = ModelEntity(dot, red).place(PARKED).also {
                        it.components.set(InteractableComponent())
                        // A generous box: the ping is across the room, and the far pinch is not a fine pointer.
                        it.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3(0.36f, 0.3f, 0.36f))), physicsMaterial = PhysicsMaterialResource()))
                        it.components.set(HoverEffectComponent())
                        root.addChild(it)
                    }
                    val z = Vector3(0f, 0f, 1f)
                    // A mark of the bearing scale, and the bracket that holds the ping's bearing (the viewer's red box, small).
                    val chevron = MeshBuilder().apply { strip(Vector3(0f, -0.016f, 0f), Vector3(0f, 0.016f, 0f), 0.004f, z) }.build("bearingMark")
                    thingMeshes += chevron
                    val scale = glow(Color4(0.45f, 0.95f, 1f, 1f), 0.95f)
                    repeat(ARROWS) { chevrons += ModelEntity(chevron, scale).place(PARKED).also { it.fade(0.001f); root.addChild(it) } }
                    val bracket = MeshBuilder().apply {
                        val w = 0.045f; val h = 0.04f; val t = 0.006f; val l = 0.016f
                        for (sx in listOf(-1f, 1f)) {
                            strip(Vector3(sx * w, -h, 0f), Vector3(sx * w, h, 0f), t, z)
                            for (sy in listOf(-1f, 1f)) strip(Vector3(sx * w, sy * h, 0f), Vector3(sx * (w - l), sy * h, 0f), t, z)
                        }
                    }.build("bearingBracket")
                    thingMeshes += bracket
                    bearingMark = ModelEntity(bracket, red).place(PARKED).also { it.fade(0.001f); root.addChild(it) }
                    if (!pingTried) {
                        pingTried = true
                        runCatching {
                            val file = Game.pingFile ?: error("no file")
                            val src = Entity()
                            src.components.set(ObjectAudioComponent().apply { volume = 1f; reverbVolume = 0.3f; directivity = Directivity(0f, 0f) })
                            root.addChild(src)
                            pingPlayer = src.prepareAudio(AudioResource.load("findPing", Uri.fromFile(File(file)), context))
                            pingSource = src
                            Log.i(Game.TAG, "outside: spatial ping ready")
                        }.onFailure { Log.w(Game.TAG, "outside: spatial ping unavailable, flat fallback: $it") }
                    }
                    thingsReady = things.size == p.things.size
                    Log.i(Game.TAG, "outside: ${things.size} things to find built")
                }
            }.onFailure { Log.w(Game.TAG, "outside: the things to find did not build: $it") }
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

    /**
     * A hand through Kevin: the points within [STIR_R] of the path a fingertip or palm took since the last step are
     * thrown the way the hand moves (and outward), heat up and take the ramp's colours; they coast, and as the heat
     * goes they are drawn back to where the flipbook has them. A point adrift is hit where it is now, so a second
     * pass throws it again. Works on [bodyXyz] in place, [h] seconds on. True while colours need writing.
     */
    private fun stir(n: Int, base: FloatArray, h: Float): Boolean {
        if (stirOff.size != n * 3) { stirOff = FloatArray(n * 3); stirVel = FloatArray(n * 3); stirHeat = FloatArray(n); stirRgb = base.copyOf(); stirred = 0 }
        val landed = s < 0.02f
        val m = hands.size.coerceAtMost(handWas.size)
        // Each hand point's path this step: from a to a + d, moving at v.
        val ax = FloatArray(m); val ay = FloatArray(m); val az = FloatArray(m)
        val dx = FloatArray(m); val dy = FloatArray(m); val dz = FloatArray(m); val dd = FloatArray(m)
        val vx = FloatArray(m); val vy = FloatArray(m); val vz = FloatArray(m); val sp = FloatArray(m)
        var paths = 0
        for (j in 0 until handWas.size) {
            val t = if (landed && j < m) hands[j] else null
            val was = handWas[j]
            handWas[j] = t
            if (t == null || was == null) continue
            val q = paths++
            ax[q] = was.x; ay[q] = was.y; az[q] = was.z
            dx[q] = t.x - was.x; dy[q] = t.y - was.y; dz[q] = t.z - was.z
            dd[q] = dx[q] * dx[q] + dy[q] * dy[q] + dz[q] * dz[q]
            var k = 1f / h
            val speed = kotlin.math.sqrt(dd[q]) * k
            if (speed > STIR_MAX) k *= STIR_MAX / speed
            vx[q] = dx[q] * k; vy[q] = dy[q] * k; vz[q] = dz[q] * k; sp[q] = minOf(speed, STIR_MAX)
        }
        if (paths == 0 && stirred == 0) return false
        val drag = exp(-STIR_DRAG * h); val cool = exp(-STIR_COOL * h)
        var live = 0; var hit = 0
        for (i in 0 until n) {
            val o = i * 3
            var heat = stirHeat[i]
            val px = bodyXyz[o] + stirOff[o]; val py = bodyXyz[o + 1] + stirOff[o + 1]; val pz = bodyXyz[o + 2] + stirOff[o + 2]
            for (q in 0 until paths) {
                // The nearest place on the hand point's path.
                var ex = px - ax[q]; var ey = py - ay[q]; var ez = pz - az[q]
                if (dd[q] > 1e-9f) {
                    val u = ((ex * dx[q] + ey * dy[q] + ez * dz[q]) / dd[q]).coerceIn(0f, 1f)
                    ex -= dx[q] * u; ey -= dy[q] * u; ez -= dz[q] * u
                }
                val d2 = ex * ex + ey * ey + ez * ez
                if (d2 > STIR_R * STIR_R) continue
                val d = kotlin.math.sqrt(d2).coerceAtLeast(0.004f); val w = 1f - d / STIR_R
                // Carried with the hand, and burst outward from it: more of both the faster it goes.
                val out = (STIR_BURST + 0.6f * sp[q]) * w / d
                stirVel[o] += (vx[q] * STIR_CARRY * w + ex * out); stirVel[o + 1] += (vy[q] * STIR_CARRY * w + ey * out); stirVel[o + 2] += (vz[q] * STIR_CARRY * w + ez * out)
                heat = maxOf(heat, 0.7f + 0.3f * w); hit++
            }
            if (heat < 0.004f && stirOff[o] == 0f && stirOff[o + 1] == 0f && stirOff[o + 2] == 0f) { stirHeat[i] = 0f; continue }
            // No faster than a thrown thing would go, however many hand points hit it.
            val v2 = stirVel[o] * stirVel[o] + stirVel[o + 1] * stirVel[o + 1] + stirVel[o + 2] * stirVel[o + 2]
            val cap = if (v2 > STIR_FAST * STIR_FAST) STIR_FAST / kotlin.math.sqrt(v2) else 1f
            // Coast while hot; the pull home comes in as the heat goes.
            val home = exp(-STIR_HOME * (1f - heat) * (1f - heat) * (1f - heat) * h)
            for (c in 0 until 3) {
                stirVel[o + c] *= drag * cap
                stirOff[o + c] = (stirOff[o + c] + stirVel[o + c] * h) * home
                bodyXyz[o + c] += stirOff[o + c]
            }
            heat *= cool
            val far = abs(stirOff[o]) + abs(stirOff[o + 1]) + abs(stirOff[o + 2])
            if (heat < 0.004f && far < 0.0006f) { heat = 0f; for (c in 0 until 3) { stirOff[o + c] = 0f; stirVel[o + c] = 0f } } else live++
            stirHeat[i] = heat
            // The colour: the ramp, running with time and differing point to point, over the point's own as the heat goes.
            val mix = (heat * 1.6f).coerceIn(0f, 1f)
            val (r, g, b) = PointCloud.turbo(((time * 0.35f + (i % 23) / 23f * 0.45f + heat * 0.5f) % 1f))
            stirRgb[o] = base[o] + (r * 1.5f - base[o]) * mix; stirRgb[o + 1] = base[o + 1] + (g * 1.5f - base[o + 1]) * mix; stirRgb[o + 2] = base[o + 2] + (b * 1.5f - base[o + 2]) * mix
        }
        if (hit > 0 && time - stirSaid > 2f) { stirSaid = time; Log.i(Game.TAG, "outside: a hand through Kevin, $hit hits, $live adrift, step ${(h * 1000).toInt()} ms") }
        val was = stirred; stirred = live
        if (was > 0 && live == 0) Log.i(Game.TAG, "outside: Kevin is whole again")
        return live > 0 || was > 0
    }

    private fun takeDown(why: String) {
        generation++
        for (c in chunks) { runCatching { c.entity.removeFromParent() }; runCatching { c.mesh.close() } }
        chunks.clear()
        cam.stop()
        bodyEntity?.let { runCatching { it.removeFromParent() } }
        body?.let { runCatching { it.mesh.close() } }
        body = null; bodyEntity = null; bodyTried = false; stirOff = FloatArray(0); stirred = 0; handWas.fill(null)
        enhance.close()
        for (e in things.map { it.entity } + listOfNotNull(haloEntity, beamEntity, tapEntity, bearingMark) + chevrons) runCatching { e.removeFromParent() }
        for (k in thingMeshes) runCatching { k.close() }
        thingMeshes.clear(); things.clear(); chevrons.clear(); chevronsOut = false; bearingMark = null
        haloEntity = null; beamEntity = null; tapEntity = null; thingsBuilt = 0; thingsReady = false
        cur = null; asked = null; pingAt = -1f; arrowLevel = 0f
        swing?.let { runCatching { it.removeFromParent() } }
        swing = null; material = null; plan = null
        state = State.IDLE; posed = false; landed = false; s = 1f
        liftedAt = -1f; outsideAt = -1f; leaving = -1f; roomLevel = 1f; perch = null; darkness = null
        Log.i(Game.TAG, "outside: taken down ($why)")
    }

    // ------------------------------------------------------------------ off the main thread

    private fun work(pieces: List<RoomScan.Piece>, walls: List<com.jamesashley.agentjones.platform.WallSpan>, floorHint: Float, floorPlane: Float?, eye: Vector3, yaw: Float): Plan {
        val rnd = Random(11)
        var tris = RoomScan.triangles(pieces)
        // Upstairs the scan can hold the storey below (a stairwell): only what is above the player's own floor counts.
        if (tris.isNotEmpty()) tris = RoomScan.above(tris, RoomScan.floorUnder(tris, eye, floorPlane))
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

        // Kevin's set (the flipbook's set points join [furniture] below), drawn in his own frame (x right, y up, z toward the wall) and moved into the room.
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

        // The room as a lidar scanned it, from a scanner on a stand beside the player (to one side, so the shadows Kevin
        // and the furniture cast are in view from where the player stands; beside them, not at their eye, where every
        // shadow would hide exactly behind what cast it). Whichever side sees more of the room: one may be in a wall.
        val occ = ArrayList<Float>()
        if (kevin != null) {
            for (i in 0 until kevin.n) { val q = real(Vector3(kevin.pos[0][i * 3], kevin.pos[0][i * 3 + 1], kevin.pos[0][i * 3 + 2])); occ += q.x; occ += q.y; occ += q.z }
        }
        for (b in listOf(body, headPts, armL, armR, furniture)) for (i in 0 until b.n) { occ += b.xyz[i * 3]; occ += b.xyz[i * 3 + 1]; occ += b.xyz[i * 3 + 2] }
        val occluders = occ.toFloatArray()
        val side = Vector3(-sin(yaw - Math.PI.toFloat() / 2), 0f, -cos(yaw - Math.PI.toFloat() / 2))
        // Which side: tried on the sparse sample (cheap), then the real scan once on the dense one.
        val tries = listOf(1f, -1f, 0f).map { s ->
            val at = Vector3(eye.x + side.x * SCANNER_SIDE * s, floor + SCANNER_H, eye.z + side.z * SCANNER_SIDE * s)
            at to PointCloud.scan(bag, at, occluders, 0, rnd).seen
        }
        val scanner = tries.maxByOrNull { it.second }!!.first
        val dense = PointCloud.sample(tris, ROOM_POINTS * SCAN_OVER, rnd)
        val scan = PointCloud.scan(dense, scanner, occluders, ROOM_POINTS, rnd)
        Log.i(Game.TAG, "outside: scanned from (%.2f, %.2f, %.2f): %d points, saw %.0f%% (sides %s)".format(
            scanner.x, scanner.y, scanner.z, scan.bag.n, scan.seen * 100f, tries.joinToString { "%.0f%%".format(it.second * 100f) }))

        // Colours: a scan's return strength through the plasma ramp (deep violet for weak returns, through magenta, to
        // orange for strong); for points not in the scan, the same, from how square they face the scanner.
        fun strength(q: Vector3, nm: Vector3): Float {
            val d = q - scanner; val r = d.len().coerceAtLeast(0.3f)
            val facing = kotlin.math.abs(nm.x * d.x + nm.y * d.y + nm.z * d.z) / r
            return ((0.12f + 0.88f * facing) / (1f + (r / 5f) * (r / 5f))).coerceIn(0f, 1f)
        }
        fun colour(b: PointCloud.Bag, white: Float, gain: Float, power: FloatArray? = null): PointCloud.Points {
            val rgb = FloatArray(b.n * 3)
            for (i in 0 until b.n) {
                val s = power?.get(i) ?: (strength(b.at(i), b.normal(i)) * (0.85f + 0.3f * rnd.nextFloat()))
                val (r, g, bl) = PointCloud.plasma(RAMP_LOW + (1f - RAMP_LOW) * s)
                val k = gain * (0.55f + 0.6f * s)
                rgb[i * 3] = (r + (1f - r) * white) * k; rgb[i * 3 + 1] = (g + (1f - g) * white) * k; rgb[i * 3 + 2] = (bl + (1f - bl) * white) * k
            }
            return PointCloud.Points(b.xyz.copyOf(b.n * 3), rgb)
        }

        // The room: points near the webcam would be in the player's face when lifted (LATE); the rest by bearing.
        val near = PointCloud.Bag(); val far = PointCloud.Bag()
        val nearPow = ArrayList<Float>(); val farPow = ArrayList<Float>()
        for (i in 0 until scan.bag.n) {
            val q = scan.bag.at(i)
            if ((q - webcam).len() < NEAR_WEBCAM) { near.add(q, scan.bag.normal(i)); nearPow += scan.intensity[i] } else { far.add(q, scan.bag.normal(i)); farPow += scan.intensity[i] }
        }
        for (i in 0 until monitor.n) { near.add(monitor.at(i), monitor.normal(i)); nearPow += strength(monitor.at(i), monitor.normal(i)) }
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
        split(Kind.ROOM, colour(far, 0f, ROOM_GAIN, farPow.toFloatArray()))
        split(Kind.LATE, colour(near, 0f, ROOM_GAIN, nearPow.toFloatArray()))
        // Kevin's own points: the colours of the webcam's picture where each one sits in it, so the picture turns into
        // him without a change of colour; hidden ones (his back) take the colour in front of them, darker. Without the
        // colours file: the ramp by height, toward white, lit by his texture (so a face, hair, a shirt read).
        val kevinRgb = kevin?.let { k ->
            val ph = k.photo
            if (ph != null) FloatArray(k.n * 3).also { c ->
                for (i in 0 until k.n) {
                    val lit = (if (ph[i * 4 + 3] > 0.5f) PHOTO_GAIN else PHOTO_HIDDEN) * (0.9f + 0.2f * rnd.nextFloat())
                    for (j in 0 until 3) c[i * 3 + j] = ph[i * 4 + j] * lit
                }
            } else FloatArray(k.n * 3).also { c ->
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
        // Hung further out than his face (and that much bigger, so it fills the same angle and the points still take
        // its place): at his face's distance it cut through the caption and the chat, which stand about 1 m off.
        val panelDist = maxOf(faceDist, PANEL_DIST)
        // The clip was made from a frame of the render, and the image model drew him larger and a little lower than the
        // render had him: measured against the points projected through the webcam (16 Dec), the clip's man is the
        // points' size times [VIDEO_ZOOM], [VIDEO_DX] and [VIDEO_DY] pixels (of 1280 x 720) right and down. So the
        // picture is shown that much smaller and moved the other way, and he lands on his points.
        val fullW = 2f * panelDist * kotlin.math.tan(Math.toRadians((kevin?.hfov ?: 62f) / 2.0)).toFloat()
        val panelW = fullW / VIDEO_ZOOM
        val panelH = panelW / (kevin?.aspect ?: (16f / 9f))
        val camUp = UP * cos(tilt) - f * sin(tilt)
        val camRight = right * -1f
        val px = fullW / 1280f
        val panelShift = camRight * (-VIDEO_DX / VIDEO_ZOOM * px) + camUp * (VIDEO_DY / VIDEO_ZOOM * px)
        val panelTurn = qmul(yawQuat(webcamYaw), Quat(Vector3(1f, 0f, 0f), -tilt))
        if (kevin != null) Log.i(Game.TAG, "outside: Kevin from the flipbook, the picture %.2f x %.2f m at %.2f m".format(panelW, panelH, panelDist))
        // The three things of the search, each on something real behind Kevin; under and beside his chair if the scan
        // offers nothing.
        val where = spots(bag, floor, eye, yaw, seat, f, rnd, listOf(real(Vector3(0.3f, 0.03f, -0.4f)), real(Vector3(-0.9f, 0.03f, -0.9f)), real(Vector3(1f, 0.03f, -1f))))
        val things = thingPlans(where, rnd)
        // The ping's ring, with four marks outside it; and the column of light for the keys.
        val haloBag = PointCloud.Bag()
        for (i in 0 until 170) { val a = i * 2 * Math.PI / 170; haloBag.add(Vector3(cos(a).toFloat() * 0.12f, 0.01f, sin(a).toFloat() * 0.12f), UP) }
        for (ray in 0 until 4) for (i in 0 until 14) {
            val a = ray * Math.PI / 2; val u = 0.135f + 0.004f * i
            haloBag.add(Vector3(cos(a).toFloat() * u, 0.01f, sin(a).toFloat() * u), UP)
        }
        val beamBag = PointCloud.Bag()
        for (i in 0 until 420) {
            val h = rnd.nextFloat(); val a = rnd.nextFloat() * 2 * Math.PI.toFloat(); val rr = 0.02f + 0.05f * rnd.nextFloat() * (1f - h * 0.6f)
            beamBag.add(Vector3(cos(a) * rr, 0.03f + h * h * 0.9f, sin(a) * rr), UP)
        }
        return Plan(chunks, webcam, webcamYaw, head, eye, yaw, right, f, seat, floor, kevin, kevinRgb, webcam + look * panelDist + panelShift, panelTurn, panelW, panelH,
            things, tint(haloBag, 1f, 0.14f, 0.1f, 1.25f, rnd), tint(beamBag, 1f, 0.88f, 0.55f, 0.8f, rnd))
    }

    private fun tint(b: PointCloud.Bag, r: Float, g: Float, bl: Float, gain: Float, rnd: Random): PointCloud.Points {
        val rgb = FloatArray(b.n * 3)
        for (i in 0 until b.n) { val k = gain * (0.75f + 0.5f * rnd.nextFloat()); rgb[i * 3] = r * k; rgb[i * 3 + 1] = g * k; rgb[i * 3 + 2] = bl * k }
        return PointCloud.Points(b.xyz.copyOf(b.n * 3), rgb)
    }

    /**
     * The wallet, the book and the keys as points, life size (the owner found a larger bunch of keys too big and
     * unreal, 14 December; the ping marks the place and the viewer does the enlarging), each lying flat in its own
     * frame (y up), with its outline from above for the viewer to print.
     */
    private fun thingPlans(where: List<Vector3>, rnd: Random): List<ThingPlan> {
        fun join(vararg parts: PointCloud.Points): PointCloud.Points {
            val n = parts.sumOf { it.size }
            val xyz = FloatArray(n * 3); val rgb = FloatArray(n * 3); var o = 0
            for (q in parts) { q.xyz.copyInto(xyz, o); q.rgb.copyInto(rgb, o); o += q.xyz.size }
            return PointCloud.Points(xyz, rgb)
        }
        fun solid(count: Int, r: Float, g: Float, b: Float, gain: Float, build: PointCloud.Shapes.() -> Unit) =
            tint(PointCloud.sample(PointCloud.Shapes().apply(build).tris, count, rnd), r, g, b, gain, rnd)
        fun dots(r: Float, g: Float, b: Float, gain: Float, pts: List<Vector3>): PointCloud.Points {
            val bag = PointCloud.Bag()
            for (q in pts) bag.add(q, UP)
            return tint(bag, r, g, b, gain, rnd)
        }
        fun along(a: Vector3, b: Vector3, n: Int) = List(n) { lerp(a, b, it / (n - 1f)) }
        fun rect(hx: Float, hz: Float, cx: Float = 0f, cz: Float = 0f) = floatArrayOf(cx - hx, cz - hz, cx + hx, cz - hz, cx + hx, cz + hz, cx - hx, cz + hz, cx - hx, cz - hz)
        fun circle(cx: Float, cz: Float, r: Float, n: Int = 14) = FloatArray((n + 1) * 2) { i -> val a = (i / 2) * 2 * Math.PI / n; if (i % 2 == 0) cx + r * cos(a).toFloat() else cz + r * sin(a).toFloat() }

        // The wallet: a closed bifold, 11 by 9 cm, a card standing out of the top, a row of stitches round the edge.
        val w = 1f
        val walletPts = join(
            solid(1100, 0.85f, 0.45f, 0.2f, 1f) { box(Vector3(0f, 0.008f * w, 0f), Vector3(0.11f * w, 0.016f * w, 0.09f * w)) },
            solid(170, 0.85f, 0.9f, 1f, 1.1f) { box(Vector3(0.01f * w, 0.011f * w, -0.048f * w), Vector3(0.08f * w, 0.003f * w, 0.014f * w)) },
            dots(1f, 0.72f, 0.4f, 1.25f, listOf(-1f, 1f).flatMap { sg ->
                along(Vector3(-0.047f * w, 0.0165f * w, sg * 0.037f * w), Vector3(0.047f * w, 0.0165f * w, sg * 0.037f * w), 30) +
                    along(Vector3(sg * 0.047f * w, 0.0165f * w, -0.037f * w), Vector3(sg * 0.047f * w, 0.0165f * w, 0.037f * w), 24)
            }))
        val walletLines = listOf(
            rect(0.055f * w, 0.045f * w),
            floatArrayOf(-0.044f * w, -0.045f * w, -0.044f * w, 0.045f * w),
            floatArrayOf(-0.03f * w, -0.045f * w, -0.03f * w, -0.056f * w, 0.05f * w, -0.056f * w, 0.05f * w, -0.045f * w),
            floatArrayOf(-0.025f * w, -0.012f * w, 0.046f * w, -0.012f * w),
            floatArrayOf(-0.025f * w, 0.012f * w, 0.046f * w, 0.012f * w))

        // The book: a fat paperback, 13 by 20 cm and 4.5 cm thick, its cover up; pale page edges, a darker spine, and
        // the title as two bars of gold on the cover.
        val b = 1f
        val bookPts = join(
            solid(760, 0.25f, 0.6f, 0.75f, 1f) { box(Vector3(0f, 0.046f * b, 0f), Vector3(0.13f * b, 0.002f * b, 0.2f * b)) },
            solid(520, 0.95f, 0.88f, 0.7f, 0.8f) { box(Vector3(0.004f * b, 0.0225f * b, 0f), Vector3(0.12f * b, 0.04f * b, 0.19f * b)) },
            solid(230, 0.2f, 0.42f, 0.6f, 1f) { box(Vector3(-0.0645f * b, 0.0225f * b, 0f), Vector3(0.003f * b, 0.046f * b, 0.2f * b)) },
            dots(1f, 0.85f, 0.5f, 1.3f,
                along(Vector3(-0.04f * b, 0.048f * b, -0.055f * b), Vector3(0.04f * b, 0.048f * b, -0.055f * b), 46) +
                    along(Vector3(-0.028f * b, 0.048f * b, -0.035f * b), Vector3(0.028f * b, 0.048f * b, -0.035f * b), 34) +
                    along(Vector3(-0.02f * b, 0.048f * b, 0.06f * b), Vector3(0.02f * b, 0.048f * b, 0.06f * b), 24)))
        val bookLines = listOf(
            rect(0.065f * b, 0.1f * b),
            floatArrayOf(-0.054f * b, -0.1f * b, -0.054f * b, 0.1f * b),
            floatArrayOf(-0.04f * b, -0.055f * b, 0.04f * b, -0.055f * b),
            floatArrayOf(-0.028f * b, -0.035f * b, 0.028f * b, -0.035f * b),
            rect(0.022f * b, 0.008f * b, 0f, 0.06f * b))

        // The keys, life size: a thin split ring, two keys hung on it by the holes in their bows (one steel, one brass,
        // each with a toothed blade), and the car's fob, dark, with two buttons.
        val steel = Triple(0.72f, 0.82f, 0.95f); val brass = Triple(1f, 0.78f, 0.36f)
        val blades = listOf(Triple(0.42f, 0.031f, steel), Triple(-0.34f, 0.026f, brass))
        val ringR = 0.014f; val bowAt = 0.023f; val bowR = 0.0095f; val bladeAt = 0.034f
        val teeth = floatArrayOf(0.0022f, 0.0008f, 0.003f, 0.0014f, 0.0026f, 0.001f)
        val keyParts = ArrayList<PointCloud.Points>()
        keyParts += solid(420, 0.85f, 0.9f, 1f, 1.1f) {
            for (i in 0 until 18) {
                val a0 = i * 2 * Math.PI / 18; val a1 = (i + 1) * 2 * Math.PI / 18
                capsule(Vector3(cos(a0).toFloat() * ringR, 0.003f, sin(a0).toFloat() * ringR), Vector3(cos(a1).toFloat() * ringR, 0.003f, sin(a1).toFloat() * ringR), 0.0008f, 4)
            }
        }
        val keyLines = ArrayList<FloatArray>()
        keyLines += circle(0f, 0f, ringR, 18)
        for ((ang, len, tone) in blades) {
            val dx = cos(ang); val dz = sin(ang); val px = -dz; val pz = dx
            fun at(u: Float, v: Float, y: Float = 0.002f) = Vector3(dx * u + px * v, y, dz * u + pz * v)
            keyParts += solid(700, tone.first, tone.second, tone.third, 0.8f) {
                // The bow: a flat ring with a hole (the split ring passes through it), then the shoulder.
                for (i in 0 until 12) {
                    val a0 = i * 2 * Math.PI / 12; val a1 = (i + 1) * 2 * Math.PI / 12
                    capsule(at(bowAt + cos(a0).toFloat() * bowR * 0.72f, sin(a0).toFloat() * bowR * 0.72f), at(bowAt + cos(a1).toFloat() * bowR * 0.72f, sin(a1).toFloat() * bowR * 0.72f), 0.0027f, 5)
                }
                // The blade: a thin bar, cut along one edge, narrowing to the tip.
                val n = 10
                for (i in 0 until n) {
                    val u = bladeAt + len * (i + 0.5f) / n
                    val cutDepth = if (i < 2) 0f else teeth[(i - 2) % teeth.size]
                    val wide = (if (i == n - 1) 0.0045f else 0.0075f) - cutDepth
                    box(at(u, -cutDepth / 2), Vector3(len / n * 1.02f, 0.0022f, wide))
                }
            }
            keyLines += circle(dx * bowAt, dz * bowAt, bowR, 14)
            keyLines += circle(dx * bowAt, dz * bowAt, bowR * 0.42f, 8)
            // The blade's outline: straight down one edge, round the tip, back along the cuts.
            val edge = ArrayList<Float>()
            fun add(u: Float, v: Float) { edge += dx * u + px * v; edge += dz * u + pz * v }
            add(bladeAt - 0.002f, 0.00375f); add(bladeAt + len - 0.003f, 0.00375f); add(bladeAt + len, 0.001f); add(bladeAt + len - 0.002f, -0.0015f)
            for (i in 9 downTo 2) { val u = bladeAt + len * i / 10f; val v = -0.00375f + teeth[(i - 2) % teeth.size]; add(u, v); add(u - len / 20f, v) }
            add(bladeAt + len * 0.2f, -0.00375f); add(bladeAt - 0.002f, -0.00375f)
            keyLines += edge.toFloatArray()
        }
        // The fob: a rounded slab off the far side of the ring, a short link to it, a red button and a pale one.
        val fob = Vector3(-0.046f, 0.006f, 0.004f)
        keyParts += solid(620, 0.34f, 0.38f, 0.5f, 1f) {
            ellipsoid(fob, Vector3(0.027f, 0.006f, 0.016f), 14)
            capsule(Vector3(-0.02f, 0.004f, 0.002f), Vector3(-0.0125f, 0.003f, 0.001f), 0.0012f, 4)
        }
        keyParts += solid(110, 1f, 0.25f, 0.2f, 1.2f) { ellipsoid(Vector3(-0.055f, 0.0118f, 0.004f), Vector3(0.0052f, 0.0012f, 0.0052f), 8) }
        keyParts += solid(110, 0.85f, 0.9f, 1f, 1.1f) { ellipsoid(Vector3(-0.039f, 0.0118f, 0.004f), Vector3(0.0052f, 0.0012f, 0.0052f), 8) }
        keyLines += FloatArray(34) { i -> val a2 = (i / 2) * 2 * Math.PI / 16; if (i % 2 == 0) fob.x + 0.027f * cos(a2).toFloat() else fob.z + 0.016f * sin(a2).toFloat() }
        keyLines += circle(-0.055f, 0.004f, 0.0052f, 8)
        keyLines += circle(-0.039f, 0.004f, 0.0052f, 8)
        keyLines += floatArrayOf(-0.02f, 0.002f, -0.0135f, 0.001f)
        val keyPts = join(*keyParts.toTypedArray())
        return listOf(
            ThingPlan(Thing.WALLET, where[0], walletPts, 0.058f * w, walletLines, 0.0022f),
            ThingPlan(Thing.BOOK, where[1], bookPts, 0.1f * b, bookLines, 0.0026f),
            ThingPlan(Thing.KEYS, where[2], keyPts, 0.074f, keyLines, 0.0011f))
    }

    /**
     * Where the three things lie: flat patches of something real (a bed, a shelf, a table: scan points facing up, 0.3
     * to 1.25 m above the floor, with neighbours at the same height), behind Kevin's back and away from his desk, 0.9
     * to 3 m from [eye], best off to a side of the heading [yaw] so the player has to look round, and well apart from
     * each other (a metre, and 50 degrees of turn; 26 degrees if the room is small). Then the floor on the same terms,
     * then [fallback] (round his chair).
     */
    private fun spots(b: PointCloud.Bag, floor: Float, eye: Vector3, yaw: Float, seat: Vector3, f: Vector3, rnd: Random, fallback: List<Vector3>): List<Vector3> {
        fun bearing(q: Vector3) = atan2(-(q.x - eye.x), -(q.z - eye.z))
        val kevinBearing = bearing(seat)
        val got = ArrayList<Vector3>()
        for (apart in listOf(0.87f, 0.45f)) for (pass in 0..1) {
            if (got.size >= 3) break
            val c = ArrayList<Vector3>()
            for (i in 0 until b.n) {
                if (b.nrm[i * 3 + 1] < 0.85f) continue
                val q = b.at(i); val h = q.y - floor
                if (pass == 0 && (h < 0.3f || h > 1.25f)) continue
                if (pass == 1 && h > 0.08f) continue
                val d = hypot(q.x - eye.x, q.z - eye.z)
                if (d < 0.9f || d > 3f) continue
                if ((q.x - seat.x) * f.x + (q.z - seat.z) * f.z > -0.2f) continue
                if (hypot(q.x - seat.x, q.z - seat.z) < 1.1f) continue
                c += q
            }
            if (c.size < 12) continue
            val scored = ArrayList<Pair<Float, Vector3>>()
            repeat(minOf(320, c.size)) {
                val q = c[rnd.nextInt(c.size)]
                var n = 0
                for (o in c) if (abs(o.y - q.y) < 0.03f && hypot(o.x - q.x, o.z - q.z) < 0.14f) n++
                if (n < (if (pass == 0) 6 else 3)) return@repeat
                val off = abs(wrap(bearing(q) - yaw)); val fromKevin = abs(wrap(bearing(q) - kevinBearing))
                // Off to a side or behind (not straight ahead), and not beside Kevin, where the player is looking anyway.
                scored += (minOf(n, 30) / 30f + (if (off > 0.9f) 1f else off) + (if (fromKevin > 0.7f) 1f else fromKevin) + (if (pass == 0) 0.3f * (1f - abs((q.y - floor) - 0.7f)) else 0f)) to q
            }
            for ((_, q) in scored.sortedByDescending { it.first }) {
                if (got.size >= 3) break
                if (got.any { g -> hypot(g.x - q.x, g.z - q.z) < 1f || abs(wrap(bearing(g) - bearing(q))) < apart }) continue
                got += q + UP * 0.012f
                Log.i(Game.TAG, "outside: thing ${got.size} on %s %.2f m up, %.0f deg off the heading".format(if (pass == 0) "a surface" else "the floor", q.y - floor, Math.toDegrees(wrap(bearing(q) - yaw).toDouble())))
            }
        }
        for (q in fallback) {
            if (got.size >= 3) break
            if (got.any { g -> hypot(g.x - q.x, g.z - q.z) < 0.5f }) continue
            got += q
            Log.i(Game.TAG, "outside: thing ${got.size} by Kevin's chair (no clear surface or floor left in the scan)")
        }
        while (got.size < 3) got += fallback[got.size]
        return got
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
        /** The webcam's picture hangs at least this far off, behind the caption and the chat. */
        const val PANEL_DIST = 1.7f
        /** The clip's man against his points: scale, and offset in pixels right and down (see the plan). */
        const val VIDEO_ZOOM = 1.18f
        const val VIDEO_DX = 3f
        const val VIDEO_DY = 9f
        /** Fewer would leave the scan lines broken; each point is smaller than before the scan look (16 Dec), so the
         *  fill (the headset's limit) is below what 40,000 at 7.5 mm cost. */
        const val ROOM_POINTS = 50_000
        /** How far Kevin's colours lean toward white, so he stands out a little from the room. */
        const val KEVIN_WHITE = 0.12f
        const val CHUNK = 5_000
        const val ROOM_POINT = 0.0058f
        const val KEVIN_POINT = 0.0042f
        /**
         * A hand through Kevin: the reach of a fingertip or palm (m); how near his head a hand must be for every-frame
         * updates (m); the fastest hand counted and the fastest a point may fly (m/s); how much of the hand's speed a
         * point takes and the outward burst (m/s at the centre); and the rates (1/s) of drag, cooling and the pull home.
         */
        const val STIR_R = 0.13f
        const val STIR_NEAR = 1.2f
        const val STIR_MAX = 3.5f
        const val STIR_FAST = 4.5f
        const val STIR_CARRY = 1.1f
        const val STIR_BURST = 0.3f
        const val STIR_DRAG = 2.0f
        const val STIR_COOL = 0.55f
        const val STIR_HOME = 2.2f
        const val ROOM_GAIN = 0.85f
        /** Dense samples per kept point, before the scan keeps those on its beams that it can see. */
        const val SCAN_OVER = 12
        /** The scanner: this far to the player's side, this high above the floor. */
        const val SCANNER_SIDE = 0.8f
        const val SCANNER_H = 1.7f
        /** Where on the plasma ramp the weakest return starts (below it is near black). */
        const val RAMP_LOW = 0.12f
        /** Kevin's clip colours, brightened a little (points are small), and darker where the webcam could not see. */
        const val PHOTO_GAIN = 1.15f
        const val PHOTO_HIDDEN = 0.5f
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
        /** The room's points while the keys are looked for, the sweep's turn rate (rad/s) and half-width (rad). */
        const val ROOM_SEARCH = 0.3f
        const val SWEEP_RATE = 1.3f
        const val SWEEP_WIDTH = 0.5f
        /** The room's points while the viewer is up. */
        const val ROOM_VIEWING = 0.05f
        /** A ping every this many seconds, the first this long after the search starts. */
        const val PING_S = 2.2f   // the scan tone runs 1.9 s: one a ping, with a breath between
        const val PING_LEAD = 0.4f
        /** The viewer hangs this far from the player. */
        const val VIEWER_DIST = 1.15f
        /** The chevrons: how many, how far out, how far below the eyes; shown when the ping is further off the facing than this (rad). */
        const val ARROWS = 90
        const val ARROW_R = 0.9f
        const val ARROW_DROP = 0.38f
        const val ARROW_OFF = 0.7f
        private val FLIP = Quat(Vector3(0f, 0f, 1f), Math.PI.toFloat())
        /** After this long looking, the Harness goes and waits over the ping. */
        const val HARNESS_HELP_S = 25f
    }
}
