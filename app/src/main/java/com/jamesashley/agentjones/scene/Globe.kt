package com.jamesashley.agentjones.scene

import com.jamesashley.agentjones.core.Lexicon
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

private val G_CYAN = Color4(0.25f, 0.95f, 1f, 1f)
private val G_HOT = Color4(0.8f, 1f, 1f, 1f)
private val G_ICE = Color4(0.55f, 0.85f, 1f, 1f)
private val G_ROSE = Color4(1f, 0.45f, 0.6f, 1f)

/**
 * The vector database as a planet of meaning, after the "God's Eye View" globe: a dark solid sphere whose surface is lit
 * by clusters of points (topics, like cities seen at night), arcs between related meanings, a halo, a face-on reticle
 * ring with ticks, a tilted orbit and two long survey lines. When a question comes in the globe turns until the
 * matching cluster faces the player, that cluster flares, and the answers lift out of it ([front]).
 *
 * The meshes are built once; everything moves by transform and fades by material opacity.
 */
class Globe(private val root: Entity, private val atlas: WordAtlas) {
    private val r = 0.17f
    private lateinit var pivot: Entity
    private lateinit var billboard: Entity
    private lateinit var orbit: Entity
    private lateinit var beam: Entity
    private val parts = ArrayList<Pair<UnlitMaterial, Float>>()
    private lateinit var focusMat: UnlitMaterial
    private lateinit var litArcMat: UnlitMaterial
    private lateinit var beamMat: UnlitMaterial
    /** The light-graph versions (null: the flat look): a glass body, an atmosphere, current in the lit arcs and beam. */
    private var bodyMat: UnlitMaterial? = null
    private var glass: Entity? = null
    private var glassIn = 0f
    private var atmosphere: Params? = null
    private var litTube: Params? = null
    private var beamTube: Params? = null

    private var shown = 0f
    private var focus = 0f
    private var beamOn = 0f
    private var spin = 2.2f
    private var time = 0f
    private var seen = 0f

    /** The found cluster faces the player (or the globe is not shown): the answers may come out. */
    var aligned = true
        private set

    private fun centre() = Layout.cloud()
    /** The heading from the globe to the player, as a turn of +Z. */
    private fun faceYaw() = kotlin.math.atan2(-centre().x, -centre().z)
    private fun towardPlayer() = Vector3(sin(faceYaw()), 0f, cos(faceYaw()))

    /** Where the matching cluster sits once the globe has turned it to the player: the answers start here. */
    fun front(): Vector3 = centre() + towardPlayer() * (r * 1.04f)

    private fun mat(color: Color4, base: Float, depth: Boolean = false): UnlitMaterial =
        UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(color); setOpacity(0f); setDepthWrite(depth); setCullingMode(MaterialCullingMode.NONE)
        }.also { parts += it to base }

    /** Materials showing the word atlas: hidden until its texture lands, then faded like the rest. */
    private val textured = ArrayList<UnlitMaterial>()
    private var wordsReady = false

    private fun atlasMat(color: Color4, base: Float): UnlitMaterial = mat(color, base).apply { setApplyToneMapping(false) }.also { textured += it }

    private fun add(parent: Entity, e: Entity, bias: Float): Entity {
        e.place(Vector3(0f, 0f, 0f)); e.components.set(SortAsUIElementComponent(bias)); parent.addChild(e); return e
    }

    fun build() {
        atlas.onTexture { tex -> textured.forEach { runCatching { it.setBaseColorTexture(tex) } }; wordsReady = true }
        pivot = Entity().apply { components.set(TransformComponent(PARKED, Quat.identity(), Vector3(1f, 1f, 1f))) }
        billboard = Entity().apply { components.set(TransformComponent(PARKED, Quat.identity(), Vector3(1f, 1f, 1f))) }
        orbit = Entity().apply { components.set(TransformComponent(PARKED, Quat.identity(), Vector3(1f, 1f, 1f))) }
        root.addChild(pivot); root.addChild(billboard); root.addChild(orbit)

        // The body: dark, nearly opaque, and it writes depth, so the far side's points and arcs are hidden behind it
        // (the off-the-page occluder pattern). Sorted before the surface so it is drawn first.
        val body = mat(Color4(0.02f, 0.10f, 0.15f, 1f), 0.94f, depth = true)
        bodyMat = body
        add(pivot, ModelEntity(MeshResource.createSphere(r * 0.985f), body), -450f)
        // Under it, once the globe is fully up, a ball of dark glass (Orb, with a faint core): opaque, so it cannot fade
        // in itself; the flat body above fades out over it instead, and the room shows in its reflections.
        Shaders.params("Orb") {
            set("Core", Color4(0.1f, 0.6f, 0.8f, 1f)); set("Gain", 0.12f); set("Glass", Color4(0.01f, 0.04f, 0.06f, 1f)); set("Rough", 0.08f)
        }?.let { o ->
            glass = ModelEntity(MeshResource.createSphere(r * 0.98f), o.material).also { add(pivot, it, -451f); it.move(PARKED) }
        }

        val rnd = Random(2027)
        // Topic clusters; cluster 0 (on the local +Z equator) is "gifts and anniversaries", the one the question finds.
        val clusters = ArrayList<Vector3>()
        clusters += Vector3(0f, 0f, 1f)
        while (clusters.size < 10) {
            val d = Vector3(rnd.gauss(), rnd.gauss() * 0.7f, rnd.gauss()).normalized()
            if (clusters.all { (it - d).len() > 0.75f }) clusters += d
        }
        val dim = MeshBuilder(); val words = MeshBuilder(); val hotWords = MeshBuilder(); val focusB = MeshBuilder()
        fun dot(b: MeshBuilder, d: Vector3, size: Float) {
            val (u, v) = tangents(d)
            b.square(d * (r * 1.004f), size, u, v)
        }
        /** A word lying on the surface at unit direction [d], reading upright from outside. */
        fun word(b: MeshBuilder, d: Vector3, index: Int, w: Float) {
            val (u, v) = tangents(d)
            // Lifted by the sphere's bulge under a flat word, so its ends do not sink into the body.
            b.label(d * (r * 1.008f + w * w / (8 * r) + 0.001f), u, v, w, atlas.heightFor(w), atlas.uv(index))
        }
        for ((ci, c) in clusters.withIndex()) {
            val (cu, cv) = tangents(c)
            val topic = Lexicon.topics[ci]
            // Each topic is a few blobs, so its outline is ragged like a coastline, dusted with points and written
            // over with its own words, each placed clear of the others.
            val blobs = List(3 + rnd.nextInt(2)) {
                (c + cu * (rnd.gauss() * 0.14f) + cv * (rnd.gauss() * 0.1f)).normalized() to (0.05f + rnd.nextFloat() * 0.06f)
            }
            for ((sub, sigma) in blobs) {
                val (su, sv) = tangents(sub)
                repeat(40) { dot(dim, (sub + su * (rnd.gauss() * sigma) + sv * (rnd.gauss() * sigma)).normalized(), 0.003f) }
            }
            val placed = ArrayList<Pair<Vector3, Float>>()
            // The found topic leads with its key words (anniversary, tin, ten years, watering can, gift, engraved), large.
            val order = if (ci == 0) (0 until 6).toList() + (6 until topic.size).shuffled(rnd)
                else topic.indices.shuffled(rnd) + topic.indices.shuffled(rnd).take(10)
            for ((k, wi) in order.withIndex()) {
                val key = ci == 0 && k < 6
                val w = when { key -> 0.095f + rnd.nextFloat() * 0.02f; ci == 0 -> 0.06f + rnd.nextFloat() * 0.015f; else -> 0.045f + rnd.nextFloat() * 0.025f }
                for (attempt in 0 until 24) {
                    val (sub, sigma) = blobs[rnd.nextInt(blobs.size)]
                    val (su, sv) = tangents(sub)
                    val spread = if (key) 0.6f else 1.6f
                    val d = (sub + su * (rnd.gauss() * sigma * spread * 1.4f) + sv * (rnd.gauss() * sigma * spread)).normalized()
                    val clear = placed.all { (p, pw) -> abs((p - d).x * su.x + (p - d).y * su.y + (p - d).z * su.z) * r > (w + pw) * 0.5f ||
                        abs((p - d).x * sv.x + (p - d).y * sv.y + (p - d).z * sv.z) * r > atlas.heightFor(maxOf(w, pw)) * 1.1f }
                    if (!clear && attempt < 23) continue
                    if (!clear) break
                    placed += d to w
                    word(if (ci == 0) focusB else if (rnd.nextFloat() < 0.2f) hotWords else words, d, Lexicon.index(ci, wi), w)
                    break
                }
            }
        }
        // Loose meanings everywhere in between.
        repeat(800) { dot(dim, Vector3(rnd.gauss(), rnd.gauss(), rnd.gauss()).normalized(), 0.0024f) }
        add(pivot, ModelEntity(dim.build("globe_dust"), mat(G_CYAN, 0.6f)), -300f)
        add(pivot, ModelEntity(words.build("globe_words"), atlasMat(G_CYAN, 1f)), -300f)
        add(pivot, ModelEntity(hotWords.build("globe_words_hot"), atlasMat(G_HOT, 1f)), -300f)
        focusMat = atlasMat(G_CYAN, 0.9f)
        add(pivot, ModelEntity(focusB.build("globe_focus"), focusMat), -300f)

        // A faint graticule: the coordinates of meaning-space.
        add(pivot, meshEntity("globe_grid", mat(G_CYAN, 0.06f)) {
            for (lat in listOf(-60f, -30f, 0f, 30f, 60f)) {
                val a = Math.toRadians(lat.toDouble()).toFloat()
                circle(this, 72) { t -> Vector3(cos(a) * sin(t), sin(a), cos(a) * cos(t)) }
            }
            for (m in 0 until 12) {
                val lon = m * PI.toFloat() / 6
                for (k in 0 until 32) {
                    val a0 = -1.4f + 2.8f * k / 32; val a1 = -1.4f + 2.8f * (k + 1) / 32
                    val p0 = Vector3(cos(a0) * sin(lon), sin(a0), cos(a0) * cos(lon))
                    val p1 = Vector3(cos(a1) * sin(lon), sin(a1), cos(a1) * cos(lon))
                    strip(p0 * (r * 1.002f), p1 * (r * 1.002f), 0.0011f, (p0 + p1).normalized())
                }
            }
        }, -300f)

        // Arcs: links between related meanings. Most stay inside a topic; some leap between topics.
        val arcs = MeshBuilder(); val lit = MeshBuilder(); val rose = MeshBuilder()
        // The lit arcs carry current (Tube) and are drawn wider for it, the light fading to their edges.
        litTube = Shaders.params("Tube") { set("Color", G_HOT); set("Gain", 0f); set("Pulse", 1f); set("Density", 6f); set("Speed", 0.12f) }
        val lw = if (litTube != null) 2.2f else 1f
        repeat(90) { i ->
            val a = clusters[rnd.nextInt(clusters.size)]
            val far = i % 3 == 0
            val b = if (far) clusters[rnd.nextInt(clusters.size)] else a
            val (au, av) = tangents(a); val (bu, bv) = tangents(b)
            val p = (a + au * (rnd.gauss() * 0.12f) + av * (rnd.gauss() * 0.12f)).normalized()
            val q = (b + bu * (rnd.gauss() * 0.2f) + bv * (rnd.gauss() * 0.2f)).normalized()
            if ((p - q).len() < 0.08f) return@repeat
            val target = when { i % 11 == 0 -> rose; i % 4 == 0 -> lit; else -> arcs }
            arc(target, p, q, if (far) 0.1f else 0.04f, if (target === arcs) 0.0012f else if (target === lit) 0.0018f * lw else 0.0018f)
        }
        // The found cluster's links fan out to every other topic.
        for (c in clusters.drop(1).take(6)) arc(lit, clusters[0], c, 0.07f, 0.0016f * lw)
        add(pivot, ModelEntity(arcs.build("globe_arcs"), mat(G_ICE, 0.35f)), -300f)
        litArcMat = mat(G_HOT, 0f)
        add(pivot, ModelEntity(lit.build("globe_lit"), litTube?.material ?: litArcMat), -300f)
        add(pivot, ModelEntity(rose.build("globe_rose"), mat(G_ROSE, 0.5f)), -300f)

        // Face-on: the atmosphere halo, the reticle ring with its ticks, and two long survey lines.
        val n = Vector3(0f, 0f, 1f)
        // The atmosphere: a glow just outside the body's edge, brightest at the rim and fading outward (Halo).
        atmosphere = Shaders.params("Halo") { set("Color", G_CYAN); set("Inner", 0.86f); set("Gain", 0f) }
        atmosphere?.let { add(billboard, ModelEntity(MeshResource.createSphere(r * 1.15f), it.material), -449f) }
        add(billboard, meshEntity("globe_halo", mat(G_CYAN, 0.22f)) {
            for ((k, rad) in listOf(1.0f, 1.012f, 1.028f, 1.05f, 1.08f).withIndex()) {
                val w = 0.004f - k * 0.0006f
                circle(this, 120, w, n) { t -> Vector3(sin(t), cos(t), 0f) * (r * rad) }
            }
        }, -300f)
        add(billboard, meshEntity("globe_reticle", mat(G_CYAN, 0.45f)) {
            circle(this, 160, 0.0016f, n) { t -> Vector3(sin(t), cos(t), 0f) * (r * 1.42f) }
            for (k in 0 until 72) {
                val t = k * 2 * PI.toFloat() / 72
                val d = Vector3(sin(t), cos(t), 0f)
                val len = if (k % 6 == 0) 0.016f else 0.007f
                strip(d * (r * 1.42f), d * (r * 1.42f + len), 0.0014f, n)
            }
            // Corner brackets, as on the screen's frame.
            val s = r * 1.65f; val l = 0.03f
            for ((sx, sy) in listOf(1f to 1f, -1f to 1f, 1f to -1f, -1f to -1f)) {
                val c = Vector3(sx * s, sy * s, 0f)
                strip(c, c + Vector3(-sx * l, 0f, 0f), 0.002f, n)
                strip(c, c + Vector3(0f, -sy * l, 0f), 0.002f, n)
            }
        }, -300f)
        add(billboard, meshEntity("globe_survey", mat(G_ICE, 0.12f)) {
            strip(Vector3(-0.75f, -0.55f, -0.02f), Vector3(0.65f, 0.42f, -0.02f), 0.0012f, n)
            strip(Vector3(-0.6f, 0.36f, -0.03f), Vector3(0.75f, 0.2f, -0.03f), 0.001f, n)
        }, -300f)

        // A tilted orbit with one bright satellite on it.
        add(orbit, meshEntity("globe_orbit", mat(G_ICE, 0.4f)) {
            val up = Vector3(0f, 1f, 0f)
            circle(this, 140, 0.0014f, up) { t -> Vector3(sin(t), 0f, cos(t)) * (r * 1.3f) }
            square(Vector3(r * 1.3f, 0f, 0f), 0.012f, Vector3(0f, 0f, 1f), Vector3(1f, 0f, 0f))
        }, -300f)

        // The query beam, from the chat's edge to the cluster's place in front of the globe.
        beamMat = mat(G_HOT, 0f)
        beamTube = Shaders.params("Tube") { set("Color", G_HOT); set("Gain", 0f); set("Pulse", 1f); set("Density", 5f); set("Speed", 1.2f) }
        val bw = if (beamTube != null) 2.4f else 1f
        beam = meshEntity("globe_beam", beamTube?.material ?: beamMat) {
            val from = Layout.chat() + Vector3(0.3f, 0.05f, 0f)
            strip(from, front(), 0.003f * bw, Vector3(0f, 0f, 1f))
            strip(from + Vector3(0f, 0.006f, 0f), front() + Vector3(0f, 0.004f, 0f), 0.001f * bw, Vector3(0f, 0f, 1f))
        }.place(PARKED)
        beam.components.set(SortAsUIElementComponent(-300f))
        root.addChild(beam)
    }

    /**
     * One frame. [want] the database is on screen; [picking] the question's answers are up; [emerging] they are still
     * lifting out of the globe.
     */
    fun update(dt: Float, want: Boolean, picking: Boolean, emerging: Boolean) {
        time += dt
        seen = if (want) seen + dt else 0f
        // For its first moments on screen the globe searches: a fast spin, nothing found yet.
        val searching = want && seen < 1.8f
        shown = ease(shown, if (want) 1f else 0f, dt, 0.5f)
        focus = ease(focus, if (picking && want && !searching) 1f else 0f, dt, 0.35f)
        beamOn = ease(beamOn, if (picking && emerging && want) 1f else 0f, dt, if (emerging) 0.12f else 0.5f)

        // Spin; when a question is open, turn the found cluster (local +Z) to the player and hold it there.
        if (focus > 0.05f) {
            var d = (faceYaw() - spin) % (2 * PI.toFloat())
            if (d < 0) d += 2 * PI.toFloat()
            if (d > PI.toFloat()) d -= 2 * PI.toFloat()
            spin += (d * (dt * 3f).coerceAtMost(1f)).coerceIn(-dt * 2.5f, dt * 2.5f)
            aligned = abs(d) < 0.12f
        } else {
            spin += dt * if (searching) 2.2f * smoothstep(seen / 0.6f) + 0.16f else 0.16f
            aligned = !want
        }

        val on = shown > 0.01f
        val c = centre()
        val tilt = Quat(towardPlayer(), 0.38f)
        val scale = 0.7f + 0.3f * shown
        pivot.move(if (on) c else PARKED, tilt * yawQuat(spin), scale)
        billboard.move(if (on) c else PARKED, Layout.facing(c), scale)
        orbit.move(if (on) c else PARKED, yawQuat(faceYaw()) * Quat(Vector3(0f, 0f, 1f), -0.55f) * Quat(Vector3(1f, 0f, 0f), 1.2f) * yawQuat(time * 0.35f), scale)
        beam.move(if (beamOn > 0.01f) Vector3(0f, 0f, 0f) else PARKED)

        glassIn = ease(glassIn, if (glass != null && shown > 0.95f) 1f else 0f, dt, 0.3f)
        glass?.move(if (glassIn > 0.001f) Vector3(0f, 0f, 0f) else PARKED)
        for ((m, base) in parts) m.setOpacity(when {
            !wordsReady && m in textured -> 0f
            m === bodyMat -> base * shown * (1f - 0.9f * glassIn)
            else -> base * shown
        })
        atmosphere?.set("Gain", shown * (1.6f + 0.6f * focus), 0.01f)
        val litLevel = shown * (0.15f + 0.35f * (0.5f + 0.5f * sin(time * 2.1f)) + 0.4f * focus)
        litArcMat.setOpacity(litLevel); litTube?.set("Gain", 1.4f * litLevel, 0.01f)
        beamTube?.set("Gain", 1.5f * beamOn, 0.01f)
        focusMat.setBaseColor(if (focus > 0.5f) G_HOT else G_CYAN)
        if (wordsReady) focusMat.setOpacity(shown * (0.8f + 0.2f * focus * (0.6f + 0.4f * sin(time * 6f))))
        beamMat.setOpacity(beamOn * (0.55f + 0.35f * sin(time * 18f)))
    }

    /** A closed loop of [segments] strips through [at] (t from 0 to 2π), each facing [n] or, if null, outward. */
    private fun circle(b: MeshBuilder, segments: Int, width: Float = 0.0011f, n: Vector3? = null, at: (Float) -> Vector3) {
        for (k in 0 until segments) {
            val t0 = k * 2 * PI.toFloat() / segments; val t1 = (k + 1) * 2 * PI.toFloat() / segments
            val p0 = at(t0); val p1 = at(t1)
            if (n == null) b.strip(p0 * (r * 1.002f), p1 * (r * 1.002f), width, (p0 + p1).normalized())
            else b.strip(p0, p1, width, n)
        }
    }

    /** An arc over the surface from unit direction [a] to [b], rising [lift] (in radii) at its middle. */
    private fun arc(b: MeshBuilder, a: Vector3, c: Vector3, lift: Float, width: Float) {
        val segs = 20
        var prev = a * (r * 1.006f)
        var u = 0f
        for (k in 1..segs) {
            val t = k / segs.toFloat()
            val d = lerp(a, c, t).normalized()
            val p = d * (r * (1.006f + lift * sin(PI.toFloat() * t)))
            b.strip(prev, p, width, d, u0 = u)
            u += (p - prev).len()
            prev = p
        }
    }

    private fun smoothstep(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    private fun tangents(d: Vector3): Pair<Vector3, Vector3> {
        val u = (if (abs(d.y) > 0.95f) Vector3(1f, 0f, 0f) else UP.cross(d)).normalized()
        return u to d.cross(u).normalized()
    }

    private fun ease(now: Float, target: Float, dt: Float, tau: Float): Float {
        val next = target + (now - target) * exp(-dt / tau)
        return if (abs(next - target) < 0.002f) target else next
    }
}

internal fun Random.gauss(): Float {
    // Box-Muller, enough for scattering points.
    val u = nextFloat().coerceAtLeast(1e-6f); val v = nextFloat()
    return (kotlin.math.sqrt(-2f * kotlin.math.ln(u)) * cos(2f * PI.toFloat() * v))
}
