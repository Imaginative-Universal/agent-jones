package com.jamesashley.agentjones.scene

import android.content.Context
import android.net.Uri
import android.util.Log
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.Sfx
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

    /**
     * The static's loops (see [com.jamesashley.agentjones.Sfx.staticFiles]): the hum, plain and harsh, from this same
     * source at the base of the skull; the sizzle, plain and harsh, from a second source that follows the fingertip the
     * beams are locked onto.
     */
    private val sizzleSource = Entity()
    private val loops = arrayOfNulls<Loop>(4)

    private class Loop(val player: AudioPlayerController, val name: String) {
        var on = false
        /** [volume] 0 stops it. False if the player refused (use the fallback). */
        fun set(volume: Float, rate: Float): Boolean = runCatching {
            if (volume < 0.005f) {
                if (on) { player.stop(); on = false; Log.i(Game.TAG, "static: $name off") }
                return@runCatching true
            }
            player.setVolume(volume.coerceIn(0f, 1f))
            player.setPlaybackSpeed(rate.coerceIn(0.5f, 2f))
            if (!on) { on = player.play(); if (on) Log.i(Game.TAG, "static: $name on") }
            on
        }.getOrDefault(false)
    }

    fun build(files: List<String>, staticFiles: List<String> = emptyList()) {
        runCatching {
            // Omnidirectional, no fall-off with distance, dry (no room reverb: it is inside the player, not in the room).
            source.components.set(dry())
            root.addChild(source)
            files.forEachIndexed { k, path ->
                val res = AudioResource.load("neck$k", Uri.fromFile(File(path)), context)
                players[k] = source.prepareAudio(res)
            }
            ready = players.all { it != null }
            Log.i(Game.TAG, "neck: spatial thump ready=$ready")
        }.onFailure { Log.w(Game.TAG, "neck: spatial thump unavailable, flat fallback: $it") }
        if (staticFiles.size < 4) return
        runCatching {
            sizzleSource.components.set(dry())
            root.addChild(sizzleSource)
            val names = listOf("buzz", "harsh buzz", "sizzle", "harsh sizzle")
            staticFiles.forEachIndexed { k, path ->
                val res = AudioResource.load("static$k", Uri.fromFile(File(path)), context)
                val p = (if (k < 2) source else sizzleSource).prepareAudio(res)
                p.setLoop(true)
                loops[k] = Loop(p, names[k])
            }
            Log.i(Game.TAG, "neck: spatial static ready=${loops.all { it != null }}")
        }.onFailure { Log.w(Game.TAG, "neck: spatial static unavailable, flat fallback: $it") }
    }

    private fun dry() = ObjectAudioComponent().apply {
        volume = 1f; reverbVolume = 0f; directivity = Directivity(0f, 0f)
        distanceAttenuationMode = DistanceAttenuationMode.FIXED
    }

    /**
     * The static's hum at the neck at [volume] (0 stops it), pitched by [rate]; [harsh] for a security ball or a
     * honeypot (4 dB hotter). False if it could not play (use the flat fallback).
     */
    fun hum(volume: Float, rate: Float, harsh: Boolean): Boolean {
        val plain = loops[0] ?: return false
        val nasty = loops[1] ?: return false
        return plain.set(if (harsh) 0f else volume, rate) and nasty.set(if (harsh) volume * Sfx.HARSH_GAIN else 0f, rate)
    }

    /**
     * The sizzle of the beams on a fingertip: [level] 0 (no beam locked) .. 1 (touching), from [at]; [harsh] for a
     * security ball or a honeypot. It starts and stops with the beams. False if it could not play (use the fallback).
     */
    fun sizzle(level: Float, at: Vector3?, harsh: Boolean): Boolean {
        val plain = loops[2] ?: return false
        val nasty = loops[3] ?: return false
        at?.let { sizzleSource.move(it) }
        val v = Sfx.sizzleVolume(level)
        return plain.set(if (harsh) 0f else v, Sfx.sizzleRate(level)) and nasty.set(if (harsh) v * 1.4f else 0f, 1f)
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
