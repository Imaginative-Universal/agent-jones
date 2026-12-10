package com.jamesashley.agentjones.platform

import android.util.Log
import com.jamesashley.agentjones.Game
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * The head, read every frame in a [frame] entity's space: where the eyes are and which way the face is turned (yaw,
 * radians, 0 = the frame's -z). Used to keep the menu button within reach when the player turns around.
 */
class Head {
    private val hmd = HMDTrackingProvider()
    private var running = false
    var eye: Vector3? = null
        private set
    var yaw = 0f
        private set

    fun start() {
        running = runCatching { hmd.start() }.onFailure { Log.w(Game.TAG, "head: no head tracking ($it)") }.isSuccess
    }

    fun stop() { if (running) runCatching { hmd.stop() }; running = false }

    /** Reads the latest pose; false if there is none. */
    fun read(frame: Entity): Boolean {
        if (!running) return false
        val pose = runCatching { hmd.latestData.hmdPose }.getOrNull() ?: return false
        val p = pose.position ?: return false
        if (p.x == 0f && p.y == 0f && p.z == 0f) return false
        eye = frame.convertPositionFrom(p, null)
        val fwd = frame.convertRotationFrom(pose.rotation, null).rotateVector(Vector3(0f, 0f, -1f))
        if (hypot(fwd.x, fwd.z) > 1e-3f) yaw = atan2(-fwd.x, -fwd.z)
        return true
    }
}
