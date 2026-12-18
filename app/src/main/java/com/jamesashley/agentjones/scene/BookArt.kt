package com.jamesashley.agentjones.scene

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout as TextLayout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * The textures of the Fielding that comes off the library's shelf in chapter 4 ([Exhibit]), painted once off the main
 * thread (owner, 17 Dec: "make it look much more detailed and realistic"). A calf binding of 1749: oxblood leather with
 * its grain, rubbed corners and blind-tooled rules, gilt title and fleurons; a rounded spine with five raised bands and
 * a dark title label; marbled endpapers; sprinkled page edges; the first edition's title page; and the opening of
 * Book I, chapter I, on the leaves that riffle (all public domain, 1749).
 *
 * Every bitmap is portrait at the book's 16 : 22 (cover, title page, leaf), or sized for its face. Shading is painted
 * in (the materials are unlit).
 */
object BookArt {
    class Set(val cover: Bitmap, val gilt: Bitmap, val spine: Bitmap, val leather: Bitmap, val edge: Bitmap,
              val endpaper: Bitmap, val title: Bitmap, val leaf: Bitmap, val last: Bitmap)

    private const val W = 512
    private const val H = 704
    private val OXBLOOD = Color.rgb(92, 36, 24)
    private val INK = Color.rgb(38, 30, 24)
    private val PAPER = Color.rgb(236, 225, 196)
    private val serif: Typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
    private val serifBold: Typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
    private val serifItalic: Typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)

    fun paint(): Set = Set(cover(), gilt(alone = true), spine(), leather(128, 128, 7), edge(), endpaper(), titlePage(), leaf(), lastLeaf())

    // ---------------------------------------------------------------- leather

    /** Calf: a mottled ground, fine grain, a few scuffs, the edges and corners rubbed paler. */
    private fun leatherOn(c: Canvas, w: Int, h: Int, seed: Int, rub: Boolean = true) {
        val r = Random(seed)
        c.drawColor(OXBLOOD)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Mottling: soft dark and light clouds.
        repeat(26) {
            val x = r.nextFloat() * w; val y = r.nextFloat() * h; val rad = (0.08f + r.nextFloat() * 0.25f) * maxOf(w, h)
            val dark = r.nextBoolean()
            val col = if (dark) Color.argb(46, 40, 12, 6) else Color.argb(30, 150, 70, 44)
            p.shader = RadialGradient(x, y, rad, col, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            c.drawCircle(x, y, rad, p)
        }
        p.shader = null
        // Grain: thousands of tiny pores and highlights.
        repeat(w * h / 22) {
            val x = r.nextFloat() * w; val y = r.nextFloat() * h
            p.color = if (r.nextFloat() < 0.6f) Color.argb(60 + r.nextInt(50), 30, 8, 4) else Color.argb(30 + r.nextInt(30), 170, 90, 60)
            c.drawCircle(x, y, 0.5f + r.nextFloat() * 0.9f, p)
        }
        // Scuffs: short pale scratches.
        p.strokeWidth = 1f; p.style = Paint.Style.STROKE
        repeat(18) {
            val x = r.nextFloat() * w; val y = r.nextFloat() * h; val a = r.nextFloat() * 6.28f; val l = 6f + r.nextFloat() * 26f
            p.color = Color.argb(40 + r.nextInt(40), 190, 120, 90)
            c.drawLine(x, y, x + cos(a) * l, y + sin(a) * l, p)
        }
        p.style = Paint.Style.FILL
        if (rub) {
            // Rubbed edges and corners: paler and browner where hands have held it.
            val edgeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = w * 0.05f; color = Color.argb(70, 150, 84, 52); maskFilter = BlurMaskFilter(w * 0.03f, BlurMaskFilter.Blur.NORMAL) }
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), edgeP)
            for ((x, y) in listOf(0f to 0f, w.toFloat() to 0f, 0f to h.toFloat(), w.toFloat() to h.toFloat())) {
                p.shader = RadialGradient(x, y, w * 0.16f, Color.argb(120, 160, 96, 62), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                c.drawCircle(x, y, w * 0.16f, p)
            }
            p.shader = null
        }
        // A soft fall-off of light toward the bottom, as if lit from above.
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), Color.argb(26, 255, 220, 190), Color.argb(46, 0, 0, 0), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    }

    private fun leather(w: Int, h: Int, seed: Int): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { leatherOn(Canvas(it), w, h, seed) }

    /** Gold leaf: a warm gradient, bright along the top of each stroke. */
    private fun giltPaint(h: Float, alone: Boolean) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = if (alone) null else LinearGradient(0f, 0f, 0f, h, intArrayOf(Color.rgb(246, 214, 128), Color.rgb(196, 146, 60), Color.rgb(236, 196, 104), Color.rgb(150, 104, 36)),
            floatArrayOf(0f, 0.35f, 0.6f, 1f), Shader.TileMode.MIRROR)
        color = if (alone) Color.WHITE else Color.rgb(214, 170, 82)
    }

    /** A blind-tooled rule: pressed dark, with a pale lip on its lower edge. */
    private fun blindRect(c: Canvas, inset: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.4f }
        p.color = Color.argb(150, 30, 8, 4); c.drawRect(inset, inset, W - inset, H - inset, p)
        p.color = Color.argb(60, 200, 130, 100); p.strokeWidth = 1f; c.drawRect(inset + 1.6f, inset + 1.6f, W - inset + 1.6f, H - inset + 1.6f, p)
    }

    /** The gilt of the front cover: a ruled frame, fleurons at its corners, a central lozenge, the title and author. */
    private fun giltOn(c: Canvas, alone: Boolean) {
        val g = giltPaint(H.toFloat(), alone)
        val line = Paint(g).apply { style = Paint.Style.STROKE; strokeWidth = 2.6f }
        val inset = 46f
        c.drawRect(inset, inset, W - inset, H - inset, line)
        line.strokeWidth = 1.2f; c.drawRect(inset + 7f, inset + 7f, W - inset - 7f, H - inset - 7f, line)
        // Fleurons: a small four-petalled flower with a dot, at each corner of the frame.
        for ((x, y) in listOf(inset to inset, W - inset to inset, inset to H - inset, W - inset to H - inset)) fleuron(c, x, y, 11f, g)
        // The lozenge in the middle, in a ring of dots.
        val cx = W / 2f; val cy = H * 0.56f
        val lz = Path().apply { moveTo(cx, cy - 40f); lineTo(cx + 26f, cy); lineTo(cx, cy + 40f); lineTo(cx - 26f, cy); close() }
        line.strokeWidth = 2f; c.drawPath(lz, line)
        fleuron(c, cx, cy, 9f, g)
        for (k in 0 until 16) { val a = k * 6.283f / 16; c.drawCircle(cx + cos(a) * 54f, cy + sin(a) * 66f, 2.2f, g) }
        // Title and author.
        val t = TextPaint(g).apply { typeface = serifBold; textAlign = Paint.Align.CENTER }
        fun row(s: String, y: Float, size: Float, spacing: Float = 0.12f, face: Typeface = serifBold) { t.textSize = size; t.letterSpacing = spacing; t.typeface = face; c.drawText(s, cx, y, t) }
        row("THE HISTORY OF", 128f, 22f, 0.22f)
        row("TOM JONES,", 176f, 46f, 0.06f)
        row("A FOUNDLING", 214f, 24f, 0.24f)
        line.strokeWidth = 1.6f; c.drawLine(cx - 70f, 236f, cx + 70f, 236f, line)
        row("HENRY FIELDING", H - 92f, 20f, 0.2f)
    }

    private fun fleuron(c: Canvas, x: Float, y: Float, r: Float, p: Paint) {
        for (k in 0 until 4) {
            val a = k * 1.5708f + 0.785f
            c.drawOval(x + cos(a) * r * 0.55f - r * 0.32f, y + sin(a) * r * 0.55f - r * 0.32f, x + cos(a) * r * 0.55f + r * 0.32f, y + sin(a) * r * 0.55f + r * 0.32f, p)
        }
        c.drawCircle(x, y, r * 0.22f, p)
    }

    private fun cover(): Bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b)
        leatherOn(c, W, H, 3)
        blindRect(c, 20f); blindRect(c, 28f)
        giltOn(c, alone = false)
        // The gilt is worn through in places: leather shows again.
        val r = Random(5); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(160) { p.color = Color.argb(150, 80, 30, 20); c.drawCircle(r.nextFloat() * W, r.nextFloat() * H, 0.6f + r.nextFloat() * 1.4f, p) }
    }

    /** The gilt alone, white on transparent: the glint that pulses over the cover while it hangs in the air. */
    private fun gilt(alone: Boolean): Bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888).also { giltOn(Canvas(it), alone) }

    // ---------------------------------------------------------------- spine

    /** The spine, 128 across (back to front) by 704: raised bands, gilt panels, a dark title label. */
    private fun spine(): Bitmap {
        val w = 128; val h = H
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b)
            leatherOn(c, w, h, 11)
            // Rounded: darker toward both edges, as the spine turns away.
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader = LinearGradient(0f, 0f, w.toFloat(), 0f, intArrayOf(Color.argb(120, 0, 0, 0), Color.TRANSPARENT, Color.argb(20, 255, 220, 190), Color.TRANSPARENT, Color.argb(120, 0, 0, 0)),
                floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
            val g = giltPaint(h.toFloat(), false)
            val gl = Paint(g).apply { style = Paint.Style.STROKE; strokeWidth = 1.6f }
            // Five raised bands, each a dark ridge with a lit top, gilt rules either side.
            val bands = (1..5).map { h * (0.12f + 0.155f * (it - 1)) + 36f }
            for (y in bands) {
                p.color = Color.argb(150, 30, 8, 4); c.drawRect(0f, y - 7f, w.toFloat(), y + 7f, p)
                p.color = Color.argb(90, 190, 120, 90); c.drawRect(0f, y - 7f, w.toFloat(), y - 4f, p)
                c.drawLine(6f, y - 11f, w - 6f, y - 11f, gl); c.drawLine(6f, y + 11f, w - 6f, y + 11f, gl)
            }
            // The panels between: the second holds the title label, the third the author, the others a fleuron.
            val panels = listOf(24f) + bands
            for (k in 0 until panels.size - 1) {
                val top = panels[k] + 12f; val bot = panels[k + 1] - 12f; val mid = (top + bot) / 2
                when (k) {
                    1 -> {
                        p.color = Color.rgb(34, 18, 14); c.drawRect(10f, top + 6f, w - 10f, bot - 6f, p)
                        c.drawRect(13f, top + 9f, w - 13f, bot - 9f, gl)
                        val t = TextPaint(g).apply { typeface = serifBold; textAlign = Paint.Align.CENTER; textSize = 19f; letterSpacing = 0.06f }
                        c.drawText("TOM", w / 2f, mid - 4f, t); c.drawText("JONES", w / 2f, mid + 20f, t)
                    }
                    2 -> {
                        val t = TextPaint(g).apply { typeface = serifBold; textAlign = Paint.Align.CENTER; textSize = 15f; letterSpacing = 0.08f }
                        c.drawText("FIELDING", w / 2f, mid + 5f, t)
                    }
                    3 -> {
                        val t = TextPaint(g).apply { typeface = serifBold; textAlign = Paint.Align.CENTER; textSize = 15f }
                        c.drawText("VOL. I.", w / 2f, mid + 5f, t)
                    }
                    else -> fleuron(c, w / 2f, mid, 12f, g)
                }
            }
        }
    }

    // ---------------------------------------------------------------- paper

    private fun paperOn(c: Canvas, w: Int, h: Int, seed: Int) {
        val r = Random(seed)
        c.drawColor(PAPER)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Laid paper: faint chain lines; and foxing, the brown spots of age.
        p.color = Color.argb(14, 120, 100, 60)
        for (x in 0 until w step 34) c.drawRect(x.toFloat(), 0f, x + 1.5f, h.toFloat(), p)
        repeat(14) {
            val x = r.nextFloat() * w; val y = r.nextFloat() * h; val rad = 3f + r.nextFloat() * 12f
            p.shader = RadialGradient(x, y, rad, Color.argb(70, 150, 100, 50), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            c.drawCircle(x, y, rad, p)
        }
        p.shader = null
        // Toned toward the edges.
        val e = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = w * 0.06f; color = Color.argb(60, 170, 130, 70); maskFilter = BlurMaskFilter(w * 0.04f, BlurMaskFilter.Blur.NORMAL) }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), e)
    }

    /** The first edition's title page (London, Andrew Millar, 1749). */
    private fun titlePage(): Bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b)
        paperOn(c, W, H, 21)
        val t = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textAlign = Paint.Align.CENTER }
        val rule = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; strokeWidth = 1.2f }
        val cx = W / 2f
        var y = 92f
        fun row(s: String, size: Float, face: Typeface = serif, spacing: Float = 0.08f, gap: Float = 1.25f) {
            t.textSize = size; t.typeface = face; t.letterSpacing = spacing; y += size * gap * 0.82f; c.drawText(s, cx, y, t); y += size * 0.25f
        }
        fun ruleLine(wide: Float = 120f, double: Boolean = false) { y += 10f; c.drawLine(cx - wide, y, cx + wide, y, rule); if (double) c.drawLine(cx - wide, y + 4f, cx + wide, y + 4f, rule); y += 10f }
        row("THE", 22f, serif, 0.3f)
        row("HISTORY", 40f, serif, 0.16f)
        row("OF", 18f)
        row("TOM JONES,", 46f, serifBold, 0.06f)
        row("A", 18f)
        row("FOUNDLING.", 30f, serif, 0.14f)
        ruleLine()
        row("In SIX VOLUMES.", 20f)
        ruleLine()
        row("By HENRY FIELDING, Esq;", 20f)
        ruleLine(90f)
        row("— Mores hominum multorum vidit. —", 16f, serifItalic, 0.02f)
        ruleLine(90f)
        row("VOL. I.", 22f, serif, 0.12f)
        ruleLine(150f, double = true)
        row("LONDON:", 20f, serif, 0.2f)
        row("Printed for A. MILLAR, over-against", 15f, serif, 0.04f)
        row("Catharine-street in the Strand.", 15f, serif, 0.04f)
        row("MDCCXLIX.", 20f, serif, 0.18f)
    }

    /** A leaf of Book I, chapter I: running head, chapter heading, the opening paragraph, the page number. */
    private fun leaf(): Bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b)
        paperOn(c, W, H, 31)
        val t = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; typeface = serif }
        t.textSize = 14f; t.letterSpacing = 0.12f
        c.drawText("THE HISTORY OF", 52f, 54f, t)
        t.textAlign = Paint.Align.RIGHT; c.drawText("A FOUNDLING.", W - 52f, 54f, t); t.textAlign = Paint.Align.LEFT
        c.drawLine(52f, 64f, W - 52f, 64f, Paint(t).apply { strokeWidth = 1f })
        t.textAlign = Paint.Align.CENTER
        t.textSize = 22f; t.letterSpacing = 0.14f; c.drawText("BOOK I.", W / 2f, 106f, t)
        t.textSize = 17f; c.drawText("CHAP. I.", W / 2f, 136f, t)
        t.typeface = serifItalic; t.textSize = 15f; t.letterSpacing = 0.02f
        c.drawText("The Introduction to the Work, or Bill of Fare to the Feast.", W / 2f, 162f, t)
        val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; typeface = serif; textSize = 17.5f }
        val text = "AN author ought to consider himself, not as a gentleman who gives a private or eleemosynary treat, " +
            "but rather as one who keeps a public ordinary, at which all persons are welcome for their money. In the former " +
            "case, it is well known that the entertainer provides what fare he pleases; and though this should be very " +
            "indifferent, and utterly disagreeable to the taste of his company, they must not find any fault; nay, on the " +
            "contrary, good breeding forces them outwardly to approve and to commend whatever is set before them. Now the " +
            "contrary of this happens to the master of an ordinary. Men who pay for what they eat will insist on gratifying " +
            "their palates, however nice and whimsical these may prove; and if every thing is not agreeable to their taste, " +
            "will challenge a right to censure, to abuse, and to d—n their dinner without controul."
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, body, W - 104)
            .setAlignment(TextLayout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.28f)
            .setJustificationMode(android.text.Layout.JUSTIFICATION_MODE_INTER_WORD).build()
        c.save(); c.translate(52f, 186f); layout.draw(c); c.restore()
        t.typeface = serif; t.textSize = 15f; c.drawText("1", W / 2f, H - 40f, t)
    }

    /**
     * The last page (page 800), on the back of every leaf: once the book has been read the leaves lie on the left with
     * their backs up, and they showed page 1 again (owner, 18 Dec). The novel's own last paragraph, Book XVIII,
     * Chapter the Last (1749), and FINIS.
     */
    private fun lastLeaf(): Bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b)
        paperOn(c, W, H, 37)
        val t = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; typeface = serif }
        t.textSize = 14f; t.letterSpacing = 0.12f
        c.drawText("THE HISTORY OF", 52f, 54f, t)
        t.textAlign = Paint.Align.RIGHT; c.drawText("A FOUNDLING.", W - 52f, 54f, t); t.textAlign = Paint.Align.LEFT
        c.drawLine(52f, 64f, W - 52f, 64f, Paint(t).apply { strokeWidth = 1f })
        val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; typeface = serif; textSize = 17.5f }
        val text = "To conclude, as there are not to be found a worthier man and woman, than this fond couple, so neither can " +
            "any be imagined more happy. They preserve the purest and tenderest affection for each other, an affection daily " +
            "encreased and confirmed by mutual endearments and mutual esteem. Nor is their conduct towards their relations and " +
            "friends less amiable than towards one another. And such is their condescension, their indulgence, and their " +
            "beneficence to those below them, that there is not a neighbour, a tenant, or a servant, who doth not most " +
            "gratefully bless the day when Mr Jones was married to his Sophia."
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, body, W - 104)
            .setAlignment(TextLayout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.28f)
            .setJustificationMode(android.text.Layout.JUSTIFICATION_MODE_INTER_WORD).build()
        c.save(); c.translate(52f, 96f); layout.draw(c); c.restore()
        val y = 96f + layout.height + 64f
        t.textAlign = Paint.Align.CENTER; t.textSize = 24f; t.letterSpacing = 0.3f
        c.drawText("FINIS.", W / 2f, y, t)
        val rule = Paint(t).apply { strokeWidth = 1f }
        c.drawLine(W / 2f - 60f, y + 22f, W / 2f + 60f, y + 22f, rule)
        t.textSize = 15f; t.letterSpacing = 0f; c.drawText("800", W / 2f, H - 40f, t)
    }

    /** Marbled endpaper: a blue ground combed through with red, ochre and white veins. */
    private fun endpaper(): Bitmap {
        val w = 256; val h = 352; val r = Random(41)
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b)
            c.drawColor(Color.rgb(46, 66, 104))
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
            val colours = intArrayOf(Color.rgb(150, 46, 38), Color.rgb(196, 156, 74), Color.rgb(224, 214, 190), Color.rgb(28, 40, 70))
            repeat(170) {
                p.color = colours[r.nextInt(colours.size)]; p.alpha = 80 + r.nextInt(90); p.strokeWidth = 1.5f + r.nextFloat() * 4.5f
                val x0 = r.nextFloat() * w; val y0 = r.nextFloat() * h
                val path = Path().apply {
                    moveTo(x0, y0)
                    // Combed: each vein drifts mostly downward, swirling side to side.
                    var x = x0; var y = y0
                    repeat(4) { val dx = (r.nextFloat() - 0.5f) * 40f; val dy = 10f + r.nextFloat() * 26f; quadTo(x + dx * 1.8f, y + dy / 2, x + dx, y + dy); x += dx; y += dy }
                }
                c.drawPath(path, p)
            }
        }
    }

    /** The page edges: cream with the fine lines of the leaves, sprinkled red as bookbinders did. Lines run along v. */
    private fun edge(): Bitmap {
        val w = 64; val h = 256; val r = Random(51)
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b)
            c.drawColor(Color.rgb(226, 212, 176))
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            for (x in 0 until w) { p.color = Color.argb(20 + r.nextInt(50), 110, 90, 60); c.drawRect(x.toFloat(), 0f, x + 0.6f, h.toFloat(), p) }
            repeat(500) { p.color = Color.argb(160, 160, 40, 30); c.drawCircle(r.nextFloat() * w, r.nextFloat() * h, 0.5f + r.nextFloat() * 0.8f, p) }
        }
    }
}
