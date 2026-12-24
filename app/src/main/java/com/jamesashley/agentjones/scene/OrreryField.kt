package com.jamesashley.agentjones.scene

import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The orrery's points (chapter 6, `Prop.WINDOWS`), sampled once and pure, so safe off the main thread: FUI Lab's
 * Orrery field (apps/orrery/Field.kt), which grew out of this game's first field (a shell round the player, binned
 * by radial band and sector, one mesh per bin) with spiral galaxies, clusters, filaments, dust and a few big bright
 * stars. Local frame: origin at the player's eye, ahead -Z. The room has a floor, so everything below the eye is
 * squashed by [squash] to stay above it (the lab's map goes as far down as up).
 */
internal object OrreryField {
    const val R0 = 0.8f
    const val R1 = 4.0f
    const val BANDS = 4
    const val SECTORS = 8
    private val EDGES = floatArrayOf(0.8f, 1.3f, 2.0f, 3.0f, 4.0f)
    /**
     * Circumradius of a point's triangle per band: grows with range so far points stay visible. Between the lab's
     * guess (2.8 to 6.8 mm, unseen) and this game's first field (4.5 to 13.5 mm, seen on the emulator).
     */
    val POINT_R = floatArrayOf(0.0035f, 0.0050f, 0.0070f, 0.0095f)
    const val BIG_K = 2.0f
    private const val TAU = (2 * PI).toFloat()

    private val GOLD = floatArrayOf(1.00f, 0.80f, 0.42f)
    private val WHITE = floatArrayOf(0.92f, 0.94f, 1.00f)
    private val BLUE = floatArrayOf(0.38f, 0.58f, 1.00f)
    private val TEAL = floatArrayOf(0.18f, 0.85f, 0.78f)

    /** A growing float list (no boxing): the sampler pushes tens of thousands of values. */
    class Floats {
        var a = FloatArray(1024); var n = 0
        fun add(v: Float) { if (n == a.size) a = a.copyOf(n * 2); a[n++] = v }
        fun array(): FloatArray = a.copyOf(n)
    }

    /** The points of one mesh: radial [band] (0 nearest), azimuth [sector], and whether they are the larger bright stars. */
    class Bin(val band: Int, val sector: Int, val big: Boolean) {
        val xyz = Floats(); val rgb = Floats()
        val count get() = xyz.n / 3
    }

    /** How much of a downward reach survives: [below] is how far the floor lies under the eye. */
    fun squash(below: Float): Float = ((below - 0.1f) / (R1 * 0.85f)).coerceIn(0.2f, 1f)

    /** Two perpendicular unit vectors across [n]. */
    private fun basis(n: Vector3): Pair<Vector3, Vector3> {
        val a = if (kotlin.math.abs(n.y) < 0.9f) UP else Vector3(1f, 0f, 0f)
        val u = a.cross(n).normalized()
        return u to n.cross(u).normalized()
    }

    fun sample(below: Float, seed: Long = 2077L): List<Bin> {
        val rnd = java.util.Random(seed)
        val down = squash(below)
        val bins = HashMap<Int, Bin>()
        fun rf() = rnd.nextFloat()
        fun gauss() = rnd.nextGaussian().toFloat()
        fun tone(): FloatArray { val t = rf(); return when { t < 0.28f -> GOLD; t < 0.55f -> WHITE; t < 0.80f -> BLUE; else -> TEAL } }
        fun mixc(a: FloatArray, b: FloatArray, k: Float) = floatArrayOf(a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k)
        fun dir(): Vector3 {
            while (true) {
                val v = Vector3(gauss(), gauss() * 0.85f, gauss()); val l = v.len()
                if (l > 1e-3f) return v * (1f / l)
            }
        }
        fun add(p0: Vector3, c: FloatArray, k: Float, big: Boolean) {
            val p = if (p0.y < 0f) Vector3(p0.x, p0.y * down, p0.z) else p0
            val d = sqrt(p.x * p.x + p.y * p.y + p.z * p.z)
            if (d < R0 || d >= R1) return
            var band = 0
            while (band < BANDS - 1 && d >= EDGES[band + 1]) band++
            val a = atan2(p.x, -p.z)
            val sector = (((a + PI.toFloat()) / TAU) * SECTORS).toInt().coerceIn(0, SECTORS - 1)
            // Dimmer near: a point at arm's length is a ghost; the far ones are bright.
            val depth = 0.45f + 0.55f * ((d - R0) / 1.4f).coerceIn(0f, 1f)
            val key = ((if (big) BANDS else 0) + band) * SECTORS + sector
            val b = bins.getOrPut(key) { Bin(band, sector, big) }
            b.xyz.add(p.x); b.xyz.add(p.y); b.xyz.add(p.z)
            b.rgb.add(c[0] * k * depth); b.rgb.add(c[1] * k * depth); b.rgb.add(c[2] * k * depth)
        }

        val centres = ArrayList<Vector3>()
        // Spiral galaxies: a bulge and arms, each tipped its own way.
        repeat(14) {
            val c = dir() * (1.5f + rf() * 2.1f); centres += c
            val n = dir(); val (u, v) = basis(n)
            val radius = 0.25f + rf() * 0.30f
            val arms = 2 + rnd.nextInt(2)
            val hub = if (rf() < 0.6f) GOLD else WHITE
            val rim = if (rf() < 0.55f) BLUE else TEAL
            val total = 1200
            repeat(total) { i ->
                if (i < total * 0.18f) {
                    val p = c + u * (gauss() * radius * 0.12f) + v * (gauss() * radius * 0.12f) + n * (gauss() * radius * 0.07f)
                    add(p, hub, 0.7f + 0.3f * rf(), i % 40 == 0)
                } else {
                    val t = sqrt(rf())
                    val th = rnd.nextInt(arms) * TAU / arms + t * 3.3f + gauss() * 0.13f
                    val r = radius * t
                    val p = c + u * (r * cos(th)) + v * (r * sin(th)) + n * (gauss() * radius * 0.03f * (1.2f - t))
                    add(p, mixc(hub, rim, t), (0.55f + 0.45f * rf()) * (1f - 0.35f * t), rf() < 0.025f)
                }
            }
        }
        // Clusters: a knot of stars round a bright heart.
        repeat(60) {
            val c = dir() * (1.1f + rf() * 2.7f); centres += c
            val col = tone(); val spread = 0.05f + rf() * 0.15f
            repeat(90 + rnd.nextInt(80)) { add(Vector3(c.x + gauss() * spread, c.y + gauss() * spread, c.z + gauss() * spread), col, 0.5f + 0.5f * rf(), false) }
            add(c, WHITE, 1f, true)
        }
        // Filaments: each centre strung to its two nearest.
        val fil = floatArrayOf(0.22f, 0.42f, 0.72f)
        val filTeal = floatArrayOf(0.12f, 0.50f, 0.52f)
        for ((i, c) in centres.withIndex()) {
            val near = centres.indices.filter { it != i }.sortedBy { (centres[it] - c).len() }.take(2)
            for (j in near) {
                if (j < i) continue
                val o = centres[j]; val l = (o - c).len()
                val n = (l * 60f).toInt().coerceIn(10, 170)
                val col = if ((i + j) % 3 == 0) filTeal else fil
                repeat(n) {
                    val t = rf()
                    add(c + (o - c) * t + Vector3(gauss(), gauss(), gauss()) * 0.012f, col, 0.6f + 0.4f * rf(), false)
                }
            }
        }
        // Dust: a fine haze through the whole shell, a few specks gold.
        repeat(6500) {
            val d = Math.cbrt((R0 * R0 * R0 + rf() * (R1 * R1 * R1 - R0 * R0 * R0)).toDouble()).toFloat()
            add(dir() * d, if (rf() < 0.12f) GOLD else floatArrayOf(0.18f, 0.30f, 0.46f), 0.4f + 0.6f * rf(), false)
        }
        // Bright stars: the big ones.
        repeat(900) {
            val d = Math.cbrt((R0 * R0 * R0 + rf() * (R1 * R1 * R1 - R0 * R0 * R0)).toDouble()).toFloat()
            add(dir() * d, tone(), 0.75f + 0.25f * rf(), true)
        }
        return bins.values.sortedWith(compareBy({ it.band }, { it.big }, { it.sector }))
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Planets: a Fibonacci sphere of points, each in one of two sets (land and sea, bands A and B...) by a noise.

    private fun hash(x: Int, y: Int, z: Int, seed: Int): Float {
        var h = x * 374761393 + y * 668265263 + z * 1274126177 + seed * 362437
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFF) / 65535f
    }

    private fun vnoise(x: Float, y: Float, z: Float, seed: Int): Float {
        val xi = floor(x).toInt(); val yi = floor(y).toInt(); val zi = floor(z).toInt()
        fun s(t: Float) = t * t * (3f - 2f * t)
        val fx = s(x - xi); val fy = s(y - yi); val fz = s(z - zi)
        fun l(a: Float, b: Float, t: Float) = a + (b - a) * t
        val c00 = l(hash(xi, yi, zi, seed), hash(xi + 1, yi, zi, seed), fx)
        val c10 = l(hash(xi, yi + 1, zi, seed), hash(xi + 1, yi + 1, zi, seed), fx)
        val c01 = l(hash(xi, yi, zi + 1, seed), hash(xi + 1, yi, zi + 1, seed), fx)
        val c11 = l(hash(xi, yi + 1, zi + 1, seed), hash(xi + 1, yi + 1, zi + 1, seed), fx)
        return l(l(c00, c10, fy), l(c01, c11, fy), fz)
    }

    private fun fbm(x: Float, y: Float, z: Float, seed: Int): Float {
        var a = 0.5f; var f = 1f; var s = 0f
        for (o in 0 until 4) { s += a * vnoise(x * f, y * f, z * f, seed + o * 17); a *= 0.5f; f *= 2.03f }
        return s / 0.9375f
    }

    /**
     * [n] points over a sphere of [radius], in two sets (A, B) whose meaning depends on [variant]: 0 continents and sea
     * (with white polar caps in A), 1 gas-giant bands, 2 an ice or rock ball with dark blotches. The sets are grey
     * values only: the orrery tints each with a material colour per world.
     */
    fun planet(variant: Int, n: Int, radius: Float): Pair<PointCloud.Points, PointCloud.Points> {
        val rnd = java.util.Random(900L + variant)
        val ax = Floats(); val ac = Floats(); val bx = Floats(); val bc = Floats()
        val ga = PI.toFloat() * (3f - sqrt(5f))
        for (i in 0 until n) {
            val y0 = 1f - 2f * (i + 0.5f) / n
            val rr = sqrt((1f - y0 * y0).coerceAtLeast(0f))
            val th = ga * i
            var x = cos(th) * rr + (rnd.nextFloat() - 0.5f) * 0.02f
            var y = y0 + (rnd.nextFloat() - 0.5f) * 0.02f
            var z = sin(th) * rr + (rnd.nextFloat() - 0.5f) * 0.02f
            val l = sqrt(x * x + y * y + z * z); x /= l; y /= l; z /= l
            val a: Boolean; val g: Float
            when (variant) {
                0 -> {
                    val c = fbm(x * 2.3f + 5f, y * 2.3f + 5f, z * 2.3f + 5f, 7)
                    val pole = kotlin.math.abs(y) > 0.86f + 0.04f * c
                    a = c > 0.5f || pole
                    g = if (pole) 0.95f else (0.55f + 0.45f * fbm(x * 9f, y * 9f, z * 9f, 3)).coerceIn(0.3f, 1f)
                }
                1 -> {
                    val b = sin(y * 15f + fbm(x * 3f, y * 1.2f, z * 3f, 11) * 5f)
                    a = b > 0f
                    g = (0.62f + 0.38f * fbm(x * 6f, y * 14f, z * 6f, 5)).coerceIn(0.3f, 1f)
                }
                else -> {
                    val c = fbm(x * 3.2f, y * 3.2f, z * 3.2f, 13)
                    val blot = fbm(x * 7f + 9f, y * 7f, z * 7f, 21)
                    a = c > 0.42f && blot > 0.28f
                    g = (0.5f + 0.5f * fbm(x * 12f, y * 12f, z * 12f, 2)).coerceIn(0.3f, 1f)
                }
            }
            val xs = if (a) ax else bx; val cs = if (a) ac else bc
            xs.add(x * radius); xs.add(y * radius); xs.add(z * radius)
            val v = g * (0.85f + 0.15f * rnd.nextFloat())
            cs.add(v); cs.add(v); cs.add(v)
        }
        return PointCloud.Points(ax.array(), ac.array()) to PointCloud.Points(bx.array(), bc.array())
    }
}
