package com.jamesashley.agentjones.scene

import com.jamesashley.agentjones.core.Lexicon
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * The rest of the database: a word cloud on a vast scale, on a shell 2.2 to 2.7 m out, all round the player and beyond
 * the circuit walls, facing in, turning very slowly. It fades in with the globe, so the question is asked of everything
 * Jones knows.
 *
 * About [TOTAL] labels and no word twice. Each word of [atlas] once: the question's own words first and largest
 * ([Queries.walls][com.jamesashley.agentjones.core.Queries.walls]), then the two topics nearest it, smaller, then the
 * rest of [Lexicon] in patches by topic; and the small words of [filler] (the [com.jamesashley.agentjones.core.Filler]
 * list, one static texture) in the gaps. Until 16 December the 2,100 labels were drawn from 240 cells, so every word
 * showed many times.
 *
 * Drawn after the dome and before the circuit traces (which are nearer), so the walls stay in front of it.
 */
class WordSky(private val root: Entity, private val atlas: WordAtlas, private val filler: WordAtlas, private val fillers: Int) {
    private companion object {
        const val OWN = 24
        const val NEAR = OWN + 48
        const val TOTAL = 2100
    }
    private lateinit var sky: Entity
    private val mats = ArrayList<Pair<UnlitMaterial, Float>>()
    private val fillerMats = ArrayList<UnlitMaterial>()
    private var ready = false
    private var shown = 0f
    private var time = 0f

    private fun direction(rnd: Random, loose: Boolean, centre: () -> Vector3): Vector3 {
        var d: Vector3
        do {
            d = if (loose) Vector3(rnd.gauss(), rnd.gauss() * 0.6f + 0.15f, rnd.gauss()).normalized()
                else (centre() + Vector3(rnd.gauss(), rnd.gauss() * 0.7f, rnd.gauss()) * 0.28f).normalized()
            // Not under the floor, and not straight up or down (no heading to read along there).
        } while (d.y < -0.25f || abs(d.y) > 0.9f)
        return d
    }

    private fun MeshBuilder.place(d: Vector3, rnd: Random, w: Float, h: Float, uv: FloatArray) {
        val dist = 2.2f + rnd.nextFloat() * 0.5f
        // Facing the centre: text runs to the viewer's right, upright.
        val right = d.cross(UP).normalized()
        val up = right.cross(d).normalized()
        label(d * dist, right, up, w, h, uv)
    }

    fun build() {
        sky = Entity().apply { components.set(TransformComponent(PARKED, Quat.identity(), Vector3(1f, 1f, 1f))) }
        root.addChild(sky)
        val rnd = Random(4242)
        // Three layers twinkle out of step; the far, faint majority and a brighter few. Two more for the filler.
        val layers = List(3) { MeshBuilder() }
        val fill = List(2) { MeshBuilder() }
        val patches = List(Lexicon.topics.size * 2) { t ->
            val d = Vector3(rnd.gauss(), 0.2f + rnd.gauss() * 0.35f, rnd.gauss()).normalized()
            (t % Lexicon.topics.size) to d
        }
        for (index in Lexicon.all.indices) {
            val t = Lexicon.topics.indices.last { Lexicon.index(it, 0) <= index }
            val own = index < OWN
            val d = direction(rnd, own || index < NEAR || rnd.nextFloat() < 0.3f) {
                patches[t + Lexicon.topics.size * rnd.nextInt(2)].second
            }
            val w = when {
                own -> 0.26f + rnd.nextFloat() * 0.12f
                index < NEAR -> 0.16f + rnd.nextFloat() * 0.07f
                else -> 0.09f + rnd.nextFloat() * rnd.nextFloat() * 0.12f
            }
            val layer = when { own -> 2; index < NEAR || rnd.nextFloat() < 0.5f -> 1; else -> 0 }
            layers[layer].place(d, rnd, w, atlas.heightFor(w), atlas.uv(index))
        }
        for (index in 0 until minOf(fillers, TOTAL - Lexicon.all.size)) {
            val w = 0.06f + rnd.nextFloat() * rnd.nextFloat() * 0.08f
            fill[index % 2].place(direction(rnd, true) { UP }, rnd, w, filler.heightFor(w), filler.uv(index))
        }
        val looks = listOf(Color4(0.25f, 0.95f, 1f, 1f) to 0.22f, Color4(0.55f, 0.85f, 1f, 1f) to 0.24f, Color4(0.8f, 1f, 1f, 1f) to 0.4f)
        fun material(color: Color4) = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(color); setOpacity(0f); setDepthWrite(false); setCullingMode(MaterialCullingMode.NONE); setApplyToneMapping(false)
        }
        fun add(m: UnlitMaterial, b: MeshBuilder, name: String) {
            val e = ModelEntity(b.build(name), m).place(Vector3(0f, 0f, 0f))
            e.components.set(SortAsUIElementComponent(-600f))
            sky.addChild(e)
        }
        for ((k, b) in layers.withIndex()) {
            val (color, base) = looks[k]
            val m = material(color)
            mats += m to base
            add(m, b, "sky$k")
        }
        for ((k, b) in fill.withIndex()) {
            val m = material(looks[k].first)
            mats += m to 0.17f
            fillerMats += m
            add(m, b, "skyfill$k")
        }
        var words = false
        var small = false
        atlas.onTexture { tex -> mats.filter { (m, _) -> m !in fillerMats }.forEach { (m, _) -> runCatching { m.setBaseColorTexture(tex) } }; words = true; ready = small }
        filler.onTexture { tex -> fillerMats.forEach { runCatching { it.setBaseColorTexture(tex) } }; small = true; ready = words }
    }

    fun update(dt: Float, want: Boolean) {
        time += dt
        val target = if (want && ready) 1f else 0f
        // Slow to arrive (the scale should dawn on the player), quick to go.
        shown = target + (shown - target) * exp(-dt / if (target > shown) 1.6f else 0.4f)
        if (abs(shown - target) < 0.002f) shown = target
        val on = shown > 0.005f
        sky.move(if (on) Vector3(0f, Layout.eye, 0f) else PARKED, yawQuat(time * 0.012f))
        for ((k, pair) in mats.withIndex()) {
            val (m, base) = pair
            m.setOpacity(shown * base * (0.75f + 0.25f * sin(time * (0.7f + k * 0.37f) + k * 2f)))
        }
    }
}
