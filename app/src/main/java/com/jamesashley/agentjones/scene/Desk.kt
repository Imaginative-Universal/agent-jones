package com.jamesashley.agentjones.scene

import com.jamesashley.agentjones.core.Envelope
import com.jamesashley.agentjones.core.Tray
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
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
private val PAPER = Color4(0.96f, 0.93f, 0.86f, 1f)
private val TAPE = Color4(0.85f, 0.18f, 0.16f, 1f)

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
    private lateinit var slats: Entity
    private lateinit var grab: Entity
    private val piles = ArrayList<Entity>()
    private lateinit var tape: Entity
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
    /** Fell off the end of the belt. */
    private var falling = 0f
    private val counts = IntArray(4)

    fun build() {
        val top = glowSolid(KRAFT); val side = glowSolid(KRAFT_DARK)
        parts += meshEntity("deskTop", top) {
            quad(Vector3(-W, 0f, F), Vector3(W + R, 0f, F), Vector3(W + R, 0f, B), Vector3(-W, 0f, B))
        }.sorted(-450f)
        parts += meshEntity("deskFront", side) {
            quad(Vector3(-W, -0.06f, F), Vector3(W + R, -0.06f, F), Vector3(W + R, 0f, F), Vector3(-W, 0f, F))
            // Two legs, seen from the front, down to the floor.
            for (x in listOf(-W + 0.04f, W + R - 0.08f)) quad(Vector3(x, -Layout.eye, F + 0.02f), Vector3(x + 0.04f, -Layout.eye, F + 0.02f), Vector3(x + 0.04f, -0.06f, F + 0.02f), Vector3(x, -0.06f, F + 0.02f))
        }.sorted(-449f)
        parts += meshEntity("belt", glowSolid(BELT)) {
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
        parts += meshEntity("hopper", glowSolid(CARD)) {
            val x0 = BELT_R - 0.02f; val x1 = W + R - 0.02f; val z0 = BZ + 0.1f; val z1 = BZ - 0.1f; val y1 = 0.16f
            quad(Vector3(x0, 0f, z0), Vector3(x1, 0f, z0), Vector3(x1, y1, z0), Vector3(x0, y1, z0))
            quad(Vector3(x0, y1, z0), Vector3(x1, y1, z0), Vector3(x1, y1, z1), Vector3(x0, y1, z1))
        }.sorted(-430f)
        parts += meshEntity("hopperSlot", glowSolid(BELT)) {
            val x0 = BELT_R - 0.02f
            quad(Vector3(x0 - 0.001f, H, BZ + 0.075f), Vector3(x0 - 0.001f, H, BZ - 0.075f), Vector3(x0 - 0.001f, 0.06f, BZ - 0.075f), Vector3(x0 - 0.001f, 0.06f, BZ + 0.075f))
        }.sorted(-429f)
        for ((i, x) in TRAY_X.withIndex()) {
            parts += meshEntity("tray$i", glowSolid(CARD)) {
                quad(Vector3(x - TW / 2, 0.002f, TZ + TD / 2), Vector3(x + TW / 2, 0.002f, TZ + TD / 2), Vector3(x + TW / 2, 0.002f, TZ - TD / 2), Vector3(x - TW / 2, 0.002f, TZ - TD / 2))
            }.sorted(-428f)
            parts += meshEntity("trayRim$i", glowSolid(CARD_RIM)) {
                val y = 0.035f
                quad(Vector3(x - TW / 2, 0f, TZ + TD / 2), Vector3(x + TW / 2, 0f, TZ + TD / 2), Vector3(x + TW / 2, y, TZ + TD / 2), Vector3(x - TW / 2, y, TZ + TD / 2))
                quad(Vector3(x - TW / 2, y, TZ - TD / 2), Vector3(x + TW / 2, y, TZ - TD / 2), Vector3(x + TW / 2, 0.05f, TZ - TD / 2 - 0.01f), Vector3(x - TW / 2, 0.05f, TZ - TD / 2 - 0.01f))
            }.sorted(-427f)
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
        (parts + piles).forEach { root.addChild(it.place(PARKED)) }

        grab = ModelEntity(MeshResource.createBox(Vector3(0.001f, 0.001f, 0.001f)), glow(PAPER, 0f)).place(PARKED)
        grab.components.set(InteractableComponent())
        grab.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3(ENV_W, ENV_H, 0.04f))), physicsMaterial = PhysicsMaterialResource()))
        root.addChild(grab)
    }

    private fun Entity.sorted(order: Float): Entity = also { it.components.set(SortAsUIElementComponent(order)) }

    fun isEnvelope(e: Entity?) = e != null && e.id == grab.id && current != null && filing == null && falling == 0f

    fun dragStart() { dragging = true; beltX = pos.x - deskOrigin().x }
    fun dragBy(delta: Vector3) { if (dragging) pos = pos + delta }

    /** The drag ended: the tray it was let go over, if any. */
    fun dragEnd(): Tray? {
        dragging = false
        val o = deskOrigin()
        val local = pos - o
        return Tray.entries.firstOrNull { t ->
            val x = TRAY_X[t.ordinal]
            kotlin.math.abs(local.x - x) < TW / 2 + 0.04f && kotlin.math.abs(local.z - TZ) < TD / 2 + 0.08f && local.y < 0.3f
        }
    }

    /** The envelope was taken by [tray]: it drops in. */
    fun file(tray: Tray) { filing = tray; fileT = 0f }

    /** The tray did not take it: it goes back to the belt (the update eases it). */
    fun refuse() { filing = null }

    /** The envelope on the belt now: null when none. Returns true the frame it falls off the end. */
    private fun deskOrigin() = Layout.desk()

    /**
     * One frame. [envelope] the one at the head of the belt (null: none), [running] the belt moves (a sort is open
     * and nothing else is playing), [fast] permissions are bypassed and it moves faster, [calendar] the calendar tray
     * is open. Returns true if the envelope fell off the end this frame.
     */
    fun update(dt: Float, on: Boolean, envelope: Envelope?, running: Boolean, fast: Boolean, calendar: Boolean): Boolean {
        time += dt
        val o = deskOrigin()
        if (on != shown) {
            shown = on
            for (p in parts) p.move(if (on) o else PARKED, Quat.identity())
            if (!on) { for (p in piles) p.move(PARKED); grab.move(PARKED); label?.move(PARKED); trayLabels?.move(PARKED) }
        }
        if (!on) { current = null; return false }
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
            pos = o + Vector3(BELT_R - 0.14f, ENV_Y, BZ)
            beltX = pos.x - o.x
            falling = 0f
        }
        val env = current
        if (env == null) { grab.move(PARKED); label?.move(PARKED); return false }
        val home = belt(o)
        when {
            filing != null -> {
                val target = o + Vector3(TRAY_X[filing!!.ordinal], 0.02f, TZ)
                fileT += dt
                pos = lerp(pos, target, (dt * 10f).coerceAtMost(1f))
                if (fileT > 0.35f) { counts[filing!!.ordinal]++; filing = null; current = null; grab.move(PARKED); label?.move(PARKED); return false }
            }
            falling > 0f -> {
                falling += dt
                pos = pos + Vector3(-0.15f * dt, -1.2f * falling * dt * 2f, 0f)
                if (falling > 0.6f) { falling = 0f; current = null; grab.move(PARKED); label?.move(PARKED); return false }
            }
            dragging -> {}
            else -> {
                // Back onto the belt if it was dropped elsewhere, then ride.
                val onBelt = kotlin.math.abs(pos.y - home.y) < 0.01f && kotlin.math.abs(pos.z - home.z) < 0.01f
                if (!onBelt) pos = lerp(pos, Vector3(o.x + beltX, home.y, home.z), (dt * 8f).coerceAtMost(1f))
                else if (running) pos = pos + Vector3(-speed * dt, 0f, 0f)
                if (pos.x < o.x + BELT_L + 0.02f && onBelt) { falling = 0.001f; fell = true }
            }
        }
        val rot = tilt(pos)
        grab.move(pos, rot)
        label?.move(pos + rot.rotateVector(Vector3(0f, 0f, -0.016f)), rot)
        return fell
    }

    private fun belt(o: Vector3) = o + Vector3(0f, ENV_Y, BZ)

    /** Faces the eye, tipped back: a panel lying at desk height turned up to be read. */
    private fun tilt(p: Vector3): Quat {
        val eye = Vector3(0f, Layout.eye, 0f)
        val d = eye - p
        val pitch = atan2(d.y, hypot(d.x, d.z))
        return Layout.facing(p) * Quat(Vector3(1f, 0f, 0f), -pitch)
    }

    /** Where the label panel of tray [t] stands, for autoplay drops. */
    fun trayPoint(t: Tray) = Layout.desk() + Vector3(TRAY_X[t.ordinal], 0.05f, TZ)

    /** Autoplay: carries the envelope to [t]'s tray as a hand would. */
    fun carryTo(t: Tray) { beltX = pos.x - deskOrigin().x; pos = trayPoint(t) }

    fun reset() { counts.fill(0); current = null; filing = null; falling = 0f; dragging = false }

    private fun glowSolid(c: Color4): UnlitMaterial = glow(c, 1f)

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
        const val TW = 0.22f
        const val TD = 0.17f
        val TRAY_X = floatArrayOf(-0.36f, -0.12f, 0.12f, 0.36f)
        /** The envelope's size, and how high its centre rides over the desk. */
        const val ENV_W = 0.22f
        const val ENV_H = 0.14f
        const val ENV_Y = 0.07f
    }
}
