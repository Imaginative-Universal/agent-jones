package com.jamesashley.agentjones.scene

import android.util.Log
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.core.Look
import com.jamesashley.agentjones.core.Prop
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.TextureCreateOption
import com.pico.spatial.core.ecs.resource.TextureMipmapMode
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector2
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * The set pieces of [Prop] that are drawn in the room (the panels draw the rest: the schema, the job posting, the
 * message board). Each frame [update] reads the prop up now and runs it: the book that comes off the library's shelf
 * and is read in seconds, the turning android of chapter 5, the résumés flying in to the noir desk, and the library's
 * drifting gold motes. [t] is how long the prop up now has been up.
 */
class Exhibit(private val root: Entity) {
    private var prop: Prop? = null
    var t = 0f
        private set
    private val sparks = Sparks(root)
    private val rnd = Random(29)

    // The library's motes.
    private class Mote(val e: Entity, var pos: Vector3, val speed: Float, val phase: Float)
    private val motes = ArrayList<Mote>()
    private lateinit var moteMat: UnlitMaterial

    // The book.
    private lateinit var book: Entity
    private lateinit var cover: Entity
    private val leaves = ArrayList<Entity>()
    /** The bound book's right-hand page: the title page until it has been read, then the back endpaper. */
    private var titleE: Entity? = null
    private var endE: Entity? = null
    private lateinit var bookGlow: UnlitMaterial
    /** Where the book is now, for the page counter over it. */
    var bookAt: Vector3 = PARKED
        private set
    private var lastSpark = 0f
    /** The glow's strength (the gilt glint of the bound book is a gentler thing than the plain one's amber cover). */
    private var glintScale = 1f
    private var coverZ = 0f
    /** The bound book is up (see [fineBook]). */
    private var bound = false

    // Résumés.
    /** A résumé: where it flies in from, its place in the stack on the desk ([off] from the stack's corner), and where it flies off to. */
    private class Sheet(val e: Entity, val from: Vector3, val off: Vector3, val spin: Float, val away: Vector3) {
        val to get() = Layout.desk().let { d -> Vector3(STACK_X + off.x, d.y + off.y, STACK_Z + off.z) }
        var pos = PARKED; var landed = false
    }
    private val sheets = ArrayList<Sheet>()

    // The android: each part dim and lit, under one turning frame.
    private var android: Entity? = null
    private val parts = HashMap<String, Pair<Entity, Entity>>()
    private val lit = HashSet<String>()
    private var litFor: Any? = null
    /**
     * The figure itself as a model drawn with the Hologram shader graph (props/vitruvian.glb, made by
     * tools/models/vitruvian.py; the shader by tools/shaders/make_shaders.py): its "mind" and "body" parts, each with
     * its own material so each lights on its own, and the gain each is at now. Empty until [loadModels] has run, or if
     * either failed: the figure is then drawn in points as before.
     */
    private var holo: Entity? = null
    private val holoParts = HashMap<String, ShaderGraphMaterial>()
    private val holoGain = HashMap<String, Float>()
    /** The projector's cone of light under the hologram, and its material (Gain follows the brightest part). */
    private var beam: Entity? = null
    private var beamMat: ShaderGraphMaterial? = null
    private var beamGain = -1f

    /** Loads the hologram figure (the file off the main thread, the materials on it). Called once, after [build]. */
    suspend fun loadModels() {
        // The Fielding, painted off the main thread and dressed here (owner, 17 Dec: "much more detailed and realistic").
        withContext(Dispatchers.Default) { runCatching { BookArt.paint() }.onFailure { Log.w(Game.TAG, "exhibit: book art failed", it) }.getOrNull() }
            ?.let { art -> runCatching { fineBook(art) }.onFailure { Log.w(Game.TAG, "exhibit: fine book failed, keeping the plain one", it) } }
        val model = withContext(Dispatchers.IO) {
            runCatching { Entity.load(uriString = "asset://props/vitruvian.glb") }.onFailure { Log.w(Game.TAG, "exhibit: vitruvian failed", it) }.getOrNull()
        } ?: return
        val found = HashMap<String, ShaderGraphMaterial>()
        fun walk(e: Entity) {
            val n = e.getName()
            if (n == "mind" || n == "body") e.components[ModelComponent::class.java]?.let { mc ->
                val m = Shaders.load("Hologram") ?: return@let
                m.setParameter("Gain", HOLO_DIM)
                e.components.set(ModelComponent(mc.mesh, m))
                e.components.set(SortAsUIElementComponent(-429f))
                found[n] = m
            }
            e.getChildren().forEach { walk(it) }
        }
        walk(model)
        if (found.size != 2) { Log.w(Game.TAG, "exhibit: vitruvian parts ${found.keys}, keeping the points"); return }
        holoParts.putAll(found); holo = model
        Shaders.load("Beam")?.let { m -> beamMat = m; beam = ModelEntity(beamMesh(), m).also { it.components.set(SortAsUIElementComponent(-430f)) } }
        // Built already: swap the point figure for the model now.
        android?.let { a -> listOf("mind", "body").forEach { n -> parts.remove(n)?.let { (d, l) -> a.removeChild(d); a.removeChild(l) } }; a.addChild(model.place(Vector3(0f, 0f, 0f))); beam?.let { a.addChild(it.place(Vector3(0f, 0f, 0f))) } }
        Log.i(Game.TAG, "exhibit: vitruvian hologram ready (beam ${beam != null})")
    }

    fun build() {
        moteMat = glow(GOLD, 0.8f)
        repeat(MOTES) {
            val e = ModelEntity(MeshResource.createSphere(0.004f), moteMat).place(PARKED)
            e.components.set(SortAsUIElementComponent(-430f))
            root.addChild(e)
            motes += Mote(e, moteStart(true), 0.03f + rnd.nextFloat() * 0.05f, rnd.nextFloat() * 6.28f)
        }

        // A book 16 by 22 cm, 5 cm thick, its spine on local x = 0, its cover facing +z (the player).
        bookGlow = glow(AMBER, 1f)
        book = Entity().place(PARKED)
        val w = 0.16f; val h = 0.22f; val d = 0.05f
        book.addChild(meshEntity("bookBack", glow(LEATHER, 1f)) {
            label(Vector3(w / 2, 0f, -d / 2), Vector3(1f, 0f, 0f), UP, w, h, FULL)
            // The spine.
            label(Vector3(0f, 0f, 0f), Vector3(0f, 0f, 1f), UP, d, h, FULL)
        }.place(Vector3(0f, 0f, 0f)).sorted(-436f))
        book.addChild(meshEntity("bookBlock", glow(PAGE, 1f)) {
            label(Vector3(w / 2, 0f, d / 2 - 0.004f), Vector3(1f, 0f, 0f), UP, w * 0.96f, h * 0.96f, FULL)
            // The fore-edge.
            label(Vector3(w * 0.98f, 0f, 0f), Vector3(0f, 0f, -1f), UP, d * 0.9f, h * 0.96f, FULL)
        }.place(Vector3(0f, 0f, 0f)).sorted(-435f))
        cover = meshEntity("bookCover", bookGlow) {
            label(Vector3(w / 2, 0f, 0f), Vector3(1f, 0f, 0f), UP, w, h, FULL)
        }.sorted(-433f)
        book.addChild(cover.place(Vector3(0f, 0f, d / 2)))
        repeat(LEAVES) { k ->
            val leaf = meshEntity("leaf$k", glow(PAGE, 1f)) {
                label(Vector3(w * 0.47f, 0f, 0f), Vector3(1f, 0f, 0f), UP, w * 0.94f, h * 0.94f, FULL)
                // A few lines of print.
                for (row in 0 until 9) strip(Vector3(w * 0.1f, h * (0.35f - row * 0.08f), 0.001f), Vector3(w * 0.85f, h * (0.35f - row * 0.08f), 0.001f), 0.004f, Vector3(0f, 0f, 1f))
            }.sorted(-434f)
            book.addChild(leaf.place(PARKED))
            leaves += leaf
        }
        root.addChild(book)

        // Forty résumés: paper with a few grey lines, each flying in from somewhere round the player.
        val paper = glow(Color4(0.96f, 0.96f, 0.93f, 1f), 1f); val print = glow(Color4(0.45f, 0.45f, 0.48f, 1f), 1f)
        repeat(RESUMES) { k ->
            val e = Entity().place(PARKED)
            e.addChild(meshEntity("cv$k", paper) { label(Vector3(0f, 0f, 0f), Vector3(1f, 0f, 0f), UP, 0.085f, 0.11f, FULL) }.place(Vector3(0f, 0f, 0f)).sorted(-432f))
            e.addChild(meshEntity("cvText$k", print) {
                strip(Vector3(-0.03f, 0.04f, 0.001f), Vector3(0.01f, 0.04f, 0.001f), 0.006f, Vector3(0f, 0f, 1f))
                for (row in 0 until 6) strip(Vector3(-0.03f, 0.022f - row * 0.012f, 0.001f), Vector3(0.03f - (row % 3) * 0.008f, 0.022f - row * 0.012f, 0.001f), 0.003f, Vector3(0f, 0f, 1f))
            }.place(Vector3(0f, 0f, 0f)).sorted(-431f))
            root.addChild(e)
            val a = rnd.nextFloat() * 2 * PI.toFloat()
            val from = Vector3(sin(a) * 1.9f, Layout.eye + (rnd.nextFloat() - 0.3f) * 1.2f, cos(a) * 1.9f)
            val away = Vector3(sin(a + 2f) * 3f, Layout.eye + 1.5f + rnd.nextFloat(), cos(a + 2f) * 3f)
            val off = Vector3((rnd.nextFloat() - 0.5f) * 0.03f, 0.004f + k * 0.0022f, (rnd.nextFloat() - 0.5f) * 0.03f)
            sheets += Sheet(e, from, off, (rnd.nextFloat() - 0.5f) * 0.5f, away)
        }
        sparks.build()
    }

    private fun Entity.sorted(order: Float): Entity = also { it.components.set(SortAsUIElementComponent(order)) }

    /**
     * Swaps the plain book for a bound one: calf boards with their squares, a rounded spine with raised bands, page
     * edges, marbled endpapers, the title page under the cover and printed leaves; a gilt glint pulses over the cover.
     * The plain one is parked, never removed (removing an entity can close its material, and [bookGlow] is set each frame).
     */
    private fun fineBook(art: BookArt.Set) {
        fun tex(bmp: android.graphics.Bitmap, n: String) = TextureResource.create(bmp, TextureCreateOption().apply { name = "book-$n"; mipmapMode = TextureMipmapMode.GENERATE_ALL })
            .apply { toGlobal() }.also { bmp.recycle() }
        fun mat(t: TextureResource) = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(1f, 1f, 1f, 1f)); setBaseColorTexture(t); setApplyToneMapping(false); setCullingMode(MaterialCullingMode.NONE)
        }
        val cover = mat(tex(art.cover, "cover")); val spine = mat(tex(art.spine, "spine")); val leather = mat(tex(art.leather, "leather"))
        val edge = mat(tex(art.edge, "edge")); val endpaper = mat(tex(art.endpaper, "endpaper"))
        val title = mat(tex(art.title, "title")); val leaf = mat(tex(art.leaf, "leaf")); val last = mat(tex(art.last, "last"))
        val glint = UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(1f, 0.82f, 0.45f, 1f)); setBaseColorTexture(tex(art.gilt, "gilt")); setOpacity(0.3f); setDepthWrite(false)
            setCullingMode(MaterialCullingMode.NONE); setApplyToneMapping(false)
        }
        val w = 0.16f; val h = 0.22f; val d = 0.05f
        val t = 0.0035f                       // board thickness
        val sq = 0.003f                       // the boards stand proud of the pages by this
        val bw = w + sq; val hh = h / 2 + sq  // board width from the spine, half height
        val bz = d / 2                         // the boards' inner faces, front and back
        val v0 = Vector2(0f, 0f)
        fun v(x: Float, y: Float, z: Float) = Vector3(x, y, z)
        fun uv(a: Float, b: Float) = Vector2(a, b)
        fun MeshBuilder.face(a: Vector3, b: Vector3, c: Vector3, dd: Vector3, u0: Float = 0f, v0_: Float = 0f, u1: Float = 1f, v1: Float = 1f) =
            quadUv(a, b, c, dd, uv(u0, v0_), uv(u1, v0_), uv(u1, v1), uv(u0, v1))

        val fine = Entity().place(PARKED)
        // The back board: outside leather, inside marbled, its edges leather.
        fine.addChild(meshEntity("fbBack", leather) {
            face(v(bw, -hh, -bz - t), v(0f, -hh, -bz - t), v(0f, hh, -bz - t), v(bw, hh, -bz - t))
            face(v(bw, -hh, -bz), v(bw, -hh, -bz - t), v(bw, hh, -bz - t), v(bw, hh, -bz), 0f, 0f, 0.03f, 1f)
            face(v(0f, hh, -bz), v(bw, hh, -bz), v(bw, hh, -bz - t), v(0f, hh, -bz - t), 0f, 0f, 1f, 0.03f)
            face(v(0f, -hh, -bz - t), v(bw, -hh, -bz - t), v(bw, -hh, -bz), v(0f, -hh, -bz), 0f, 0f, 1f, 0.03f)
        }.place(v(0f, 0f, 0f)))
        fine.addChild(meshEntity("fbBackIn", endpaper) { face(v(0.002f, -hh + 0.002f, -bz + 0.0004f), v(bw - 0.003f, -hh + 0.002f, -bz + 0.0004f), v(bw - 0.003f, hh - 0.002f, -bz + 0.0004f), v(0.002f, hh - 0.002f, -bz + 0.0004f)) }.place(v(0f, 0f, 0f)))
        // The rounded spine: twelve facets from the back board round to the front, bulging out to -x.
        fine.addChild(meshEntity("fbSpine", spine) {
            val n = 12
            for (k in 0 until n) {
                val a0 = PI.toFloat() * k / n; val a1 = PI.toFloat() * (k + 1) / n
                val r = bz + t
                // Angle 0 at the back board (z = -r), PI at the front (z = +r); x bulges to -0.012 at the middle.
                fun p(a: Float, y: Float) = v(-0.012f * sin(a), y, -r * cos(a))
                face(p(a0, -hh), p(a1, -hh), p(a1, hh), p(a0, hh), k / n.toFloat(), 0f, (k + 1) / n.toFloat(), 1f)
            }
        }.place(v(0f, 0f, 0f)))
        // The page block: the fore-edge and the head and tail, sprinkled; the title page on top, under the cover.
        val px = 0.003f; val pw = w - 0.001f; val pz = bz - 0.0004f; val ph = h / 2
        fine.addChild(meshEntity("fbEdges", edge) {
            face(v(pw, -ph, pz), v(pw, -ph, -pz), v(pw, ph, -pz), v(pw, ph, pz))
            face(v(px, ph, pz), v(pw, ph, pz), v(pw, ph, -pz), v(px, ph, -pz), 0f, 0f, 1f, 0.3f)
            face(v(px, -ph, -pz), v(pw, -ph, -pz), v(pw, -ph, pz), v(px, -ph, pz), 0f, 0f, 1f, 0.3f)
        }.place(v(0f, 0f, 0f)))
        titleE = meshEntity("fbTitle", title) { face(v(px, -ph, pz), v(pw, -ph, pz), v(pw, ph, pz), v(px, ph, pz)) }.place(v(0f, 0f, 0f)).also { fine.addChild(it) }
        endE = meshEntity("fbEndRight", endpaper) { face(v(px, -ph, pz), v(pw, -ph, pz), v(pw, ph, pz), v(px, ph, pz)) }.place(PARKED).also { fine.addChild(it) }
        // The front board, hinged at the spine: leather out, marbled in, the gilt glint just over it.
        val front = Entity()
        front.addChild(meshEntity("fbFront", cover) { face(v(0f, -hh, t), v(bw, -hh, t), v(bw, hh, t), v(0f, hh, t)) }.place(v(0f, 0f, 0f)))
        front.addChild(meshEntity("fbFrontEdge", leather) {
            face(v(bw, -hh, t), v(bw, -hh, 0f), v(bw, hh, 0f), v(bw, hh, t), 0f, 0f, 0.03f, 1f)
            face(v(0f, hh, t), v(bw, hh, t), v(bw, hh, 0f), v(0f, hh, 0f), 0f, 0f, 1f, 0.03f)
            face(v(0f, -hh, 0f), v(bw, -hh, 0f), v(bw, -hh, t), v(0f, -hh, t), 0f, 0f, 1f, 0.03f)
        }.place(v(0f, 0f, 0f)))
        front.addChild(meshEntity("fbFrontIn", endpaper) { face(v(bw - 0.003f, -hh + 0.002f, -0.0004f), v(0.002f, -hh + 0.002f, -0.0004f), v(0.002f, hh - 0.002f, -0.0004f), v(bw - 0.003f, hh - 0.002f, -0.0004f)) }.place(v(0f, 0f, 0f)))
        front.addChild(meshEntity("fbGlint", glint) { face(v(0f, -hh, t + 0.0006f), v(bw, -hh, t + 0.0006f), v(bw, hh, t + 0.0006f), v(0f, hh, t + 0.0006f)) }.place(v(0f, 0f, 0f)).sorted(-433f))
        fine.addChild(front.place(v(0f, 0f, bz)))
        // The leaves that riffle: page 1 on the front, the last page (800) on the back, a hair behind with its u flipped
        // so it reads the right way. Read, they lie on the left backs up: the last page shows.
        val newLeaves = ArrayList<Entity>()
        repeat(LEAVES) { k ->
            val lf = meshEntity("fbLeaf$k", leaf) { face(v(0f, -ph, 0f), v(pw, -ph, 0f), v(pw, ph, 0f), v(0f, ph, 0f)) }
            lf.addChild(meshEntity("fbLeafBack$k", last) {
                face(v(0f, -ph, -0.0004f), v(pw, -ph, -0.0004f), v(pw, ph, -0.0004f), v(0f, ph, -0.0004f), 1f, 0f, 0f, 1f)
            }.place(v(0f, 0f, 0f)))
            fine.addChild(lf.place(PARKED)); newLeaves += lf
        }
        root.addChild(fine)
        // Swap: the plain book goes away for good, parked; its leaves too.
        book.move(PARKED); leaves.forEach { it.move(PARKED) }
        book = fine; this.cover = front; bookGlow = glint; glintScale = 0.45f
        leaves.clear(); leaves += newLeaves
        coverZ = 0f; bound = true
        Log.i(Game.TAG, "exhibit: the bound Fielding ready")
    }

    private fun moteStart(anyHeight: Boolean): Vector3 {
        val a = rnd.nextFloat() * 2 * PI.toFloat(); val r = 0.55f + rnd.nextFloat() * 0.75f
        return Vector3(sin(a) * r, if (anyHeight) rnd.nextFloat() * 3f else -0.1f, -cos(a) * r)
    }

    /** One frame: [look] the room's look, [eye] the head (root frame) or null. */
    fun update(dt: Float, now: Prop?, look: Look, blackout: Boolean, eye: Vector3?) {
        if (now != prop) {
            Log.i(Game.TAG, "exhibit: $prop -> $now")
            prop = now; t = 0f
        }
        t += dt
        Game.exhibitT = t
        sparks.update(dt)
        val e = eye ?: Vector3(0f, Layout.eye, 0f)

        // Motes drift up through the library, all the while it is up.
        val library = look == Look.LIBRARY && !blackout
        for (m in motes) {
            if (!library) { m.e.move(PARKED); continue }
            m.pos = Vector3(m.pos.x + sin(t * 0.7f + m.phase) * 0.02f * dt, m.pos.y + m.speed * dt, m.pos.z + cos(t * 0.5f + m.phase) * 0.02f * dt)
            if (m.pos.y > 3.2f) m.pos = moteStart(false)
            m.e.move(m.pos, null, 0.7f + 0.5f * sin(t * 2f + m.phase))
        }

        book(dt, now, e)
        resumes(now)
        android(dt, now, look)
    }

    private fun book(dt: Float, now: Prop?, eye: Vector3) {
        val shelf = Vector3(-1.3f, Layout.eye + 0.12f, -0.05f)
        val hover = Vector3(-1.0f, Layout.eye, -0.05f)
        val read = Vector3(eye.x - 0.78f, eye.y - 0.1f, eye.z - 0.08f)
        fun ease(k: Float) = k.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        val at: Vector3; var open = 0f; var riffle = -1f
        when (now) {
            Prop.TOM_JONES -> {
                // It slides off the shelf by itself, and hangs there glowing.
                val k = ease(t / 1.6f)
                at = lerp(shelf, hover, k) + Vector3(0f, 0.012f * sin(t * 2.2f), 0f)
            }
            Prop.TOM_JONES_READ -> {
                at = lerp(hover, read, ease(t / 0.6f))
                open = ease((t - 0.5f) / 0.3f)
                riffle = ((t - 0.7f) / READ_S).coerceIn(0f, 1f)
                if (t in 0.7f..(0.7f + READ_S)) {
                    val p = (1 + 799 * riffle * riffle).toInt().coerceAtMost(800)
                    if (p / 50 != Game.exhibitCount / 50) Game.tickSoft()
                    Game.exhibitCount = p
                    // Print streaming off the pages.
                    lastSpark += dt
                    if (lastSpark > 0.09f) { lastSpark = 0f; sparks.burst(at + Vector3(0.03f, 0.04f, 0.02f), PAGE, 4) }
                } else if (t > 0.7f + READ_S) Game.exhibitCount = 800
            }
            else -> { book.move(PARKED); bookAt = PARKED; return }
        }
        bookAt = at
        // The book's +z faces the player: turned by the yaw from it to the eye.
        book.move(at, yawQuat(atan2(eye.x - at.x, eye.z - at.z)))
        cover.move(Vector3(0f, 0f, 0.025f + coverZ), yawQuat(-PI.toFloat() * 0.92f * open))
        bookGlow.setOpacity(glintScale * (0.75f + 0.25f * sin(t * 3f)) * (1f - open))
        // Read to the end: the last page on the left (the leaves' backs), the back endpaper on the right.
        val finished = bound && riffle >= 1f
        titleE?.move(if (finished) PARKED else Vector3(0f, 0f, 0f)); endE?.move(if (finished) Vector3(0f, 0f, 0f) else PARKED)
        for ((k, leaf) in leaves.withIndex()) {
            if (riffle < 0f || riffle >= 1f) {
                // At rest: the leaves lie on the left once read, else none show.
                if (bound && riffle >= 1f) {
                    // The bound book: the read leaves lie on the open cover, on its own hinge and at its angle, a hair
                    // proud of its marbled inside (on their own hinge they sat at another angle and the marbling showed
                    // through between them: owner, 17 Dec).
                    val q = yawQuat(-PI.toFloat() * 0.92f * open)
                    leaf.move(Vector3(0f, 0f, 0.025f) + q.rotateVector(Vector3(0f, 0f, -0.0012f - k * 0.0003f)), q)
                } else leaf.move(if (riffle >= 1f) Vector3(0f, 0f, 0.02f) else PARKED, yawQuat(-PI.toFloat() * 0.9f))
                continue
            }
            // Each leaf turns over and over, faster and faster.
            val speed = 2.5f + 14f * riffle
            val phase = ((t * speed + k / LEAVES.toFloat()) % 1f)
            leaf.move(Vector3(0f, 0f, 0.022f), yawQuat(-PI.toFloat() * 0.9f * phase))
        }
    }

    private fun resumes(now: Prop?) {
        val flying = now == Prop.RESUMES
        val leaving = now == Prop.RESUMES_GONE
        if (!flying && !leaving) { sheets.forEach { it.e.move(PARKED); it.landed = false; it.pos = PARKED }; return }
        var landed = 0
        for ((k, s) in sheets.withIndex()) {
            if (flying) {
                // A few one at a time, then a rush.
                val start = if (k < 5) k * 0.55f else 2.75f + (k - 5) * 0.045f
                val u = ((t - start) / FLY_S).coerceIn(0f, 1f)
                if (u <= 0f) { s.e.move(PARKED); continue }
                val arc = Vector3(0f, 0.35f * sin(u * PI.toFloat()), 0f)
                s.pos = lerp(s.from, s.to, u * u * (3 - 2 * u)) + arc
                val flat = Quat(Vector3(1f, 0f, 0f), -PI.toFloat() / 2 * u)
                s.e.move(s.pos, yawQuat(s.spin + (1 - u) * 6f) * flat)
                if (u >= 1f) { if (!s.landed) { s.landed = true; Game.tickSoft() }; landed++ }
            } else {
                // They lift off the stack from the top, one after another, and fly away out of the room.
                val start = (RESUMES - 1 - k) * 0.07f
                val u = ((t - start) / 0.9f).coerceIn(0f, 1f)
                if (u >= 1f) { s.e.move(PARKED); continue }
                val from = if (s.landed) s.to else s.from
                s.pos = lerp(from, s.away, u * u)
                s.e.move(s.pos, yawQuat(s.spin + u * 4f) * Quat(Vector3(1f, 0f, 0f), -PI.toFloat() / 2 * (1 - u)), 1f - 0.6f * u)
                if (u <= 0f) landed++
            }
        }
        Game.exhibitCount = if (flying) landed else 40
    }

    private fun android(dt: Float, now: Prop?, look: Look) {
        val on = now == Prop.ANDROID && look == Look.NOIR
        if (!on) { android?.move(PARKED); return }
        if (android == null) buildAndroid()
        val a = android ?: return
        // A new run of the chapter starts dark.
        if (litFor !== Game.director) { litFor = Game.director; lit.clear() }
        Game.board?.takeIf { it.id == "c5_life" }?.let { b ->
            val placed = Game.director?.placed ?: emptySet()
            for (p in b.pieces) if (p.id in placed && p.slot != null && lit.add(p.slot!!)) {
                Log.i(Game.TAG, "exhibit: android ${p.slot} lit")
                sparks.burst(Vector3(ANDROID_X, Layout.desk().y + 0.3f, ANDROID_Z), CYAN, 24)
            }
        }
        val d = Layout.desk()
        a.move(Vector3(ANDROID_X, d.y + 0.02f, ANDROID_Z), yawQuat(t * 2 * PI.toFloat() / TURN_S), ANDROID_SCALE)
        // The hologram's parts brighten over half a second when lit (a Float parameter per part).
        for ((name, m) in holoParts) {
            val want = if (name in lit) 1f else HOLO_DIM
            val g = holoGain[name] ?: HOLO_DIM
            val next = if (kotlin.math.abs(want - g) < 0.01f) want else g + (want - g) * (dt * 5f).coerceAtMost(1f)
            if (next != g || name !in holoGain) { holoGain[name] = next; m.setParameter("Gain", next) }
        }
        beamMat?.let { m ->
            val want = 0.35f + 0.65f * (holoGain.values.maxOrNull() ?: HOLO_DIM)
            if (kotlin.math.abs(want - beamGain) > 0.005f) { beamGain = want; m.setParameter("Gain", want) }
        }
        for ((name, pair) in parts) {
            val on2 = name == "frame" || name in lit
            pair.first.move(if (on2) PARKED else Vector3(0f, 0f, 0f))
            pair.second.move(if (on2) Vector3(0f, 0f, 0f) else PARKED)
        }
    }

    /**
     * The projector's light, in the figure's own units (0.9 tall, feet at 0): an emitter disc on the desk under its feet
     * and a cone of light opening upward round it. uv: u around, v 0 at the emitter to 1 at the cone's top (the disc:
     * v 0 at its centre to 1 at its rim), which the Beam graph fades along.
     */
    private fun beamMesh(): MeshResource {
        val b = MeshBuilder()
        val seg = 48
        val y0 = -0.035f; val y1 = 1.08f; val r0 = 0.05f; val r1 = 0.62f
        fun at(k: Int, r: Float, y: Float): Vector3 { val a = k * 2 * PI.toFloat() / seg; return Vector3(r * cos(a), y, r * sin(a)) }
        for (k in 0 until seg) {
            val u0 = k.toFloat() / seg; val u1 = (k + 1).toFloat() / seg
            b.quadUv(at(k, r0, y0), at(k + 1, r0, y0), at(k + 1, r1, y1), at(k, r1, y1),
                Vector2(u0, 0f), Vector2(u1, 0f), Vector2(u1, 1f), Vector2(u0, 1f))
            b.quadUv(at(k, 0.004f, y0 + 0.003f), at(k + 1, 0.004f, y0 + 0.003f), at(k + 1, 0.1f, y0 + 0.003f), at(k, 0.1f, y0 + 0.003f),
                Vector2(u0, 0f), Vector2(u1, 0f), Vector2(u1, 1f), Vector2(u0, 1f))
        }
        return b.build("hologram beam")
    }

    /** The android, drawn in points: two poses of arms and legs inside a circle and a square, Leonardo's way. */
    private fun buildAndroid() {
        val a = Entity().place(PARKED)
        root.addChild(a)
        android = a
        holo?.let { a.addChild(it.place(Vector3(0f, 0f, 0f))) }
        beam?.let { a.addChild(it.place(Vector3(0f, 0f, 0f))) }
        val mat = UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(1f, 1f, 1f, 1f)); setCullingMode(MaterialCullingMode.NONE); setDepthWrite(false)
        }
        val r = Random(41)
        fun shapes(f: PointCloud.Shapes.() -> Unit) = PointCloud.Shapes().apply(f).tris
        val sets = linkedMapOf(
            // MIND: the head (points only if the hologram model did not load).
            "mind" to (PointCloud.sample(shapes { ellipsoid(Vector3(0f, 0.9f, 0f), Vector3(0.062f, 0.078f, 0.068f)); capsule(Vector3(0f, 0.8f, 0f), Vector3(0f, 0.84f, 0f), 0.025f) }, 900, r) to CYAN_WHITE),
            // BODY: the trunk and both poses of the limbs.
            "body" to (PointCloud.sample(shapes {
                ellipsoid(Vector3(0f, 0.63f, 0f), Vector3(0.11f, 0.16f, 0.065f))
                ellipsoid(Vector3(0f, 0.46f, 0f), Vector3(0.09f, 0.06f, 0.06f))
                for (s in listOf(-1f, 1f)) {
                    capsule(Vector3(s * 0.12f, 0.75f, 0f), Vector3(s * 0.47f, 0.75f, 0f), 0.022f)
                    capsule(Vector3(s * 0.12f, 0.76f, 0f), Vector3(s * 0.43f, 0.9f, 0f), 0.02f)
                    capsule(Vector3(s * 0.06f, 0.43f, 0f), Vector3(s * 0.07f, 0.02f, 0f), 0.03f)
                    capsule(Vector3(s * 0.06f, 0.43f, 0f), Vector3(s * 0.25f, 0.04f, 0f), 0.028f)
                }
            }, 3800, r) to CYAN),
            "clock" to (ring(Vector3(0f, 0.66f, 0.068f), 0.042f, 260, r) to AMBER),
            "memory" to (column(r) to VIOLET),
            "frame" to (frame(r) to GOLD_DIM),
        )
        if (holo != null) { sets.remove("mind"); sets.remove("body") }
        for ((name, pair) in sets) {
            val (bag, c) = pair
            fun points(k: Float): PointCloud.Points {
                val xyz = bag.xyz.copyOf(bag.n * 3)
                val rgb = FloatArray(bag.n * 3) { i -> (when (i % 3) { 0 -> c.red; 1 -> c.green; else -> c.blue }) * k }
                return PointCloud.Points(xyz, rgb)
            }
            fun ent(k: Float, tag: String): Entity {
                val mesh = PointCloud.mesh("android-$name-$tag", points(k), 0, bag.n, 0.007f) { p ->
                    // Every point faces its own way, so the turning figure never goes edge-on all at once.
                    val h = sin(p.x * 91.7f + p.y * 37.3f + p.z * 53.1f) * 43758.5f
                    val u = h - kotlin.math.floor(h); val v = (h * 7.13f) - kotlin.math.floor(h * 7.13f)
                    val th = u * 2 * PI.toFloat(); val z = v * 2 - 1; val q = kotlin.math.sqrt(1 - z * z)
                    Vector3(q * cos(th), z, q * sin(th))
                }
                return ModelEntity(mesh!!, mat).place(PARKED).also { it.components.set(SortAsUIElementComponent(-429f)); a.addChild(it) }
            }
            parts[name] = ent(0.05f, "dim") to ent(1f, "lit")
        }
        Log.i(Game.TAG, "exhibit: android built, ${sets.values.sumOf { it.first.n }} points")
    }

    private fun ring(c: Vector3, rr: Float, n: Int, r: Random): PointCloud.Bag {
        val b = PointCloud.Bag()
        val nz = Vector3(0f, 0f, 1f)
        repeat(n) { val a = r.nextFloat() * 2 * PI.toFloat(); b.add(Vector3(c.x + cos(a) * rr, c.y + sin(a) * rr, c.z), nz) }
        // The two hands.
        repeat(50) { val k = it / 50f; b.add(Vector3(c.x, c.y + rr * 0.8f * k, c.z), nz) }
        repeat(40) { val k = it / 40f; b.add(Vector3(c.x + rr * 0.55f * k, c.y, c.z), nz) }
        return b
    }

    private fun column(r: Random): PointCloud.Bag {
        val b = PointCloud.Bag()
        repeat(520) { val k = r.nextFloat(); val a = k * 40f; b.add(Vector3(cos(a) * 0.012f, 0.36f + k * 0.48f, -0.055f + sin(a) * 0.012f), UP) }
        return b
    }

    private fun frame(r: Random): PointCloud.Bag {
        val b = PointCloud.Bag()
        val n = Vector3(0f, 0f, 1f)
        // The circle on the navel, touching the raised hands and the spread feet; the square as tall as the arms are wide
        // (tools/models/vitruvian.py prints both).
        repeat(700) { val a = r.nextFloat() * 2 * PI.toFloat(); b.add(Vector3(cos(a) * 0.56f, 0.54f + sin(a) * 0.56f, 0f), n) }
        repeat(700) {
            val k = r.nextFloat(); val side = it % 4
            b.add(when (side) {
                0 -> Vector3(-0.45f + 0.9f * k, 0f, 0f); 1 -> Vector3(-0.45f + 0.9f * k, 0.9f, 0f)
                2 -> Vector3(-0.45f, 0.9f * k, 0f); else -> Vector3(0.45f, 0.9f * k, 0f)
            }, n)
        }
        return b
    }

    private fun lerp(a: Vector3, b: Vector3, k: Float) = Vector3(a.x + (b.x - a.x) * k, a.y + (b.y - a.y) * k, a.z + (b.z - a.z) * k)

    private companion object {
        const val MOTES = 40
        const val LEAVES = 5
        const val RESUMES = 40
        const val FLY_S = 0.7f
        /** How long the reading takes, s (the Harness says three seconds). */
        const val READ_S = 2.8f
        const val TURN_S = 20f
        /** Off the desk's right end, clear of the menu button (low left) and the notes (right, further back). */
        const val ANDROID_X = 0.88f
        const val ANDROID_Z = -0.55f
        const val ANDROID_SCALE = 0.45f
        /** The hologram's gain while a part is not yet lit. */
        const val HOLO_DIM = 0.12f
        const val STACK_X = 0.48f
        const val STACK_Z = -0.78f
        val FULL = floatArrayOf(0f, 0f, 1f, 1f)
        val GOLD = Color4(1f, 0.82f, 0.45f, 1f)
        val GOLD_DIM = Color4(0.55f, 0.45f, 0.25f, 1f)
        val AMBER = Color4(1f, 0.62f, 0.2f, 1f)
        val LEATHER = Color4(0.38f, 0.16f, 0.1f, 1f)
        val PAGE = Color4(0.97f, 0.93f, 0.82f, 1f)
        val CYAN = Color4(0.35f, 0.85f, 1f, 1f)
        val CYAN_WHITE = Color4(0.8f, 0.97f, 1f, 1f)
        val VIOLET = Color4(0.75f, 0.45f, 1f, 1f)
    }
}
