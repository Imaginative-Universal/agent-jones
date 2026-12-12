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
    private val pool = SoundPool.Builder().setMaxStreams(10)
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

    // Static, for the network's charged nodes: crackles made of single-sample clicks (very bright, like real static),
    // and a low thump under them that is felt in the neck more than heard (after Tonandi's fake haptics).
    private val zapTick = pool.load(wav(context, "zap_tick", 0.09f) { t, rnd ->
        crackle(rnd, 0.22f * exp(-t * 45f), 0.9f) + 0.06f * exp(-t * 60f) * (rnd.nextFloat() * 2 - 1)
    }, 1)
    private val zapSnap = pool.load(wav(context, "zap_snap", 0.16f) { t, rnd ->
        // A crack (a few milliseconds of loud noise), then a spit of crackle.
        (if (t < 0.004f) 0.95f * (rnd.nextFloat() * 2 - 1) else 0f) + crackle(rnd, 0.35f * exp(-t * 28f), 1f)
    }, 1)
    private val zapDischarge = pool.load(wav(context, "zap_discharge", 0.7f) { t, rnd ->
        // A loud crack, a buzzing arc (mains hum through noise) that dies away, and crackle all through it.
        val crack = if (t < 0.008f) (rnd.nextFloat() * 2 - 1) else 0f
        val buzz = exp(-t * 5f) * 0.45f * sin(2 * PI.toFloat() * 120f * t).let { if (it > 0f) 1f else -1f } * (0.5f + 0.5f * rnd.nextFloat())
        crack + buzz * 0.5f + crackle(rnd, 0.5f * exp(-t * 6f), 1f)
    }, 1)
    private val neck = pool.load(wav(context, "neck_thump", 0.3f) { t, _ ->
        // 48 Hz, a fast rise and a quick fall: a push rather than a note.
        (1f - exp(-t * 400f)) * exp(-t * 16f) * sin(2 * PI.toFloat() * 48f * t)
    }, 1)

    /**
     * The neck thumps for [com.jamesashley.agentjones.scene.Neck], as files (tick, snap, discharge): a 30 Hz push with a
     * 60 Hz partial (headset speakers barely play 30 Hz; the 60 makes the low end heard, the 30 adds the weight) and a
     * faint 90 Hz edge. The discharge is longer and trembles.
     */
    val neckFiles: List<String> = listOf(0.35f to 0.55f, 0.5f to 0.8f, 1.1f to 1f).mapIndexed { k, (len, gain) ->
        wav(context, "neck_spatial_$k", len) { t, _ ->
            val w = 2 * PI.toFloat() * t
            val env = (1f - exp(-t * 120f)) * exp(-t * (if (k == 2) 3.2f else 9f))
            val tremble = if (k == 2) 0.75f + 0.25f * sin(2 * PI.toFloat() * 7f * t) else 1f
            gain * env * tremble * (0.55f * sin(30f * w) + 0.35f * sin(60f * w) + 0.1f * sin(90f * w))
        }
    }

    // The static's hum, felt more than heard: a 1 s loop (every partial a whole number of cycles, so it loops without a
    // seam) of a 50 Hz body with a buzzy 100 Hz saw over it, trembling eight times a second, with a faint fizz.
    private val buzzSound = pool.load(wav(context, "buzz", 1f) { t, rnd ->
        val tau = 2 * PI.toFloat()
        var saw = 0f
        for (k in 1..7) saw += sin(tau * 100f * k * t) / k
        val tremble = 0.75f + 0.25f * sin(tau * 8f * t)
        (0.45f * sin(tau * 50f * t) + 0.3f * saw) * tremble + crackle(rnd, 0.015f, 0.25f)
    }, 1)
    private var buzzStream = 0

    /** The static's hum at [volume] (0 stops it), pitched by [rate], panned by [pan] (-1 left .. 1 right). */
    fun buzz(volume: Float, rate: Float, pan: Float) {
        if (volume < 0.005f) { if (buzzStream != 0) { pool.stop(buzzStream); buzzStream = 0; android.util.Log.i(Game.TAG, "static: buzz off") }; return }
        val p = pan.coerceIn(-1f, 1f) * 0.6f
        val l = volume * (1f - p).coerceAtMost(1f); val r = volume * (1f + p).coerceAtMost(1f)
        if (buzzStream == 0) {
            buzzStream = pool.play(buzzSound, l, r, 1, -1, rate.coerceIn(0.5f, 2f))
            if (buzzStream != 0) android.util.Log.i(Game.TAG, "static: buzz on")
        }
        else { pool.setVolume(buzzStream, l, r); pool.setRate(buzzStream, rate.coerceIn(0.5f, 2f)) }
    }

    /** The touch's crackle alone (the thump comes from the neck). */
    fun crackleOnly(kind: Int, pan: Float) {
        val (id, v) = when (kind) { 0 -> zapTick to 0.45f; 1 -> zapSnap to 0.7f; else -> zapDischarge to 0.9f }
        val p = pan.coerceIn(-1f, 1f)
        pool.play(id, v * (1f - p).coerceAtMost(1f), v * (1f + p).coerceAtMost(1f), 2, 0, 0.9f + Random.nextFloat() * 0.25f)
    }

    private fun crackle(rnd: Random, density: Float, gain: Float) = if (rnd.nextFloat() < density) gain * (rnd.nextFloat() * 2 - 1) else 0f

    /**
     * A touch of static: [kind] 0 a tick, 1 a snap, 2 a discharge, panned by [pan] (-1 left .. 1 right), with the
     * thump under it, centred (low notes cannot be placed by ear: it reads as inside the head, at the neck).
     */
    fun zap(kind: Int, pan: Float) {
        val (id, v, thump) = when (kind) { 0 -> Triple(zapTick, 0.45f, 0.35f); 1 -> Triple(zapSnap, 0.7f, 0.6f); else -> Triple(zapDischarge, 0.9f, 1f) }
        val p = pan.coerceIn(-1f, 1f)
        val rate = 0.9f + Random.nextFloat() * 0.25f
        pool.play(id, v * (1f - p).coerceAtMost(1f), v * (1f + p).coerceAtMost(1f), 2, 0, rate)
        pool.play(neck, thump, thump, 2, 0, if (kind == 2) 0.8f else 1f)
    }

    // A facility alarm: a rising two-tone whoop with a square-ish edge, four whoops, the last fading out.
    private val alarmSound = pool.load(wav(context, "alarm", 2.6f) { t, _ ->
        val w = Game.ALARM_WHOOP_S
        val k = (t % w) / w
        val f = 520f + 480f * k
        val ph = 2 * PI.toFloat() * f * t
        val tone = 0.6f * sin(ph) + 0.25f * sin(3 * ph) + 0.12f * sin(5 * ph)
        val env = (k * 30f).coerceAtMost(1f) * (1f - k).coerceAtLeast(0f).let { 0.4f + 0.6f * it } * (if (t > 1.95f) (2.6f - t) / 0.65f else 1f)
        0.55f * tone * env
    }, 1)

    /** The alarm going off. */
    fun alarm(volume: Float = 0.8f) { pool.play(alarmSound, volume, volume, 3, 0, 1f) }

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
