package com.jamesashley.agentjones.scene

import android.util.Log
import com.jamesashley.agentjones.Game
import com.pico.spatial.core.ecs.DynamicShadowComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.PointLightComponent
import com.pico.spatial.core.ecs.SpotLightComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sin

/**
 * Testing the graphics pass (a `lab` file beside `autoplay`): a row of test objects below the title, each answering one
 * question about the SDK's light, in one screenshot. Left to right:
 * 1. a chrome ball under whatever environment light is active (in a passthrough Stage, the system's from the room?);
 * 2. a chrome ball with EnvironmentLightingSettingsComponent(0.2): does it dim the environment's light?
 * 3. the `Orb` graph at rest, in its `Halo`;
 * 4. the `Orb` graph charged (Charge swinging 0..1), in its `Halo`;
 * 5. a gold ball lit by a magenta point light beside it (does a point light light PBR?);
 * 6. a `Tube` line with pulses running up it.
 * Below: a plinth (a box on a slab) under a spot light that casts shadows.
 * Everything here is logged with its load time. Nothing else uses this class.
 */
class Lab(private val root: Entity) {
    private val charged = ArrayList<ShaderGraphMaterial>()

    suspend fun build(scope: CoroutineScope) {
        val y = Layout.eye - 0.32f
        val z = -0.85f
        val xs = listOf(-0.5f, -0.3f, -0.1f, 0.1f, 0.3f, 0.5f)
        val ball = MeshResource.createSphere(0.065f)
        val t0 = System.nanoTime()
        fun ms() = (System.nanoTime() - t0) / 1e6

        // 1. Chrome under the active environment.
        root.addChild(ModelEntity(ball, chrome()).place(Vector3(xs[0], y, z)))
        // 2. Chrome with the environment's light turned down to a fifth (to darken the room's reflection when the game
        //    darkens the room). Our own map given by ImageBasedLightComponent + Receiver changed nothing (round 1).
        root.addChild(ModelEntity(ball, chrome()).place(Vector3(xs[1], y, z)).apply {
            components.set(com.pico.spatial.core.ecs.EnvironmentLightingSettingsComponent(0.2f))
        })
        // 3 and 4. The orb at rest and charged, each in its halo.
        for (k in 0..1) {
            val at = Vector3(xs[2 + k], y, z)
            val orb = Shaders.load("Orb")
            Log.i(Game.TAG, "lab: Orb ${if (orb != null) "loaded" else "FAILED"} at %.0f ms".format(ms()))
            if (orb != null) {
                if (k == 1) charged += orb
                root.addChild(ModelEntity(ball, orb).place(at))
            }
            Shaders.load("Halo")?.let { h ->
                h.setParameter("Inner", 0.5f)
                root.addChild(ModelEntity(MeshResource.createSphere(0.13f), h).place(at))
            }
        }
        // 5. Gold beside a magenta point light (a small bright bead marks where the light is).
        val gold = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1f, 0.78f, 0.34f, 1f)); setMetallic(1f); setRoughness(0.22f)
        }
        root.addChild(ModelEntity(ball, gold).place(Vector3(xs[4], y, z)))
        val lamp = Vector3(xs[4] + 0.1f, y + 0.08f, z + 0.08f)
        root.addChild(ModelEntity(MeshResource.createSphere(0.008f), glow(Color4(1f, 0.4f, 1f, 1f))).place(lamp).apply {
            components.set(PointLightComponent(Color4(1f, 0.25f, 0.95f, 1f), 8000f, 0.6f))
        })
        // 6. A line of light.
        Shaders.load("Tube")?.let { m ->
            m.setParameter("Pulse", 1f)
            val b = MeshBuilder().apply { rod(Vector3(xs[5], y - 0.12f, z), Vector3(xs[5], y + 0.12f, z), 0.03f) }
            root.addChild(ModelEntity(b.build("labTube"), m))
        }
        // The plinth under a spot light from the upper left, both casting and taking shadows; a second box asks
        // GroundShadowComponent for its shadow instead.
        val stone = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply { setBaseColor(Color4(0.7f, 0.7f, 0.72f, 1f)); setRoughness(0.6f) }
        val py = y - 0.3f
        root.addChild(ModelEntity(MeshResource.createBox(Vector3(0.9f, 0.02f, 0.35f), 0.004f), stone).place(Vector3(0f, py, z)).apply {
            components.set(DynamicShadowComponent(false, true, false))
        })
        root.addChild(ModelEntity(MeshResource.createBox(Vector3(0.08f, 0.14f, 0.08f), 0.006f), stone).place(Vector3(-0.1f, py + 0.08f, z)).apply {
            components.set(DynamicShadowComponent(true, true, false))
        })
        root.addChild(ModelEntity(MeshResource.createBox(Vector3(0.08f, 0.14f, 0.08f), 0.006f), stone).place(Vector3(0.2f, py + 0.08f, z)).apply {
            components.set(com.pico.spatial.core.ecs.GroundShadowComponent(true, true))
        })
        root.addChild(Entity().apply {
            components.set(TransformComponent(Vector3(-0.45f, py + 0.35f, z), turnMinusZTo(Vector3(1f, -0.8f, 0f)), Vector3(1f)))
            components.set(SpotLightComponent(Color4(1f, 0.92f, 0.8f, 1f), 6000f, 2.5f, 40f, 80f, true))
        })
        Log.i(Game.TAG, "lab: built in %.0f ms".format(ms()))
        scope.launch {
            var t = 0f
            while (true) {
                delay(33); t += 0.033f
                val c = 0.5f + 0.5f * sin(t * 1.3f)
                charged.forEach { it.setParameter("Charge", c) }
            }
        }
    }

    /** The turn that takes -Z (a light's direction) onto [d]. */
    private fun turnMinusZTo(d: Vector3): Quat {
        val n = d.normalized()
        val axis = Vector3(0f, 0f, -1f).cross(n)
        val angle = kotlin.math.acos((-n.z).coerceIn(-1f, 1f))
        return if (axis.len() < 1e-5f) Quat.identity() else Quat(axis.normalized(), angle)
    }

    private fun chrome() = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(Color4(0.95f, 0.95f, 0.97f, 1f)); setMetallic(1f); setRoughness(0.04f)
    }
}
