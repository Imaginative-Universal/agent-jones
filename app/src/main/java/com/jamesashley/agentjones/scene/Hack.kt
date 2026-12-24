package com.jamesashley.agentjones.scene

import android.util.Log
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.ui.HackText
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * The hack of chapter 6 ([com.jamesashley.agentjones.core.Beat.Hack]) in the room: where its console, its three
 * sub-agent cards and its eight terminal windows stand (the panels themselves are SpatialUI, placed by the game
 * screen from [console], [card], [slot] and [open]), and the light between them: a stream of dashes from the console
 * to every open window with a bright packet running out along it, and the spark of a sub-agent sent off.
 *
 * Panels always draw over 3D, so the streams leave from under the console and run outward, not across the cards.
 * Built when a hack comes up and taken down when it goes; materials are made anew each time (see [Enhance]).
 */
class Hack(private val root: Entity) {
    private var holder: Entity? = null
    private val streams = ArrayList<Entity>()
    private val packets = ArrayList<Entity>()
    private var spark: Entity? = null
    private val owned = ArrayList<MeshResource>()
    private val level = FloatArray(HackText.SLOTS)
    private val wasOpen = BooleanArray(HackText.SLOTS)
    private var time = 0f
    private var chatterAt = 0f
    private var sentFrom = Vector3(0f, 0f, 0f)
    private var wasWorking = false

    /** A sound: name, volume, pan, pitch. */
    var onSound: ((String, Float, Float, Float) -> Unit)? = null

    private fun build() {
        val h = Entity().place(Vector3(0f, 0f, 0f))
        root.addChild(h)
        holder = h
        val dashMat = glow(Color4(0.45f, 0.95f, 1f, 1f), 0.9f)
        val hotMat = glow(Color4(0.9f, 1f, 1f, 1f), 1f)
        // One stream's mesh, a unit long along +x: dashes of two lengths, like a line of type seen from far off.
        val dashes = MeshBuilder().apply {
            var u = 0.04f; var i = 0
            while (u < 0.97f) { val l = if (i % 3 == 0) 0.035f else 0.016f; rod(Vector3(u, 0f, 0f), Vector3(u + l, 0f, 0f), 0.004f); u += l + 0.018f; i++ }
        }.build("hackStream")
        owned += dashes
        val ball = MeshResource.createSphere(0.012f)
        owned += ball
        repeat(HackText.SLOTS) {
            streams += ModelEntity(dashes, dashMat).place(PARKED).also { it.fade(0.001f); h.addChild(it) }
            packets += ModelEntity(ball, hotMat).place(PARKED).also { it.fade(0.001f); h.addChild(it) }
        }
        spark = ModelEntity(ball, hotMat).place(PARKED).also { it.fade(0.001f); h.addChild(it) }
        Log.i(Game.TAG, "hack: scene built")
    }

    private fun takeDown() {
        holder?.let { runCatching { it.removeFromParent() } }
        for (m in owned) runCatching { m.close() }
        owned.clear(); streams.clear(); packets.clear(); spark = null; holder = null
        level.fill(0f); wasOpen.fill(false); wasWorking = false
        Log.i(Game.TAG, "hack: scene taken down")
    }

    /** One frame. [up]: a hack is showing. */
    fun update(dt: Float, up: Boolean) {
        if (!up) { if (holder != null) takeDown(); return }
        if (holder == null) runCatching { build() }.onFailure { Log.w(Game.TAG, "hack: scene did not build: $it"); return }
        time += dt
        val working = Game.hackWorking
        val t = Game.hackMs / 1000f
        if (working && !wasWorking) sentFrom = card(1)
        wasWorking = working
        val hub = console() + Vector3(0f, -0.15f, 0.02f)
        var openNow = 0
        for (i in 0 until HackText.SLOTS) {
            val on = open(i) != null
            if (on) openNow++
            if (on != wasOpen[i]) {
                wasOpen[i] = on
                val pan = (slot(i).x / 1.2f).coerceIn(-1f, 1f)
                onSound?.invoke(if (on) "hk_open" else "hk_close", 0.4f, pan, 0.85f + 0.07f * (i % 5))
            }
            level[i] += ((if (on) 1f else 0f) - level[i]) * (dt / 0.2f).coerceAtMost(1f)
            val s = streams[i]; val p = packets[i]
            if (level[i] < 0.02f) { s.fade(0.001f); p.fade(0.001f); continue }
            val to = slot(i)
            // An outer window hangs off the inner one beside it, not off the console: a line straight from the console
            // would pass in front of the inner window and be drawn across its text.
            val outer = i % 4 >= 2
            val from = if (outer) slot(i - 2) else hub
            val skip = if (outer) 0.2f else 0f
            val d = to - from; val len = d.len().coerceAtLeast(0.01f); val dir = d * (1f / len)
            // The dashes slide outward by one pattern's length and start again, so they seem to run without end.
            val slide = (time * 0.5f + i * 0.13f) % 0.07f
            s.move(from + dir * (skip + slide), aim(dir), (len - 0.2f - skip).coerceAtLeast(0.05f))
            s.fade((level[i] * (0.35f + 0.25f * sin(time * 9f + i))).coerceIn(0.001f, 1f))
            val u = (time * (0.9f + 0.17f * (i % 4)) + i * 0.31f) % 1f
            p.move(from + dir * (skip + u * (len - 0.18f - skip)))
            p.fade((level[i] * (1f - u * 0.5f)).coerceIn(0.001f, 1f))
        }
        // The sub-agent going out: a spark from the cards to the first window, in the first half second.
        spark?.let { sp ->
            val first = if (working) Game.hack?.stages?.getOrNull(Game.hackStage)?.let { HackText.plan(it.show).first() } else null
            if (first != null && t < 0.6f) { sp.move(lerp(sentFrom, slot(first.slot), (t / 0.6f) * (t / 0.6f)), null, 2f - t); sp.fade(1f) } else sp.fade(0.001f)
        }
        // The sound of data: quick, quiet, uneven, more of it the more windows are open.
        if (working && openNow > 0 && time >= chatterAt) {
            chatterAt = time + 0.5f / openNow + 0.12f * ((time * 37f) % 1f)
            onSound?.invoke(if ((time * 13f).toInt() % 3 == 0) "step" else "chatter", 0.1f + 0.02f * openNow, sin(time * 5f), 1.1f + 0.5f * ((time * 7f) % 1f))
        }
    }

    /** The turn that points a mesh's +x along [dir]. */
    private fun aim(dir: Vector3): Quat {
        val yaw = Quat(UP, atan2(-dir.z, dir.x)); val pitch = Quat(Vector3(0f, 0f, 1f), asin(dir.y.coerceIn(-1f, 1f)))
        return yaw * pitch
    }

    companion object {
        /** The console, straight ahead and a little high; the three cards under it. */
        fun console() = Vector3(0f, Layout.eye + 0.19f, -1.2f)
        /** The world map, when it is up: a little larger and higher than the console, so the cards still clear it. */
        fun map() = Vector3(0f, Layout.eye + 0.24f, -1.22f)
        fun card(i: Int, pitch: Float = 0.32f) = Vector3((i - 1) * pitch, Layout.eye - 0.21f, -1.1f)
        /** The eight places a terminal window can open: left and right of the console, two rings, two heights. */
        fun slot(i: Int): Vector3 {
            val side = if (i % 2 == 0) -1f else 1f
            val wide = i % 4 >= 2
            val low = i >= 4
            val bearing = Math.toRadians(if (wide) 52.0 else 28.0).toFloat() * side
            val r = if (wide) 1.1f else 1.25f
            return Vector3(-sin(bearing) * r, Layout.eye + (if (low) -0.16f else 0.2f) + (if (wide) -0.03f else 0f), -cos(bearing) * r)
        }
        /** What is open in place [i] now: a window of the show while a sub-agent works, or the refusal on a wrong pick. */
        fun open(i: Int): com.jamesashley.agentjones.ui.Win? {
            val h = Game.hack ?: return null
            if (Game.hackWorking) return h.stages.getOrNull(Game.hackStage)?.let { HackText.at(it.show, i, Game.hackMs / 1000f) }
            val since = (System.nanoTime() - Game.hackRefusedAt) / 1e9f
            if (i == REFUSAL_SLOT && Game.hackRefused != null && since < REFUSAL_S) return REFUSAL
            // Against the clock, their monitor's log stays up while the player chooses.
            return if (i == ALERT_SLOT && Game.hacking && Game.hackLeft >= 0) ALERT else null
        }
        /** The world map stands in for the console: the job up now (or the last, once all are done) is routed across it. */
        fun mapStage(): com.jamesashley.agentjones.core.HackStage? {
            val h = Game.hack ?: return null
            val st = h.stages[Game.hackStage.coerceAtMost(h.stages.lastIndex)]
            return st.takeIf { it.show == com.jamesashley.agentjones.core.HackShow.ROUTE || it.show == com.jamesashley.agentjones.core.HackShow.ESCAPE }
        }
        const val ALERT_SLOT = 0
        private val ALERT = com.jamesashley.agentjones.ui.Win(ALERT_SLOT, com.jamesashley.agentjones.ui.Term.ALERT, "deepwell · monitor", 0f, 99f)
        const val REFUSAL_SLOT = 1
        const val REFUSAL_S = 2.2f
        private val REFUSAL = com.jamesashley.agentjones.ui.Win(REFUSAL_SLOT, com.jamesashley.agentjones.ui.Term.DENIED, "connection", 0f, REFUSAL_S)
    }
}
