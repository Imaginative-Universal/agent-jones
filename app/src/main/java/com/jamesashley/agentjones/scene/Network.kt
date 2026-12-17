package com.jamesashley.agentjones.scene

import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.TagStyle
import com.jamesashley.agentjones.TagView
import com.jamesashley.agentjones.core.Beat
import com.jamesashley.agentjones.core.NodeKind
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.EnvironmentLightingSettingsComponent
import com.pico.spatial.core.ecs.PointLightComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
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
import com.pico.spatial.core.math.Vector2
import com.pico.spatial.core.math.Vector3
import android.util.Log
import kotlin.math.sin
import kotlin.random.Random

/**
 * Chapter 6's network ([Beat.Run]): neon nodes and links filling the room. Jones is the cyan halo on its node; the
 * nodes it can hop to pulse; pinching one hops there. Hunters are red, spinning; crowds of bots are clouds of grey dots.
 * The goal and the honeypot look alike, on purpose. Node names are tag panels ([tags]).
 *
 * Each run is laid out from where the player stands when it starts, and fitted inside the scanned walls ([RoomFit]).
 *
 * The nodes are charged (after Tonandi's static): a node brightens as a fingertip comes near and plasma reaches for it,
 * as on a plasma globe; inside 12 cm the filaments lock onto the fingertip. A touch gives a spark and a crackle,
 * panned to the hand's side, and a very low thump from the base of the head ([Neck]). Now and then a touch snaps harder. A node a hunter stands on crackles red
 * and discharges hard. Honeypots feel like any node until they are taken ([discharge]).
 */
class Network(private val root: Entity) {
    var tags: List<Entity?> = emptyList()

    /**
     * A node: a glass ball with light inside ([orb], the `Orb` graph) in a glow ([halo]); when the graphs did not load,
     * the flat [material] of old.
     */
    /** A node; [pool] the light it throws on the floor, drawn (the real floor cannot receive it), with the graphs only. */
    private class NodeView(val entity: Entity, val material: UnlitMaterial, val orb: Params?, val halo: Params?, val pool: Pair<Entity, Params>?) { var id: String? = null }

    private val nodes = ArrayList<NodeView>()
    private val hunters = ArrayList<Entity>()
    private val hunterPos = ArrayList<Vector3>()
    private lateinit var halo: Entity
    private lateinit var jonesLight: Entity
    private lateinit var chargeLight: Entity
    private var haloPos = PARKED
    private var links: Entity? = null
    private var hot: Entity? = null
    private var crowds: Entity? = null
    // Each rebuilt mesh gets a fresh material: removing an entity closes the material it used (SDK 6.2.8 throws
    // "can't construct ModelComponent with a closed UnlitMaterial" if it is reused).
    private var shownId: String? = null
    private var hotFrom: String? = null
    private var time = 0f
    /** Where each node of the run showing stands (root frame), fixed when the run starts. */
    private val placed = HashMap<String, Vector3>()

    // The static.
    private val charge = FloatArray(MAX_NODES)
    /** This frame: the strongest charge on any node (0..1), whether that node is guarded, and where it is. */
    var hum = 0f; private set
    var humGuarded = false; private set
    var humAt: Vector3? = null; private set
    /**
     * The beams locked onto a fingertip this frame: how hard (0 none .. 1 touching), where, and whether from a security
     * ball or a honeypot. The sizzle plays from there, in step with the beams.
     */
    var beam = 0f; private set
    var beamAt: Vector3? = null; private set
    var beamNasty = false; private set

    /**
     * The static's sound this frame (the phantom touch, second pass): [hiss] 0..1, a fingertip inside [HISS] of a ball
     * (silent further out: the contrast makes the touch); [contact] 0..1, how deep a fingertip is in a ball; [rub]
     * 0..1, how fast it moves while in; all from [staticAt], [staticNasty] for a guarded ball or a honeypot.
     */
    var hiss = 0f; private set
    var contact = 0f; private set
    var rub = 0f; private set
    var staticAt: Vector3? = null; private set
    var staticNasty = false; private set
    /** Per ball: the nearest fingertip's distance last frame (for its approach speed), held by an arc since a touch,
     *  sparks still clinging to the fingertip after the arc snapped, and how far the ball leans toward the hand. */
    private val prevBest = FloatArray(MAX_NODES) { 99f }
    private val tether = BooleanArray(MAX_NODES)
    private val cling = FloatArray(MAX_NODES)
    private val lean = Array(MAX_NODES) { Vector3(0f, 0f, 0f) }
    private var lastTips: List<Vector3?> = emptyList()
    /** The probes: the ball looked at, how long, the ball probing and how far its probes have grown (0..1). */
    private var gazeNode = -1
    private var gazeT = 0f
    private var probeNode = -1
    private var probeK = 0f
    private var probeSaid = -1
    /** A fingertip has gone into this ball ([TOUCH] from its centre): the scene hops the marker there. */
    var onEnter: ((String) -> Unit)? = null
    private val cool = FloatArray(MAX_NODES)
    private val auras = ArrayList<Pair<Entity, UnlitMaterial>>()
    // The plasma: filaments of rod segments (a wide glow and a thin core each), and a hot spot where they meet a finger.
    private val plasmaGlow = ArrayList<Pair<Entity, UnlitMaterial>>()
    private val plasmaCore = ArrayList<Pair<Entity, UnlitMaterial>>()
    private val spots = ArrayList<Pair<Entity, UnlitMaterial>>()
    private val flashes = ArrayList<Pair<Entity, UnlitMaterial>>()
    /** With the graphs: each plasma segment one line of light (core and glow in one), and each flash a burst of glow. */
    private val plasmaTube = ArrayList<Pair<Entity, Params>>()
    private val flashGlow = ArrayList<Params?>()
    private val flashT = FloatArray(MAX_NODES)
    private val flashRed = BooleanArray(MAX_NODES)
    private val sparks = Sparks(root)
    private val rnd = Random(17)
    private var jitter = 0f
    private val bends = FloatArray(FILAMENTS * FIL_SEGS * 2)

    fun build() {
        val sphere = MeshResource.createSphere(NODE_R)
        val haloMesh = MeshResource.createSphere(NODE_R * HALO_X)
        // A 1 m square on the floor, uv 0..1 across it, for the pools of light (the Pool graph), scaled per node.
        val poolMesh = MeshBuilder().apply {
            val h = 0.5f
            quadUv(Vector3(-h, 0f, -h), Vector3(h, 0f, -h), Vector3(h, 0f, h), Vector3(-h, 0f, h),
                Vector2(0f, 0f), Vector2(1f, 0f), Vector2(1f, 1f), Vector2(0f, 1f))
        }.build("nodePool")
        for (i in 0 until MAX_NODES) {
            val m = glow(PLAIN, 0.9f)
            val orb = Shaders.params("Orb")
            val e = ModelEntity(sphere, orb?.material ?: m).place(PARKED)
            // The room's reflection in the glass, dimmed as the network darkens the room.
            if (orb != null) e.components.set(EnvironmentLightingSettingsComponent(ENV_DIM))
            val halo = if (orb == null) null else Shaders.params("Halo") { set("Inner", 1f / HALO_X); set("Gain", 0.2f) }
            halo?.let { h -> e.addChild(ModelEntity(haloMesh, h.material).place(Vector3(0f, 0f, 0f))) }
            e.components.set(InteractableComponent())
            // A 7 cm tap box: at 12 cm a hand still reaching counted as a tap, and the marker hopped before the finger got there.
            e.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3(0.07f, 0.07f, 0.07f))), physicsMaterial = PhysicsMaterialResource()))
            e.components.set(HoverEffectComponent())
            e.components.set(SortAsUIElementComponent(-420f))
            root.addChild(e)
            val pool = if (orb == null) null else Shaders.params("Pool") { set("Gain", 0f) }?.let { pp ->
                ModelEntity(poolMesh, pp.material).place(PARKED).also { it.components.set(SortAsUIElementComponent(-440f)); root.addChild(it) } to pp
            }
            nodes += NodeView(e, m, orb, halo, pool)
        }
        val red = glow(RED, 0.95f)
        repeat(MAX_HUNTERS) {
            // A hunter: a block of dark red metal, its seams lit, on three spikes of red light. Flat red when the graphs
            // did not load.
            val spikes = Shaders.params("Tube") { set("Color", RED); set("Gain", 1.2f); set("Pulse", 0.8f); set("Density", 8f); set("Speed", 0.25f) }
            val h = if (spikes == null) meshEntity("hunter$it", red) {
                cube(Vector3(0f, 0f, 0f), 0.045f)
                rod(Vector3(-0.045f, 0f, 0f), Vector3(0.045f, 0f, 0f), 0.006f)
                rod(Vector3(0f, -0.045f, 0f), Vector3(0f, 0.045f, 0f), 0.006f)
                rod(Vector3(0f, 0f, -0.045f), Vector3(0f, 0f, 0.045f), 0.006f)
            } else meshEntity("hunter$it", spikes.material) {
                rod(Vector3(-0.06f, 0f, 0f), Vector3(0.06f, 0f, 0f), 0.016f)
                rod(Vector3(0f, -0.06f, 0f), Vector3(0f, 0.06f, 0f), 0.016f)
                rod(Vector3(0f, 0f, -0.06f), Vector3(0f, 0f, 0.06f), 0.016f)
            }.also { s ->
                s.addChild(ModelEntity(MeshResource.createBox(Vector3(0.04f, 0.04f, 0.04f), 0.004f), PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
                    setBaseColor(Color4(0.35f, 0.03f, 0.03f, 1f)); setMetallic(1f); setRoughness(0.28f); setEmissiveColor(Color4(0.45f, 0.02f, 0.02f, 1f))
                }).place(Vector3(0f, 0f, 0f)).apply { components.set(EnvironmentLightingSettingsComponent(ENV_DIM)) })
            }
            h.place(PARKED)
            h.components.set(SortAsUIElementComponent(-410f))
            root.addChild(h); hunters += h; hunterPos += PARKED
        }
        halo = meshEntity("halo", Shaders.params("Tube") { set("Color", JONES); set("Gain", 1.3f) }?.material ?: glow(JONES, 0.95f)) {
            val seg = 28; val r = 0.06f
            for (k in 0 until seg) {
                val a0 = k * 2 * Math.PI.toFloat() / seg; val a1 = (k + 1) * 2 * Math.PI.toFloat() / seg
                strip(Vector3(kotlin.math.cos(a0) * r, kotlin.math.sin(a0) * r, 0f), Vector3(kotlin.math.cos(a1) * r, kotlin.math.sin(a1) * r, 0f), 0.022f, Vector3(0f, 0f, 1f))
            }
        }.place(PARKED)
        halo.components.set(SortAsUIElementComponent(-405f))
        root.addChild(halo)
        // Real light: cyan from Jones's node, violet (red on a guarded ball) from the ball a hand is charging. Both
        // light the glass of the balls round them.
        jonesLight = Entity().place(PARKED).apply { components.set(PointLightComponent(JONES, 0f, 0.9f)) }
        chargeLight = Entity().place(PARKED).apply { components.set(PointLightComponent(PLASMA_GLOW, 0f, 0.7f)) }
        root.addChild(jonesLight); root.addChild(chargeLight)
        val aura = MeshResource.createSphere(0.055f)
        val flash = MeshResource.createSphere(0.1f)
        repeat(MAX_NODES) {
            val a = glow(SPARK, 0f); val e = ModelEntity(aura, a).place(PARKED)
            e.components.set(SortAsUIElementComponent(-421f)); root.addChild(e); auras += e to a
            val f = glow(SPARK, 0f)
            val fg = if (nodes.firstOrNull()?.orb != null) Shaders.params("Halo") { set("Inner", 0f); set("Gain", 0f) } else null
            val fe = ModelEntity(flash, fg?.material ?: f).place(PARKED)
            fe.components.set(SortAsUIElementComponent(-404f)); root.addChild(fe); flashes += fe to f; flashGlow += fg
        }
        // Plasma segments: unit rods along +Y, stretched and turned each frame.
        val wide = MeshBuilder().apply { rod(Vector3(0f, 0f, 0f), Vector3(0f, 1f, 0f), 0.009f) }.build("plasmaGlow")
        val thin = MeshBuilder().apply { rod(Vector3(0f, 0f, 0f), Vector3(0f, 1f, 0f), 0.0022f) }.build("plasmaCore")
        val tubeRod = MeshBuilder().apply { rod(Vector3(0f, 0f, 0f), Vector3(0f, 1f, 0f), 0.016f) }.build("plasmaTube")
        if (nodes.firstOrNull()?.orb != null) repeat(FILAMENTS * FIL_SEGS) {
            val t = Shaders.params("Tube") { set("Gain", 0f) } ?: return@repeat
            val te = ModelEntity(tubeRod, t.material).place(PARKED)
            te.components.set(SortAsUIElementComponent(-406f)); root.addChild(te); plasmaTube += te to t
        }
        if (plasmaTube.size != FILAMENTS * FIL_SEGS) repeat(FILAMENTS * FIL_SEGS) {
            val g = glow(PLASMA_GLOW, 0f); val ge = ModelEntity(wide, g).place(PARKED)
            ge.components.set(SortAsUIElementComponent(-406f)); root.addChild(ge); plasmaGlow += ge to g
            val c = glow(PLASMA_CORE, 0f); val ce = ModelEntity(thin, c).place(PARKED)
            ce.components.set(SortAsUIElementComponent(-403f)); root.addChild(ce); plasmaCore += ce to c
        }
        val spot = MeshResource.createSphere(0.008f)
        repeat(2) {
            val m = glow(PLASMA_CORE, 0f); val e = ModelEntity(spot, m).place(PARKED)
            e.components.set(SortAsUIElementComponent(-402f)); root.addChild(e); spots += e to m
        }
        sparks.build()
    }

    /** The node [e] is, if it is one in the run showing. */
    private var lastRun: Beat.Run? = null
    fun nodeOf(e: Entity?): String? = e?.let { x -> nodes.firstOrNull { it.entity.id == x.id }?.id }

    /** Where node [id] of the run showing stands, or null. */
    fun nodeAt(id: String): Vector3? = placed[id]

    private fun where(r: Beat.Run, id: String): Vector3 = placed[id] ?: r.node(id).let { Vector3(it.x, Layout.eye + it.y, it.z) }

    /** Lays the run out from where the player stands now, facing where they face, inside the walls. */
    private fun layOut(r: Beat.Run) {
        placed.clear()
        val eye = Gaze.eye
        val anchor = if (eye != null) Vector3(eye.x, 0f, eye.z) else Vector3(0f, 0f, 0f)
        val yaw = if (eye != null) Gaze.yaw else 0f
        val pts = RoomFit.fit(r.nodes.map { Vector3(it.x, it.y, it.z) }, anchor, yaw, eye?.y ?: Layout.eye)
        r.nodes.zip(pts).forEach { (n, p) -> placed[n.id] = p }
        Log.i(Game.TAG, "network: ${r.id} laid out from (%.2f, %.2f) facing %.0f deg, %d walls".format(anchor.x, anchor.z,
            Math.toDegrees(yaw.toDouble()), RoomFit.walls.size))
    }

    /** A hard discharge at node [id] (a honeypot shut, a hunter's catch). */
    fun discharge(id: String) {
        val r = lastRun ?: return
        val i = r.nodes.indexOfFirst { it.id == id }
        if (i < 0) return
        val at = where(r, id)
        flashT[i] = 1f; flashRed[i] = true
        sparks.burst(at, RED, 32)
        Game.shock(at, Game.Shock.DISCHARGE)
    }

    /**
     * One frame. [r] the run up (null: none), [at] Jones's node, [hunterAt] where the hunters are, [open] it takes hops,
     * [tips] the index fingertips (left, right; null: not tracked).
     */
    fun update(dt: Float, r: Beat.Run?, at: String?, hunterAt: List<String>, open: Boolean, tips: List<Vector3?> = emptyList()) {
        time += dt
        lastRun = r
        hum = 0f; humGuarded = false; humAt = null
        beam = 0f; beamAt = null; beamNasty = false
        hiss = 0f; contact = 0f; rub = 0f; staticAt = null; staticNasty = false
        sparks.update(dt)
        if (r?.id != shownId) {
            shownId = r?.id
            if (r != null) layOut(r) else placed.clear()
            charge.fill(0f); cool.fill(0f); flashT.fill(0f)
            prevBest.fill(99f); tether.fill(false); cling.fill(0f); for (k in lean.indices) lean[k] = Vector3(0f, 0f, 0f)
            gazeNode = -1; gazeT = 0f; probeNode = -1; probeK = 0f
            links?.removeFromParent(); links = null
            crowds?.removeFromParent(); crowds = null
            hot?.removeFromParent(); hot = null; hotFrom = null
            nodes.forEach { it.id = null; it.entity.move(PARKED) }
            if (r != null) {
                // A rebuilt mesh needs a fresh material (removing an entity closes its material), and a graph's later
                // instances load in about a millisecond.
                val tube = Shaders.params("Tube") { set("Color", LINK); set("Gain", 0.7f) }
                links = meshEntity("links", tube?.material ?: glow(LINK, 0.45f)) { r.links.forEach { (a, b) -> rod(where(r, a), where(r, b), if (tube != null) 0.012f else 0.004f) } }.also {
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
                halo.move(PARKED); hunters.forEach { it.move(PARKED) }; jonesLight.move(PARKED); chargeLight.move(PARKED)
                nodes.forEach { it.pool?.first?.move(PARKED) }
                (auras + plasmaGlow + plasmaCore + spots + flashes).forEach { (e, m) -> e.move(PARKED); m.setOpacity(0f) }
                plasmaTube.forEach { (e, p) -> e.move(PARKED); p.set("Gain", 0f) }
                return
            }
        }
        if (r == null) return
        // The links Jones can take now, bright.
        if (at != hotFrom) {
            hotFrom = at
            hot?.removeFromParent(); hot = null
            // The ways Jones can go: brighter lines with pulses running away from his node toward each.
            val tube = Shaders.params("Tube") { set("Color", HOT); set("Gain", 1.1f); set("Pulse", 1f); set("Density", 3f); set("Speed", 0.45f) }
            if (at != null) hot = meshEntity("hotLinks", tube?.material ?: glow(HOT, 0.9f)) { r.neighbours(at).forEach { rod(where(r, at), where(r, it), if (tube != null) 0.02f else 0.007f) } }.also {
                it.components.set(SortAsUIElementComponent(-428f)); root.addChild(it.place(Vector3(0f, 0f, 0f)))
            }
        }
        val reach = at?.let { r.neighbours(it).toSet() } ?: emptySet()
        // The reachable node being looked at swells, so the next hop is chosen with the eyes before the pinch.
        val looked = if (!open) -1 else Gaze.pick(r.nodes.map { if (it.id in reach) where(r, it.id) else null })
        if (open) Gaze.note(r.nodes.getOrNull(looked)?.id ?: "-")
        var fil = feel(dt, r, hunterAt, tips)
        fil = probes(dt, r, looked, hunterAt, tips, fil)
        for (k in fil until FILAMENTS) parkFilament(k)
        for ((i, v) in nodes.withIndex()) {
            val n = r.nodes.getOrNull(i) ?: run { v.pool?.first?.move(PARKED); null } ?: continue
            val base = when (n.kind) { NodeKind.GOAL, NodeKind.HONEYPOT -> GOLD; NodeKind.CROWD -> CROWD; NodeKind.PLAIN -> PLAIN }
            val c = charge[i]
            val guarded = n.id in hunterAt
            val col = if (n.id == at) JONES else base
            val pulse = if (open && n.id in reach) 0.75f + 0.25f * sin(time * 6f) else 0.55f
            val orb = v.orb
            if (orb != null) {
                // Glass: gold balls (the goal and the honeypot, alike on purpose) are polished metal, a crowd's frosted.
                when (n.kind) {
                    NodeKind.GOAL, NodeKind.HONEYPOT -> { orb.set("Glass", GOLD_METAL); orb.set("Metal", 1f); orb.set("Rough", 0.16f) }
                    NodeKind.CROWD -> { orb.set("Glass", FROST); orb.set("Metal", 0f); orb.set("Rough", 0.45f) }
                    NodeKind.PLAIN -> { orb.set("Glass", DARK_GLASS); orb.set("Metal", 0f); orb.set("Rough", 0.06f) }
                }
                orb.set("Core", if (c > 0f) mix(col, if (guarded) RED else PLASMA_GLOW, c * 0.6f) else col)
                orb.set("Charge", c)
                val gain = if (n.id == at) 1.6f else 0.55f + pulse * 0.8f
                orb.set("Gain", gain + 0.6f * c, 0.01f)
                v.halo?.set("Color", if (guarded && c > 0.1f) RED else col)
                v.halo?.set("Gain", (0.1f + 0.22f * gain + 0.35f * c).coerceAtMost(0.75f), 0.01f)
                // Its light on the floor below: wider and fainter the higher the ball floats.
                v.pool?.let { (pe, pp) ->
                    val p = where(r, n.id)
                    val h = (p.y - Layout.floor).coerceIn(0.2f, 2.5f)
                    pe.move(Vector3(p.x, Layout.floor + 0.006f, p.z), null, 0.3f + 0.22f * h)
                    pp.set("Color", if (guarded && c > 0.1f) RED else col)
                    pp.set("Gain", ((0.22f * gain + 0.4f * c) / (0.6f + h)).coerceAtMost(0.6f), 0.01f)
                }
            } else {
                v.material.setBaseColor(if (c > 0f) mix(col, if (guarded) RED else PLASMA_CORE, c * 0.8f) else col)
                // Charged, the ball turns to glass like a plasma globe's, so the filaments show inside it.
                v.material.setOpacity(if (n.id == at) 1f - 0.5f * c else (pulse + c).coerceAtMost(1f) * (1f - 0.6f * c))
            }
            val size = if (n.id == at) 1.5f else if (i == looked) 1.7f else if (n.id in reach && open) 1.25f + 0.15f * sin(time * 6f) else 1f
            v.entity.move(where(r, n.id) + lean[i], null, size * (1f + 0.25f * c))
        }
        val target = at?.let { where(r, it) } ?: PARKED
        haloPos = if (haloPos.y < -50f) target else lerp(haloPos, target, (dt * 7f).coerceAtMost(1f))
        halo.move(haloPos, Layout.facing(haloPos), 1f + 0.08f * sin(time * 4f))
        jonesLight.move(haloPos)
        jonesLight.components[PointLightComponent::class.java]?.let { if (kotlin.math.abs(it.intensity - JONES_LUX) > 1f) it.intensity = JONES_LUX }
        chargeLight.move(humAt ?: PARKED)
        chargeLight.components[PointLightComponent::class.java]?.let { l ->
            val want = CHARGE_LUX * hum
            if (kotlin.math.abs(l.intensity - want) > 20f) l.intensity = want
            val tint = if (humGuarded) RED else PLASMA_GLOW
            if (l.color.red != tint.red || l.color.blue != tint.blue) l.color = tint
        }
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

    /** The static: charge from the nearest fingertip, arcs, touches. */
    private fun feel(dt: Float, r: Beat.Run, hunterAt: List<String>, tips: List<Vector3?>): Int {
        // Each fingertip's speed, from where it was last frame.
        val speeds = FloatArray(tips.size) { j ->
            val t = tips[j]; val q = lastTips.getOrNull(j)
            if (t != null && q != null && dt > 0f) dist(t, q) / dt else 0f
        }
        lastTips = tips.toList()
        var hissAt: Vector3? = null; var hissNasty = false
        var contactAt: Vector3? = null; var contactNasty = false
        jitter -= dt
        val rejig = jitter <= 0f
        if (rejig) { jitter = 1f / 30f; for (k in bends.indices) bends[k] = rnd.nextFloat() * 2 - 1 }
        var fil = 0
        var spot = 0
        for (i in 0 until MAX_NODES) {
            val n = r.nodes.getOrNull(i)
            val (aura, auraMat) = auras[i]
            val (flash, flashMat) = flashes[i]
            cool[i] = (cool[i] - dt).coerceAtLeast(0f)
            if (n == null) { charge[i] = 0f; aura.move(PARKED); flash.move(PARKED); continue }
            val base = where(r, n.id)
            // The nearest fingertip.
            var best = 99f; var tip: Vector3? = null; var bj = -1
            for ((j, t) in tips.withIndex()) if (t != null) { val d = dist(t, base); if (d < best) { best = d; tip = t; bj = j } }
            // How fast it is closing on the ball (m/s), for a touch fired on its predicted moment.
            val approach = if (tip != null && prevBest[i] < 50f && dt > 0f) (prevBest[i] - best) / dt else 0f
            prevBest[i] = if (tip != null) best else 99f
            // The ball leans toward a fingertip inside [LOCK], up to [LEAN] as it touches: it wants the touch.
            val leanWant = if (tip != null && best < LOCK) (tip - base).normalized() * (LEAN * smoothstep(LOCK, TOUCH, best)) else Vector3(0f, 0f, 0f)
            lean[i] = lerp(lean[i], leanWant, (dt * 12f).coerceAtMost(1f))
            val p = base + lean[i]
            val guarded = n.id in hunterAt
            // A security ball (a hunter on it) and a honeypot both buzz harder and nastier as the hand comes close.
            val nasty = guarded || n.kind == NodeKind.HONEYPOT
            val target = smoothstep(REACH, TOUCH, best)
            charge[i] += (target - charge[i]) * (dt * 10f).coerceAtMost(1f)
            val c = charge[i]
            if (c > hum) { hum = c; humGuarded = nasty; humAt = p }
            // The sound: nothing until 15 cm, then a faint hiss; inside the ball, the contact's buzz and crackle bed.
            if (tip != null && best < HISS) {
                val h = smoothstep(HISS, TOUCH, best)
                if (h > hiss) { hiss = h; hissAt = tip; hissNasty = nasty }
            }
            if (tip != null && best < TOUCH) {
                val depth = ((TOUCH - best) / TOUCH).coerceIn(0.2f, 1f)
                if (depth > contact) { contact = depth; rub = (speeds.getOrElse(bj) { 0f } / RUB_FULL).coerceAtMost(1f); contactAt = tip; contactNasty = nasty }
            }
            val col = if (guarded) RED else PLASMA_CORE
            // The flat aura is the old look; a glass orb shows its charge itself (core, filaments, glow).
            if (c > 0.02f && nodes[i].orb == null) {
                aura.move(p, null, 1f + 0.25f * c + 0.08f * sin(time * 40f + i))
                auraMat.setBaseColor(if (guarded) RED else PLASMA_GLOW); auraMat.setOpacity(0.28f * c * (0.8f + 0.2f * sin(time * 53f + i * 3)))
            } else { aura.move(PARKED); auraMat.setOpacity(0f) }
            // The plasma: like a hand on a plasma globe. Within reach, a filament or two feels out toward the hand; within
            // [LOCK] they all bend onto the fingertip, more of them the closer it is, with a hot spot where they meet.
            if (tip != null && best < REACH && fil < FILAMENTS) {
                val locked = best < LOCK
                // Held since a touch and pulled away: one arc, thinning as it stretches, until it snaps.
                val stretched = tether[i] && best > TOUCH
                val want = when { stretched -> 1; guarded -> 4; best < 0.05f -> 4; locked -> 3; c > 0.35f -> 2; else -> 1 }
                val thin = if (stretched) 1f - 0.75f * ((best - TOUCH) / STRETCH).coerceIn(0f, 1f) else 1f
                val toward = (tip - p).normalized()
                repeat(want) { j ->
                    if (fil >= FILAMENTS) return@repeat
                    val seed = i * 1.7f + j * 2.3f
                    val end = if (locked) tip else {
                        // Not touching yet: a filament wanders out from the electrode, leaning toward the hand.
                        val reach = 0.03f + 0.1f * c
                        val w = Vector3(sin(time * 1.3f + seed * 3f), sin(time * 1.1f + seed * 5f), kotlin.math.cos(time * 0.9f + seed))
                        p + (toward + w * 0.6f).normalized() * reach
                    }
                    filament(fil, p, end, guarded, if (locked) thin else c, seed)
                    fil++
                }
                if (locked) {
                    val b = 1f - best / LOCK
                    if (b > beam) { beam = b; beamAt = tip; beamNasty = nasty }
                }
                if (locked && spot < spots.size) {
                    val (se, sm) = spots[spot++]
                    se.move(tip, null, 0.8f + 0.4f * (1f - best / LOCK) + 0.15f * sin(time * 47f))
                    sm.setBaseColor(col); sm.setOpacity(0.5f + 0.4f * (1f - best / LOCK))
                }
            }
            // A touch: when the fingertip reaches the ball, or [LEAD] before it will at the speed it is closing (the
            // sound then lands with the touch, not a frame or two of tracking and mixing after it). Once per touch: the
            // arc holds until the finger is drawn [STRETCH] back out, then snaps.
            // Only within [PREDICT] and at a hand's speeds: a fingertip lost and found again (or the emulator's fake one
            // jumping between balls) "closes" at tens of metres a second, which fired touches at balls half a metre off.
            val predicted = tip != null && best >= TOUCH && best < TOUCH + PREDICT && approach in 0.15f..MAX_HAND &&
                best - TOUCH < approach * LEAD
            if (tip != null && (best < TOUCH || predicted) && cool[i] == 0f && !tether[i]) {
                cool[i] = 0.4f
                tether[i] = true
                if (predicted) Log.i(Game.TAG, "static: touch at ${n.id} fired %.0f ms ahead (closing at %.2f m/s)".format((best - TOUCH) / approach * 1000f, approach))
                val shock = when {
                    guarded -> Game.Shock.DISCHARGE
                    rnd.nextFloat() < 0.2f -> Game.Shock.SNAP
                    else -> Game.Shock.TICK
                }
                sparks.burst(tip, col, when (shock) { Game.Shock.TICK -> 5; Game.Shock.SNAP -> 12; Game.Shock.DISCHARGE -> 28 })
                if (shock != Game.Shock.TICK) { flashT[i] = if (shock == Game.Shock.DISCHARGE) 1f else 0.5f; flashRed[i] = guarded }
                Game.shock(tip, shock)
                onEnter?.invoke(n.id)
            }
            if (tether[i] && (tip == null || best > TOUCH + STRETCH)) {
                tether[i] = false
                if (tip != null) {
                    sparks.burst(tip, col, 6)
                    cling[i] = CLING_S
                    Game.release(tip)
                    Log.i(Game.TAG, "static: arc at ${n.id} snapped at %.0f cm".format(best * 100f))
                }
            }
            // Sparks clinging to the fingertip a moment after the arc snapped.
            if (cling[i] > 0f) {
                cling[i] -= dt
                if (tip != null && rnd.nextFloat() < 0.45f) sparks.burst(tip, col, 1)
            }
            // The flash of a snap or a discharge: a bright sphere that swells and fades.
            if (flashT[i] > 0f) {
                flashT[i] = (flashT[i] - dt / 0.35f).coerceAtLeast(0f)
                val f = flashT[i]
                flash.move(p, null, 0.4f + 2.2f * (1f - f))
                val fg = flashGlow.getOrNull(i)
                if (fg != null) { fg.set("Color", if (flashRed[i]) RED else SPARK); fg.set("Gain", 0.95f * f * f, 0.01f) }
                else { flashMat.setBaseColor(if (flashRed[i]) RED else WHITE); flashMat.setOpacity(0.7f * f * f) }
            } else { flash.move(PARKED); flashMat.setOpacity(0f); flashGlow.getOrNull(i)?.set("Gain", 0f) }
        }
        for (k in spot until spots.size) spots[k].let { (e, m) -> e.move(PARKED); m.setOpacity(0f) }
        staticAt = contactAt ?: hissAt
        staticNasty = if (contactAt != null) contactNasty else hissNasty
        if (contactAt == null) rub = 0f
        return fil
    }

    /**
     * The probes: a ball Jones can hop to, looked at for [PROBE_DWELL], feels out toward the player with two or three
     * thin arcs of static, toward the nearest hand (toward the chest, under the eyes, if no hand is tracked), growing to
     * [PROBE_LEN] and drawing back when the eyes leave it; red on a guarded ball. A hand within [REACH] has the ball's
     * own plasma instead. Filaments from [fil0] on; returns the next free one.
     */
    private fun probes(dt: Float, r: Beat.Run, looked: Int, hunterAt: List<String>, tips: List<Vector3?>, fil0: Int): Int {
        if (looked >= 0 && looked == gazeNode) gazeT += dt else { gazeNode = looked; gazeT = 0f }
        val want = looked >= 0 && gazeT > PROBE_DWELL
        // A new ball takes over once the last one's probes are drawn in.
        if (want && probeNode != looked && probeK < 0.05f) probeNode = looked
        val growing = want && probeNode == looked
        probeK = if (growing) (probeK + dt / PROBE_GROW_S).coerceAtMost(1f) else (probeK - dt / PROBE_BACK_S).coerceAtLeast(0f)
        if (probeK <= 0f || probeNode < 0) { if (probeSaid >= 0) { probeSaid = -1; Log.i(Game.TAG, "probe: drawn in") }; return fil0 }
        val n = r.nodes.getOrNull(probeNode) ?: return fil0
        val p = where(r, n.id) + lean[probeNode]
        var target: Vector3? = null; var best = 99f
        for (t in tips) if (t != null) { val d = dist(t, p); if (d < best) { best = d; target = t } }
        val toHand = target != null
        if (target == null) target = Gaze.eye?.let { it + Vector3(0f, -0.25f, 0f) } ?: return fil0
        val d = dist(target, p)
        if (toHand && d < REACH) return fil0
        if (probeSaid != probeNode) { probeSaid = probeNode; Log.i(Game.TAG, "probe: ${n.id} reaching toward the ${if (toHand) "hand" else "player"}") }
        val guarded = n.id in hunterAt
        val k = probeK * probeK * (3 - 2 * probeK)
        val len = minOf(PROBE_LEN * k, d - 0.06f).coerceAtLeast(0.01f)
        val dir = (target - p).normalized()
        var fil = fil0
        val count = if (guarded) 3 else 2 + (if (probeK > 0.6f) 1 else 0)
        repeat(count) { j ->
            if (fil >= FILAMENTS) return@repeat
            val seed = 40f + j * 2.9f
            // Each feels its own way: fanned a little, its tip flickering in and out like static.
            val w = Vector3(sin(time * 1.7f + seed * 3f), sin(time * 1.3f + seed * 5f), kotlin.math.cos(time * 1.1f + seed))
            val reachJ = len * (0.7f + 0.3f * (0.5f + 0.5f * sin(time * 9f + j * 2.1f + sin(time * 23f + j))))
            val end = p + (dir + w * 0.3f).normalized() * reachJ
            filament(fil, p, end, guarded, 0.3f + 0.35f * probeK, seed)
            fil++
        }
        return fil
    }

    /**
     * Filament [k] of the plasma, from the node (the globe's electrode) toward [to]: a smooth line that writhes slowly
     * and flickers a little, pinned at both ends, drawn twice (a wide violet glow and a thin hot core). [seed] keeps
     * each filament its own shape.
     */
    private fun filament(k: Int, from: Vector3, to: Vector3, guarded: Boolean, bright: Float, seed: Float) {
        val axis = to - from
        val len = axis.len().coerceAtLeast(1e-4f)
        val dir = axis * (1f / len)
        val side = (if (kotlin.math.abs(dir.y) < 0.9f) dir.cross(UP) else dir.cross(Vector3(1f, 0f, 0f))).normalized()
        val up = dir.cross(side).normalized()
        val amp = len * (if (guarded) 0.3f else 0.17f)
        val slow = time * (if (guarded) 9f else 4f)
        val flick = FloatArray(2) { 0f }
        var prev = from
        val core = if (guarded) PLASMA_CORE_HOT else PLASMA_CORE
        val glow = if (guarded) RED else PLASMA_GLOW
        val flicker = 0.75f + 0.25f * sin(time * 37f + seed * 11f)
        for (s in 0 until FIL_SEGS) {
            val t = (s + 1f) / FIL_SEGS
            val env = sin(Math.PI.toFloat() * t)
            val b = (k * FIL_SEGS + s) * 2
            flick[0] = bends[b] * 0.12f; flick[1] = bends[b + 1] * 0.12f
            val a = sin(3.1f * t + slow + seed * 5f) * 0.7f + 0.3f * sin(7.3f * t - slow * 1.7f + seed * 2f) + flick[0]
            val c = kotlin.math.cos(2.6f * t + slow * 1.3f + seed * 7f) * 0.7f + 0.3f * kotlin.math.cos(6.1f * t + slow * 2.1f + seed) + flick[1]
            val next = if (s == FIL_SEGS - 1) to else from + axis * t + side * (a * amp * env) + up * (c * amp * env)
            val seg = next - prev
            val sl = seg.len()
            val i = k * FIL_SEGS + s
            if (plasmaTube.isNotEmpty()) {
                val (te, tp) = plasmaTube[i]
                if (sl < 1e-4f) { te.move(PARKED); prev = next; continue }
                te.move(prev, rotateUpTo(seg * (1f / sl)), null)
                te.components[com.pico.spatial.core.ecs.TransformComponent::class.java]?.setScaleVector(Vector3(1f, sl, 1f))
                tp.set("Color", glow)
                tp.set("Gain", (0.55f + 0.6f * bright) * flicker, 0.02f)
                prev = next
                continue
            }
            val (ge, gm) = plasmaGlow[i]; val (ce, cm) = plasmaCore[i]
            if (sl < 1e-4f) { ge.move(PARKED); ce.move(PARKED); prev = next; continue }
            val rot = rotateUpTo(seg * (1f / sl))
            ge.move(prev, rot, null); ce.move(prev, rot, null)
            ge.components[com.pico.spatial.core.ecs.TransformComponent::class.java]?.setScaleVector(Vector3(1f, sl, 1f))
            ce.components[com.pico.spatial.core.ecs.TransformComponent::class.java]?.setScaleVector(Vector3(1f, sl, 1f))
            gm.setBaseColor(glow); gm.setOpacity(0.4f * bright * flicker)
            cm.setBaseColor(core); cm.setOpacity((0.7f + 0.3f * bright) * flicker)
            prev = next
        }
    }

    private fun parkFilament(k: Int) {
        for (s in 0 until FIL_SEGS) {
            val i = k * FIL_SEGS + s
            if (plasmaTube.isNotEmpty()) { plasmaTube[i].let { (e, p) -> e.move(PARKED); p.set("Gain", 0f) }; continue }
            plasmaGlow[i].let { (e, m) -> e.move(PARKED); m.setOpacity(0f) }
            plasmaCore[i].let { (e, m) -> e.move(PARKED); m.setOpacity(0f) }
        }
    }

    /** The turn that takes +Y onto [d] (a unit vector). */
    private fun rotateUpTo(d: Vector3): Quat {
        val c = UP.cross(d)
        val dot = d.y
        if (c.len() < 1e-5f) return if (dot > 0f) Quat.identity() else Quat(Vector3(1f, 0f, 0f), Math.PI.toFloat())
        return Quat(c.normalized(), kotlin.math.acos(dot.coerceIn(-1f, 1f)))
    }

    private fun smoothstep(far: Float, near: Float, d: Float): Float {
        val t = ((far - d) / (far - near)).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }

    private fun mix(a: Color4, b: Color4, t: Float) = Color4(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f)

    companion object {
        /** A fingertip starts to charge a node from here (m), and touches it here. The plasma locks onto it inside [LOCK]. */
        const val REACH = 0.25f
        const val TOUCH = 0.035f
        const val LOCK = 0.12f
        const val FILAMENTS = 11
        /** The static's hiss starts here (m); a ball leans this far toward a fingertip as it touches. */
        const val HISS = 0.15f
        const val LEAN = 0.012f
        /** A touch fires this long before a closing fingertip arrives (s); its arc snaps this far back out (m). */
        const val LEAD = 0.04f
        const val STRETCH = 0.08f
        /** A touch is only predicted this close (m), and for a fingertip closing no faster than a hand can (m/s). */
        const val PREDICT = 0.06f
        const val MAX_HAND = 3f
        /** Sparks cling to a fingertip this long after the arc snaps (s); a fingertip this fast (m/s) rubs fully. */
        const val CLING_S = 0.3f
        const val RUB_FULL = 0.4f
        /** The probes: looked at this long (s) before they start, grown over and drawn back in over (s), and how long (m). */
        const val PROBE_DWELL = 0.25f
        const val PROBE_GROW_S = 0.7f
        const val PROBE_BACK_S = 0.4f
        const val PROBE_LEN = 0.35f
        const val FIL_SEGS = 10
        private val PLASMA_CORE = Color4(1f, 0.82f, 1f, 1f)
        private val PLASMA_CORE_HOT = Color4(1f, 0.85f, 0.7f, 1f)
        private val PLASMA_GLOW = Color4(0.72f, 0.3f, 1f, 1f)
        private val SPARK = Color4(0.85f, 0.97f, 1f, 1f)
        private val WHITE = Color4(1f, 1f, 1f, 1f)
        const val MAX_NODES = 12
        /** A node's radius, and its glow's as a multiple of it. */
        const val NODE_R = 0.028f
        const val HALO_X = 2.2f
        /** How much of the room's light the glass reflects (the network darkens the room). */
        const val ENV_DIM = 0.35f
        const val JONES_LUX = 2500f
        const val CHARGE_LUX = 5000f
        private val DARK_GLASS = Color4(0.05f, 0.03f, 0.07f, 1f)
        private val GOLD_METAL = Color4(1f, 0.78f, 0.36f, 1f)
        private val FROST = Color4(0.35f, 0.36f, 0.4f, 1f)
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
