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
import com.pico.spatial.core.ecs.resource.TextureCreateOption
import com.pico.spatial.core.ecs.resource.TextureMipmapMode
import com.pico.spatial.core.ecs.resource.TextureResource

/**
 * The titles on the library's spines (ch. 4): real books from every age, field and tongue, each in its own language
 * and script, to show how much Jones has read. Painted once, off the main thread, into one atlas of long cells; a
 * spine shows its cell turned to run down it, read with the head tipped right as English spines are. Chinese and
 * Japanese titles stand upright, a character under a character, as they do on their own shelves.
 */
object Spines {
    private const val W = 2048
    private const val H = 2048
    private const val COLS = 4
    private const val CELL_W = W / COLS
    private const val CELL_H = 40
    private const val ROWS = H / CELL_H

    val TITLES = listOf(
        // Literature
        "The Iliad", "Ἰλιάς", "The Odyssey", "Beowulf", "The Divine Comedy", "Divina Commedia", "Don Quixote",
        "Hamlet", "King Lear", "The Tempest", "Paradise Lost", "Gulliver's Travels", "Robinson Crusoe",
        "Pride and Prejudice", "Emma", "Jane Eyre", "Wuthering Heights", "Middlemarch", "Bleak House",
        "Great Expectations", "Moby-Dick", "Leaves of Grass", "Madame Bovary", "Les Misérables", "Le Rouge et le Noir",
        "À la recherche du temps perdu", "Война и мир", "Анна Каренина", "Преступление и наказание",
        "Братья Карамазовы", "Мёртвые души", "Faust", "Die Verwandlung", "Der Zauberberg", "Buddenbrooks",
        "Ulysses", "Dubliners", "Mrs Dalloway", "To the Lighthouse", "The Great Gatsby",
        "Cien años de soledad", "Ficciones", "Pedro Páramo", "Things Fall Apart", "Beloved", "Invisible Man",
        "One Thousand and One Nights", "The Canterbury Tales", "Frankenstein", "Dracula", "Heart of Darkness",
        "The Trial", "Der Prozess", "Il nome della rosa", "I promessi sposi", "Il Gattopardo", "Lolita", "Pnin",
        "The Sound and the Fury", "Middlemarch", "Little Women", "Huckleberry Finn", "The Tale of Genji",
        "红楼梦", "西游记", "水浒传", "三国演义", "源氏物語", "枕草子", "吾輩は猫である", "雪国", "呐喊", "围城",
        "边城", "骆驼祥子",
        // Poetry and drama
        "The Waste Land", "Songs of Innocence", "Rubáiyát", "Gitanjali", "Les Fleurs du mal", "Duino Elegies",
        "Oedipus Rex", "Antigone", "Medea", "The Cherry Orchard", "Peer Gynt", "Waiting for Godot", "诗经", "楚辞",
        "唐诗三百首",
        // Philosophy and religion
        "The Republic", "Nicomachean Ethics", "Meditations", "Confessions", "Summa Theologica", "The Prince",
        "Il Principe", "Leviathan", "Ethica", "Essais", "Pensées", "Critique of Pure Reason", "Kritik der reinen Vernunft",
        "Also sprach Zarathustra", "Being and Time", "Sein und Zeit", "Tractatus Logico-Philosophicus",
        "Philosophical Investigations", "The Second Sex", "Le Deuxième Sexe", "Walden", "On Liberty", "Leviathan",
        "A Treatise of Human Nature", "Beyond Good and Evil", "论语", "道德经", "庄子", "孟子", "孙子兵法", "易经",
        "Bhagavad Gita", "Dhammapada", "Tao Te Ching", "The Analects",
        // Science and mathematics
        "Elements", "Στοιχεῖα", "Almagest", "De revolutionibus", "Dialogo", "Principia Mathematica",
        "Philosophiæ Naturalis Principia", "Opticks", "On the Origin of Species", "The Descent of Man",
        "Disquisitiones Arithmeticae", "A Treatise on Electricity and Magnetism", "Relativity",
        "The Structure of Scientific Revolutions", "Silent Spring", "The Selfish Gene", "Gödel, Escher, Bach",
        "A Brief History of Time", "The Feynman Lectures", "Cosmos", "The Double Helix", "Micrographia",
        "Sidereus Nuncius", "De humani corporis fabrica", "天工开物", "本草纲目", "九章算术", "梦溪笔谈",
        "The Art of Computer Programming", "Structure and Interpretation", "On Computable Numbers",
        "A Mathematical Theory of Communication", "Cybernetics",
        // History, society, economics
        "Histories", "The Peloponnesian War", "The Decline and Fall", "The Wealth of Nations", "Das Kapital",
        "Democracy in America", "The Federalist Papers", "Common Sense", "Leviathan", "The Social Contract",
        "Du contrat social", "Muqaddimah", "史记", "资治通鉴", "The Gulag Archipelago", "The Origins of Totalitarianism",
        "A People's History", "Guns, Germs, and Steel", "Orientalism", "The Interpretation of Dreams",
        "Die Traumdeutung", "The Golden Bough", "Tristes Tropiques", "Course in General Linguistics",
        "Ways of Seeing", "The Feminine Mystique", "The Jungle",
        // Ordinary useful books, because he read those too
        "Gray's Anatomy", "The Joy of Cooking", "Larousse Gastronomique", "Roget's Thesaurus",
        "The Elements of Style", "Mrs Beeton's Book of Household Management", "Robert's Rules of Order",
        "The Chicago Manual of Style", "Bartlett's Familiar Quotations", "An Atlas of the World", "Bird Songs",
        "Hoyle's Games", "The Complete Gardener", "Knots", "随园食单", "新华字典",
    ).distinct()

    /** The atlas rectangle of title [i]: u0, v0 (cell bottom), u1, v1 (cell top). */
    fun uv(i: Int): FloatArray {
        val x = (i % COLS) * CELL_W; val y = (i / COLS) * CELL_H
        return floatArrayOf(x.toFloat() / W, 1f - (y + CELL_H).toFloat() / H, (x + CELL_W).toFloat() / W, 1f - y.toFloat() / H)
    }

    /** A cell's length over its height (a spine label keeps it, so the letters are not stretched). */
    const val ASPECT = CELL_W.toFloat() / CELL_H

    private var texture: TextureResource? = null
    private var painting = false
    private val waiting = ArrayList<(TextureResource) -> Unit>()

    /** [f] gets the painted titles on the main thread (at once if they are ready). Main thread. */
    fun onTexture(f: (TextureResource) -> Unit) {
        texture?.let { f(it); return }
        waiting += f
        if (painting) return
        painting = true
        val main = Handler(Looper.getMainLooper())
        Thread {
            val t0 = System.nanoTime()
            val tex = runCatching { paint() }.onFailure { Log.w(Game.TAG, "spines: no titles", it) }.getOrNull()
            main.post {
                painting = false
                if (tex == null) return@post
                texture = tex
                Log.i(Game.TAG, "spines: ${TITLES.size} titles painted in %.0f ms".format((System.nanoTime() - t0) / 1e6))
                waiting.forEach { runCatching { it(tex) } }; waiting.clear()
            }
        }.apply { name = "spine-titles"; priority = Thread.MIN_PRIORITY }.start()
    }

    private fun upright(s: String) = s.any { it.code in 0x3040..0x30FF || it.code in 0x4E00..0x9FFF }

    private fun paint(): TextureResource {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val serif = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        val crisp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = serif; textAlign = Paint.Align.CENTER }
        val room = CELL_W * 0.9f
        for ((i, title) in TITLES.withIndex()) {
            if (i >= COLS * ROWS) break
            val x0 = (i % COLS) * CELL_W; val y0 = (i / COLS) * CELL_H
            val cy = y0 + CELL_H / 2f
            if (upright(title)) {
                // A character under a character: each turned a quarter left, so it stands up on the spine.
                val step = minOf(CELL_H * 0.86f, room / title.length)
                crisp.textSize = step * 0.92f
                val first = x0 + CELL_W / 2f - step * (title.length - 1) / 2f
                for ((k, ch) in title.withIndex()) {
                    val cx = first + k * step
                    canvas.save(); canvas.rotate(-90f, cx, cy)
                    val base = cy - (crisp.descent() + crisp.ascent()) / 2f
                    canvas.drawText(ch.toString(), cx, base, crisp)
                    canvas.restore()
                }
            } else {
                var size = CELL_H * 0.7f
                crisp.textSize = size
                val wide = crisp.measureText(title)
                if (wide > room) size *= room / wide
                crisp.textSize = size
                val base = cy - (crisp.descent() + crisp.ascent()) / 2f
                canvas.drawText(title, x0 + CELL_W / 2f, base, crisp)
            }
        }
        // Straight alpha, as the texture reads it.
        val px = IntArray(W * H)
        bmp.getPixels(px, 0, W, 0, 0, W, H)
        bmp.recycle()
        val straight = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        straight.isPremultiplied = false
        straight.setPixels(px, 0, W, 0, 0, W, H)
        val option = TextureCreateOption().apply { name = "spine-titles"; mipmapMode = TextureMipmapMode.GENERATE_ALL }
        return TextureResource.create(straight, option).apply { toGlobal() }.also { straight.recycle() }
    }

}
