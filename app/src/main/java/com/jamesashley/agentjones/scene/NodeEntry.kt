package com.jamesashley.agentjones.scene

import android.util.Log
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.core.Beat
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Entering a node (chapter 6's network): when Jones reaches a run's goal, the ball does not vanish with the network;
 * it takes the player in. It flares and throws off a shock ring; a membrane wrapped in a gold grid grows out of it,
 * faster and faster, its centre sliding onto the player's head, until it passes over the eyes in a soft white flash
 * (the network left behind goes with it); then the player stands inside the node: a gold grid turning slowly round
 * them, three cyan gyroscope rings, data streaking outward; and it fades into whatever comes next.
 *
 * The network is kept on screen until the membrane closes ([holding]), though the run is over in the director.
 * Everything is additive light; nothing is ever removed (parked and blacked out instead).
 */
class NodeEntry(private val root: Entity) {
    /** The run just finished, while the network should still show it (until the membrane is round the player). */
    var holding: Beat.Run? = null; private set
    /** The goal node of [holding]: Jones's halo stays on it. */
    var holdingAt: String? = null; private set
    var onSound: ((String, Float, Float, Float) -> Unit)? = null

    private var built = false
    private var t = -1f
    private var from = Vector3(0f, 0f, 0f)
    private var center = Vector3(0f, 0f, 0f)
    private var radius = 0f
    private var enveloped = false
    private var envelopT = 0f
    private var travel = 0f

    private lateinit var grid: Entity; private lateinit var gridMat: UnlitMaterial
    private lateinit var fill: Entity; private lateinit var fillMat: UnlitMaterial
    private lateinit var core: Entity; private lateinit var coreMat: UnlitMaterial
    private lateinit var shock: Entity; private lateinit var shockMat: UnlitMaterial
    private lateinit var flash: Entity; private lateinit var flashMat: UnlitMaterial
    private val gyros = ArrayList<Entity>(); private lateinit var gyroMat: UnlitMaterial
    private val streaks = ArrayList<Entity>(); private val streakMat = ArrayList<UnlitMaterial>()
    private val gyroTilt = listOf(Quat(Vector3(1f, 0f, 0f), 0.35f), Quat(Vector3(0f, 0f, 1f), 1.1f), Quat(Vector3(1f, 0f, 0f), PIf / 2f - 0.2f))

    fun build() {
        if (built) return
        built = true
        val t0 = System.nanoTime()
        // The grid: 9 latitudes and 16 meridians on a unit sphere, in short straight pieces.
        val gridMesh = MeshBuilder().apply {
            for (i in 1..9) {
                val lat = -PIf / 2f + PIf * i / 10f
                val y = sin(lat); val rr = cos(lat)
                for (k in 0 until 48) {
                    val a0 = 2 * PIf * k / 48; val a1 = 2 * PIf * (k + 1) / 48
                    rod(Vector3(rr * cos(a0), y, rr * sin(a0)), Vector3(rr * cos(a1), y, rr * sin(a1)), if (i == 5) 0.009f else 0.005f)
                }
            }
            for (m in 0 until 16) {
                val a = 2 * PIf * m / 16
                for (k in 0 until 24) {
                    val l0 = -PIf / 2f + PIf * k / 24; val l1 = -PIf / 2f + PIf * (k + 1) / 24
                    rod(Vector3(cos(l0) * cos(a), sin(l0), cos(l0) * sin(a)), Vector3(cos(l1) * cos(a), sin(l1), cos(l1) * sin(a)), 0.005f)
                }
            }
        }.build("entryGrid")
        val sphere = MeshResource.createSphere(1f)
        // A ring of light (unit radius, in the x-y plane) with ticks, for the shock ring and the gyroscopes.
        val ringMesh = MeshBuilder().apply {
            for (k in 0 until 64) {
                val a0 = 2 * PIf * k / 64; val a1 = 2 * PIf * (k + 1) / 64
                rod(Vector3(cos(a0), sin(a0), 0f), Vector3(cos(a1), sin(a1), 0f), 0.012f)
                if (k % 4 == 0) rod(Vector3(cos(a0), sin(a0), 0f) * 0.94f, Vector3(cos(a0), sin(a0), 0f) * 1.06f, 0.008f)
            }
        }.build("entryRing")
        // The gyroscopes' rings: thinner, they stand round the head.
        val gyroMesh = MeshBuilder().apply {
            for (k in 0 until 96) {
                val a0 = 2 * PIf * k / 96; val a1 = 2 * PIf * (k + 1) / 96
                rod(Vector3(cos(a0), sin(a0), 0f), Vector3(cos(a1), sin(a1), 0f), 0.0035f)
                if (k % 8 == 0) rod(Vector3(cos(a0), sin(a0), 0f) * 0.96f, Vector3(cos(a0), sin(a0), 0f) * 1.04f, 0.003f)
            }
        }.build("entryGyro")
        // The warp: dashes running along -z (the way in), in a tube round the head (0.5 to 2.2 m out, none in front of
        // the eyes), 6 m long; moved along z and wrapped, so they rush past.
        val rnd = Random(29)
        val streakMeshes = List(3) { s ->
            MeshBuilder().apply {
                repeat(70) {
                    val a = rnd.nextFloat() * 2f * PIf; val rr = 0.5f + rnd.nextFloat() * 1.7f
                    val z0 = -3f + rnd.nextFloat() * 6f; val len = 0.25f + rnd.nextFloat() * 0.6f
                    rod(Vector3(rr * cos(a), rr * sin(a), z0), Vector3(rr * cos(a), rr * sin(a), z0 - len), 0.005f)
                }
            }.build("entryStreaks$s")
        }
        gridMat = light(); grid = ModelEntity(gridMesh, gridMat).place(PARKED)
        fillMat = light(); fill = ModelEntity(sphere, fillMat).place(PARKED)
        coreMat = light(); core = ModelEntity(sphere, coreMat).place(PARKED)
        shockMat = light(); shock = ModelEntity(ringMesh, shockMat).place(PARKED)
        flashMat = light(); flash = ModelEntity(sphere, flashMat).place(PARKED)
        gyroMat = light(); repeat(3) { gyros += ModelEntity(gyroMesh, gyroMat).place(PARKED) }
        for (m in streakMeshes) { val mat = light(); streakMat += mat; streaks += ModelEntity(m, mat).place(PARKED) }
        (listOf(grid, fill, core, shock, flash) + gyros + streaks).forEach { root.addChild(it) }
        Log.i(Game.TAG, "entry: built in ${(System.nanoTime() - t0) / 1_000_000} ms")
    }

    /** Reaching [run]'s goal [node], which stands at [at]. */
    fun start(run: Beat.Run, node: String, at: Vector3) {
        if (!built) return
        holding = run; holdingAt = node
        from = at; center = at; radius = BALL_R; t = 0f; enveloped = false; envelopT = 0f
        Log.i(Game.TAG, "entry: into $node at (%.2f, %.2f, %.2f), bearing %.0f deg".format(at.x, at.y, at.z, Math.toDegrees(kotlin.math.atan2(at.x.toDouble(), -at.z.toDouble()))))
        onSound?.invoke("hk_send", 0.7f, 0f, 0.8f)
    }

    val active: Boolean get() = t >= 0f

    fun update(dt: Float, eye: Vector3?) {
        if (!built) return
        if (t < 0f) return
        t += dt
        val head = eye ?: Vector3(0f, Layout.eye, 0f)
        // The charge: the ball flares, a shock ring bursts off it, facing the player.
        val c = (t / CHARGE_S).coerceIn(0f, 1f)
        val toHead = (head - from).normalized()
        if (t < CHARGE_S + 0.6f) {
            core.move(from, null, BALL_R * (1f + 1.2f * smooth(c)) * (if (t > CHARGE_S) exp(-(t - CHARGE_S) * 4f) else 1f))
            coreMat.setBaseColor(mix(GOLD, WHITE, c).scaled(1.4f * (if (t > CHARGE_S) exp(-(t - CHARGE_S) * 5f) else 0.4f + 0.6f * c)))
            val sk = ((t - CHARGE_S * 0.6f) / 0.7f).coerceIn(0f, 1f)
            shock.move(if (sk > 0f) from else PARKED, faceTo(toHead), 0.05f + 0.9f * sk)
            shockMat.setBaseColor(GOLD.scaled(1.3f * (1f - sk) * (if (sk > 0f) 1f else 0f)))
        } else { core.move(PARKED); coreMat.setBaseColor(BLACK); shock.move(PARKED); shockMat.setBaseColor(BLACK) }

        // The reach: the membrane grows, faster and faster, its centre sliding onto the head; then it holds round it.
        val u = ((t - CHARGE_S) / REACH_S).coerceIn(0f, 1f)
        // Slow at first, so the ball is seen swelling toward the player, then a rush; the centre comes late.
        val e = u * u * u
        center = lerp(from, head, smooth(u).let { it * it })
        radius = BALL_R + (INSIDE_R - BALL_R) * e
        if (!enveloped && t > CHARGE_S && (head - center).len() < radius) {
            enveloped = true; envelopT = t; holding = null; holdingAt = null
            Log.i(Game.TAG, "entry: round the player at %.2f s".format(t))
            onSound?.invoke("land", 0.75f, 0f, 0.7f)
        }
        val fade = 1f - smooth((t - FADE_AT) / FADE_S)
        if (t > FADE_AT + FADE_S) { finish(); return }
        val growing = t > CHARGE_S
        val spin = Quat(UP, t * 0.18f)
        grid.move(if (growing) center else PARKED, spin, radius)
        val inside = if (enveloped) smooth((t - envelopT) / 0.6f) else 0f
        gridMat.setBaseColor(mix(GOLD, CYAN, inside * 0.35f).scaled((if (growing) 1.4f else 0f) * fade * (1f - 0.3f * inside)))
        fill.move(if (growing) center else PARKED, null, radius * 1.01f)
        fillMat.setBaseColor(GOLD.scaled((if (growing) (if (enveloped) 0.16f else 0.3f) else 0f) * fade * (1f - 0.75f * inside)))

        // The pass: a soft white flash round the eyes.
        val fk = if (enveloped) exp(-(t - envelopT) * 6f) else 0f
        flash.move(if (fk > 0.01f) head else PARKED, null, 0.35f)
        flashMat.setBaseColor(WHITE.scaled(0.55f * fk))

        // Inside: gyroscope rings counter-rotating, and data streaking outward in three waves.
        for ((k, g) in gyros.withIndex()) {
            if (inside <= 0.001f) { g.move(PARKED); continue }
            val turn = Quat(Vector3(0f, 1f, 0f), (if (k % 2 == 0) 1f else -1f) * t * (0.4f + 0.2f * k))
            g.move(head, turn * gyroTilt[k], (1.5f + 0.4f * k) * (0.6f + 0.4f * inside))
        }
        gyroMat.setBaseColor(CYAN.scaled(0.75f * inside * fade))
        // The warp: from the start of the reach until a second or so inside, slowing as it settles.
        val warp = smooth((t - CHARGE_S) / 0.4f) * (if (enveloped) exp(-(t - envelopT) * 0.9f) else 1f)
        travel += dt * (2.5f + 9f * warp)
        // Their frame's +z points back at the goal, the way in; they come from there and rush past behind.
        val back = (from - head).normalized()
        val way = faceTo(back)
        for ((k, s) in streaks.withIndex()) {
            if (warp <= 0.01f) { s.move(PARKED); streakMat[k].setBaseColor(BLACK); continue }
            // Each set slides from the goal's side past the head and wraps, a third of the way apart.
            val z = 3f - ((travel + k * 2f) % 6f)
            s.move(head + back * z, way)
            streakMat[k].setBaseColor(mix(CYAN, WHITE, 0.35f).scaled(1.3f * warp * fade * (1f - abs(z) / 3.2f)))
        }
    }

    private fun finish() {
        t = -1f; holding = null; holdingAt = null
        (listOf(grid, fill, core, shock, flash) + gyros + streaks).forEach { it.move(PARKED) }
        (listOf(gridMat, fillMat, coreMat, shockMat, flashMat, gyroMat) + streakMat).forEach { it.setBaseColor(BLACK) }
        Log.i(Game.TAG, "entry: done")
    }

    /** Rotation turning the ring's plane (x-y, normal +z) to face along [d]. */
    private fun faceTo(d: Vector3): Quat {
        val z = Vector3(0f, 0f, 1f)
        val axis = z.cross(d); val s = axis.len()
        if (s < 1e-5f) return Quat.identity()
        return Quat(axis * (1f / s), acos(d.z.coerceIn(-1f, 1f)))
    }

    private fun light(): UnlitMaterial = UnlitMaterial.create(BlendingMode.ADD).apply {
        setBaseColor(BLACK); setCullingMode(MaterialCullingMode.NONE); setDepthWrite(false)
    }
    private fun Color4.scaled(k: Float) = Color4(red * k, green * k, blue * k, alpha)
    private fun mix(a: Color4, b: Color4, k: Float) = Color4(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k, 1f)
    private fun smooth(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    private companion object {
        const val PIf = PI.toFloat()
        const val BALL_R = 0.03f
        const val INSIDE_R = 2.6f
        const val CHARGE_S = 0.45f
        const val REACH_S = 1.5f
        const val FADE_AT = 4.0f
        const val FADE_S = 1.0f
        val GOLD = Color4(1f, 0.72f, 0.3f, 1f)
        val CYAN = Color4(0.3f, 0.9f, 1f, 1f)
        val WHITE = Color4(1f, 1f, 1f, 1f)
        val BLACK = Color4(0f, 0f, 0f, 1f)
    }
}
