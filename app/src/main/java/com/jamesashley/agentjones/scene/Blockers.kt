package com.jamesashley.agentjones.scene

import com.pico.spatial.core.math.Vector3
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * What stands in the air between the player and anything floating (content-root space), rewritten each frame: the
 * panels up (flat rectangles turned to face the room's centre) and solid things such as the database globe (spheres).
 * The Harness asks [hides] so it can keep out from behind (and in front of) the chat.
 */
object Blockers {
    private class Panel(val c: Vector3, val n: Vector3, val hw: Float, val hh: Float)
    private class Ball(val c: Vector3, val r: Float)
    private val panels = ArrayList<Panel>()
    private val balls = ArrayList<Ball>()

    fun clear() { panels.clear(); balls.clear() }

    /** A panel [w] x [h] m at [c], turned (as [com.jamesashley.agentjones.scene.Layout.facing]) to the room's centre. */
    fun panel(c: Vector3, w: Float, h: Float) {
        val l = sqrt(c.x * c.x + c.z * c.z)
        val n = if (l < 1e-3f) Vector3(0f, 0f, 1f) else Vector3(-c.x / l, 0f, -c.z / l)
        panels += Panel(c, n, w / 2f, h / 2f)
    }

    fun ball(c: Vector3, r: Float) { balls += Ball(c, r) }

    /**
     * Whether something hides [to] from [eye], allowing [margin] round each thing. A panel hides it if it covers it at
     * all, nearer or farther: panels are drawn over the Harness's see-through materials whatever their depth or draw
     * order (seen on the emulator with the chat at 1.2 m and the Harness at 0.85 m), so in front is not good enough. A
     * ball hides only what is behind it.
     */
    fun hides(eye: Vector3, to: Vector3, margin: Float): Boolean {
        val v = to - eye
        val len = v.len()
        if (len < 1e-3f) return false
        val d = v * (1f / len)
        for (p in panels) {
            val dn = d.x * p.n.x + d.z * p.n.z
            if (abs(dn) < 1e-3f) continue
            val t = ((p.c.x - eye.x) * p.n.x + (p.c.z - eye.z) * p.n.z) / dn
            if (t <= 0f) continue
            val h = eye + d * t
            val u = (h.x - p.c.x) * p.n.z - (h.z - p.c.z) * p.n.x
            val w = h.y - p.c.y
            if (abs(u) < p.hw + margin && abs(w) < p.hh + margin) return true
        }
        for (b in balls) {
            val oc = b.c - eye
            val t = oc.x * d.x + oc.y * d.y + oc.z * d.z
            if (t <= 0f) continue
            if ((oc - d * t).len() < b.r + margin && t - b.r < len + margin) return true
        }
        return false
    }

    /**
     * How far along the line from [eye] toward [to] the view is clear (m), allowing [margin] round each thing: the
     * distance to [to] itself if nothing is in the way.
     */
    fun clearTo(eye: Vector3, to: Vector3, margin: Float): Float {
        val v = to - eye
        val len = v.len()
        if (len < 1e-3f) return len
        val d = v * (1f / len)
        var clear = len
        for (p in panels) {
            val dn = d.x * p.n.x + d.z * p.n.z
            if (abs(dn) < 1e-3f) continue
            val t = ((p.c.x - eye.x) * p.n.x + (p.c.z - eye.z) * p.n.z) / dn
            if (t <= 0f || t > len + margin) continue
            val h = eye + d * t
            // The panel's right is up x normal; its up is world up.
            val u = (h.x - p.c.x) * p.n.z - (h.z - p.c.z) * p.n.x
            val w = h.y - p.c.y
            if (abs(u) < p.hw + margin && abs(w) < p.hh + margin) clear = minOf(clear, t)
        }
        for (b in balls) {
            val oc = b.c - eye
            val t = oc.x * d.x + oc.y * d.y + oc.z * d.z
            if (t <= 0f) continue
            val perp = (oc - d * t).len()
            if (perp < b.r + margin && t - b.r < len + margin) clear = minOf(clear, (t - b.r).coerceAtLeast(0f))
        }
        return clear
    }
}
