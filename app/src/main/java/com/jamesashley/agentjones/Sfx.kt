package com.jamesashley.agentjones

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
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

    /**
     * The static's loops, as files for the spatial sources in [com.jamesashley.agentjones.scene.Neck] (plain hum, harsh
     * hum, sizzle, harsh sizzle), and loaded here too for the flat fallback. Each is 1 s, every partial a whole number of
     * cycles, so it loops without a seam. Headset speakers barely play below about 80 Hz, so each low pitch also has its
     * harmonics, from which the ear hears the fundamental.
     */
    val staticFiles: List<String> = listOf(
        // Plain: a 35 Hz push (70, 105 and 140 Hz carry it), a 50 Hz body and a buzzy 100 Hz saw, trembling eight times
        // a second, with a faint fizz.
        wav(context, "buzz", 1f) { t, rnd ->
            val tau = 2 * PI.toFloat()
            var saw = 0f
            for (k in 1..7) saw += sin(tau * 100f * k * t) / k
            val sub = 0.4f * sin(tau * 35f * t) + 0.3f * sin(tau * 70f * t) + 0.2f * sin(tau * 105f * t) + 0.1f * sin(tau * 140f * t)
            val tremble = 0.72f + 0.28f * sin(tau * 8f * t)
            (0.5f * sub + 0.3f * sin(tau * 50f * t) + 0.22f * saw) * tremble + crackle(rnd, 0.015f, 0.25f)
        },
        // A security ball or a honeypot: a 30 Hz push hard-clipped (its odd harmonics make it rasp), a 120 Hz square, a
        // beating pair at 147 and 151 Hz, a fast uneven 13 Hz judder, and denser crackle.
        wav(context, "buzz_harsh", 1f) { t, rnd ->
            val tau = 2 * PI.toFloat()
            val push = (1.4f * sin(tau * 30f * t) + 0.5f * sin(tau * 60f * t)).coerceIn(-0.55f, 0.55f)
            val square = if (sin(tau * 120f * t) > 0f) 1f else -1f
            val beat = 0.5f * (sin(tau * 147f * t) + sin(tau * 151f * t))
            val judder = 0.55f + 0.45f * abs(sin(tau * 13f * t)) * (0.8f + 0.2f * sin(tau * 3f * t))
            (0.6f * push + 0.16f * square + 0.18f * beat) * judder + crackle(rnd, 0.06f, 0.45f)
        },
        // The sizzle where a beam meets the fingertip: high and dry (after Tonandi: the felt shock came from a high sound
        // in step with a beam reaching the hand). White noise differenced twice (mostly above 4 kHz), chopped into sparks
        // 40 times a second with a 7 Hz wobble, and a thin 7.2 kHz whine. The harsh one chops at 90 Hz, sparks more often
        // and adds a 3.1 kHz tone.
        wav(context, "sizzle", 1f, sizzle(harsh = false)),
        wav(context, "sizzle_harsh", 1f, sizzle(harsh = true)),
    )

    private fun sizzle(harsh: Boolean): (Float, Random) -> Float {
        var h1 = 0f; var h2 = 0f
        return { t, rnd ->
            val n = rnd.nextFloat() * 2 - 1
            val d1 = n - h1; h1 = n
            val d2 = d1 - h2; h2 = d1
            val tau = 2 * PI.toFloat()
            val chop = if (harsh) 0.5f + 0.5f * sin(tau * 90f * t) else 0.5f + 0.5f * sin(tau * 40f * t + 2f * sin(tau * 7f * t))
            val spark = if (rnd.nextFloat() < (if (harsh) 0.35f else 0.18f)) 1f else 0.35f
            val whine = 0.12f * sin(tau * 7200f * t) + (if (harsh) 0.18f * sin(tau * 3100f * t) else 0f)
            (0.32f * d2 * spark * chop + whine * chop) * (if (harsh) 1f else 0.8f)
        }
    }

    /** One of the static's loops through the SoundPool: started, steered and stopped frame by frame. */
    private inner class Loop(file: String, val name: String) {
        val sound = pool.load(file, 1)
        var stream = 0
        fun set(volume: Float, rate: Float, pan: Float) {
            if (volume < 0.005f) { if (stream != 0) { pool.stop(stream); stream = 0; android.util.Log.i(Game.TAG, "static: $name off (flat)") }; return }
            val v = volume.coerceAtMost(1f)
            val p = pan.coerceIn(-1f, 1f) * 0.6f
            val l = v * (1f - p).coerceAtMost(1f); val r = v * (1f + p).coerceAtMost(1f)
            if (stream == 0) {
                stream = pool.play(sound, l, r, 1, -1, rate.coerceIn(0.5f, 2f))
                if (stream != 0) android.util.Log.i(Game.TAG, "static: $name on (flat)")
            } else { pool.setVolume(stream, l, r); pool.setRate(stream, rate.coerceIn(0.5f, 2f)) }
        }
    }
    private val buzzLoop = Loop(staticFiles[0], "buzz")
    private val harshLoop = Loop(staticFiles[1], "harsh buzz")
    private val sizzleLoop = Loop(staticFiles[2], "sizzle")
    private val sizzleHarshLoop = Loop(staticFiles[3], "harsh sizzle")

    /**
     * The flat fallback for the static's hum at [volume] (0 stops it), pitched by [rate], panned by [pan] (-1 left .. 1
     * right); [harsh] for a security ball or a honeypot, which runs 4 dB hotter.
     */
    fun buzz(volume: Float, rate: Float, pan: Float, harsh: Boolean = false) {
        buzzLoop.set(if (harsh) 0f else volume, rate, pan)
        harshLoop.set(if (harsh) volume * HARSH_GAIN else 0f, rate, pan)
    }

    /** The flat fallback for the sizzle of the beams on a fingertip: [level] as in [sizzleVolume], panned by [pan]. */
    fun sizzle(level: Float, pan: Float, harsh: Boolean) {
        val v = sizzleVolume(level)
        sizzleLoop.set(if (harsh) 0f else v, sizzleRate(level), pan)
        sizzleHarshLoop.set(if (harsh) v * 1.4f else 0f, 1f, pan)
    }

    companion object {
        /** The harsh hum's lift over the plain one: 4 dB. */
        const val HARSH_GAIN = 1.6f
        /** The sizzle's volume for a beam locked [level] 0 (none) .. 1 (touching). */
        fun sizzleVolume(level: Float) = if (level < 0.01f) 0f else 0.25f + 0.75f * level
        fun sizzleRate(level: Float) = 0.95f + 0.15f * level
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

    // "Outside" (scene/Outside.kt).
    private val liftSound = pool.load(wav(context, "outside_lift", 2.4f) { t, rnd ->
        // The picture breaking into points: a cloud of tiny high glints thickening then thinning, over a soft rising air.
        val tau = 2 * PI.toFloat()
        val env = (1f - exp(-t * 3f)) * exp(-t * 1.4f)
        val glint = crackle(rnd, 0.05f * env, 0.5f)
        val air = (rnd.nextFloat() * 2 - 1) * 0.08f * env
        val tone = 0.07f * env * (sin(tau * (1760f + 300f * t) * t) + 0.6f * sin(tau * (2637f + 400f * t) * t))
        glint + air + tone
    }, 1)
    private val swingSound = pool.load(wav(context, "outside_swing", 7.8f) { t, rnd ->
        // The room turning round you: a long low drone that swells and falls with the swing's ease (0.6 s held, 7 s
        // eased), its pitch rising and settling, under breathy noise that is loudest where the turn is fastest.
        val tau = 2 * PI.toFloat()
        val x = ((t - 0.6f) / 7f).coerceIn(0f, 1f)
        val speed = 6f * x * (1f - x) / 1.5f
        val fade = (t / 0.5f).coerceAtMost(1f) * ((7.8f - t) / 0.6f).coerceIn(0f, 1f)
        val hz = 55f + 25f * x
        val drone = 0.35f * sin(tau * hz * t) + 0.18f * sin(tau * hz * 2.01f * t) + 0.08f * sin(tau * hz * 3f * t)
        fade * ((0.35f + 0.65f * speed) * drone + 0.12f * speed * (rnd.nextFloat() * 2 - 1))
    }, 1)
    private val landSound = pool.load(wav(context, "outside_land", 1.6f) { t, rnd ->
        // Landing on the real walls: a soft low lock, a small bright click on top, and a chord ringing out.
        val tau = 2 * PI.toFloat()
        val knock = exp(-t * 14f) * 0.6f * sin(tau * 72f * t)
        val click = if (t < 0.006f) 0.5f * (rnd.nextFloat() * 2 - 1) else 0f
        val ring = exp(-t * 2.2f) * 0.12f * (sin(tau * 440f * t) + sin(tau * 554.4f * t) + sin(tau * 659.3f * t))
        knock + click + ring
    }, 1)

    /** "Outside": [cue] is lift, swing or land. */
    fun outside(cue: String, volume: Float = 0.6f) {
        val id = when (cue) { "lift" -> liftSound; "swing" -> swingSound; "land" -> landSound; else -> return }
        pool.play(id, volume, volume, 2, 0, 1f)
    }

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
