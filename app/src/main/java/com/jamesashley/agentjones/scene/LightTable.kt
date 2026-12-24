package com.jamesashley.agentjones.scene

import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/*
 * The look of the FUI Lab's Light Table (fui-lab, apps/lighttable: Gfx.kt and Terrain.kt), ported back for the hack's
 * world table (chapter 6, [HackPuzzle]): a black glossy glass slab with thin white and pale-blue lines of light flat on
 * it, one red for alerts. Everything here is flat in the x-z plane at a height y (x right, y up, z toward the player).
 * No shader-graph materials: the lab's table is plain PBR glass plus unlit see-through lines.
 */

/** The light table's inks (the lab's `Ink4`). */
internal object LtInk {
    val WHITE = Color4(0.93f, 0.96f, 1f, 1f)
    val BLUE = Color4(0.50f, 0.78f, 1f, 1f)
    val DIM = Color4(0.34f, 0.56f, 0.82f, 1f)
    val RED = Color4(1f, 0.20f, 0.17f, 1f)
}

/** A line of light: see-through unlit, not tone-mapped, so white stays white (the lab's `lightMat`). */
internal fun ltGlow(color: Color4, opacity: Float): UnlitMaterial = glow(color, opacity).apply { setApplyToneMapping(false) }

/**
 * The black glass: opaque PBR, near-black, glossy, a touch metallic (lit by [Lighting]'s key, fill and environment map,
 * so glints and a grazing sheen show). Both sides drawn. Falls back to an opaque near-black unlit if PBR fails.
 */
internal fun ltGlass(): Material = runCatching {
    PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(Color4(0.010f, 0.012f, 0.017f, 1f)); setRoughness(0.08f); setMetallic(0.25f)
        setCullingMode(MaterialCullingMode.NONE)
    } as Material
}.getOrElse {
    UnlitMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(Color4(0.004f, 0.005f, 0.008f, 1f)); setApplyToneMapping(false); setCullingMode(MaterialCullingMode.NONE)
    }
}

/** A flat strip [w] wide from (x0, z0) to (x1, z1) at height [y]. */
internal fun MeshBuilder.fseg(x0: Float, z0: Float, x1: Float, z1: Float, w: Float, y: Float = 0f) {
    val dx = x1 - x0; val dz = z1 - z0
    val l = hypot(dx, dz)
    if (l < 1e-6f) return
    val sx = -dz / l * w / 2f; val sz = dx / l * w / 2f
    quad(Vector3(x0 - sx, y, z0 - sz), Vector3(x1 - sx, y, z1 - sz), Vector3(x1 + sx, y, z1 + sz), Vector3(x0 + sx, y, z0 + sz))
}

/** A flat ring of radius [r]. */
internal fun MeshBuilder.fring(cx: Float, cz: Float, r: Float, w: Float, seg: Int = 48, y: Float = 0f) {
    val tau = (2 * Math.PI).toFloat()
    for (i in 0 until seg) {
        val a = tau * i / seg; val b = tau * (i + 1) / seg
        fseg(cx + r * cos(a), cz + r * sin(a), cx + r * cos(b), cz + r * sin(b), w, y)
    }
}

/** Dashes round a circle: [count] dashes each covering [fill] of its slot. */
internal fun MeshBuilder.fdashes(cx: Float, cz: Float, r: Float, w: Float, count: Int, fill: Float, y: Float = 0f) {
    val tau = (2 * Math.PI).toFloat()
    for (i in 0 until count) {
        val a = tau * i / count; val b = a + tau / count * fill
        fseg(cx + r * cos(a), cz + r * sin(a), cx + r * cos(b), cz + r * sin(b), w, y)
    }
}

/** A rectangle outline from (x0, z0) to (x1, z1). */
internal fun MeshBuilder.frect(x0: Float, z0: Float, x1: Float, z1: Float, w: Float, y: Float = 0f) {
    fseg(x0 - w / 2, z0, x1 + w / 2, z0, w, y); fseg(x1, z0, x1, z1, w, y)
    fseg(x1 + w / 2, z1, x0 - w / 2, z1, w, y); fseg(x0, z1, x0, z0, w, y)
}

/** An L at a corner (x, z), arms of [l] going in direction [sx], [sz] (each +-1). */
internal fun MeshBuilder.fcorner(x: Float, z: Float, sx: Float, sz: Float, l: Float, w: Float, y: Float = 0f) {
    fseg(x - sx * w / 2, z, x + sx * l, z, w, y)
    fseg(x, z - sz * w / 2, x, z + sz * l, w, y)
}

/** A diamond outline of half-diagonal [r]. */
internal fun MeshBuilder.fdiamond(cx: Float, cz: Float, r: Float, w: Float, y: Float = 0f) {
    fseg(cx, cz - r, cx + r, cz, w, y); fseg(cx + r, cz, cx, cz + r, w, y)
    fseg(cx, cz + r, cx - r, cz, w, y); fseg(cx - r, cz, cx, cz - r, w, y)
}

/** A flat arrow from (x0, z0) to (x1, z1) with a head. */
internal fun MeshBuilder.farrow(x0: Float, z0: Float, x1: Float, z1: Float, w: Float, head: Float, y: Float = 0f) {
    fseg(x0, z0, x1, z1, w, y)
    val a = kotlin.math.atan2(z1 - z0, x1 - x0)
    for (s in listOf(-1f, 1f)) {
        val b = a + 2.6f * s
        fseg(x1, z1, x1 + head * cos(b), z1 + head * sin(b), w, y)
    }
}

/**
 * Marching squares (the lab's `Land.contour`) over a [gw] x [gh] grid of samples [f] (row-major, row j = y): every
 * segment of the [level] line, in grid units (x along a row, y across rows), to [out] (x0, y0, x1, y1). No wrap.
 */
internal fun ltContour(f: FloatArray, gw: Int, gh: Int, level: Float, out: (Float, Float, Float, Float) -> Unit) {
    fun frac(a: Float, b: Float) = if (b == a) 0.5f else ((level - a) / (b - a)).coerceIn(0f, 1f)
    for (j in 0 until gh - 1) for (i in 0 until gw - 1) {
        val v00 = f[j * gw + i]; val v10 = f[j * gw + i + 1]; val v11 = f[(j + 1) * gw + i + 1]; val v01 = f[(j + 1) * gw + i]
        var c = 0
        if (v00 >= level) c = c or 1
        if (v10 >= level) c = c or 2
        if (v11 >= level) c = c or 4
        if (v01 >= level) c = c or 8
        if (c == 0 || c == 15) continue
        val xa = i.toFloat(); val ya = j.toFloat(); val xb = xa + 1f; val yb = ya + 1f
        val ly = ya + frac(v00, v01)
        val bx = xa + frac(v00, v10)
        val ry = ya + frac(v10, v11)
        val tx = xa + frac(v01, v11)
        when (c) {
            1, 14 -> out(xa, ly, bx, ya)
            2, 13 -> out(bx, ya, xb, ry)
            3, 12 -> out(xa, ly, xb, ry)
            4, 11 -> out(xb, ry, tx, yb)
            5 -> { out(xa, ly, bx, ya); out(xb, ry, tx, yb) }
            6, 9 -> out(bx, ya, tx, yb)
            7, 8 -> out(xa, ly, tx, yb)
            10 -> { out(bx, ya, xb, ry); out(xa, ly, tx, yb) }
        }
    }
}
