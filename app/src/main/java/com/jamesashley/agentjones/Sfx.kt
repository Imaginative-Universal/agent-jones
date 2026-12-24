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

    /**
     * One of the static's sounds from assets/audio/static (third pass, 18 Dec: cut from generated recordings of real
     * electricity by tools/sfx/static/build.py), copied out to the cache because the spatial player wants a path; null
     * if it is missing, and the sound is made in code as before.
     */
    private fun staticAsset(context: Context, name: String): String? = runCatching {
        val f = File(context.cacheDir, "static_$name.wav")
        context.assets.open("audio/static/$name.wav").use { i -> f.outputStream().use { o -> i.copyTo(o) } }
        f.absolutePath
    }.getOrNull()

    // Static, for the network's charged nodes: crackles made of single-sample clicks (very bright, like real static),
    // and a low thump under them that is felt in the neck more than heard (after Tonandi's fake haptics).
    private val zapTick = pool.load(staticAsset(context, "grain_0_0") ?: wav(context, "zap_tick", 0.09f) { t, rnd ->
        crackle(rnd, 0.22f * exp(-t * 45f), 0.9f) + 0.06f * exp(-t * 60f) * (rnd.nextFloat() * 2 - 1)
    }, 1)
    private val zapSnap = pool.load(staticAsset(context, "grain_1_0") ?: wav(context, "zap_snap", 0.16f) { t, rnd ->
        // A crack (a few milliseconds of loud noise), then a spit of crackle.
        (if (t < 0.004f) 0.95f * (rnd.nextFloat() * 2 - 1) else 0f) + crackle(rnd, 0.35f * exp(-t * 28f), 1f)
    }, 1)
    private val zapDischarge = pool.load(staticAsset(context, "grain_2_0") ?: wav(context, "zap_discharge", 0.7f) { t, rnd ->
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
        // The contact's buzz (second pass, 16 Dec): harmonics of 110 Hz (eight of them, so small speakers carry it)
        // pulsed 30 times a second with sharp pulses, a 60 Hz body under it, and a faint fizz. It plays only while a
        // fingertip is in a ball.
        staticAsset(context, "buzz_pulse") ?: wav(context, "buzz_pulse", 1f) { t, rnd ->
            val tau = 2 * PI.toFloat()
            var h = 0f
            for (k in 1..8) h += sin(tau * 110f * k * t) / k
            val pulse = (0.5f + 0.5f * sin(tau * 30f * t)).let { it * it * it }
            (0.5f * h + 0.3f * sin(tau * 60f * t)) * (0.15f + 0.85f * pulse) + crackle(rnd, 0.02f, 0.3f)
        },
        // A security ball or a honeypot: a 120 Hz square and a beating pair at 147 and 151 Hz over a clipped 30 Hz push,
        // pulsed 40 times a second and juddering 13 times, with denser crackle.
        staticAsset(context, "buzz_pulse_harsh") ?: wav(context, "buzz_pulse_harsh", 1f) { t, rnd ->
            val tau = 2 * PI.toFloat()
            val push = (1.4f * sin(tau * 30f * t) + 0.5f * sin(tau * 60f * t)).coerceIn(-0.55f, 0.55f)
            val square = if (sin(tau * 120f * t) > 0f) 1f else -1f
            val beat = 0.5f * (sin(tau * 147f * t) + sin(tau * 151f * t))
            val pulse = (0.5f + 0.5f * sin(tau * 40f * t)).let { it * it }
            val judder = 0.55f + 0.45f * abs(sin(tau * 13f * t))
            (0.5f * push + 0.2f * square + 0.25f * beat) * (0.2f + 0.8f * pulse) * judder + crackle(rnd, 0.06f, 0.45f)
        },
        // The sizzle where a beam meets the fingertip: high and dry (after Tonandi: the felt shock came from a high sound
        // in step with a beam reaching the hand). White noise differenced twice (mostly above 4 kHz), chopped into sparks
        // 40 times a second with a 7 Hz wobble, and a thin 7.2 kHz whine. The harsh one chops at 90 Hz, sparks more often
        // and adds a 3.1 kHz tone.
        staticAsset(context, "sizzle") ?: wav(context, "sizzle", 1f, sizzle(harsh = false)),
        staticAsset(context, "sizzle_harsh") ?: wav(context, "sizzle_harsh", 1f, sizzle(harsh = true)),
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

    /** The flat fallback for the hiss and crackle bed at [volume] (0 stops it), [rate], panned by [pan]. */
    fun sizzle(volume: Float, rate: Float, pan: Float, harsh: Boolean) {
        sizzleLoop.set(if (harsh) 0f else volume, rate, pan)
        sizzleHarshLoop.set(if (harsh) volume * 1.4f else 0f, rate, pan)
    }

    /**
     * The touch's grains, as files for the fingertip source in [com.jamesashley.agentjones.scene.Neck]: for each kind
     * (0 tick, 1 snap, 2 discharge, 3 the arc snapping on the way out) several takes, each its own random noise, so no
     * touch sounds the same twice. Every one opens with a crack of a few milliseconds of differenced noise (its energy
     * above 2 kHz, the band that makes skin feel touched), then a spit of single-sample crackle; the snap and the
     * discharge carry the contact buzz's 30 Hz pulses.
     */
    val grainFiles: List<List<String>> = listOf(4 to 0.09f, 3 to 0.2f, 2 to 0.7f, 3 to 0.06f).mapIndexed { kind, (takes, len) ->
        List(takes) { take ->
            var h1 = 0f; var h2 = 0f
            val crackMs = when (kind) { 0 -> 0.003f; 1 -> 0.005f; 2 -> 0.008f; else -> 0.002f }
            staticAsset(context, "grain_${kind}_$take") ?: wav(context, "grain_${kind}_$take", len) { t, rnd ->
                val tau = 2 * PI.toFloat()
                val n = rnd.nextFloat() * 2 - 1
                val d1 = n - h1; h1 = n
                val d2 = d1 - h2; h2 = d1
                val crack = if (t < crackMs) 0.6f * d2 else 0.6f * d2 * exp(-(t - crackMs) * 900f)
                val spit = when (kind) {
                    0 -> crackle(rnd, 0.25f * exp(-t * 55f), 0.8f)
                    1 -> crackle(rnd, 0.35f * exp(-t * 25f), 0.95f)
                    2 -> crackle(rnd, 0.5f * exp(-t * 6f), 1f)
                    else -> crackle(rnd, 0.2f * exp(-t * 90f), 0.6f)
                }
                val pulse = (0.5f + 0.5f * sin(tau * 30f * t)).let { it * it * it }
                var hm = 0f
                for (k in 1..6) hm += sin(tau * 110f * k * t) / k
                val buzz = when (kind) { 1 -> 0.35f * exp(-t * 20f); 2 -> 0.45f * exp(-t * 4f); else -> 0f } * hm * pulse
                crack + spit + buzz
            }
        }
    }

    init {
        val files = staticFiles + grainFiles.flatten()
        android.util.Log.i(Game.TAG, "sfx: static from recordings ${files.count { it.contains("static_") }}/${files.size}")
    }

    companion object {
        /** The harsh hum's lift over the plain one: 4 dB. */
        const val HARSH_GAIN = 1.6f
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

    // The search in "Outside" (scene/Enhance.kt): a viewer that pans, pulls in and prints. All made here.
    /** The ping: a sonar blip with a long tail. Also played from where the thing lies ([pingFile], a spatial source). */
    val pingFile: String = runCatching {
        // The room scan, from its file (copied out: the spatial player wants a path).
        val f = File(context.cacheDir, "esper_scan.wav")
        context.assets.open("audio/esper/scan.wav").use { i -> f.outputStream().use { o -> i.copyTo(o) } }
        f.absolutePath
    }.getOrNull() ?: wav(context, "find_ping", 1.1f) { t, _ ->
        val tau = 2 * PI.toFloat()
        val f = 1480f - 220f * (1f - exp(-t * 9f))
        val body = sin(tau * f * t) + 0.35f * sin(tau * f * 2.01f * t) * exp(-t * 9f)
        // The tail comes back twice, fainter: an echo off the walls.
        val echo = if (t > 0.21f) 0.3f * sin(tau * f * (t - 0.21f)) * exp(-(t - 0.21f) * 7f) else 0f
        val echo2 = if (t > 0.43f) 0.14f * sin(tau * f * (t - 0.43f)) * exp(-(t - 0.43f) * 7f) else 0f
        0.5f * ((1f - exp(-t * 400f)) * exp(-t * 5.5f) * body + echo + echo2)
    }
    private val pingSound = pool.load(pingFile, 1)
    // The viewer's machine (scene/Enhance.kt). After the photo-enhancing machines of film: it is all relays, ratchets
    // and a thin electronic voice of its own, no smooth servo. Made here from noise and sines, not sampled from anything.
    /** One tick of the ratchet: dry, woody, short. A burst of dulled noise with a knock under it. */
    private val stepSound = run {
        var lp = 0f
        pool.load(wav(context, "find_step", 0.07f) { t, rnd ->
            val tau = 2 * PI.toFloat()
            lp += ((rnd.nextFloat() * 2 - 1) - lp) * 0.35f
            0.95f * lp * exp(-t * 520f) * 1.6f + 0.45f * sin(tau * 930f * t) * exp(-t * 210f) + 0.3f * sin(tau * 310f * t) * exp(-t * 120f)
        }, 1)
    }
    /**
     * The view moving: the ratchet running (about 17 ticks a second, each a little different, the last few slowing), a
     * thin two-note warble riding over it like a line of data being read out, and a low motor under both. It stops on
     * a heavier clunk.
     */
    private val whirrSound = run {
        var lp = 0f
        pool.load(wav(context, "find_whirr", 1.25f) { t, rnd ->
            val tau = 2 * PI.toFloat()
            lp += ((rnd.nextFloat() * 2 - 1) - lp) * 0.3f
            // Ticks: evenly at first, then the gaps stretch as it comes to rest.
            val beat = if (t < 0.9f) t * 17f else 0.9f * 17f + (t - 0.9f) * 17f * (1f - (t - 0.9f) * 1.6f)
            val since = (beat % 1f) / 17f
            val k = beat.toInt()
            val tick = (lp * 1.5f * exp(-since * 520f) + 0.4f * sin(tau * (880f + 60f * (k % 3)) * since) * exp(-since * 230f)) * (0.75f + 0.25f * ((k * 7) % 4) / 3f)
            // The warble: two high notes swapping twelve times a second, with a faint third now and then.
            val note = if ((t * 12f).toInt() % 2 == 0) 2380f else 3140f
            val warble = 0.11f * sin(tau * note * t) * (0.6f + 0.4f * sin(tau * 3f * t)) + (if ((t * 12f).toInt() % 5 == 3) 0.05f * sin(tau * 4700f * t) else 0f)
            val motor = 0.16f * sin(tau * 104f * t) + 0.07f * sin(tau * 208f * t)
            val body = (if (t < 1.12f) 1f else 0f) * (0.55f * tick + (warble + motor) * (1f - exp(-t * 40f)))
            // The stop.
            val u = t - 1.12f
            val clunk = if (u > 0f) 0.9f * (lp * 1.4f * exp(-u * 240f) + 0.7f * sin(tau * 150f * u) * exp(-u * 45f) + 0.2f * sin(tau * 1100f * u) * exp(-u * 150f)) else 0f
            0.6f * (body + clunk)
        }, 1)
    }
    /** A command taken: two quick high pips, the second higher. */
    private val ackSound = pool.load(wav(context, "find_ack", 0.2f) { t, _ ->
        val tau = 2 * PI.toFloat()
        fun pip(at: Float, f: Float): Float { val u = t - at; if (u < 0f || u > 0.055f) return 0f; return sin(tau * f * u) * (1f - exp(-u * 900f)) * (if (u > 0.045f) (0.055f - u) / 0.01f else 1f) }
        0.3f * (pip(0f, 2090f) + pip(0.08f, 2790f))
    }, 1)
    /** The hard copy: a solenoid's heavy clack, the paper motor buzzing for a third of a second, and the cutter. */
    private val shutterSound = run {
        var lp = 0f
        pool.load(wav(context, "find_shutter", 0.62f) { t, rnd ->
            val tau = 2 * PI.toFloat()
            lp += ((rnd.nextFloat() * 2 - 1) - lp) * 0.4f
            fun clack(at: Float, gain: Float): Float {
                if (t < at) return 0f
                val u = t - at
                return gain * (lp * 1.5f * exp(-u * 230f) + 0.8f * sin(tau * 165f * u) * exp(-u * 50f) + 0.25f * sin(tau * 1180f * u) * exp(-u * 130f))
            }
            val u = t - 0.09f
            // The feed: a 118 Hz buzz with its teeth showing, wavering a little.
            val buzz = if (u > 0f && u < 0.36f) {
                val saw = ((u * 118f) % 1f) * 2f - 1f
                (0.32f * saw + 0.12f * lp) * (1f - exp(-u * 120f)) * (if (u > 0.31f) (0.36f - u) / 0.05f else 1f) * (0.85f + 0.15f * sin(tau * 9f * u))
            } else 0f
            0.8f * (clack(0f, 1f) + clack(0.5f, 0.7f)) + buzz
        }, 1)
    }
    /** The printer drawing one line of the outline: a short buzz of the head, pins rattling inside it. */
    private val chatterSound = pool.load(wav(context, "find_chatter", 0.2f) { t, rnd ->
        val tau = 2 * PI.toFloat()
        val k = t * 88f
        val u = (k % 1f) / 88f
        val pin = (rnd.nextFloat() * 2 - 1) * exp(-u * 1300f) + 0.5f * sin(tau * (1900f + 500f * sin(k.toInt() * 7.3f)) * u) * exp(-u * 650f)
        val head = 0.3f * (((t * 176f) % 1f) * 2f - 1f)
        0.5f * (pin + head) * (1f - exp(-t * 200f)) * (if (t > 0.17f) (0.2f - t) / 0.03f else 1f)
    }, 1)
    /** Found and it is what was looked for: three soft rising tones. */
    private val matchSound = pool.load(wav(context, "find_match", 0.9f) { t, _ ->
        val tau = 2 * PI.toFloat()
        var s = 0f
        for ((k, f) in listOf(587.3f, 880f, 1174.7f).withIndex()) {
            val u = t - k * 0.13f
            if (u > 0f) s += (1f - exp(-u * 300f)) * exp(-u * 5f) * (sin(tau * f * u) + 0.3f * sin(tau * f * 2f * u))
        }
        0.28f * s
    }, 1)
    /** Found, and it is not the keys: two low flat tones, the second lower. */
    private val missSound = pool.load(wav(context, "find_miss", 0.6f) { t, _ ->
        val tau = 2 * PI.toFloat()
        fun tone(at: Float, f: Float): Float {
            val u = t - at
            if (u < 0f || u > 0.2f) return 0f
            val sq = if (sin(tau * f * u) > 0f) 1f else -1f
            return (0.6f * sin(tau * f * u) + 0.2f * sq) * (1f - exp(-u * 500f)) * (if (u > 0.17f) (0.2f - u) / 0.03f else 1f)
        }
        0.3f * (tone(0f, 311f) + tone(0.26f, 233f))
    }, 1)

    // The hack (chapter 6, scene/Hack.kt): windows opening and closing, a sub-agent sent off, the trace rising.
    private val winOpenSound = pool.load(wav(context, "hack_open", 0.12f) { t, _ ->
        val tau = 2 * PI.toFloat()
        0.35f * sin(tau * (900f + 5200f * t) * t) * (1f - exp(-t * 600f)) * exp(-t * 28f)
    }, 1)
    private val winCloseSound = pool.load(wav(context, "hack_close", 0.1f) { t, _ ->
        val tau = 2 * PI.toFloat()
        0.3f * sin(tau * (1500f - 5000f * t) * t) * (1f - exp(-t * 600f)) * exp(-t * 34f)
    }, 1)
    private val sendSound = pool.load(wav(context, "hack_send", 0.7f) { t, rnd ->
        // A sub-agent going out: a rush of air rising, with a thin tone riding it.
        val tau = 2 * PI.toFloat()
        val env = (1f - exp(-t * 14f)) * exp(-t * 4.5f)
        env * (0.3f * (rnd.nextFloat() * 2 - 1) * (0.4f + 0.6f * sin(tau * 3f * t)) + 0.25f * sin(tau * (300f + 900f * t) * t))
    }, 1)
    private val warnSound = pool.load(wav(context, "hack_warn", 0.5f) { t, _ ->
        // The trace rising: two harsh low pips.
        val tau = 2 * PI.toFloat()
        fun pip(at: Float): Float { val u = t - at; if (u < 0f || u > 0.14f) return 0f; return (if (sin(tau * 196f * u) > 0f) 0.5f else -0.5f) * (1f - exp(-u * 500f)) * (if (u > 0.11f) (0.14f - u) / 0.03f else 1f) + 0.3f * sin(tau * 392f * u) }
        0.45f * (pip(0f) + pip(0.2f))
    }, 1)

    /**
     * "Outside": [cue] is lift, swing or land; and for the search, ping, step, whirr, shutter, chatter, match or miss.
     * [pan] -1 left .. 1 right (the ping, when it has no spatial source), [rate] the pitch (the servo climbs as it pulls in).
     */
    fun outside(cue: String, volume: Float = 0.6f, pan: Float = 0f, rate: Float = 1f) {
        val id = when (cue) {
            // The viewer's sounds from files; each falls back to one made in code if its file is missing.
            "pass" -> if (passFile != 0) passFile else whirrSound
            "zoom" -> zoomClicks.filter { it != 0 }.randomOrNull() ?: stepSound
            "identify" -> if (identifyFile != 0) identifyFile else ackSound
            "lift" -> liftSound; "swing" -> swingSound; "land" -> landSound
            "ping" -> pingSound; "step" -> stepSound; "whirr" -> whirrSound; "shutter" -> shutterSound
            "chatter" -> chatterSound; "match" -> matchSound; "miss" -> missSound
            "hk_open" -> winOpenFiles.filter { it != 0 }.randomOrNull() ?: winOpenSound
            "hk_close" -> winCloseFiles.filter { it != 0 }.randomOrNull() ?: winCloseSound
            "hk_send" -> sendSound; "hk_warn" -> warnSound
            "ts_pluck" -> tessPluck; "ts_arrive" -> tessArrive
            else -> return
        }
        val l = volume * (1f - pan.coerceIn(0f, 1f)); val r = volume * (1f + pan.coerceIn(-1f, 0f))
        pool.play(id, l, r, 2, 0, rate.coerceIn(0.5f, 2f))
    }

    // The tesseract (chapter 4, scene/Tesseract.kt). A thread rung: a deep plucked string (Karplus-Strong: a burst of
    // noise round a delay line of one period, each pass averaged, so it rings and darkens), 98 Hz, with a faint fifth.
    private val tessPluck = run {
        val period = (44100 / 98f).toInt(); val line = FloatArray(period); var i = 0; var filled = false
        val p2 = (44100 / 147f).toInt(); val line2 = FloatArray(p2); var j = 0
        pool.load(wav(context, "tess_pluck", 3.2f) { t, rnd ->
            if (!filled) { for (k in line.indices) line[k] = rnd.nextFloat() * 2 - 1; for (k in line2.indices) line2[k] = 0.5f * (rnd.nextFloat() * 2 - 1); filled = true }
            val a = line[i]; val nb = line[(i + 1) % period]; line[i] = 0.4985f * (a + nb); i = (i + 1) % period
            val c = line2[j]; val nc = line2[(j + 1) % p2]; line2[j] = 0.497f * (c + nc); j = (j + 1) % p2
            0.55f * (a + 0.35f * c) * (1f - exp(-t * 300f)) * (if (t > 2.6f) (3.2f - t) / 0.6f else 1f)
        }, 1)
    }
    /** The card out: a soft low bell, two notes a fifth apart, the second a breath later. */
    private val tessArrive = pool.load(wav(context, "tess_arrive", 2.2f) { t, _ ->
        val tau = 2 * PI.toFloat()
        fun bell(at: Float, f: Float): Float { val u = t - at; if (u < 0f) return 0f
            return (1f - exp(-u * 200f)) * exp(-u * 2.2f) * (sin(tau * f * u) + 0.4f * sin(tau * f * 2.76f * u) * exp(-u * 4f) + 0.2f * sin(tau * f * 5.4f * u) * exp(-u * 8f)) }
        0.3f * (bell(0f, 392f) + 0.8f * bell(0.14f, 587.3f))
    }, 1)

    // The hack's windows: techy blips and glitches (tools/sfx/hackwin/build.py), one at random per window; the swept
    // sines above (the owner's "cartoonish pop") are only the fallback.
    private val hackFile = { name: String -> runCatching { context.assets.openFd("audio/hack/$name").use { pool.load(it, 1) } }.getOrDefault(0) }
    private val winOpenFiles = (1..4).map { hackFile("open_$it.ogg") }
    private val winCloseFiles = (1..2).map { hackFile("close_$it.ogg") }

    // The viewer's sounds: files built by tools/sfx/esper/build.py (the fourth, the scan, is [pingFile] above).
    private val esper = { name: String -> runCatching { context.assets.openFd("audio/esper/$name").use { pool.load(it, 1) } }.getOrDefault(0) }
    private val passFile = esper("pass.ogg")
    private val zoomClicks = (1..4).map { esper("zoom_click_$it.ogg") }
    private val identifyFile = esper("identify.ogg")
    init { android.util.Log.i(Game.TAG, "sfx: viewer files loaded: scan ${pingFile.endsWith("esper_scan.wav")}, pass ${passFile != 0}, zoom clicks ${zoomClicks.count { it != 0 }}/4, identify ${identifyFile != 0}, hack windows ${winOpenFiles.count { it != 0 } + winCloseFiles.count { it != 0 }}/6") }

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
