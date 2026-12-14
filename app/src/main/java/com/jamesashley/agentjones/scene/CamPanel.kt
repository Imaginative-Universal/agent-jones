package com.jamesashley.agentjones.scene

import android.content.Context
import android.media.MediaPlayer
import android.util.Log
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.R
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.VideoComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.SurfaceRenderTexture
import com.pico.spatial.core.ecs.resource.VideoMaterial
import com.pico.spatial.core.ecs.video.VideoDimensionMode
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3

/**
 * Kevin's webcam, flat (`res/raw/kevin_cam.mp4`, looping): a MediaPlayer into a [SurfaceRenderTexture] behind a
 * [VideoMaterial] on a [VideoComponent] (hindsight-pico's FilmScreen; umber-pico's transparent SurfaceLayer, so it can
 * fade). Placed by [Outside] where the webcam's picture would hang if the player's eye were the webcam, so the points
 * that replace it land on the picture.
 */
class CamPanel(private val context: Context) {
    private var player: MediaPlayer? = null
    private var entity: Entity? = null
    val up get() = entity != null

    /** Under [parent] (the swing, so it sits in the lifted pose with the points), at [at] facing along [rotation]'s +Z. */
    fun show(parent: Entity, at: Vector3, rotation: Quat, w: Float, h: Float) {
        if (entity != null) return
        val mp = runCatching { MediaPlayer.create(context, R.raw.kevin_cam) }.onFailure { Log.w(Game.TAG, "cam: $it") }.getOrNull()
            ?: run { Log.w(Game.TAG, "cam: no kevin_cam.mp4"); return }
        val tex = SurfaceRenderTexture(1280, 720).apply { toGlobal() }
        if (!tex.valid) { mp.release(); Log.w(Game.TAG, "cam: no surface texture"); return }
        val material = VideoMaterial(BlendingMode.TRANSPARENT, VideoDimensionMode.MONO, MaterialCullingMode.NONE, Color4(0f, 0f, 0f, 0f))
        material.bindSurfaceRenderTexture(tex)
        val s = tex.acquireSurface() ?: run { mp.release(); return }
        mp.setSurface(s)
        mp.isLooping = true
        mp.setVolume(0f, 0f)
        val e = Entity().apply { components.set(VideoComponent(MeshResource.createVideoPanel(w, h, 0f), material)) }.place(at, rotation)
        parent.addChild(e)
        mp.start()
        player = mp; entity = e
        Log.i(Game.TAG, "cam: playing kevin_cam.mp4 (%d ms) on a %.2f x %.2f m panel".format(mp.duration, w, h))
    }

    /** Where the loop is, seconds, or null when not playing. */
    fun seconds(): Float? = player?.let { runCatching { it.currentPosition / 1000f }.getOrNull() }

    fun fade(o: Float) { entity?.fade(o.coerceIn(0.001f, 1f)) }

    fun stop() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        entity?.let { runCatching { it.removeFromParent() } }
        entity = null
    }
}
