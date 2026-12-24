package com.jamesashley.agentjones.scene

import com.pico.spatial.core.math.Vector3
import kotlin.math.sqrt

/*
 * The light table's trace countdown for the hack (chapter 6, owner 18 Dec), in seven segments. Each segment is its own small mesh, so a display shows a character by
 * parking the segments it does not use: nothing is rebuilt per frame.
 *
 * A character cell is 1 wide and 2 tall in its own units (x right, y up), drawn in the plane spanned by two axes, so
 * the same glyphs stand upright in the room or lie flat on the table.
 */

/** A stroke from (x0, y0) to (x1, y1) of the cell, [w] wide, in the plane at [o] with axes [ax] (x) and [ay] (y). */
internal fun MeshBuilder.cellSeg(o: Vector3, ax: Vector3, ay: Vector3, x0: Float, y0: Float, x1: Float, y1: Float, w: Float) {
    val dx = x1 - x0; val dy = y1 - y0
    val l = sqrt(dx * dx + dy * dy)
    if (l < 1e-6f) return
    // The stroke's half width across it, in cell units, and a little shortened at the ends so neighbours show a gap.
    val nx = -dy / l * w / 2; val ny = dx / l * w / 2
    val gx = dx / l * w * 0.7f; val gy = dy / l * w * 0.7f
    fun p(x: Float, y: Float) = o + ax * x + ay * y
    quad(p(x0 + gx - nx, y0 + gy - ny), p(x1 - gx - nx, y1 - gy - ny), p(x1 - gx + nx, y1 - gy + ny), p(x0 + gx + nx, y0 + gy + ny))
}

/** The seven segments of a digit cell. */
internal object Seg7 {
    val SEGS: List<FloatArray> = listOf(
        floatArrayOf(0f, 2f, 1f, 2f), // top
        floatArrayOf(1f, 2f, 1f, 1f), // upper right
        floatArrayOf(1f, 1f, 1f, 0f), // lower right
        floatArrayOf(0f, 0f, 1f, 0f), // bottom
        floatArrayOf(0f, 1f, 0f, 0f), // lower left
        floatArrayOf(0f, 2f, 0f, 1f), // upper left
        floatArrayOf(0f, 1f, 1f, 1f), // middle
    )
    /** Segments lit for each digit 0 to 9, as bits (bit i: segment i). */
    val DIGITS = intArrayOf(0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F)
}
