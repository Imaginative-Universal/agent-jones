package com.jamesashley.agentjones.scene

import android.content.Context
import android.net.Uri
import android.util.Log
import com.jamesashley.agentjones.Game
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ObjectAudioComponent
import com.pico.spatial.core.ecs.audio.AudioPlayerController
import com.pico.spatial.core.ecs.audio.Directivity
import com.pico.spatial.core.ecs.audio.DistanceAttenuationMode
import com.pico.spatial.core.ecs.resource.AudioResource
import com.pico.spatial.core.math.Vector3
import java.io.File

/**
 * The static's "haptic" (after Magic Leap's Tonandi): a very low thump placed at the base of the player's skull, a
 * little behind and below the ears, so a touch is felt in the neck more than heard.
 *
 * One spatial source ([ObjectAudioComponent]) that follows the head, and one player per strength, made once and
 * replayed: the SDK's notes warn that making a new player for each short effect drops frames.
 * [ready] false (loading failed): the caller falls back to the flat thump in [com.jamesashley.agentjones.Sfx].
 */
class Neck(private val root: Entity, private val context: Context) {
    private val source = Entity()
    private val players = arrayOfNulls<AudioPlayerController>(3)
    var ready = false
        private set

    fun build(files: List<String>) {
        runCatching {
            // Omnidirectional, no fall-off with distance, dry (no room reverb: it is inside the player, not in the room).
            source.components.set(ObjectAudioComponent().apply {
                volume = 1f; reverbVolume = 0f; directivity = Directivity(0f, 0f)
                distanceAttenuationMode = DistanceAttenuationMode.FIXED
            })
            root.addChild(source)
            files.forEachIndexed { k, path ->
                val res = AudioResource.load("neck$k", Uri.fromFile(File(path)), context)
                players[k] = source.prepareAudio(res)
            }
            ready = players.all { it != null }
            Log.i(Game.TAG, "neck: spatial thump ready=$ready")
        }.onFailure { Log.w(Game.TAG, "neck: spatial thump unavailable, flat fallback: $it") }
    }

    /** Each frame: follow the head. Forward is (-sin yaw, 0, -cos yaw), so behind is (sin, 0, cos). */
    fun follow(eye: Vector3?, yaw: Float) {
        val e = eye ?: return
        source.move(Vector3(e.x + kotlin.math.sin(yaw) * BACK, e.y - DOWN, e.z + kotlin.math.cos(yaw) * BACK))
    }

    /** Thump [kind]: 0 a tick, 1 a snap, 2 a discharge. False if it could not play (use the fallback). */
    fun thump(kind: Int): Boolean {
        val p = players.getOrNull(kind) ?: return false
        return runCatching { if (p.isPlaying()) p.stop(); p.seekTo(0); p.play() }.getOrDefault(false)
    }

    companion object {
        /** The base of the skull from the eyes: about 9 cm back and 12 cm down. */
        const val BACK = 0.09f
        const val DOWN = 0.12f
    }
}
