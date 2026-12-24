package com.jamesashley.agentjones.platform

import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.scene.cross
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.lifecycle.Cancellable
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.sense.base.AnchorUpdate
import com.pico.spatial.sense.mesh.MeshAnchor
import com.pico.spatial.sense.mesh.MeshTrackingManager
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * The headset's mesh of the room (MeshTrackingManager), for "Outside"'s point cloud. Modelled on monsters-pico's
 * RoomMesh (proven on a PICO 4 Ultra by off-the-page, 2026-12-04; the emulator eyrie_62 gives its virtual bedroom as
 * about 67,500 triangles). Waits for [SPATIAL_PERMISSION] the way [Walls] does. Only collects anchors; [triangles]
 * reads them when asked.
 */
class RoomScan(private val context: Context) {
    private val anchors = ConcurrentHashMap<UUID, MeshAnchor>()
    private var sub: Cancellable? = null
    private val main = Handler(Looper.getMainLooper())
    private var started = false
    private var heard = false

    val pieces get() = anchors.size

    fun start() {
        if (started) return
        if (context.checkSelfPermission(SPATIAL_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            main.postDelayed({ start() }, 2000)
            return
        }
        started = true
        runCatching {
            // Subscribe first, then start: updates before start can be lost.
            sub = MeshTrackingManager.subscribeAnchorUpdate { u ->
                if (u.event == AnchorUpdate.Event.REMOVED) anchors.remove(u.anchor.anchorUUID) else anchors[u.anchor.anchorUUID] = u.anchor
                if (!heard) { heard = true; Log.i(Game.TAG, "room scan: the first mesh piece has arrived (${u.event})") }
            }
            MeshTrackingManager.start()
        }.onSuccess { Log.i(Game.TAG, "room scan: mesh tracking ${runCatching { MeshTrackingManager.state }.getOrNull()}") }
            .onFailure { Log.w(Game.TAG, "room scan: no mesh tracking ($it)") }
    }

    fun stop() {
        main.removeCallbacksAndMessages(null)
        sub?.cancel(); sub = null
        if (started) runCatching { MeshTrackingManager.stop() }
        started = false
    }

    /** One piece of the mesh, its pose already in the root's frame: [triangles] is pure and safe off the main thread. */
    class Piece(private val o: Vector3, private val q: Quat, private val verts: List<Vector3>, private val idx: IntArray) {
        fun triangles(): FloatArray {
            if (verts.isEmpty() || idx.size < 3) return FloatArray(0)
            val pos = FloatArray(verts.size * 3)
            for ((i, v) in verts.withIndex()) {
                val r = q.rotateVector(v)
                pos[i * 3] = o.x + r.x; pos[i * 3 + 1] = o.y + r.y; pos[i * 3 + 2] = o.z + r.z
            }
            val out = FloatArray(idx.size / 3 * 9)
            var k = 0
            for (t in 0 until idx.size / 3) {
                val ia = idx[t * 3]; val ib = idx[t * 3 + 1]; val ic = idx[t * 3 + 2]
                if (ia !in verts.indices || ib !in verts.indices || ic !in verts.indices) continue
                for (i in intArrayOf(ia, ib, ic)) { out[k++] = pos[i * 3]; out[k++] = pos[i * 3 + 1]; out[k++] = pos[i * 3 + 2] }
            }
            return out.copyOf(k)
        }
    }

    /**
     * The mesh's pieces now, each anchor's pose converted into [frame] (the root) once (monsters-pico's RoomMesh does
     * the same: anchor-local vertices, turned by the anchor's rotation, moved to its position). Main thread.
     */
    fun snapshot(frame: Entity): List<Piece> = anchors.values.toList().mapNotNull { a ->
        runCatching {
            val pose = a.transform
            Piece(frame.convertPositionFrom(pose.position, null), frame.convertRotationFrom(pose.quaternion, null),
                a.vertices.toList(), a.indices.toList().toIntArray())
        }.onFailure { Log.w(Game.TAG, "room scan: a piece unreadable: $it") }.getOrNull()
    }

    companion object {
        /** All the pieces' triangles in one array, nine floats each. Pure. */
        fun triangles(pieces: List<Piece>): FloatArray {
            val parts = pieces.map { it.triangles() }
            val all = FloatArray(parts.sumOf { it.size })
            var o = 0
            for (t in parts) { t.copyInto(all, o); o += t.size }
            return if (Game.fakeStairs) all + stairs() else all
        }

        /**
         * The height of the floor the player is on: [plane], the headset's own floor plane, when it has one; else the
         * lowest broad level surface in [tris] within 1.5 m of [eye] and 0.3 to 2.4 m below it; else 0 (the root's own
         * floor). Never the lowest thing scanned: upstairs, a stairwell shows the storey below (owner, 18 Dec: the probes
         * flew under the floor). Pure.
         */
        fun floorUnder(tris: FloatArray, eye: Vector3, plane: Float?): Float {
            if (plane != null) return plane
            val bins = FloatArray(42)
            for (i in 0 until tris.size / 9) {
                val o = i * 9
                val x = (tris[o] + tris[o + 3] + tris[o + 6]) / 3 - eye.x; val z = (tris[o + 2] + tris[o + 5] + tris[o + 8]) / 3 - eye.z
                if (x * x + z * z > 1.5f * 1.5f) continue
                val n = Vector3(tris[o + 3] - tris[o], tris[o + 4] - tris[o + 1], tris[o + 5] - tris[o + 2])
                    .cross(Vector3(tris[o + 6] - tris[o], tris[o + 7] - tris[o + 1], tris[o + 8] - tris[o + 2]))
                val a = kotlin.math.sqrt(n.x * n.x + n.y * n.y + n.z * n.z)
                if (a < 1e-9f || kotlin.math.abs(n.y) < 0.85f * a) continue
                val up = (tris[o + 1] + tris[o + 4] + tris[o + 7]) / 3 - (eye.y - 2.4f)
                val k = kotlin.math.floor(up / 0.05f).toInt()
                if (k in bins.indices) bins[k] += a / 2
            }
            val most = bins.max()
            if (most < 0.1f) return 0f
            return eye.y - 2.4f + (bins.indexOfFirst { it >= most * 0.25f } + 0.5f) * 0.05f
        }

        /** [tris] without what lies below [floor] (a triangle goes by its middle). Pure. */
        fun above(tris: FloatArray, floor: Float): FloatArray {
            val out = FloatArray(tris.size); var k = 0
            for (i in 0 until tris.size / 9) {
                val o = i * 9
                if ((tris[o + 1] + tris[o + 4] + tris[o + 7]) / 3 < floor - 0.15f) continue
                tris.copyInto(out, k, o, o + 9); k += 9
            }
            return out.copyOf(k)
        }

        /** For the "fakestairs" test: a 4 m square of floor 2.7 m down, off to the right, with a wall up from it. */
        private fun stairs(): FloatArray {
            val x0 = 1f; val x1 = 5f; val z0 = -2f; val z1 = 2f; val y0 = -2.7f; val y1 = -0.3f
            return floatArrayOf(x0, y0, z0, x0, y0, z1, x1, y0, z1, x0, y0, z0, x1, y0, z1, x1, y0, z0,
                x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y0, z0, x1, y1, z1, x1, y1, z0)
        }
    }
}
