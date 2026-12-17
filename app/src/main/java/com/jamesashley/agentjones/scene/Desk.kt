package com.jamesashley.agentjones.scene

import com.jamesashley.agentjones.core.Envelope
import com.jamesashley.agentjones.core.Tray
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

private val KRAFT = Color4(0.50f, 0.38f, 0.26f, 1f)
private val KRAFT_DARK = Color4(0.27f, 0.20f, 0.14f, 1f)
private val BELT = Color4(0.13f, 0.13f, 0.14f, 1f)
private val SLAT = Color4(0.30f, 0.30f, 0.32f, 1f)
private val CARD = Color4(0.80f, 0.68f, 0.50f, 1f)
private val CARD_RIM = Color4(0.92f, 0.82f, 0.64f, 1f)
private val TRAY_FLOOR = Color4(0.62f, 0.51f, 0.36f, 1f)
private val TRAY_INSIDE = Color4(0.70f, 0.58f, 0.42f, 1f)
private val PAPER = Color4(0.96f, 0.93f, 0.86f, 1f)
private val TAPE = Color4(0.85f, 0.18f, 0.16f, 1f)
private val HOT = Color4(0.25f, 0.95f, 1f, 1f)

/**
 * Chapter 2's paper office: a desk at standing-desk height in front of the player, an inbox hopper on the right, a belt
 * carrying one envelope at a time leftwards, and four trays along the front edge. Hand-moved, no physics bodies (the
 * You Live Closest port found thin paper falls through SDK colliders and sticks in desks; a belt needs none of that).
 *
 * The envelope's face is a panel ([label], set by the screen); this class owns its invisible grab box and its motion.
 * Everything is drawn after the dome (transparent materials, sort order), so the dark room never dims the desk.
 */
class Desk(private val root: Entity) {
    private val parts = ArrayList<Entity>()
    /** The flat stand-ins for the modelled desk (props/mail_desk.glb): taken away once it loads ([loadModel]). */
    private val flat = ArrayList<Entity>()
    /** The legs, down to the floor: scaled to the desk's height above it whenever the desk is shown. */
    private lateinit var legs: Entity
    /** The letter's soft shadow on the desk (it is a panel and casts none). */
    private val shade = Shade(root)
    private lateinit var slats: Entity
    private lateinit var grab: Entity
    private val piles = ArrayList<Entity>()
    private lateinit var tape: Entity
    /** The outline on the tray a carried letter would drop into. */
    private lateinit var hotTray: Entity
    private lateinit var hotMat: com.pico.spatial.core.ecs.resource.UnlitMaterial
    private var hotGlow = 0f
    /** The panel showing the envelope's face; follows [grab]. */
    var label: Entity? = null
    /** The tray-label strip panel along the front of the trays. */
    var trayLabels: Entity? = null

    private var shown = false
    private var phase = 0f
    private var time = 0f

    /** The envelope on the belt, and where it is. */
    private var current: Envelope? = null
    private var pos = PARKED
    private var dragging = false
    /** Where on the belt (x, desk frame) the envelope was when it was picked up: a refused one goes back there. */
    private var beltX = 0f
    /** Filed into a tray: it drops in and is gone. */
    private var filing: Tray? = null
    private var fileT = 0f
    /** The letter's velocity: measured from the hand while carried, then gravity's while it falls into a tray. */
    private var vel = Vector3(0f, 0f, 0f)
    private var lastPos = PARKED
    private var bounced = false
    private var fallT = 0f
    /** Fell off the end of the belt. */
    private var falling = 0f
    private val counts = IntArray(4)

    fun build() {
        val top = glowSolid(KRAFT); val side = glowSolid(KRAFT_DARK)
        flat += meshEntity("deskTop", top) {
            quad(Vector3(-W, 0f, F), Vector3(W + R, 0f, F), Vector3(W + R, 0f, B), Vector3(-W, 0f, B))
        }.sorted(-450f)
        flat += meshEntity("deskFront", side) {
            quad(Vector3(-W, -0.06f, F), Vector3(W + R, -0.06f, F), Vector3(W + R, 0f, F), Vector3(-W, 0f, F))
        }.sorted(-449f)
        // Four square legs from the top's underside (-0.03) down 1 m; [update] scales them to reach the floor.
        legs = meshEntity("deskLegs", glowSolid(Color4(0.16f, 0.11f, 0.07f, 1f))) {
            val s = 0.02f
            for (x in listOf(-W + 0.05f, W + R - 0.05f)) for (z in listOf(F - 0.05f, B + 0.05f)) {
                fun p(dx: Float, y: Float, dz: Float) = Vector3(x + dx, y, z + dz)
                quad(p(-s, -1f, s), p(s, -1f, s), p(s, 0f, s), p(-s, 0f, s))
                quad(p(s, -1f, -s), p(-s, -1f, -s), p(-s, 0f, -s), p(s, 0f, -s))
                quad(p(s, -1f, s), p(s, -1f, -s), p(s, 0f, -s), p(s, 0f, s))
                quad(p(-s, -1f, -s), p(-s, -1f, s), p(-s, 0f, s), p(-s, 0f, -s))
            }
        }.sorted(-449f)
        parts += legs
        flat += meshEntity("belt", glowSolid(BELT)) {
            quad(Vector3(BELT_L, H, BZ + BW / 2), Vector3(BELT_R, H, BZ + BW / 2), Vector3(BELT_R, H, BZ - BW / 2), Vector3(BELT_L, H, BZ - BW / 2))
            quad(Vector3(BELT_L, 0f, BZ + BW / 2), Vector3(BELT_R, 0f, BZ + BW / 2), Vector3(BELT_R, H, BZ + BW / 2), Vector3(BELT_L, H, BZ + BW / 2))
        }.sorted(-440f)
        slats = meshEntity("slats", glowSolid(SLAT)) {
            var x = BELT_L
            while (x < BELT_R - SLAT_GAP) {
                quad(Vector3(x, H + 0.001f, BZ + BW / 2), Vector3(x + 0.008f, H + 0.001f, BZ + BW / 2), Vector3(x + 0.008f, H + 0.001f, BZ - BW / 2), Vector3(x, H + 0.001f, BZ - BW / 2))
                x += SLAT_GAP
            }
        }.sorted(-435f)
        parts += slats
        // The inbox hopper at the belt's start: a cardboard box with a slot, an envelope's edge showing.
        flat += meshEntity("hopper", glowSolid(CARD)) {
            val x0 = BELT_R - 0.02f; val x1 = W + R - 0.02f; val z0 = BZ + 0.1f; val z1 = BZ - 0.1f; val y1 = 0.16f
            quad(Vector3(x0, 0f, z0), Vector3(x1, 0f, z0), Vector3(x1, y1, z0), Vector3(x0, y1, z0))
            quad(Vector3(x0, y1, z0), Vector3(x1, y1, z0), Vector3(x1, y1, z1), Vector3(x0, y1, z1))
        }.sorted(-430f)
        flat += meshEntity("hopperSlot", glowSolid(BELT)) {
            val x0 = BELT_R - 0.02f
            quad(Vector3(x0 - 0.001f, H, BZ + 0.075f), Vector3(x0 - 0.001f, H, BZ - 0.075f), Vector3(x0 - 0.001f, 0.06f, BZ - 0.075f), Vector3(x0 - 0.001f, 0.06f, BZ + 0.075f))
        }.sorted(-429f)
        for ((i, x) in TRAY_X.withIndex()) {
            // An open card tray, stylised: a floor, four walls (each face its own shade, since nothing here is lit),
            // a back wall a little taller, and a flat rim round the top that meets itself at the corners.
            val hw = TW / 2; val hd = TD / 2; val t = TRAY_WALL
            fun v(dx: Float, y: Float, dz: Float) = Vector3(x + dx, y, TZ + dz)
            flat += meshEntity("tray$i", glowSolid(TRAY_FLOOR)) {
                quad(v(-hw + t, 0.003f, hd - t), v(hw - t, 0.003f, hd - t), v(hw - t, 0.003f, -hd + t), v(-hw + t, 0.003f, -hd + t))
            }.sorted(-428f)
            flat += meshEntity("trayInside$i", glowSolid(TRAY_INSIDE)) {
                // The inner faces of the back and side walls, seen from above and in front.
                quad(v(-hw + t, 0.003f, -hd + t), v(hw - t, 0.003f, -hd + t), v(hw - t, TRAY_BACK, -hd + t), v(-hw + t, TRAY_BACK, -hd + t))
                quad(v(-hw + t, 0.003f, hd - t), v(-hw + t, 0.003f, -hd + t), v(-hw + t, TRAY_BACK, -hd + t), v(-hw + t, TRAY_H, hd - t))
                quad(v(hw - t, 0.003f, -hd + t), v(hw - t, 0.003f, hd - t), v(hw - t, TRAY_H, hd - t), v(hw - t, TRAY_BACK, -hd + t))
            }.sorted(-427.5f)
            flat += meshEntity("trayFront$i", glowSolid(CARD)) {
                // The outer front face, and the outer sides.
                quad(v(-hw, 0f, hd), v(hw, 0f, hd), v(hw, TRAY_H, hd), v(-hw, TRAY_H, hd))
                quad(v(-hw, 0f, -hd), v(-hw, 0f, hd), v(-hw, TRAY_H, hd), v(-hw, TRAY_BACK, -hd))
                quad(v(hw, 0f, hd), v(hw, 0f, -hd), v(hw, TRAY_BACK, -hd), v(hw, TRAY_H, hd))
            }.sorted(-427f)
            flat += meshEntity("trayRim$i", glowSolid(CARD_RIM)) {
                // The rim: mitred along the front and sides at the front wall's height, the back edge on the taller back wall.
                quad(v(-hw, TRAY_H, hd), v(hw, TRAY_H, hd), v(hw - t, TRAY_H, hd - t), v(-hw + t, TRAY_H, hd - t))
                quad(v(hw, TRAY_BACK, -hd), v(-hw, TRAY_BACK, -hd), v(-hw + t, TRAY_BACK, -hd + t), v(hw - t, TRAY_BACK, -hd + t))
                quad(v(-hw, TRAY_BACK, -hd), v(-hw, TRAY_H, hd), v(-hw + t, TRAY_H, hd - t), v(-hw + t, TRAY_BACK, -hd + t))
                quad(v(hw, TRAY_H, hd), v(hw, TRAY_BACK, -hd), v(hw - t, TRAY_BACK, -hd + t), v(hw - t, TRAY_H, hd - t))
            }.sorted(-426.5f)
            // The letters filed so far: a paper pile whose height is scaled by the count.
            val pile = meshEntity("pile$i", glowSolid(PAPER)) {
                quad(Vector3(-0.08f, 1f, 0.05f), Vector3(0.08f, 1f, 0.05f), Vector3(0.08f, 1f, -0.05f), Vector3(-0.08f, 1f, -0.05f))
                quad(Vector3(-0.08f, 0f, 0.05f), Vector3(0.08f, 0f, 0.05f), Vector3(0.08f, 1f, 0.05f), Vector3(-0.08f, 1f, 0.05f))
            }.sorted(-426f)
            piles += pile
        }
        // Red tape across the CALENDAR tray until the calendar is handed over.
        tape = meshEntity("tape", glowSolid(TAPE)) {
            val x = TRAY_X[Tray.CALENDAR.ordinal]; val y = 0.052f; val n = Vector3(0f, 1f, 0f)
            strip(Vector3(x - TW / 2, y, TZ + TD / 2), Vector3(x + TW / 2, y, TZ - TD / 2), 0.025f, n)
            strip(Vector3(x - TW / 2, y, TZ - TD / 2), Vector3(x + TW / 2, y, TZ + TD / 2), 0.025f, n)
        }.sorted(-425f)
        parts += tape
        parts += flat
        (parts + piles).forEach { root.addChild(it.place(PARKED)) }
        hotMat = glow(HOT, 0f)
        // The glow round the tray a letter would drop into: one frame just outside the rim, its corners joined, and a
        // fainter second frame outside it as a soft edge.
        hotTray = meshEntity("hotTray", hotMat) {
            frame(0f, TRAY_BACK + 0.004f, 0f, TW / 2 + 0.014f, TD / 2 + 0.014f, 0.012f)
        }.sorted(-424f)
        root.addChild(hotTray.place(PARKED))

        grab = ModelEntity(MeshResource.createBox(Vector3(0.001f, 0.001f, 0.001f)), glow(PAPER, 0f)).place(PARKED)
        grab.components.set(InteractableComponent())
        grab.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3(ENV_W, ENV_H, 0.04f))), physicsMaterial = PhysicsMaterialResource()))
        root.addChild(grab)
        shade.build()
    }

    /**
     * The modelled desk (props/mail_desk.glb, made by tools/models/props.py to this class's numbers): wood top, a steel
     * belt bed with rubber and rollers, a card hopper and card trays, textured. It replaces the flat stand-ins; the
     * moving slats, the piles, the tape and the glow stay drawn here. If it fails to load the flat desk stays.
     */
    suspend fun loadModel() {
        val model = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { Entity.load(uriString = "asset://props/mail_desk.glb") }
                .onFailure { android.util.Log.w(com.jamesashley.agentjones.Game.TAG, "desk: model failed", it) }.getOrNull()
        } ?: return
        flat.forEach { parts.remove(it); root.removeChild(it) }
        flat.clear()
        root.addChild(model.place(if (shown) deskOrigin() else PARKED))
        parts += model
        android.util.Log.i(com.jamesashley.agentjones.Game.TAG, "desk: model loaded")
    }

    private fun Entity.sorted(order: Float): Entity = also { it.components.set(SortAsUIElementComponent(order)) }

    /** Whether a hand pinching at [p] would take the letter. */
    fun envelopeNear(p: Vector3, reach: Float) = current != null && filing == null && falling == 0f && dist(pos, p) < reach
    fun isEnvelope(e: Entity?) = e != null && e.id == grab.id && current != null && filing == null && falling == 0f

    /** Where the hand has carried the letter; [pos] follows it but never sinks into the desk. */
    private var hand = PARKED
    fun dragStart() { dragging = true; held = null; beltX = pos.x - deskOrigin().x; hand = pos }

    /**
     * A letter let go over a tray while a line plays over the belt: it waits there, its tray glowing, and is filed when
     * the belt runs again (the screen decides). Picking it up again cancels the wait.
     */
    var held: Tray? = null
        private set
    fun hold(t: Tray) { held = t }
    fun dragBy(delta: Vector3) {
        if (!dragging) return
        hand = hand + delta
        val floor = deskOrigin().y + 0.012f
        pos = if (hand.y < floor) Vector3(hand.x, floor, hand.z) else hand
    }

    /** The drag ended: the tray it was let go over, if any. */
    fun dragEnd(): Tray? {
        val t = nearTray()
        dragging = false
        return t
    }

    /**
     * The tray a carried letter is close to: the nearest one across, if the letter is over the row of trays (a
     * generous zone: half a tray's depth plus 14 cm front and back, up to 40 cm above the desk; a letter pushed down
     * slides along the desk, see [dragBy]). Trays touch side by
     * side, so the nearest one is always the one under the letter.
     */
    private fun nearTray(): Tray? {
        if (!dragging) return null
        val local = pos - deskOrigin()
        if (kotlin.math.abs(local.z - TZ) > TD / 2 + 0.14f || local.y > 0.4f) return null
        if (local.x < TRAY_X.first() - TW / 2 - 0.08f || local.x > TRAY_X.last() + TW / 2 + 0.08f) return null
        return Tray.entries.minByOrNull { kotlin.math.abs(local.x - TRAY_X[it.ordinal]) }
    }

    /** The envelope was taken by [tray]: it drops in. */
    fun file(tray: Tray) {
        held = null
        filing = tray; fileT = 0f; bounced = false; fallT = 1.5f
        // It leaves the hand with the hand's speed, at most a gentle toss.
        val h = Vector3(vel.x, 0f, vel.z).let { if (it.len() > 1f) it.normalized() else it }
        vel = Vector3(h.x, vel.y.coerceIn(-1.5f, 1f), h.z)
    }

    /** The tray did not take it: it goes back to the belt (the update eases it). */
    fun refuse() { filing = null; held = null }

    /** The envelope on the belt now: null when none. Returns true the frame it falls off the end. */
    private fun deskOrigin() = Layout.desk()

    /** The glass desk (the refresh) is up: its trays are [chutes], lit by [update]. */
    private var glassy = false
    private var calendarOpen = false
    private val chuteMats = ArrayList<Params>()

    /**
     * The glass desk of the refresh, in place of the flat stand-ins and the modelled wooden one: a frosted glass top
     * with a lit edge, the belt a dark glass bed with lines of light running along it, the hopper and the four trays
     * glass chutes whose rims light (the tray a letter is over brightens; the taped calendar tray's rim is coral).
     * False if the `Slab` graph is not there (the caller loads the wooden model instead).
     */
    fun loadGlass(): Boolean {
        fun slab(edge: Color4, hw: Float, hh: Float, gain: Float = 1f): Params? = Shaders.params("Slab")?.apply {
            set("HW", hw); set("HH", hh); set("Glass", Slabs.GLASS); set("Edge", edge); set("EdgeGain", gain); set("Rough", 0.3f)
        }
        val face = floatArrayOf(0f, 0f, 0f, 0f)
        val up = Quat(Vector3(1f, 0f, 0f), -Math.PI.toFloat() / 2)   // a slab's face (+Z) turned to face up
        val group = Entity()
        val dw = 2 * W + R; val dd = F - B
        val top = slab(Slabs.AQUA, dw / 2, dd / 2, 0.6f) ?: return false
        group.addChild(ModelEntity(TextPlate.slab("deskGlass", dw, dd, 0.02f, face), top.material).place(Vector3(R / 2, -0.01f, (F + B) / 2), up))
        val bl = BELT_R - BELT_L
        slab(Slabs.AQUA, bl / 2, BW / 2, 0.7f)?.let { m ->
            m.set("Glass", Color4(0.015f, 0.03f, 0.04f, 1f))
            group.addChild(ModelEntity(TextPlate.slab("beltGlass", bl, BW, H, face), m.material).place(Vector3((BELT_L + BELT_R) / 2, H / 2, BZ), up))
        }
        slab(Slabs.AQUA, 1f, 0.16f)?.let { m ->
            val x0 = BELT_R - 0.02f; val x1 = W + R - 0.02f
            group.addChild(ModelEntity(Slabs.chute("hopperGlass", x1 - x0, 0.2f, 0.16f), m.material).place(Vector3((x0 + x1) / 2, 0.08f, BZ)))
        }
        for ((i, x) in TRAY_X.withIndex()) {
            val m = slab(Slabs.AQUA, 1f, TRAY_BACK) ?: continue
            chuteMats += m
            group.addChild(ModelEntity(Slabs.chute("trayGlass$i", TW, TD, TRAY_BACK), m.material).place(Vector3(x, TRAY_BACK / 2, TZ)))
        }
        // The belt's slats become the lines of light running along it; the filed piles, stacks of pale light; the legs dark glass.
        fun swap(e: Entity, m: com.pico.spatial.core.ecs.resource.Material) =
            e.components[ModelComponent::class.java]?.let { mc -> e.components.set(ModelComponent(mc.mesh, m)) }
        swap(slats, glow(HOT, 0.55f))
        piles.forEach { swap(it, glow(Color4(0.7f, 0.95f, 1f, 1f), 0.45f)) }
        runCatching {
            com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial.create(com.pico.spatial.core.ecs.resource.BlendingMode.OPAQUE).apply {
                setBaseColor(Color4(0.04f, 0.07f, 0.09f, 1f)); setRoughness(0.2f); setMetallic(0.3f)
            }
        }.getOrNull()?.let { swap(legs, it) }
        flat.forEach { parts.remove(it); root.removeChild(it) }
        flat.clear()
        root.addChild(group.place(if (shown) deskOrigin() else PARKED))
        parts += group
        glassy = true
        android.util.Log.i(com.jamesashley.agentjones.Game.TAG, "desk: glass, ${chuteMats.size} chutes")
        return true
    }

    /**
     * One frame. [envelope] the one at the head of the belt (null: none), [running] the belt moves (a sort is open
     * and nothing else is playing), [fast] permissions are bypassed and it moves faster, [calendar] the calendar tray
     * is open. Returns true if the envelope fell off the end this frame.
     */
    fun update(dt: Float, on: Boolean, envelope: Envelope?, running: Boolean, fast: Boolean, calendar: Boolean): Boolean {
        time += dt
        calendarOpen = calendar
        val o = deskOrigin()
        if (on != shown) {
            shown = on
            for (p in parts) p.move(if (on) o else PARKED, Quat.identity())
            if (on) legs.components[com.pico.spatial.core.ecs.TransformComponent::class.java]?.setScaleVector(Vector3(1f, (o.y - Layout.floor - 0.03f).coerceIn(0.2f, 1.3f), 1f))
            if (!on) { for (p in piles) p.move(PARKED); grab.move(PARKED); hideLetter(); trayLabels?.move(PARKED); hotTray.move(PARKED); hotGlow = 0f }
        }
        if (!on) { current = null; shade.hide(); return false }
        tape.move(if (calendar) PARKED else o)
        trayLabels?.let { val at = o + Vector3(0f, 0.045f, TZ + TD / 2 + 0.05f); it.move(at, tilt(at)) }
        for ((i, p) in piles.withIndex()) {
            val n = counts[i]
            p.move(if (n > 0) o + Vector3(TRAY_X[i], 0.004f, TZ) else PARKED, null, null)
            if (n > 0) p.components[com.pico.spatial.core.ecs.TransformComponent::class.java]?.setScaleVector(Vector3(1f, 0.006f * n, 1f))
        }
        val speed = if (fast) 0.075f else 0.045f
        if (running && !dragging) { phase = (phase + dt * speed) % SLAT_GAP; slats.move(o + Vector3(-phase, 0f, 0f)) }

        var fell = false
        if (envelope != current && filing == null) {
            current = envelope
            held = null
            pos = o + Vector3(BELT_R - 0.14f, ENV_Y, BZ)
            beltX = pos.x - o.x
            falling = 0f
        }
        val env = current
        if (env == null) { grab.move(PARKED); hideLetter(); hotTray.move(PARKED); hotGlow = 0f; shade.hide(); return false }
        val home = belt(o)
        when {
            filing != null -> {
                // It falls: gravity down, and a pull to the tray's middle across so it lands in it, not beside it.
                val t = filing!!.ordinal
                val centre = o + Vector3(TRAY_X[t], 0f, TZ)
                val top = o.y + 0.006f + 0.006f * counts[t]   // the pile's top (see the piles in update)
                fileT += dt
                vel = Vector3(vel.x + ((centre.x - pos.x) * 40f - vel.x * 9f) * dt, vel.y - GRAVITY * dt, vel.z + ((centre.z - pos.z) * 40f - vel.z * 9f) * dt)
                pos = pos + vel * dt
                if (pos.y <= top) {
                    pos = Vector3(pos.x, top, pos.z)
                    if (!bounced && vel.y < -0.4f) { bounced = true; vel = Vector3(vel.x * 0.5f, -vel.y * 0.25f, vel.z * 0.5f) }
                    else { fallT = fileT; fileT = LANDED }
                }
                if (fileT >= LANDED) {
                    android.util.Log.i(com.jamesashley.agentjones.Game.TAG, "desk: letter landed in ${filing} after %.2f s, ${if (bounced) "one bounce" else "no bounce"}".format(fallT))
                    counts[t]++; filing = null; current = null; grab.move(PARKED); hideLetter(); return false }
            }
            falling > 0f -> {
                falling += dt
                pos = pos + Vector3(-0.15f * dt, -1.2f * falling * dt * 2f, 0f)
                if (falling > 0.6f) { falling = 0f; current = null; grab.move(PARKED); hideLetter(); return false }
            }
            dragging || held != null -> {}
            else -> {
                // Back onto the belt if it was dropped elsewhere, then ride.
                val onBelt = kotlin.math.abs(pos.y - home.y) < 0.01f && kotlin.math.abs(pos.z - home.z) < 0.01f
                if (!onBelt) pos = lerp(pos, Vector3(o.x + beltX, home.y, home.z), (dt * 8f).coerceAtMost(1f))
                else if (running) pos = pos + Vector3(-speed * dt, 0f, 0f)
                if (pos.x < o.x + BELT_L + 0.02f && onBelt) { falling = 0.001f; fell = true }
            }
        }
        // The tray the letter would drop into glows (red while the calendar is still taped shut).
        val near = nearTray() ?: held
        hotGlow = if (near != null) (hotGlow + dt * 8f).coerceAtMost(1f) else (hotGlow - dt * 6f).coerceAtLeast(0f)
        if (near != null) {
            hotTray.move(o + Vector3(TRAY_X[near.ordinal], 0f, TZ))
            hotMat.setBaseColor(if (near == Tray.CALENDAR && !calendar) TAPE else HOT)
        } else if (hotGlow == 0f) hotTray.move(PARKED)
        hotMat.setOpacity(hotGlow * (0.75f + 0.25f * kotlin.math.sin(time * 8f)))
        if (glassy) {
            // The glass trays light themselves: the frame is not needed.
            hotTray.move(PARKED)
            for ((i, m) in chuteMats.withIndex()) {
                val taped = i == Tray.CALENDAR.ordinal && !calendar
                val hot = if (near?.ordinal == i) hotGlow else 0f
                m.set("Edge", if (taped) Slabs.CORAL else Slabs.AQUA)
                m.set("Hot", 0.12f + 0.08f * sin(time * 1.7f + i) + hot * (0.75f + 0.25f * sin(time * 8f)))
                m.set("EdgeGain", 1f + hot * 0.8f)
            }
        }
        if (dragging && dt > 0f && lastPos.y > -50f) {
            val v = (pos - lastPos) * (1f / dt)
            vel = vel + (v - vel) * (dt * 20f).coerceAtMost(1f)
        }
        lastPos = if (dragging) pos else PARKED
        // Falling into a tray it tips over flat, face up, as paper does.
        val rot = tilt(pos, if (filing != null) (fileT / 0.3f).coerceIn(0f, 1f) else 0f)
        grab.move(pos, rot)
        showLetter(env, pos + rot.rotateVector(Vector3(0f, 0f, -0.016f)), rot, near)
        // Its shadow on the desk, or on the pile in the tray it is falling into.
        val l = pos - o
        val onBelt = kotlin.math.abs(l.z - BZ) < BW / 2 + 0.02f && l.x > BELT_L && l.x < BELT_R
        val under = filing?.let { o.y + 0.006f * (counts[it.ordinal] + 1) } ?: (o.y + if (onBelt) H else 0f)
        if (falling > 0f) shade.hide() else shade.show(pos, under, ENV_W, 0.1f, atan2(-pos.x, -pos.z), 0.6f)
        return fell
    }

    private fun belt(o: Vector3) = o + Vector3(0f, ENV_Y, BZ)

    /** The letter as a glass slab (with the glass desk): its sender lit above its subject; the panel until it is built. */
    private val letter by lazy { Slabs(root, "letter") }

    private fun showLetter(env: Envelope, at: Vector3, rot: Quat, near: Tray?) {
        if (!glassy) { label?.move(at, rot); return }
        val zh = com.jamesashley.agentjones.Game.chinese
        letter.show("${env.id}-$zh", listOf(TextPlate.Card(env.subject.text(zh), ENV_W, ENV_H, title = env.from.text(zh), chinese = zh)),
            listOf(TextPlate.Page.PLAIN), depth = 0.008f)
        letter.update()
        if (!letter.ready(0)) { label?.move(at, rot); return }
        label?.move(PARKED)
        val edge = if (near == Tray.CALENDAR && !calendarOpen) Slabs.CORAL else Slabs.AQUA
        letter.put(0, at, rot, Slabs.Look(hot = if (dragging || held != null) 0.6f + 0.4f * hotGlow else 0.15f, edge = edge))
    }

    private fun hideLetter() { label?.move(PARKED); if (glassy) letter.hide(0) }

    /** Faces the eye, tipped back: a panel lying at desk height turned up to be read. */
    private fun tilt(p: Vector3, flat: Float = 0f): Quat {
        val eye = Vector3(0f, Layout.eye, 0f)
        val d = eye - p
        val pitch = atan2(d.y, hypot(d.x, d.z))
        val tipped = pitch + (Math.PI.toFloat() / 2 - pitch) * flat
        return Layout.facing(p) * Quat(Vector3(1f, 0f, 0f), -tipped)
    }

    /** Where the label panel of tray [t] stands, for autoplay drops. */
    fun trayPoint(t: Tray) = Layout.desk() + Vector3(TRAY_X[t.ordinal], 0.05f, TZ)

    /** Autoplay: carries the envelope to [t]'s tray as a hand would. */
    fun carryTo(t: Tray) { beltX = pos.x - deskOrigin().x; pos = trayPoint(t) }

    fun reset() { counts.fill(0); current = null; filing = null; falling = 0f; dragging = false; held = null }

    /**
     * A solid part: matte lit card, paper and rubber (PBR, so the room's light and the rig shade it), or the old flat
     * colour if the material cannot be made. Each face keeps its own shade from the flat look, now under real light.
     */
    private fun glowSolid(c: Color4): com.pico.spatial.core.ecs.resource.Material = runCatching {
        com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial.create(com.pico.spatial.core.ecs.resource.BlendingMode.OPAQUE).apply {
            setBaseColor(c); setRoughness(0.85f); setMetallic(0f)
            setCullingMode(com.pico.spatial.core.ecs.resource.MaterialCullingMode.NONE)
        } as com.pico.spatial.core.ecs.resource.Material
    }.getOrElse { glow(c, 1f) }

    companion object {
        /** Desk half-width to the left of centre, extra on the right for the hopper, front and back edges (z). */
        const val W = 0.56f
        const val R = 0.12f
        const val F = -0.36f
        const val B = -0.86f
        /** Belt: top height, centre z, width, ends. */
        const val H = 0.025f
        const val BZ = -0.72f
        const val BW = 0.17f
        const val BELT_L = -0.5f
        const val BELT_R = 0.52f
        const val SLAT_GAP = 0.04f
        /** Trays: centre z, width, depth. */
        const val TZ = -0.48f
        /** m/s², Earth's. */
        const val GRAVITY = 9.8f
        /** [fileT] once the letter has landed (or after 1.5 s at the most, see the filing branch). */
        const val LANDED = 1.5f
        const val TW = 0.22f
        const val TD = 0.17f
        /** A tray's front and side wall height, its back wall's, and the walls' (and rim's) thickness. */
        const val TRAY_H = 0.034f
        const val TRAY_BACK = 0.05f
        const val TRAY_WALL = 0.008f
        val TRAY_X = floatArrayOf(-0.36f, -0.12f, 0.12f, 0.36f)
        /** The envelope's size, and how high its centre rides over the desk. */
        const val ENV_W = 0.22f
        const val ENV_H = 0.14f
        // High enough that its lower edge clears the belt's top (H) when it is tipped back to the eye: at 0.07 it stood
        // 1 cm into the belt (owner, headset, 17 Dec).
        const val ENV_Y = 0.095f
    }
}
