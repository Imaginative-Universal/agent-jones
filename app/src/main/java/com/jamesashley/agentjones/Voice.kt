package com.jamesashley.agentjones

import android.content.Context
import android.media.MediaPlayer
import android.util.Log
import com.jamesashley.agentjones.core.Line
import com.jamesashley.agentjones.core.Speaker
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Plays the script's voice files from `assets/vo/`. Jones's lines exist once per chosen voice
 * (`<id>_<en|zh>_<a|b>.ogg`), everyone else's once per language (`<id>_<en|zh>.ogg`). Jones is the voice in the
 * player's head, so it is not placed in the room.
 */
class Voice(private val context: Context) {
    private var player: MediaPlayer? = null
    private val listed: Set<String> by lazy { context.assets.list("vo")?.toSet() ?: emptySet() }
    /** Each file's loudness envelope (vo/levels.json, written by tools/vo/vo.py build): file stem -> 0..99 per frame. */
    private val levels: Pair<Int, Map<String, IntArray>> by lazy {
        runCatching {
            val json = org.json.JSONObject(context.assets.open("vo/levels.json").bufferedReader().readText())
            val all = json.getJSONObject("levels")
            json.getInt("hz") to all.keys().asSequence().associateWith { k ->
                val a = all.getJSONArray(k); IntArray(a.length()) { a.getInt(it) }
            }
        }.getOrElse { Log.w(Game.TAG, "voice: no levels ($it)"); 30 to emptyMap() }
    }
    private var playing: String? = null
    private var finish: (() -> Unit)? = null

    fun fileFor(line: Line, chinese: Boolean, voiceId: String): String {
        val lang = if (chinese) "zh" else "en"
        return if (line.speaker == Speaker.JONES) "${line.id}_${lang}_$voiceId.ogg" else "${line.id}_$lang.ogg"
    }

    /** Plays [line] to its end. Null at once if it has no voice file yet (the caller times it by reading speed). */
    suspend fun play(line: Line, chinese: Boolean, voiceId: String): Unit? {
        val name = fileFor(line, chinese, voiceId)
        if (name !in listed) return null
        stop()
        return suspendCancellableCoroutine { cont ->
            val mp = MediaPlayer()
            player = mp
            playing = name.removeSuffix(".ogg")
            runCatching {
                context.assets.openFd("vo/$name").use { fd -> mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
                mp.setOnCompletionListener { if (cont.isActive) cont.resume(Unit) }
                mp.setOnErrorListener { _, _, _ -> if (cont.isActive) cont.resume(Unit); true }
                mp.prepare()
                mp.start()
                Log.i(Game.TAG, "voice: $name")
            }.onFailure {
                Log.w(Game.TAG, "voice: $name failed ($it)")
                if (cont.isActive) cont.resume(Unit)
            }
            finish = { if (cont.isActive) cont.resume(Unit) }
            cont.invokeOnCancellation { stop() }
        }
    }

    private var samplePlayer: MediaPlayer? = null

    /**
     * Plays [line] in [voiceId] as a sample (the settings' voice choice), on a player of its own, so a line paused
     * under the menu is not lost. A new sample cuts off the last. False if the file is missing.
     */
    fun sample(line: Line, chinese: Boolean, voiceId: String): Boolean {
        stopSample()
        val name = fileFor(line, chinese, voiceId)
        if (name !in listed) return false
        val mp = MediaPlayer()
        return runCatching {
            context.assets.openFd("vo/$name").use { fd -> mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
            mp.setOnCompletionListener { if (samplePlayer === it) samplePlayer = null; it.release() }
            mp.prepare(); mp.start()
            samplePlayer = mp
            Log.i(Game.TAG, "voice: sample $name")
            true
        }.getOrElse { Log.w(Game.TAG, "voice: sample $name failed ($it)"); runCatching { mp.release() }; false }
    }

    fun stopSample() { samplePlayer?.let { runCatching { it.stop() }; runCatching { it.release() } }; samplePlayer = null }

    fun stop() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        playing = null
        finish = null
    }

    /** Ends the line playing now as if it had finished (the caller carries on). */
    fun skip() {
        val f = finish
        stop()
        f?.invoke()
    }

    fun pause() { player?.let { runCatching { if (it.isPlaying) it.pause() } } }
    fun resume() { player?.let { runCatching { it.start() } } }

    /** How loud the line playing now is at this moment, 0..1; null if nothing with a recorded envelope is playing. */
    fun level(): Float? {
        val mp = player ?: return null
        val env = levels.second[playing ?: return null] ?: return null
        val ms = runCatching { mp.currentPosition }.getOrNull() ?: return null
        val i = (ms * levels.first / 1000).coerceIn(0, env.size - 1)
        return if (env.isEmpty()) null else env[i] / 99f
    }
}
