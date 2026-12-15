package com.jamesashley.agentjones.scene

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.core.Lexicon
import com.pico.spatial.core.ecs.resource.TextureCreateOption
import com.pico.spatial.core.ecs.resource.TextureMipmapMode
import com.pico.spatial.core.ecs.resource.TextureResource
import java.util.concurrent.Executors

/**
 * Every word of [Lexicon] painted once into one texture, white with a soft glow, one fixed cell each (8 across, 32
 * down), so the word meshes never change: switching language only paints a new texture.
 *
 * The approach is space-battle-pico's LabelAtlas: PICO has no text in the scene, a texture per word would exhaust the
 * runtime's handles, the canvas paints premultiplied colour that the texture would read as straight alpha (so it is
 * converted), and making a texture this size takes a second or more on the emulator, so it is made off the main thread
 * and handed over on it. Texture v is 0 at the bottom on PICO; a bitmap's row 0 is its top.
 */
class WordAtlas(private val name: String, private val words: (String?) -> List<Lexicon.Word>) {
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "word-atlas").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    private var texture: TextureResource? = null
    private var painting: Boolean? = null
    private val listeners = ArrayList<(TextureResource) -> Unit>()

    /** The language of the texture in use (null before the first one lands). */
    var language: Boolean? = null
        private set
    /** The question whose words are painted (see [com.jamesashley.agentjones.core.Queries]); null: the standing set. */
    var key: String? = null
        private set

    /** The atlas rectangle of word [index] of [Lexicon.all]: u0, v0 (bottom left), u1, v1 (top right). */
    fun uv(index: Int): FloatArray {
        val x = (index % COLS) * CELL_W; val y = (index / COLS) * CELL_H
        return floatArrayOf(
            (x + PAD).toFloat() / SIZE, 1f - (y + CELL_H - PAD).toFloat() / SIZE,
            (x + CELL_W - PAD).toFloat() / SIZE, 1f - (y + PAD).toFloat() / SIZE,
        )
    }

    /** The height of a label [w] wide. */
    fun heightFor(w: Float) = w * (CELL_H - 2 * PAD) / (CELL_W - 2 * PAD)

    /** Called on the main thread with each new texture. */
    fun onTexture(f: (TextureResource) -> Unit) { listeners += f; texture?.let(f) }

    /** Paints [key]'s words in [chinese] if that is not what is shown, unless a painting is under way. Main thread. */
    fun want(chinese: Boolean, key: String? = this.key) {
        if ((language == chinese && this.key == key) || painting != null) return
        painting = chinese
        val list = words(key)
        worker.execute {
            val t0 = System.nanoTime()
            val next = runCatching { make(chinese, list) }.onFailure { Log.w(Game.TAG, "word atlas: no texture", it) }.getOrNull()
            val took = (System.nanoTime() - t0) / 1e6
            main.post {
                painting = null
                if (next == null) return@post
                texture?.let { old -> main.postDelayed({ runCatching { old.close() } }, 500) }
                texture = next
                language = chinese
                this.key = key
                Log.i(Game.TAG, "word atlas: $name, ${key ?: "standing"}, ${if (chinese) "zh" else "en"} in %.0f ms off the main thread".format(took))
                listeners.forEach { it(next) }
            }
        }
    }

    private fun make(chinese: Boolean, list: List<Lexicon.Word>): TextureResource {
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val face = Typeface.create(Typeface.SANS_SERIF, if (chinese) Typeface.NORMAL else Typeface.BOLD)
        val crisp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = face; textAlign = Paint.Align.CENTER }
        val halo = Paint(crisp).apply { alpha = 150; maskFilter = BlurMaskFilter(7f, BlurMaskFilter.Blur.NORMAL) }
        val room = (CELL_W - 2 * PAD - 16).toFloat()
        for ((i, w) in list.take(Lexicon.all.size).withIndex()) {
            val text = w.text(chinese)
            val x = (i % COLS) * CELL_W + CELL_W / 2f
            val yTop = (i / COLS) * CELL_H
            var size = 40f
            crisp.textSize = size
            val wide = crisp.measureText(text)
            if (wide > room) size *= room / wide
            crisp.textSize = size; halo.textSize = size
            val base = yTop + CELL_H / 2f - (crisp.descent() + crisp.ascent()) / 2f
            canvas.drawText(text, x, base, halo)
            canvas.drawText(text, x, base, crisp)
        }
        // Straight alpha, as the texture reads it.
        val px = IntArray(SIZE * SIZE)
        bmp.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        bmp.recycle()
        val straight = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        straight.isPremultiplied = false
        straight.setPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        val option = TextureCreateOption().apply { name = "words-${this@WordAtlas.name}-${if (chinese) "zh" else "en"}"; mipmapMode = TextureMipmapMode.GENERATE_ALL }
        return TextureResource.create(straight, option).apply { toGlobal() }.also { straight.recycle() }
    }

    companion object {
        private const val SIZE = 2048
        private const val COLS = 8
        private const val CELL_W = SIZE / COLS
        private const val CELL_H = 64
        private const val PAD = 3
    }
}
