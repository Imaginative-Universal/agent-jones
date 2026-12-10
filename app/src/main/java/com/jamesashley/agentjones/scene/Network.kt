package com.jamesashley.agentjones.scene

import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.TagStyle
import com.jamesashley.agentjones.TagView
import com.jamesashley.agentjones.core.Beat
import com.jamesashley.agentjones.core.NodeKind
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.sin
import kotlin.random.Random

/**
 * Chapter 6's network ([Beat.Run]): neon nodes and links filling the room. Jones is the cyan halo on its node; the
 * nodes it can hop to pulse; pinching one hops there. Hunters are red, spinning; crowds of bots are clouds of grey dots.
 * The goal and the honeypot look alike, on purpose. Node names are tag panels ([tags]).
 */
class Network(private val root: Entity) {
    var tags: List<Entity?> = emptyList()

    private class NodeView(val entity: Entity, val material: UnlitMaterial) { var id: String? = null }

    private val nodes = ArrayList<NodeView>()
    private val hunters = ArrayList<Entity>()
    private val hunterPos = ArrayList<Vector3>()
    private lateinit var halo: Entity
    private var haloPos = PARKED
    private var links: Entity? = null
    private var hot: Entity? = null
    private var crowds: Entity? = null
    // Each rebuilt mesh gets a fresh material: removing an entity closes the material it used (SDK 6.2.8 throws
    // "can't construct ModelComponent with a closed UnlitMaterial" if it is reused).
    private var shownId: String? = null
    private var hotFrom: String? = null
    private var time = 0f

    fun build() {
        val sphere = MeshResource.createSphere(0.028f)
        for (i in 0 until MAX_NODES) {
            val m = glow(PLAIN, 0.9f)
            val e = ModelEntity(sphere, m).place(PARKED)
            e.components.set(InteractableComponent())
            e.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3(0.12f, 0.12f, 0.12f))), physicsMaterial = PhysicsMaterialResource()))
            e.components.set(HoverEffectComponent())
            e.components.set(SortAsUIElementComponent(-420f))
            root.addChild(e)
            nodes += NodeView(e, m)
        }
        val red = glow(RED, 0.95f)
        repeat(MAX_HUNTERS) {
            val h = meshEntity("hunter$it", red) {
                cube(Vector3(0f, 0f, 0f), 0.045f)
                rod(Vector3(-0.045f, 0f, 0f), Vector3(0.045f, 0f, 0f), 0.006f)
                rod(Vector3(0f, -0.045f, 0f), Vector3(0f, 0.045f, 0f), 0.006f)
                rod(Vector3(0f, 0f, -0.045f), Vector3(0f, 0f, 0.045f), 0.006f)
            }.place(PARKED)
            h.components.set(SortAsUIElementComponent(-410f))
            root.addChild(h); hunters += h; hunterPos += PARKED
        }
        halo = meshEntity("halo", glow(JONES, 0.95f)) {
            val seg = 28; val r = 0.06f
            for (k in 0 until seg) {
                val a0 = k * 2 * Math.PI.toFloat() / seg; val a1 = (k + 1) * 2 * Math.PI.toFloat() / seg
                strip(Vector3(kotlin.math.cos(a0) * r, kotlin.math.sin(a0) * r, 0f), Vector3(kotlin.math.cos(a1) * r, kotlin.math.sin(a1) * r, 0f), 0.014f, Vector3(0f, 0f, 1f))
            }
        }.place(PARKED)
        halo.components.set(SortAsUIElementComponent(-405f))
        root.addChild(halo)
    }

    /** The node [e] is, if it is one in the run showing. */
    fun nodeOf(e: Entity?): String? = e?.let { x -> nodes.firstOrNull { it.entity.id == x.id }?.id }

    private fun where(r: Beat.Run, id: String): Vector3 { val n = r.node(id); return Vector3(n.x, Layout.eye + n.y, n.z) }

    /** One frame. [r] the run up (null: none), [at] Jones's node, [hunterAt] where the hunters are, [open] it takes hops. */
    fun update(dt: Float, r: Beat.Run?, at: String?, hunterAt: List<String>, open: Boolean) {
        time += dt
        if (r?.id != shownId) {
            shownId = r?.id
            links?.removeFromParent(); links = null
            crowds?.removeFromParent(); crowds = null
            hot?.removeFromParent(); hot = null; hotFrom = null
            nodes.forEach { it.id = null; it.entity.move(PARKED) }
            if (r != null) {
                links = meshEntity("links", glow(LINK, 0.45f)) { r.links.forEach { (a, b) -> rod(where(r, a), where(r, b), 0.004f) } }.also {
                    it.components.set(SortAsUIElementComponent(-430f)); root.addChild(it.place(Vector3(0f, 0f, 0f)))
                }
                val rnd = Random(3)
                if (r.nodes.any { it.kind == NodeKind.CROWD }) crowds = meshEntity("crowds", glow(CROWD, 0.55f)) {
                    for (n in r.nodes.filter { it.kind == NodeKind.CROWD }) {
                        val c = where(r, n.id)
                        repeat(70) { cube(c + Vector3(rnd.nextFloat() - 0.5f, rnd.nextFloat() - 0.5f, rnd.nextFloat() - 0.5f) * 0.16f, 0.006f) }
                    }
                }.also { it.components.set(SortAsUIElementComponent(-425f)); root.addChild(it.place(Vector3(0f, 0f, 0f))) }
                for ((i, n) in r.nodes.withIndex()) nodes.getOrNull(i)?.let { v -> v.id = n.id; v.entity.move(where(r, n.id)) }
                haloPos = at?.let { where(r, it) } ?: PARKED
                for (k in hunterPos.indices) hunterPos[k] = hunterAt.getOrNull(k)?.let { where(r, it) + Vector3(0f, 0.065f, 0f) } ?: PARKED
            } else {
                halo.move(PARKED); hunters.forEach { it.move(PARKED) }
                return
            }
        }
        if (r == null) return
        // The links Jones can take now, bright.
        if (at != hotFrom) {
            hotFrom = at
            hot?.removeFromParent(); hot = null
            if (at != null) hot = meshEntity("hotLinks", glow(HOT, 0.9f)) { r.neighbours(at).forEach { rod(where(r, at), where(r, it), 0.007f) } }.also {
                it.components.set(SortAsUIElementComponent(-428f)); root.addChild(it.place(Vector3(0f, 0f, 0f)))
            }
        }
        val reach = at?.let { r.neighbours(it).toSet() } ?: emptySet()
        for ((i, v) in nodes.withIndex()) {
            val n = r.nodes.getOrNull(i) ?: continue
            val base = when (n.kind) { NodeKind.GOAL, NodeKind.HONEYPOT -> GOLD; NodeKind.CROWD -> CROWD; NodeKind.PLAIN -> PLAIN }
            v.material.setBaseColor(if (n.id == at) JONES else base)
            val pulse = if (open && n.id in reach) 0.75f + 0.25f * sin(time * 6f) else 0.55f
            v.material.setOpacity(if (n.id == at) 1f else pulse)
            v.entity.move(where(r, n.id), null, if (n.id == at) 1.5f else if (n.id in reach && open) 1.25f + 0.15f * sin(time * 6f) else 1f)
        }
        val target = at?.let { where(r, it) } ?: PARKED
        haloPos = if (haloPos.y < -50f) target else lerp(haloPos, target, (dt * 7f).coerceAtMost(1f))
        halo.move(haloPos, Layout.facing(haloPos), 1f + 0.08f * sin(time * 4f))
        for ((k, h) in hunters.withIndex()) {
            val goal = hunterAt.getOrNull(k)?.let { where(r, it) + Vector3(0f, 0.065f, 0f) } ?: PARKED
            hunterPos[k] = if (hunterPos[k].y < -50f || goal.y < -50f) goal else lerp(hunterPos[k], goal, (dt * 4f).coerceAtMost(1f))
            h.move(hunterPos[k], Quat(Vector3(0.3f, 1f, 0.2f).normalized(), time * 2.2f + k))
        }
        val zh = Game.chinese
        var used = 0
        for (n in r.nodes) {
            if (used >= tags.size) break
            val p = where(r, n.id) + Vector3(0f, -0.06f, 0f)
            val style = when (n.kind) { NodeKind.GOAL, NodeKind.HONEYPOT -> TagStyle.NODE_GOLD; NodeKind.CROWD -> TagStyle.NODE_CROWD; else -> TagStyle.NODE }
            Game.setTag(used, TagView(n.label.text(zh), style, hot = open && n.id in reach, warn = n.id in hunterAt))
            tags[used]?.move(p, Layout.facing(p))
            used++
        }
        for (k in used until tags.size) { Game.setTag(k, null); tags[k]?.move(PARKED) }
    }

    companion object {
        const val MAX_NODES = 12
        const val MAX_HUNTERS = 2
        private val PLAIN = Color4(0.85f, 0.3f, 1f, 1f)
        private val GOLD = Color4(1f, 0.8f, 0.3f, 1f)
        private val CROWD = Color4(0.7f, 0.72f, 0.75f, 1f)
        private val LINK = Color4(0.75f, 0.25f, 0.95f, 1f)
        private val HOT = Color4(0.4f, 0.95f, 1f, 1f)
        private val RED = Color4(1f, 0.2f, 0.2f, 1f)
        private val JONES = Color4(0.5f, 1f, 1f, 1f)
    }
}
