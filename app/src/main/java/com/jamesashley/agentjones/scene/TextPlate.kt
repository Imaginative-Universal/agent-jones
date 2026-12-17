package com.jamesashley.agentjones.scene

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.Layout as TextLayout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import com.jamesashley.agentjones.Game
import com.pico.spatial.core.ecs.BoundingBox
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.TextureCreateOption
import com.pico.spatial.core.ecs.resource.TextureMipmapMode
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.math.Vector2
import com.pico.spatial.core.math.Vector3
import java.util.concurrent.Executors

/**
 * The text of a set of glass cards (the `Slab` graph), painted into one texture: white text on black, one cell per
 * card at [PPM] pixels a metre of card, so the text is as sharp as the card is big. Painted off the main thread (a
 * texture this size takes a second or so) and handed over on it. One texture per set and language: every
 * `TextureResource.create` costs a runtime handle for good, so never paint per frame.
 */
class TextPlate(private val name: String) {
    /** A card: its text and its face's size in metres. [title] is drawn larger above the text, if given. */
    class Card(val text: String, val w: Float, val h: Float, val title: String? = null, val chinese: Boolean = false)

    /** Where card [i]'s face sits in the texture: u0, v0 (bottom left), u1, v1 (top right). */
    var cells: List<FloatArray> = emptyList()
        private set

    fun paint(cards: List<Card>, done: (TextureResource) -> Unit) {
        worker.execute {
            val t0 = System.nanoTime()
            val made = runCatching { make(cards) }.onFailure { Log.w(Game.TAG, "text plate $name: no texture", it) }.getOrNull()
            val took = (System.nanoTime() - t0) / 1e6
            main.post {
                val (tex, uvs) = made ?: return@post
                cells = uvs
                Log.i(Game.TAG, "text plate $name: ${cards.size} cards in %.0f ms off the main thread".format(took))
                done(tex)
            }
        }
    }

    private fun make(cards: List<Card>): Pair<TextureResource, List<FloatArray>> {
        // Shelf packing: cells in rows, left to right.
        val rects = ArrayList<IntArray>()
        var x = PAD; var y = PAD; var row = 0
        for (c in cards) {
            val w = (c.w * PPM).toInt(); val h = (c.h * PPM).toInt()
            if (x + w + PAD > SIZE) { x = PAD; y += row + PAD; row = 0 }
            rects += intArrayOf(x, y, w, h)
            x += w + PAD; row = maxOf(row, h)
        }
        val height = (y + row + PAD).coerceAtLeast(64).let { h -> var p = 64; while (p < h) p *= 2; p }
        val bmp = Bitmap.createBitmap(SIZE, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.BLACK)
        for ((i, c) in cards.withIndex()) {
            val (rx, ry, rw, rh) = rects[i]
            val margin = rw * 0.07f
            val face = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = face }
            val head = TextPaint(body).apply { typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); letterSpacing = 0.12f }
            val room = (rw - 2 * margin).toInt()
            var titleH = 0f
            canvas.save()
            canvas.clipRect(rx, ry, rx + rw, ry + rh)
            c.title?.let { t ->
                head.textSize = rh * 0.13f
                head.color = Color.argb(200, 255, 255, 255)
                canvas.drawText(t.uppercase(), rx + margin, ry + margin + head.textSize, head)
                titleH = head.textSize * 1.6f
            }
            // The largest size at which the text fits the face, wrapped.
            var size = rh * 0.22f
            var layout: StaticLayout
            while (true) {
                body.textSize = size
                layout = StaticLayout.Builder.obtain(c.text, 0, c.text.length, body, room)
                    .setAlignment(TextLayout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.12f).build()
                if (layout.height <= rh - 2 * margin - titleH || size < 10f) break
                size *= 0.92f
            }
            canvas.translate(rx + margin, ry + margin + titleH + (rh - 2 * margin - titleH - layout.height) / 2f)
            layout.draw(canvas)
            canvas.restore()
        }
        val option = TextureCreateOption().apply { name = "plate-${this@TextPlate.name}"; mipmapMode = TextureMipmapMode.GENERATE_ALL }
        val tex = TextureResource.create(bmp, option).apply { toGlobal() }
        bmp.recycle()
        val uvs = rects.map { (rx, ry, rw, rh) ->
            floatArrayOf(rx.toFloat() / SIZE, 1f - (ry + rh).toFloat() / height, (rx + rw).toFloat() / SIZE, 1f - ry.toFloat() / height)
        }
        return tex to uvs
    }

    companion object {
        const val SIZE = 2048
        /** Pixels of texture a metre of card: a 20 cm card's text is 480 px wide. */
        const val PPM = 2400f
        private const val PAD = 8
        /** A black texel (the top left corner is always margin): the sides and back of a slab show it. */
        private val BLACK = Vector2(2f / SIZE, 0.9999f)
        private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "text-plate").apply { isDaemon = true } }
        private val main = Handler(Looper.getMainLooper())

        /**
         * A glass slab [w] x [h], [d] thick, centred on its origin, its face toward +Z showing [cell] of a plate. uv1
         * is each point's place on the face in metres from the centre (the `Slab` graph lights the edge from it); the
         * sides carry the corner, so they are lit all over, and they and the back show black text.
         */
        fun slab(name: String, w: Float, h: Float, d: Float, cell: FloatArray): MeshResource {
            val hw = w / 2; val hh = h / 2; val hd = d / 2
            val pos = ArrayList<Vector3>(); val nor = ArrayList<Vector3>(); val uv0 = ArrayList<Vector2>(); val uv1 = ArrayList<Vector2>()
            val idx = ArrayList<Int>()
            fun quad(a: Vector3, b: Vector3, c: Vector3, e: Vector3, n: Vector3, t: List<Vector2>, s: List<Vector2>) {
                val i = pos.size
                pos += a; pos += b; pos += c; pos += e
                repeat(4) { nor += n }
                uv0 += t; uv1 += s
                idx += listOf(i, i + 1, i + 2, i, i + 2, i + 3)
            }
            val corner = List(4) { Vector2(hw, hh) }
            val black = List(4) { BLACK }
            // Face (+Z): text upright, uv1 the place in metres.
            quad(Vector3(-hw, -hh, hd), Vector3(hw, -hh, hd), Vector3(hw, hh, hd), Vector3(-hw, hh, hd), Vector3(0f, 0f, 1f),
                listOf(Vector2(cell[0], cell[1]), Vector2(cell[2], cell[1]), Vector2(cell[2], cell[3]), Vector2(cell[0], cell[3])),
                listOf(Vector2(-hw, -hh), Vector2(hw, -hh), Vector2(hw, hh), Vector2(-hw, hh)))
            // Back (-Z): no text, its edge lit the same way.
            quad(Vector3(hw, -hh, -hd), Vector3(-hw, -hh, -hd), Vector3(-hw, hh, -hd), Vector3(hw, hh, -hd), Vector3(0f, 0f, -1f),
                black, listOf(Vector2(hw, -hh), Vector2(-hw, -hh), Vector2(-hw, hh), Vector2(hw, hh)))
            // The four sides, lit all over.
            quad(Vector3(hw, -hh, hd), Vector3(hw, -hh, -hd), Vector3(hw, hh, -hd), Vector3(hw, hh, hd), Vector3(1f, 0f, 0f), black, corner)
            quad(Vector3(-hw, -hh, -hd), Vector3(-hw, -hh, hd), Vector3(-hw, hh, hd), Vector3(-hw, hh, -hd), Vector3(-1f, 0f, 0f), black, corner)
            quad(Vector3(-hw, hh, hd), Vector3(hw, hh, hd), Vector3(hw, hh, -hd), Vector3(-hw, hh, -hd), Vector3(0f, 1f, 0f), black, corner)
            quad(Vector3(-hw, -hh, -hd), Vector3(hw, -hh, -hd), Vector3(hw, -hh, hd), Vector3(-hw, -hh, hd), Vector3(0f, -1f, 0f), black, corner)
            val model = MeshModel(pos, idx, nor, emptyList(), uv0, uv1)
            return MeshResource.createWithMeshModel(model, BoundingBox(Vector3(-hw, -hh, -hd), Vector3(hw, hh, hd)), name)
        }
    }
}
