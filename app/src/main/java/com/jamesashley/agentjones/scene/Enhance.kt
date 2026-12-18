package com.jamesashley.agentjones.scene

import android.util.Log
import com.jamesashley.agentjones.FindStage
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.core.Thing
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.core.ecs.resource.TextureCreateOption
import com.pico.spatial.core.ecs.resource.TextureMipmapMode
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.math.Vector2
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow

/**
 * The viewer of the search in "Outside" ([Outside]): a framed window hung in the room that pulls in on a thing found
 * there, in the manner of an old photo-enhancing machine. A grid, a selection box that hops to part of the picture, a
 * stepping motor that pans and pulls in until that part fills the frame, three times over; then, on a tap, the thing's
 * outline printed line by line while its description is typed beside it (the `ENHANCE` panel).
 *
 * Meshes are static, so nothing is clipped: each step is laid out so that the thing stays inside the frame (the box is
 * placed so that what it holds, magnified to the frame, puts the thing where the next step wants it).
 *
 * The motion is in hops, not smooth: each hop clicks ([cue] "step"), over a servo's whine ("whirr") that is pitched up
 * a little each time. The sounds are most of the effect.
 */
class Enhance(private val root: Entity) {
    /** What is looked at: its points lying flat (y up) as a mesh, its longest half-side, and its outline from above (x, z pairs). */
    class Subject(val thing: Thing, val mesh: MeshResource, val material: UnlitMaterial, val half: Float, val lines: List<FloatArray>, val chars: Int)

    private enum class Stage { CLOSED, ZOOM, READY, EXTRACT, CLOSING }
    private var stage = Stage.CLOSED
    private var printing = false
    private var subject: Subject? = null
    private var holder: Entity? = null
    private var frame: Entity? = null
    private var grid: Entity? = null
    private var back: Entity? = null
    private var box: Entity? = null
    private var scan: Entity? = null
    private var cross: Entity? = null
    private var objHolder: Entity? = null
    private var obj: Entity? = null
    /** The thing's picture (owner, 17 Dec): after the first ENHANCE the points give way to it, laid on them. */
    private var photo: Entity? = null
    private var photoK = 0f
    /** Where the pictures are read from (`assets/enhance/<thing>.png`, made by `tools/models/enhance_photos.py`). */
    var assets: android.content.res.AssetManager? = null
    private val strokes = ArrayList<Entity>()
    private val owned = ArrayList<MeshResource>()
    private var pending = ArrayList<List<FloatArray>>()
    private var at = Vector3(0f, 0f, 0f)
    private var yaw = 0f
    private var t = 0f
    private var step = 0
    private var hop = -1
    private var phase = -1
    private var shownStrokes = 0
    private var verdict = false
    private var level = 0f
    private var mirror = 1f

    /** A sound: its name, volume and pitch. */
    var cue: ((String, Float, Float) -> Unit)? = null
    /** Called once the thing has been named and the viewer has closed. */
    var onDone: (() -> Unit)? = null

    val open get() = stage != Stage.CLOSED
    /** Where the viewer hangs and which way it is turned (for the read-out panel beside it), or null. */
    val place: Pair<Vector3, Float>? get() = if (open) at to yaw else null

    /** Opens on [s] at [where], turned by [turn] (facing the player). */
    fun open(s: Subject, where: Vector3, turn: Float) {
        close()
        subject = s; at = where; yaw = turn
        mirror = if (s.thing.ordinal % 2 == 1) -1f else 1f
        val x = Vector3(1f, 0f, 0f); val y = Vector3(0f, 1f, 0f); val z = Vector3(0f, 0f, 1f)
        val h = Entity().place(where, yawQuat(turn))
        root.addChild(h)
        holder = h
        strokeMaterial = glow(Color4(0.92f, 1f, 1f, 1f), 1f)
        fun part(name: String, mat: UnlitMaterial, build: MeshBuilder.() -> Unit): Entity {
            val b = MeshBuilder().apply(build)
            val mesh = b.build(name)
            owned += mesh
            return ModelEntity(mesh, mat).also { it.fade(0.001f); h.addChild(it) }
        }
        // A dark sheet behind, set back a little, so the room does not show through the picture.
        back = part("enhBack", glow(Color4(0.01f, 0.03f, 0.05f, 1f), 0.82f)) {
            quad(Vector3(-W / 2, -H / 2, -0.04f), Vector3(W / 2, -H / 2, -0.04f), Vector3(W / 2, H / 2, -0.04f), Vector3(-W / 2, H / 2, -0.04f))
        }
        frame = part("enhFrame", glow(LINE, 0.95f)) {
            outline(Vector3(0f, 0f, 0f), x, y, W / 2 + 0.012f, H / 2 + 0.012f, 0.006f, 0.022f)
            // Rule marks along the bottom and the left edge, a longer one every fifth.
            for (i in -9..9) { val u = i * 0.035f; val l = if (i % 5 == 0) 0.022f else 0.01f; strip(Vector3(u, -H / 2, 0f), Vector3(u, -H / 2 + l, 0f), 0.002f, z) }
            for (i in -6..6) { val v = i * 0.035f; val l = if (i % 5 == 0) 0.022f else 0.01f; strip(Vector3(-W / 2, v, 0f), Vector3(-W / 2 + l, v, 0f), 0.002f, z) }
        }.also {
            // The whole window takes a tap (to extract).
            it.components.set(InteractableComponent())
            it.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3(W + 0.06f, H + 0.06f, 0.05f))), physicsMaterial = PhysicsMaterialResource()))
        }
        grid = part("enhGrid", glow(LINE, 0.2f)) {
            for (i in -4..4) strip(Vector3(i * CELL, -H / 2, -0.002f), Vector3(i * CELL, H / 2, -0.002f), 0.0014f, z)
            for (i in -3..3) strip(Vector3(-W / 2, i * CELL, -0.002f), Vector3(W / 2, i * CELL, -0.002f), 0.0014f, z)
        }
        box = part("enhBox", glow(HOT, 0.95f)) {
            outline(Vector3(0f, 0f, 0.004f), x, y, W / 2, H / 2, 0.007f, 0.008f, 2)
            // Corner brackets a little inside, so the box reads as a selection and not a second frame.
            for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) {
                val c = Vector3(sx * (W / 2 - 0.03f), sy * (H / 2 - 0.03f), 0.004f)
                strip(c, c + x * (-sx * 0.05f), 0.005f, z); strip(c, c + y * (-sy * 0.05f), 0.005f, z)
            }
        }
        scan = part("enhScan", glow(LINE, 0.55f)) { strip(Vector3(-W / 2, 0f, 0.006f), Vector3(W / 2, 0f, 0.006f), 0.005f, z) }
        cross = part("enhCross", glow(LINE, 0.8f)) {
            for (s2 in listOf(-1f, 1f)) {
                strip(Vector3(s2 * 0.012f, 0f, 0.005f), Vector3(s2 * 0.045f, 0f, 0.005f), 0.002f, z)
                strip(Vector3(0f, s2 * 0.012f, 0.005f), Vector3(0f, s2 * 0.045f, 0.005f), 0.002f, z)
            }
        }
        val oh = Entity().place(Vector3(0f, 0f, 0.012f))
        h.addChild(oh)
        objHolder = oh
        obj = ModelEntity(s.mesh, s.material).also { it.place(Vector3(0f, 0f, 0f), Quat(x, TILT)); it.fade(0.001f); oh.addChild(it) }
        // The picture: a square PHOTO_SIDE across in the points' own frame, just over their top, seen from above (the
        // picture's top is the points' -z, as the outline is laid).
        photoK = 0f
        photo = photoTexture(s.thing)?.let { tex ->
            val side = PHOTO_SIDE.getValue(s.thing); val hs = side / 2; val top = PHOTO_TOP.getValue(s.thing)
            val b = MeshBuilder().apply {
                quadUv(Vector3(-hs, top, hs), Vector3(hs, top, hs), Vector3(hs, top, -hs), Vector3(-hs, top, -hs),
                    Vector2(0f, 0f), Vector2(1f, 0f), Vector2(1f, 1f), Vector2(0f, 1f))
            }
            val mesh = b.build("enhPhoto"); owned += mesh
            val m = glow(Color4(1f, 1f, 1f, 1f), 1f).apply { setBaseColorTexture(tex); setApplyToneMapping(false) }
            ModelEntity(mesh, m).also { it.place(Vector3(0f, 0f, 0f), Quat(x, TILT)); it.fade(0.001f); oh.addChild(it) }
        }
        // The outline at the size the thing ends up, cut into short pieces and dealt into strokes drawn one at a time.
        val k = FILL / s.half
        val pieces = ArrayList<FloatArray>()
        for (line in s.lines) for (i in 0 until line.size / 2 - 1) {
            val ax = line[i * 2] * k; val ay = -line[i * 2 + 1] * k; val bx = line[i * 2 + 2] * k; val by = -line[i * 2 + 3] * k
            val n = maxOf(1, (hypot(bx - ax, by - ay) / 0.035f).toInt())
            for (j in 0 until n) pieces += floatArrayOf(ax + (bx - ax) * j / n, ay + (by - ay) * j / n, ax + (bx - ax) * (j + 1) / n, ay + (by - ay) * (j + 1) / n)
        }
        val per = maxOf(1, (pieces.size + STROKES - 1) / STROKES)
        pending = ArrayList(pieces.chunked(per))
        stage = Stage.ZOOM; t = -PASS_S; step = 0; hop = -1; phase = -1; shownStrokes = 0; verdict = false; level = 0f
        Game.findStage = FindStage.ZOOM
        Game.enhanceLog = emptyList(); Game.enhanceTyped = 0
        cue?.invoke("pass", 0.5f, 1f)
        Log.i(Game.TAG, "enhance: open on ${s.thing} at (%.2f, %.2f, %.2f), ${pieces.size} outline pieces in ${pending.size} strokes".format(where.x, where.y, where.z))
    }

    /** The viewer's own tap target. */
    fun owns(e: Entity?): Boolean = e != null && frame?.id == e.id
    /** A pinch at [p] is on the viewer. */
    fun near(p: Vector3): Boolean = open && hypot(hypot(p.x - at.x, p.y - at.y), p.z - at.z) < 0.42f

    /** A tap on the viewer. True if it did something (the extraction began). */
    fun tap(): Boolean {
        if (stage != Stage.READY) return false
        stage = Stage.EXTRACT; t = 0f; shownStrokes = 0
        Game.findStage = FindStage.EXTRACT
        say("EXTRACT")
        printing = false
        Log.i(Game.TAG, "enhance: extract")
        return true
    }

    /** A command on the read-out; the machine pips as it takes one ([ack]). */
    private fun say(line: String, ack: Boolean = true) { Game.enhanceLog = (Game.enhanceLog + line).takeLast(6); }

    /** One frame. */
    fun update(dt: Float) {
        val s = subject ?: return
        val h = holder ?: return
        if (stage == Stage.CLOSED) return
        t += dt
        Blockers.panel(at, W + 0.06f, H + 0.06f)
        // One stroke's mesh a frame, while the viewer is busy pulling in.
        if (pending.isNotEmpty()) {
            val group = pending.removeAt(0)
            val b = MeshBuilder()
            val z = Vector3(0f, 0f, 1f)
            for (g in group) b.strip(Vector3(g[0], g[1], 0.016f), Vector3(g[2], g[3], 0.016f), 0.0045f, z)
            val mesh = b.build("enhStroke${strokes.size}")
            owned += mesh
            strokes += ModelEntity(mesh, strokeMaterial ?: glow(Color4(0.92f, 1f, 1f, 1f), 1f)).also { it.fade(0.001f); h.addChild(it) }
        }
        val target = if (stage == Stage.CLOSING) 0f else 1f
        level += (target - level) * (dt / 0.25f).coerceAtMost(1f)
        frame?.fade(level.coerceIn(0.001f, 1f)); grid?.fade(level.coerceIn(0.001f, 1f)); back?.fade(level.coerceIn(0.001f, 1f))

        val full = FILL / s.half
        // After the first ENHANCE the points give way to the picture of the thing.
        if (stage == Stage.ZOOM && step >= 1 || stage == Stage.READY || stage == Stage.EXTRACT) photoK = (photoK + dt / PHOTO_IN_S).coerceAtMost(1f)
        when (stage) {
            Stage.ZOOM -> {
                val k = step
                val s0 = SCALES[k] * full; val s1 = SCALES[k + 1] * full
                val c0 = centre(k); val c1 = centre(k + 1)
                val r = s0 / s1                      // the box's size as a part of the frame
                val bx = c0.first - c1.first * r; val by = c0.second - c1.second * r
                val big = 1f / r                     // how far the view is magnified by the end of the step
                var mag = 1f
                if (t < 0f) {
                    if (phase != 3) { phase = 3; say("SCAN") }
                    box?.fade(0.001f)
                } else if (t < PICK_S) {
                    // The box hops in from the whole frame to the part chosen.
                    if (phase != 0) {
                        phase = 0; hop = -1
                        say("PAN %d %s  %d %s".format((abs(bx) * 100).toInt(), if (bx >= 0) "R" else "L", (abs(by) * 100).toInt(), if (by >= 0) "U" else "D"), ack = false)
                    }
                    val n = minOf(PICK_HOPS, (t / (PICK_S * 0.8f) * PICK_HOPS).toInt() + 1)
                    hop = n
                    val u = n.toFloat() / PICK_HOPS
                    box?.move(Vector3(bx * u, by * u, 0f), null, 1f + (r - 1f) * u)
                    box?.fade(level.coerceIn(0.001f, 1f))
                } else if (t < PICK_S + PULL_S) {
                    // The motor: what the box holds is magnified until it fills the frame, in hops.
                    if (phase != 1) {
                        phase = 1; hop = -1
                        say("ENHANCE %d TO %d".format((SCALES[k] * 100).toInt(), (SCALES[k + 1] * 100).toInt()), ack = false)
                    }
                    val p = smooth(((t - PICK_S) / PULL_S).coerceIn(0f, 1f))
                    // Stepped, never swept: the picture jumps on a strict beat (250 ms), a clack with each jump and
                    // lighter ticks before the next.
                    val n = minOf(PULL_HOPS, ((t - PICK_S) / PULL_S * PULL_HOPS).toInt() + 1)
                    if (n != hop) { hop = n; cue?.invoke("zoom", 0.55f, 1f) }
                    mag = big.pow(n.toFloat() / PULL_HOPS)
                    // Magnifying about the point that carries the box's centre to the frame's.
                    val fx = bx * big / (big - 1f); val fy = by * big / (big - 1f)
                    box?.move(Vector3((bx - fx) * mag + fx, (by - fy) * mag + fy, 0f), null, r * mag)
                    box?.fade((level * (1f - p * 0.6f)).coerceIn(0.001f, 1f))
                    scan?.move(Vector3(0f, H / 2 - ((t - PICK_S) / PULL_S * 2f % 1f) * H, 0f))
                    scan?.fade((level * 0.9f).coerceIn(0.001f, 1f))
                    objHolder?.move(Vector3((c0.first - fx) * mag + fx, (c0.second - fy) * mag + fy, 0.012f), null, s0 * mag)
                    // The picture breaks up while it moves and comes back as it settles.
                    obj?.fadeObj((level * (0.35f + 0.65f * p * p)).coerceIn(0.001f, 1f))
                } else {
                    if (phase != 2) { phase = 2; say("HOLD", ack = false) }
                    box?.fade(0.001f); scan?.fade(0.001f)
                    objHolder?.move(Vector3(c1.first, c1.second, 0.012f), null, s1)
                    obj?.fadeObj(level.coerceIn(0.001f, 1f))
                    if (t > PICK_S + PULL_S + REST_S) {
                        t = 0f; phase = -1; step++
                        if (step >= SCALES.size - 1) {
                            stage = Stage.READY
                            Game.findStage = FindStage.READY
                            say("READY")
                            Log.i(Game.TAG, "enhance: ready")
                        }
                    }
                }
                if (t < PICK_S) {
                    objHolder?.move(Vector3(c0.first, c0.second, 0.012f), null, s0)
                    obj?.fadeObj(level.coerceIn(0.001f, 1f))
                    scan?.fade(0.001f)
                }
                if (t < 0f) {
                    // The second pass: the line sweeps the whole frame twice.
                    scan?.move(Vector3(0f, H / 2 - ((t + PASS_S) / PASS_S * 2f % 1f) * H, 0f))
                    scan?.fade((level * 0.9f).coerceIn(0.001f, 1f))
                }
                cross?.fade(0.001f)
            }
            Stage.READY -> {
                // Waiting for the tap: a cross-hair on the thing, breathing.
                objHolder?.move(Vector3(0f, 0f, 0.012f), null, full)
                obj?.fadeObj(level.coerceIn(0.001f, 1f))
                cross?.move(Vector3(0f, 0f, 0f), null, 1f + 0.15f * kotlin.math.sin(t * 5f))
                cross?.fade((level * (0.6f + 0.4f * kotlin.math.sin(t * 5f))).coerceIn(0.001f, 1f))
                box?.fade(0.001f); scan?.fade(0.001f)
            }
            Stage.EXTRACT -> {
                cross?.fade(0.001f)
                // The points lie down flat and thin away; the outline is printed over them, a stroke at a time.
                val flat = smooth((t / 0.4f).coerceIn(0f, 1f))
                obj?.move(Vector3(0f, 0f, 0f), Quat(Vector3(1f, 0f, 0f), TILT + (FLAT - TILT) * flat))
                photo?.move(Vector3(0f, 0f, 0f), Quat(Vector3(1f, 0f, 0f), TILT + (FLAT - TILT) * flat))
                obj?.fadeObj((level * (1f - 0.8f * flat)).coerceIn(0.001f, 1f))
                if (!printing && t >= PRINT_AT) { printing = true; cue?.invoke("identify", 0.6f, 1f) }
                val due = if (t < PRINT_AT) 0 else minOf(strokes.size, ((t - PRINT_AT) / STROKE_S).toInt() + 1)
                while (shownStrokes < due) { strokes[shownStrokes].fade(1f); shownStrokes++ }
                val typed = if (t < PRINT_AT) 0 else minOf(s.chars, ((t - PRINT_AT) * TYPE_PER_S).toInt())
                if (typed != Game.enhanceTyped) Game.enhanceTyped = typed
                val printed = PRINT_AT + maxOf(strokes.size * STROKE_S, s.chars / TYPE_PER_S) + 0.25f
                if (!verdict && t > printed && pending.isEmpty()) {
                    verdict = true
                    Game.enhanceTyped = s.chars
                    cue?.invoke(if (s.thing == Thing.KEYS) "match" else "miss", 0.6f, 1f)
                    Log.i(Game.TAG, "enhance: ${s.thing} named, ${strokes.size} strokes drawn")
                }
                if (verdict && t > printed + READ_S) { stage = Stage.CLOSING; t = 0f }
            }
            Stage.CLOSING -> {
                for (e in strokes) e.fade(level.coerceIn(0.001f, 1f))
                obj?.fadeObj((level * 0.2f).coerceIn(0.001f, 1f))
                if (t > 0.45f) { close(); Log.i(Game.TAG, "enhance: closed"); onDone?.invoke() }
            }
            Stage.CLOSED -> {}
        }
        showPhoto()
    }

    /** The points' fade as last set, shared with the picture: the points thin to nothing as the picture comes in. */
    private var objLevel = 0f
    private fun Entity.fadeObj(k: Float) { objLevel = k }
    private fun showPhoto() {
        val p = photo
        val k = if (p == null) 0f else smooth(photoK)
        obj?.fade((objLevel * (1f - k)).coerceIn(0.001f, 1f))
        p?.fade((objLevel * k).let { if (stage == Stage.EXTRACT) it * 0.9f else it }.coerceIn(0.001f, 1f))
    }

    private fun photoTexture(t: Thing): TextureResource? = PHOTOS[t] ?: runCatching {
        val a = assets ?: return null
        val bmp = a.open("enhance/${t.name.lowercase()}.png").use { android.graphics.BitmapFactory.decodeStream(it) }
        val option = TextureCreateOption().apply { name = "enhance-${t.name}"; mipmapMode = TextureMipmapMode.GENERATE_ALL }
        TextureResource.create(bmp, option).apply { toGlobal() }.also { bmp.recycle(); PHOTOS[t] = it }
    }.onFailure { Log.w(Game.TAG, "enhance: no picture of $t: $it") }.getOrNull()

    /** Where the thing sits in the frame at step [k]: off-centre at first, centred at the end. */
    private fun centre(k: Int): Pair<Float, Float> = CENTRES[k].let { it.first * mirror to it.second }

    // Made anew for each viewer: the engine releases a material once the last entity using it has gone, and a second
    // viewer built with the first one's material crashed ("closed UnlitMaterial").
    private var strokeMaterial: UnlitMaterial? = null

    /** Takes the viewer down (also when the scene goes). The subject's mesh is the caller's. */
    fun close() {
        holder?.let { runCatching { it.removeFromParent() } }
        for (m in owned) runCatching { m.close() }
        owned.clear(); strokes.clear(); pending.clear()
        holder = null; frame = null; grid = null; back = null; box = null; scan = null; cross = null; objHolder = null; obj = null; photo = null; photoK = 0f; objLevel = 0f
        subject = null; strokeMaterial = null
        stage = Stage.CLOSED
    }

    private fun smooth(x: Float) = x * x * (3 - 2 * x)

    companion object {
        /** The window, in metres, and its grid. */
        const val W = 0.70f
        const val H = 0.50f
        const val CELL = 0.07f
        /** The thing's longest half-side, once pulled in all the way. */
        const val FILL = 0.17f
        /** Its size at each step as a part of that, and where it sits in the frame (metres from the centre). */
        val SCALES = floatArrayOf(0.2f, 0.42f, 0.72f, 1f)
        val CENTRES = listOf(0.19f to -0.09f, 0.11f to 0.07f, -0.04f to -0.03f, 0f to 0f)
        /** A step: the box hops in, the motor pulls in, a rest. */
        const val PICK_S = 0.6f
        /** The second pass before the first zoom: the scan line sweeps the frame while its tone plays. */
        const val PASS_S = 1.1f
        const val PICK_HOPS = 4
        const val PULL_S = 1.25f
        const val PULL_HOPS = 5
        const val REST_S = 0.3f
        /** The thing is seen a little from the side while pulled in on, and from straight above for the outline. */
        const val TILT = 1.12f
        /** The pictures, made once each (a texture's handle is kept for good). */
        private val PHOTOS = HashMap<Thing, TextureResource>()
        /** Each picture's side and the height of the thing's top (Outside.kt's measurements; enhance_photos.py's SIDE). */
        private val PHOTO_SIDE = mapOf(Thing.WALLET to 0.14f, Thing.BOOK to 0.24f, Thing.KEYS to 0.16f)
        private val PHOTO_TOP = mapOf(Thing.WALLET to 0.0175f, Thing.BOOK to 0.049f, Thing.KEYS to 0.013f)
        const val PHOTO_IN_S = 0.7f
        const val FLAT = 1.5708f
        /** The extraction: when the printing starts, a stroke's time, the typing rate, and how long the result is left up. */
        const val PRINT_AT = 0.5f
        const val STROKE_S = 0.2f
        const val STROKES = 12
        const val TYPE_PER_S = 34f
        const val READ_S = 2.2f
        private val LINE = Color4(0.55f, 0.82f, 1f, 1f)
        private val HOT = Color4(1f, 0.3f, 0.22f, 1f)
    }
}
