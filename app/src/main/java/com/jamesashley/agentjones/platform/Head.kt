package com.jamesashley.agentjones.platform

import android.util.Log
import com.jamesashley.agentjones.Game
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.eye.EyeTrackingProvider
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * The head and the eyes, read every frame. [look] is where the player is looking: the eye-tracking gaze when the
 * headset gives one (6.2's EyeTrackingProvider; unproven, it may want a permission or calibration), else the face's
 * forward direction. Used to light the card or node being looked at.
 *
 * The head, read every frame in a [frame] entity's space: where the eyes are and which way the face is turned (yaw,
 * radians, 0 = the frame's -z). Used to keep the menu button within reach when the player turns around.
 */
class Head {
    private val hmd = HMDTrackingProvider()
    private val eyes = EyeTrackingProvider()
    private var running = false
    private var eyesOn = false
    /** Unit direction of the gaze in the frame's space. */
    var look: Vector3? = null
        private set
    /** Whether [look] came from the eyes this frame. */
    var fromEyes = false
        private set
    var eye: Vector3? = null
        private set
    var yaw = 0f
        private set
    /** The eye and heading in the tracking space itself (not a frame's), for re-anchoring the root on a recenter. */
    var world: Vector3? = null
        private set
    var worldYaw = 0f
        private set

    fun start() {
        running = runCatching { hmd.start() }.onFailure { Log.w(Game.TAG, "head: no head tracking ($it)") }.isSuccess
        val r = runCatching { eyes.start().toString() }.getOrElse { "unavailable: $it" }
        eyesOn = r == "SUCCESS"
        Log.i(Game.TAG, "head: eyes $r (${runCatching { eyes.supportState }.getOrNull()})")
    }

    fun stop() {
        if (running) runCatching { hmd.stop() }
        if (eyesOn) runCatching { eyes.stop() }
        running = false; eyesOn = false
    }

    /** Reads the latest pose; false if there is none. */
    fun read(frame: Entity): Boolean {
        if (!running) return false
        val pose = runCatching { hmd.latestData.hmdPose }.getOrNull() ?: return false
        val p = pose.position ?: return false
        if (p.x == 0f && p.y == 0f && p.z == 0f) return false
        eye = frame.convertPositionFrom(p, null)
        world = Vector3(p.x, p.y, p.z)
        val wf = pose.rotation.rotateVector(Vector3(0f, 0f, -1f))
        if (hypot(wf.x, wf.z) > 1e-3f) worldYaw = atan2(-wf.x, -wf.z)
        val fwd = frame.convertRotationFrom(pose.rotation, null).rotateVector(Vector3(0f, 0f, -1f))
        if (hypot(fwd.x, fwd.z) > 1e-3f) yaw = atan2(-fwd.x, -fwd.z)
        val gaze = if (!eyesOn) null else runCatching {
            val e = eyes.latestData.eyePose
            val r = e.rotation
            if (r.x == 0f && r.y == 0f && r.z == 0f && r.w == 0f) null
            else frame.convertRotationFrom(r, null).rotateVector(Vector3(0f, 0f, -1f))
        }.getOrNull()
        fromEyes = gaze != null
        look = gaze ?: fwd
        return true
    }
}
