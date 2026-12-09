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
 * The rest of the database: a word cloud on a vast scale. About two thousand words on a shell 2.2 to 2.7 m out, all
 * round the player and beyond the circuit walls, gathered in patches by topic and facing in, turning very slowly. It
 * fades in with the globe, so the question is asked of everything Jones knows.
 *
 * Drawn after the dome and before the circuit traces (which are nearer), so the walls stay in front of it.
 */
class WordSky(private val root: Entity, private val atlas: WordAtlas) {
    private lateinit var sky: Entity
    private val mats = ArrayList<Pair<UnlitMaterial, Float>>()
    private var ready = false
    private var shown = 0f
    private var time = 0f

    fun build() {
        sky = Entity().apply { components.set(TransformComponent(PARKED, Quat.identity(), Vector3(1f, 1f, 1f))) }
        root.addChild(sky)
        val rnd = Random(4242)
        // Three layers twinkle out of step; the far, faint majority and a brighter few.
        val layers = List(3) { MeshBuilder() }
        val patches = List(Lexicon.topics.size * 2) { t ->
            val d = Vector3(rnd.gauss(), 0.2f + rnd.gauss() * 0.35f, rnd.gauss()).normalized()
            (t % Lexicon.topics.size) to d
        }
        repeat(2100) {
            val (t, centre) = patches[rnd.nextInt(patches.size)]
            val loose = rnd.nextFloat() < 0.3f
            val d = if (loose) Vector3(rnd.gauss(), rnd.gauss() * 0.6f + 0.15f, rnd.gauss()).normalized()
                else (centre + Vector3(rnd.gauss(), rnd.gauss() * 0.7f, rnd.gauss()) * 0.28f).normalized()
            // Not under the floor, and not straight up or down (no heading to read along there).
            if (d.y < -0.25f || abs(d.y) > 0.9f) return@repeat
            val topic = Lexicon.topics[t]
            val index = Lexicon.index(t, rnd.nextInt(topic.size))
            val dist = 2.2f + rnd.nextFloat() * 0.5f
            val w = 0.07f + rnd.nextFloat() * rnd.nextFloat() * 0.3f
            // Facing the centre: text runs to the viewer's right, upright.
            val right = d.cross(UP).normalized()
            val up = right.cross(d).normalized()
            val layer = when { w > 0.25f -> 2; rnd.nextFloat() < 0.5f -> 0; else -> 1 }
            layers[layer].label(d * dist, right, up, w, atlas.heightFor(w), atlas.uv(index))
        }
        val looks = listOf(Color4(0.25f, 0.95f, 1f, 1f) to 0.22f, Color4(0.55f, 0.85f, 1f, 1f) to 0.2f, Color4(0.8f, 1f, 1f, 1f) to 0.32f)
        for ((k, b) in layers.withIndex()) {
            val (color, base) = looks[k]
            val m = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
                setBaseColor(color); setOpacity(0f); setDepthWrite(false); setCullingMode(MaterialCullingMode.NONE); setApplyToneMapping(false)
            }
            mats += m to base
            val e = ModelEntity(b.build("sky$k"), m).place(Vector3(0f, 0f, 0f))
            e.components.set(SortAsUIElementComponent(-600f))
            sky.addChild(e)
        }
        atlas.onTexture { tex -> mats.forEach { (m, _) -> runCatching { m.setBaseColorTexture(tex) } }; ready = true }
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
