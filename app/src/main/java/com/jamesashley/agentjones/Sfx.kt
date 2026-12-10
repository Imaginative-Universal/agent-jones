package com.jamesashley.agentjones

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Small sounds made in code, no asset files: the clock's tick for the lapse between sessions. Written once to the cache
 * as a WAV and played through a SoundPool, which takes rapid, overlapping plays.
 */
class Sfx(context: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(6)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .build()
    private val tick: Int
    private val stopDead: Int
    private val stampSound: Int
    private var lastTick = 0L
    /** Generated sounds in assets/audio (tools: ComfyUI, Stable Audio), loaded once. */
    private val pickup: Int = runCatching { context.assets.openFd("audio/pickup.ogg").use { pool.load(it, 1) } }.getOrDefault(0)
    private val hopSound: Int = runCatching { context.assets.openFd("audio/hop.ogg").use { pool.load(it, 1) } }.getOrDefault(0)
    private val caughtSound: Int = runCatching { context.assets.openFd("audio/caught.ogg").use { pool.load(it, 1) } }.getOrDefault(0)
    private val doneSound: Int = runCatching { context.assets.openFd("audio/done.ogg").use { pool.load(it, 1) } }.getOrDefault(0)

    /** A piece or an answer lifted. */
    fun pickUp(volume: Float = 0.35f) { if (pickup != 0) pool.play(pickup, volume, volume, 1, 0, 1f) }
    /** A hop along a link of the network. */
    fun hop(volume: Float = 0.5f) { if (hopSound != 0) pool.play(hopSound, volume, volume, 1, 0, 1f) }
    /** Caught by a hunter, or a honeypot shut. */
    fun caught(volume: Float = 0.6f) { if (caughtSound != 0) pool.play(caughtSound, volume, volume, 2, 0, 1f) }
    /** A board finished, a run won. */
    fun done(volume: Float = 0.5f) { if (doneSound != 0) pool.play(doneSound, volume, volume, 2, 0, 1f) }

    init {
        tick = pool.load(wav(context, "tick", 0.035f) { t, rnd ->
            // A dry mechanical click: a bright partial and a little noise, gone in a few milliseconds.
            exp(-t * 900f) * (0.7f * sin(2 * PI.toFloat() * 3100f * t) + 0.3f * (rnd.nextFloat() * 2 - 1))
        }, 1)
        stopDead = pool.load(wav(context, "thud", 0.5f) { t, rnd ->
            // Something heavy closing: a low knock with a short rattle.
            exp(-t * 9f) * 0.8f * sin(2 * PI.toFloat() * 58f * t) + exp(-t * 60f) * 0.25f * (rnd.nextFloat() * 2 - 1)
        }, 1)
        stampSound = pool.load(wav(context, "stamp", 0.18f) { t, rnd ->
            // A dull knock and a paper slap.
            exp(-t * 40f) * 0.7f * sin(2 * PI.toFloat() * 130f * t) + exp(-t * 120f) * 0.5f * (rnd.nextFloat() * 2 - 1)
        }, 1)
    }

    /** A rubber stamp coming down on paper. */
    fun stamp(volume: Float = 0.7f) { pool.play(stampSound, volume, volume, 2, 0, 1f) }

    /** A tick, no more than one every [minGapMs]; quieter and higher as they speed up. */
    fun tick(volume: Float = 0.5f, rate: Float = 1f, minGapMs: Long = 32) {
        val now = System.nanoTime() / 1_000_000
        if (now - lastTick < minGapMs) return
        lastTick = now
        pool.play(tick, volume, volume, 1, 0, rate.coerceIn(0.5f, 2f))
    }

    fun thud(volume: Float = 0.8f) { pool.play(stopDead, volume, volume, 2, 0, 1f) }

    private fun wav(context: Context, name: String, seconds: Float, f: (Float, Random) -> Float): String {
        val rate = 44100
        val n = (rate * seconds).toInt()
        val rnd = Random(name.hashCode())
        val data = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN)
        data.put("RIFF".toByteArray()).putInt(36 + n * 2).put("WAVE".toByteArray())
        data.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        data.put("data".toByteArray()).putInt(n * 2)
        for (i in 0 until n) data.putShort((f(i / rate.toFloat(), rnd).coerceIn(-1f, 1f) * 32000).toInt().toShort())
        val file = File(context.cacheDir, "$name.wav")
        file.writeBytes(data.array())
        return file.absolutePath
    }
}
