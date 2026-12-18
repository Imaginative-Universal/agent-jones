package com.jamesashley.agentjones.scene

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

private val VIOLET = Color4(0.85f, 0.5f, 1f, 1f)
private val VIOLET_HOT = Color4(1f, 0.85f, 1f, 1f)
private val ORCHID = Color4(1f, 0.55f, 0.92f, 1f)
private val AXIS_X = Vector3(1f, 0f, 0f)
private val AXIS_Z = Vector3(0f, 0f, 1f)
private val ORIGIN = Vector3(0f, 0f, 0f)
private const val TAU = (2 * Math.PI).toFloat()
/** The whole figure, scaled up from the sizes below (about 30 cm across the corona at rest). */
private const val SIZE = 1.2f
/** Seven petals a layer, seven ticks on the dial, seven marks on the thread: she is the seventh. */
private const val PETALS = 7
private const val BARS = 21

/**
 * Mara-7, the model from the test room (chapter 6): a violet iris of light that faces you. A small glowing core sits
 * in two layers of seven petals drawn as lines of light (an outer violet layer, an inner orchid one, counter-turning),
 * cupped toward you like a flower half open. Round her a dashed dial with seven ticks, a corona of 21 short bars and
 * two tilted gimbal rings (the rig they tested her in), and a thread of light above and below her, with seven
 * calibration marks, as if she hangs on a test stand. She unfolds from a closed bud when she arrives; when she speaks,
 * the petals open with her voice, the corona's bars leap like a level meter, the rings spin up and everything brightens.
 * Hangs to the right, a little nearer than the panels; there once she has spoken, until the chapter ends.
 *
 * Every mesh is built once in [build]; [update] only moves entities and sets brightness. The pivot faces the room's
 * centre ([Layout.facing]), so local +Z points toward the player: the petals cup toward +Z.
 */
class Mara(private val root: Entity) {
    private lateinit var pivot: Entity
    /** Brightness setters (0..1): a line of light's gain, or the flat old look's opacity if the graphs did not load. */
    private lateinit var coreFade: (Float) -> Unit
    private lateinit var rigFade: (Float) -> Unit
    private lateinit var outerFade: (Float) -> Unit
    private lateinit var innerFade: (Float) -> Unit
    private lateinit var spineFade: (Float) -> Unit
    private lateinit var spinePulse: (Float) -> Unit
    private lateinit var outerFill: UnlitMaterial
    private lateinit var innerFill: UnlitMaterial
    private lateinit var barMat: UnlitMaterial
    private val opacities = HashMap<UnlitMaterial, Float>()

    private lateinit var outerLayer: Entity
    private lateinit var innerLayer: Entity
    private val outerPetals = ArrayList<Entity>()
    private val innerPetals = ArrayList<Entity>()
    private lateinit var gimbalA: Entity
    private lateinit var gimbalB: Entity
    private lateinit var dial: Entity
    private lateinit var corona: Entity
    private val bars = ArrayList<Entity>()
    private lateinit var spine: Entity
    private lateinit var core: Entity
    private lateinit var halo: Entity

    private var shown = 0f
    private var level = 0f
    private var time = 0f
    private var spin = 0f

    /** A material for lines of light: the Tube graph (widths times [Line.w]) or a flat glow. */
    private class Line(val material: Material, val w: Float, val fade: (Float) -> Unit, val pulse: (Float) -> Unit)

    private fun line(color: Color4, base: Float, pulse: Float = 0f, density: Float = 2f, speed: Float = 0.6f): Line {
        val tube = Shaders.params("Tube") { set("Color", color); set("Pulse", pulse); set("Density", density); set("Speed", speed) }
        if (tube != null) return Line(tube.material, 2.6f, { tube.set("Gain", 1.5f * it, 0.01f) }, { tube.set("Pulse", it, 0.02f) })
        val m = glow(color, base)
        return Line(m, 1f, { setOpacity(m, base * it) }, {})
    }

    /** Sets a flat material's opacity only when it has changed. */
    private fun setOpacity(m: UnlitMaterial, v: Float) {
        val c = v.coerceIn(0f, 1f)
        val old = opacities[m]
        if (old != null && abs(old - c) < 0.004f) return
        opacities[m] = c
        m.setOpacity(c)
    }

    private fun Entity.sorted(order: Float): Entity = also { it.components.set(SortAsUIElementComponent(order)) }

    fun build() {
        pivot = Entity().place(PARKED)
        root.addChild(pivot)

        // Her core: violet glass with light inside (Orb) in a glow (Halo), smaller than before so the petals show.
        val orb = Shaders.params("Orb") { set("Core", VIOLET); set("Glass", Color4(0.05f, 0.02f, 0.07f, 1f)) }
        val coreMat = glow(VIOLET_HOT, 0.9f)
        core = ModelEntity(MeshResource.createSphere(0.02f), orb?.material ?: coreMat).place(ORIGIN).sorted(-400f)
        pivot.addChild(core)
        val haloP = if (orb != null) Shaders.params("Halo") { set("Color", VIOLET); set("Inner", 0.4f) } else null
        val haloMat = if (haloP == null) glow(VIOLET, 0.06f) else null
        halo = ModelEntity(MeshResource.createSphere(0.06f), haloP?.material ?: haloMat!!).place(ORIGIN).sorted(-405f)
        pivot.addChild(halo)
        coreFade = if (orb != null) { v ->
            orb.set("Gain", 0.4f + 1.6f * v, 0.01f); orb.set("Charge", v, 0.01f); haloP?.set("Gain", 0.12f + 0.4f * v, 0.01f)
        } else { v -> setOpacity(coreMat, v); setOpacity(haloMat!!, 0.04f + 0.1f * v) }

        // The petals: two layers of seven, each petal its own entity (one shared mesh a layer) so it can open and close.
        val outer = line(VIOLET, 0.8f, pulse = 0.5f, density = 9f, speed = 0.05f)
        outerFade = outer.fade
        outerFill = glow(VIOLET, 0.08f)
        outerLayer = Entity().place(ORIGIN).also { pivot.addChild(it) }
        petals(outerLayer, outerPetals, "mara_petal_out", outer, outerFill, length = 0.068f, width = 0.018f, r0 = 0.019f, phase = 0f)
        val inner = line(ORCHID, 0.85f, pulse = 0.6f, density = 12f, speed = 0.07f)
        innerFade = inner.fade
        innerFill = glow(ORCHID, 0.1f)
        innerLayer = Entity().place(ORIGIN).also { pivot.addChild(it) }
        petals(innerLayer, innerPetals, "mara_petal_in", inner, innerFill, length = 0.042f, width = 0.011f, r0 = 0.014f, phase = TAU / PETALS / 2)

        // The rig: two gimbal rings (lines seen from any side) and a dashed dial in her face plane with seven ticks.
        val rig = line(VIOLET, 0.7f, pulse = 0.6f, density = 10f, speed = 0.08f)
        rigFade = rig.fade
        gimbalA = meshEntity("mara_gimbal_a", rig.material) { ring(0.1f, 48, 0.0022f * rig.w) }.place(ORIGIN).sorted(-402f)
        gimbalB = meshEntity("mara_gimbal_b", rig.material) { ring(0.092f, 40, 0.0016f * rig.w) }.place(ORIGIN).sorted(-402f)
        dial = meshEntity("mara_dial", rig.material) {
            val r = 0.116f; val dashes = PETALS * 6; val step = TAU / dashes
            var u = 0f
            for (k in 0 until dashes) {
                val a0 = k * step; val a1 = a0 + step * 0.3f; val a2 = a0 + step * 0.6f
                strip(onCircle(r, a0), onCircle(r, a1), 0.0022f * rig.w, AXIS_Z, u0 = u); u += r * step * 0.3f
                strip(onCircle(r, a1), onCircle(r, a2), 0.0022f * rig.w, AXIS_Z, u0 = u); u += r * step * 0.3f
                if (k % 6 == 0) strip(onCircle(r - 0.008f, a0), onCircle(r + 0.004f, a0), 0.0026f * rig.w, AXIS_Z)
            }
        }.place(ORIGIN).sorted(-402f)
        pivot.addChild(gimbalA); pivot.addChild(gimbalB); pivot.addChild(dial)

        // The corona: short radial bars round the dial, a level meter of her voice. One mesh, one material, 1 cm long
        // along +Y, stretched per bar.
        barMat = glow(VIOLET_HOT, 0.4f)
        val bar = MeshBuilder().apply { strip(ORIGIN, Vector3(0f, 0.01f, 0f), 0.0032f, AXIS_Z) }.build("mara_bar")
        corona = Entity().place(ORIGIN).also { pivot.addChild(it) }
        for (k in 0 until BARS) {
            val a = k * TAU / BARS
            val e = ModelEntity(bar, barMat).place(onCircle(0.126f, a), Quat(AXIS_Z, a - TAU / 4)).sorted(-401f)
            corona.addChild(e); bars += e
        }

        // The test stand: a thread of light above and below her with a diamond at each end and seven marks below.
        val thread = line(VIOLET, 0.6f, pulse = 0.4f, density = 14f, speed = 0.12f)
        spineFade = thread.fade
        spinePulse = thread.pulse
        spine = meshEntity("mara_spine", thread.material) {
            val w = 0.0018f * thread.w
            strip(Vector3(0f, 0.16f, 0f), Vector3(0f, 0.255f, 0f), w, AXIS_Z)
            strip(Vector3(0f, -0.16f, 0f), Vector3(0f, -0.24f, 0f), w, AXIS_Z)
            diamond(Vector3(0f, 0.265f, 0f), 0.01f, w)
            diamond(Vector3(0f, -0.25f, 0f), 0.008f, w)
            for (k in 0 until 7) {
                val y = -0.172f - k * 0.0095f; val h = if (k % 3 == 0) 0.009f else 0.005f
                strip(Vector3(-h, y, 0f), Vector3(h, y, 0f), w * 0.8f, AXIS_Z)
            }
        }.place(ORIGIN).sorted(-402f)
        pivot.addChild(spine)
    }

    /** Builds one layer's petal mesh (outline and vein as lines of light, a faint fill) and seven petals from it. */
    private fun petals(layer: Entity, into: ArrayList<Entity>, name: String, l: Line, fill: UnlitMaterial, length: Float, width: Float, r0: Float, phase: Float) {
        val n = 10
        val left = ArrayList<Vector3>(); val right = ArrayList<Vector3>()
        for (i in 0..n) {
            val t = i.toFloat() / n
            val hw = width * sin(Math.PI.toFloat() * t) * (1f - 0.3f * t)
            left += Vector3(-hw, t * length, 0f); right += Vector3(hw, t * length, 0f)
        }
        val outline = MeshBuilder().apply {
            var u = 0f
            for (i in 0 until n) {
                strip(left[i], left[i + 1], 0.0018f * l.w, AXIS_Z, u0 = u)
                strip(right[i], right[i + 1], 0.0018f * l.w, AXIS_Z, u0 = u)
                u += (left[i + 1] - left[i]).len()
            }
            strip(Vector3(0f, 0.004f, 0f), Vector3(0f, length * 0.78f, 0f), 0.0012f * l.w, AXIS_Z)
        }.build("${name}_line")
        val body = MeshBuilder().apply { for (i in 0 until n) quad(left[i], left[i + 1], right[i + 1], right[i]) }.build("${name}_fill")
        for (k in 0 until PETALS) {
            val a = phase + k * TAU / PETALS
            val e = ModelEntity(outline, l.material).place(onCircle(r0, a), Quat(AXIS_Z, a - TAU / 4)).sorted(-401f)
            e.addChild(ModelEntity(body, fill).place(ORIGIN).sorted(-404f))
            layer.addChild(e); into += e
        }
    }

    private fun onCircle(r: Float, a: Float) = Vector3(cos(a) * r, sin(a) * r, 0f)

    /** A ring of radius [r] in the horizontal plane, drawn as rods so it shows from any side. */
    private fun MeshBuilder.ring(r: Float, seg: Int, w: Float) {
        for (k in 0 until seg) {
            val a0 = k * TAU / seg; val a1 = (k + 1) * TAU / seg
            rod(Vector3(cos(a0) * r, 0f, sin(a0) * r), Vector3(cos(a1) * r, 0f, sin(a1) * r), w)
        }
    }

    /** A diamond outline [s] across centred on [c] in the face plane. */
    private fun MeshBuilder.diamond(c: Vector3, s: Float, w: Float) {
        val h = s / 2
        val pts = listOf(c + Vector3(0f, h, 0f), c + Vector3(h, 0f, 0f), c + Vector3(0f, -h, 0f), c + Vector3(-h, 0f, 0f))
        for (i in pts.indices) strip(pts[i], pts[(i + 1) % 4], w, AXIS_Z)
    }

    /** One frame: [here] she is in the room, [speaking] how loud she is (0..1). */
    fun update(dt: Float, here: Boolean, speaking: Float) {
        time += dt
        shown += ((if (here) 1f else 0f) - shown) * (dt * 2.2f).coerceAtMost(1f)
        // Fast to rise with a syllable, slower to fall: a pulse, not a strobe.
        level += (speaking - level) * (1f - exp(-dt / (if (speaking > level) 0.03f else 0.12f)))
        if (shown < 0.01f) { pivot.move(PARKED); return }
        val s = shown * shown * (3f - 2f * shown)
        spin += dt * (0.5f + 2.2f * level)

        val at = Layout.mara() + Vector3(0f, 0.012f * sin(time * 1.3f), 0f)
        pivot.move(at, Layout.facing(at) * Quat(AXIS_Z, 0.05f * sin(time * 0.4f)), SIZE * s * (1f + 0.06f * level))

        // The petals: a closed bud as she arrives, half open at rest with a slow ripple running round, wide with her
        // voice. Inner petals stay more cupped than the outer.
        val bud = 1.45f
        val openOuter = 0.62f - 0.45f * level
        val openInner = 0.95f - 0.5f * level
        outerLayer.move(ORIGIN, Quat(AXIS_Z, spin * 0.22f))
        innerLayer.move(ORIGIN, Quat(AXIS_Z, -spin * 0.35f))
        for ((k, e) in outerPetals.withIndex()) {
            val a = k * TAU / PETALS
            val cup = bud + (openOuter - bud) * s + 0.07f * sin(time * 1.1f - k * 0.9f)
            e.move(onCircle(0.019f, a), Quat(AXIS_Z, a - TAU / 4) * Quat(AXIS_X, cup), 1f + 0.12f * level)
        }
        for ((k, e) in innerPetals.withIndex()) {
            val a = TAU / PETALS / 2 + k * TAU / PETALS
            val cup = bud + (openInner - bud) * s + 0.08f * sin(time * 1.4f + k * 0.9f)
            e.move(onCircle(0.014f, a), Quat(AXIS_Z, a - TAU / 4) * Quat(AXIS_X, cup), 1f + 0.18f * level)
        }

        // The rig turns; faster while she speaks.
        gimbalA.move(ORIGIN, Quat(Vector3(1f, 0f, 0.3f).normalized(), 0.55f) * Quat(UP, spin))
        gimbalB.move(ORIGIN, Quat(Vector3(-0.2f, 0f, 1f).normalized(), 1.1f) * Quat(UP, -spin * 0.8f))
        dial.move(ORIGIN, Quat(AXIS_Z, -spin * 0.12f), 1f + 0.04f * level)
        corona.move(ORIGIN, Quat(AXIS_Z, spin * 0.08f))
        // The corona: a slow wave runs round it at rest; her voice throws each bar out by its own flicker.
        for ((k, b) in bars.withIndex()) {
            val idle = 0.5f + 0.4f * (0.5f + 0.5f * sin(time * 2f - k * 0.6f))
            val voice = level * 4.2f * (0.3f + 0.7f * abs(sin(time * (5f + k * 0.83f) + k * 1.7f)))
            b.components[TransformComponent::class.java]?.setScaleVector(Vector3(1f, s * (idle + voice), 1f))
        }
        spine.components[TransformComponent::class.java]?.setScaleVector(Vector3(1f, s, 1f))

        coreFade(0.55f + 0.45f * level)
        outerFade(0.6f + 0.4f * level)
        innerFade(0.5f + 0.5f * level)
        rigFade(0.45f + 0.35f * level)
        spineFade(0.4f + 0.35f * level)
        spinePulse(0.4f + 1.4f * level)
        setOpacity(outerFill, 0.06f + 0.12f * level)
        setOpacity(innerFill, 0.08f + 0.16f * level)
        setOpacity(barMat, 0.3f + 0.6f * level)
    }
}
