package com.jamesashley.agentjones

import android.content.Context
import android.media.MediaPlayer
import android.util.Log
import com.jamesashley.agentjones.core.Look

/**
 * The music bed: one looping track per look (assets/audio/<track>.ogg), crossfaded when the look changes, ducked
 * under speech, silent in the dark between sessions. [update] is called every frame with where the game is.
 */
class Music(private val context: Context) {
    private class Deck(val name: String, val player: MediaPlayer) { var gain = 0f }
    private val decks = ArrayList<Deck>()
    private var duck = 1f
    private var paused = false

    fun trackFor(look: Look): String = when (look) {
        Look.DESK -> "desk"
        Look.FACTORY -> "factory"
        Look.LIBRARY -> "library"
        Look.NOIR -> "noir"
        Look.NETWORK -> "network"
        Look.LIT -> "lit"
        // "Outside": Kevin's room through his camera. A slow noir synth-and-saxophone piece of its own.
        Look.WINDOW, Look.LIFTED, Look.OUTSIDE -> "outside"
        else -> "dark"
    }

    /**
     * [track]: what should be playing (null: nothing); [speaking]: someone is talking; [hold]: the game is paused
     * (the music keeps playing, quieter).
     */
    fun update(dt: Float, track: String?, speaking: Boolean, hold: Boolean) {
        if (track != null && decks.none { it.name == track }) start(track)
        val k = (dt / FADE_S).coerceAtMost(1f)
        duck += ((if (speaking) DUCK else 1f) * (if (hold) 0.6f else 1f) - duck) * (dt * 4f).coerceAtMost(1f)
        val it = decks.iterator()
        while (it.hasNext()) {
            val d = it.next()
            val target = if (d.name == track) 1f else 0f
            d.gain += (target - d.gain).coerceIn(-k, k)
            if (d.gain <= 0f && target == 0f) { runCatching { d.player.stop() }; d.player.release(); it.remove(); continue }
            val v = d.gain * duck * VOLUME
            runCatching { d.player.setVolume(v, v) }
        }
        paused = hold
    }

    private fun start(name: String) {
        runCatching {
            val mp = MediaPlayer()
            context.assets.openFd("audio/$name.ogg").use { fd -> mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
            mp.isLooping = true
            mp.setVolume(0f, 0f)
            mp.prepare()
            mp.start()
            decks += Deck(name, mp)
            Log.i(Game.TAG, "music: $name")
        }.onFailure { Log.w(Game.TAG, "music: $name failed ($it)") }
    }

    fun stop() {
        decks.forEach { runCatching { it.player.stop() }; it.player.release() }
        decks.clear()
    }

    private companion object {
        const val FADE_S = 2.5f
        const val DUCK = 0.45f
        const val VOLUME = 0.55f
    }
}
