package com.jamesashley.agentjones.scene

import com.jamesashley.agentjones.platform.RoomThing
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import kotlin.math.sin

/**
 * Lights the real things in the room as Jones names them ([com.jamesashley.agentjones.core.Beat.Survey]): every
 * scanned outline of that kind traced in light, over a faint fill. It flashes on, settles, and fades as the next thing
 * is named (or the naming ends). Outlines are in the root's frame, so the entities stand at its origin.
 * TRANSPARENT glow, which draws over passthrough (additive light would draw nothing there).
 */
class RoomMarks(private val root: Entity) {
    private class Mark(val thing: RoomThing, val line: Entity, val fill: Entity, val lineMat: UnlitMaterial, val fillMat: UnlitMaterial) {
        var t = 0f
        var leaving = false
        var out = 0f
    }

    private val marks = ArrayList<Mark>()
    private var time = 0f

    /** One frame; [now] the thing being named (null: none). */
    fun update(dt: Float, now: RoomThing?) {
        time += dt
        if (now != null && marks.none { it.thing === now && !it.leaving }) {
            marks.forEach { it.leaving = true }
            make(now)?.let { marks += it }
        }
        if (now == null) marks.forEach { it.leaving = true }
        val gone = ArrayList<Mark>()
        for (m in marks) {
            m.t += dt
            if (m.leaving) m.out += dt
            val inK = (m.t / 0.2f).coerceIn(0f, 1f)
            // A flash as it lights, then a slow breath.
            val flash = 1f + 1.2f * (1f - (m.t / 0.6f).coerceIn(0f, 1f))
            val outK = 1f - (m.out / 0.7f).coerceIn(0f, 1f)
            val k = inK * outK
            if (m.leaving && outK <= 0f) { gone += m; continue }
            m.lineMat.setOpacity((0.75f + 0.15f * sin(time * 5f)) * k * flash.coerceAtMost(1f) )
            m.lineMat.setBaseColor(if (m.t < 0.6f) Color4(0.9f, 1f, 1f, 1f) else LINE)
            m.fillMat.setOpacity(0.14f * k * flash)
        }
        for (m in gone) {
            // Removed whole: its materials close with it, so nothing touches them again.
            runCatching { m.line.removeFromParent() }; runCatching { m.fill.removeFromParent() }
            marks.remove(m)
        }
    }

    private fun make(t: RoomThing): Mark? {
        if (t.outlines.isEmpty()) return null
        val lineMat = glow(LINE, 0f); val fillMat = glow(FILL, 0f)
        val c = t.centre
        val line = meshEntity("mark-${t.label}", lineMat) {
            for (o in t.outlines) {
                // Pulled 1 cm toward the player so a plane on a wall is not lost in it.
                val towards = { p: Vector3 -> val d = Vector3(-p.x, 0f, -p.z); val l = d.len(); if (l < 1e-3f) p else p + d * (0.01f / l) }
                for (i in o.indices) rod(towards(o[i]), towards(o[(i + 1) % o.size]), 0.008f)
            }
            // A short leader up from the nearest one, so a low thing (a table top seen edge on) still shows.
            rod(c, c + Vector3(0f, 0.25f, 0f), 0.004f)
            square(c + Vector3(0f, 0.25f, 0f), 0.012f, Vector3(1f, 0f, 0f), UP)
        }.place(Vector3(0f, 0f, 0f))
        val fill = meshEntity("markFill-${t.label}", fillMat) {
            for (o in t.outlines) {
                val m = o.fold(Vector3(0f, 0f, 0f)) { s, p -> s + p } * (1f / o.size)
                for (i in o.indices) quad(m, m, o[(i + 1) % o.size], o[i])
            }
        }.place(Vector3(0f, 0f, 0f))
        line.components.set(SortAsUIElementComponent(-60f)); fill.components.set(SortAsUIElementComponent(-61f))
        root.addChild(fill); root.addChild(line)
        android.util.Log.i(com.jamesashley.agentjones.Game.TAG, "survey: lit ${t.label} x${t.count}, ${t.outlines.size} outlines")
        return Mark(t, line, fill, lineMat, fillMat)
    }

    private companion object {
        val LINE = Color4(0.55f, 0.95f, 1f, 1f)
        val FILL = Color4(0.4f, 0.85f, 1f, 1f)
    }
}
