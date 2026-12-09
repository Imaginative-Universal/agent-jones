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
            runCatching {
                context.assets.openFd("vo/$name").use { fd -> mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
                mp.setOnCompletionListener { if (cont.isActive) cont.resume(Unit) }
                mp.setOnErrorListener { _, _, _ -> if (cont.isActive) cont.resume(Unit); true }
                mp.prepare()
                mp.start()
            }.onFailure {
                Log.w(Game.TAG, "voice: $name failed ($it)")
                if (cont.isActive) cont.resume(Unit)
            }
            cont.invokeOnCancellation { stop() }
        }
    }

    fun stop() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
    }
}
