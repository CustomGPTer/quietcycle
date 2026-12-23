// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.res.ResourcesCompat
import uk.jj.quietcycle.R
import uk.jj.quietcycle.logic.CardSpec
import uk.jj.quietcycle.logic.Report
import uk.jj.quietcycle.logic.ReportTable
import java.io.ByteArrayOutputStream

/**
 * Draws the two things that leave the app as files: the report for a GP (an A4 PDF) and the share card (a picture).
 * Both are drawn with the phone's own graphics. Nothing is uploaded to make them.
 */
object Documents {
    const val PAGE_W = 595
    const val PAGE_H = 842
    private const val M = 46f
    private const val BOTTOM = PAGE_H - 64f

    private const val INK = 0xFF221C28.toInt()
    private const val SOFT = 0xFF675F6C.toInt()
    private const val FAINT = 0xFF9B939F.toInt()
    private const val LINE = 0xFFE3DAD1.toInt()
    private const val ROSE = 0xFFB5506F.toInt()

    private class Fonts(c: Context) {
        val serif: Typeface = ResourcesCompat.getFont(c, R.font.newsreader_semibold) ?: Typeface.SERIF
        val serifMedium: Typeface = ResourcesCompat.getFont(c, R.font.newsreader_medium) ?: Typeface.SERIF
        val body: Typeface = ResourcesCompat.getFont(c, R.font.dmsans_regular) ?: Typeface.SANS_SERIF
        val medium: Typeface = ResourcesCompat.getFont(c, R.font.dmsans_medium) ?: Typeface.SANS_SERIF
        val semi: Typeface = ResourcesCompat.getFont(c, R.font.dmsans_semibold) ?: Typeface.SANS_SERIF
    }

    private fun paint(face: Typeface, size: Float, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = face; textSize = size; this.color = color }

    /** Breaks text into lines no wider than [width]. A single word that is too long is split. */
    fun wrap(text: String, paint: Paint, width: Float): List<String> {
        val out = ArrayList<String>()
        for (para in text.split('\n')) {
            var line = ""
            for (word in para.split(' ').filter { it.isNotEmpty() }) {
                var w = word
                while (paint.measureText(w) > width && w.length > 1) {
                    if (line.isNotEmpty()) { out += line; line = "" }
                    val n = paint.breakText(w, true, width, null).coerceAtLeast(1)
                    out += w.substring(0, n); w = w.substring(n)
                }
                val trial = if (line.isEmpty()) w else "$line $w"
                if (paint.measureText(trial) <= width) line = trial else { out += line; line = w }
            }
            out += line
        }
        return out.ifEmpty { listOf("") }
    }

    private interface Sink { fun start(): Canvas; fun finish() }

    /** Lays the report out across as many pages as it needs and returns the page count. */
    private fun draw(context: Context, r: Report, sink: Sink, total: Int): Int {
        val f = Fonts(context)
        val w = PAGE_W - 2 * M
        var canvas = sink.start()
        var page = 1
        var y = M

        val foot = paint(f.body, 7.6f, FAINT)
        val rule = Paint().apply { color = LINE; strokeWidth = 0.7f }
        fun footer() {
            canvas.drawLine(M, BOTTOM + 14f, PAGE_W - M, BOTTOM + 14f, rule)
            wrap(r.footer, foot, w - 70f).forEachIndexed { i, l -> canvas.drawText(l, M, BOTTOM + 27f + i * 10f, foot) }
            val label = if (total > 0) "Page $page of $total" else "Page $page"
            canvas.drawText(label, PAGE_W - M - foot.measureText(label), BOTTOM + 27f, foot)
        }
        fun newPage() { footer(); sink.finish(); canvas = sink.start(); page++; y = M }
        fun need(h: Float) { if (y + h > BOTTOM) newPage() }

        fun lines(text: String, p: Paint, x: Float, width: Float, leading: Float) {
            for (l in wrap(text, p, width)) { need(leading); y += leading; canvas.drawText(l, x, y - leading * 0.28f, p) }
        }
        fun heading(text: String) {
            need(54f); y += 20f
            val p = paint(f.serif, 14.5f, INK)
            y += 18f; canvas.drawText(text, M, y - 4f, p); y += 4f
        }

        // Title block
        canvas.drawRect(M, y, M + 34f, y + 3f, Paint().apply { color = ROSE })
        y += 16f
        lines(r.title, paint(f.serif, 24f, INK), M, w, 29f)
        if (r.name.isNotEmpty()) { y += 2f; lines(r.name, paint(f.medium, 11.5f, INK), M, w, 16f) }
        y += 2f
        lines("${r.made}. ${r.covers}.", paint(f.body, 9.5f, SOFT), M, w, 13.5f)
        y += 12f

        // Facts
        val label = paint(f.body, 10f, SOFT); val value = paint(f.medium, 10f, INK)
        for ((k, v) in r.facts) {
            val vl = wrap(v, value, w * 0.5f)
            val h = 9f + vl.size * 13.5f
            need(h)
            canvas.drawLine(M, y, PAGE_W - M, y, rule)
            canvas.drawText(k, M, y + 15.5f, label)
            vl.forEachIndexed { i, l -> canvas.drawText(l, M + w * 0.5f, y + 15.5f + i * 13.5f, value) }
            y += h
        }
        if (r.facts.isNotEmpty()) canvas.drawLine(M, y, PAGE_W - M, y, rule)

        if (r.counts.isNotEmpty()) {
            heading("Logged in this time")
            val p = paint(f.body, 10f, INK); val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ROSE }
            for (c in r.counts) {
                val ls = wrap(c, p, w - 14f)
                need(ls.size * 14f + 3f)
                canvas.drawCircle(M + 3f, y + 9.5f, 2f, dot)
                ls.forEach { l -> y += 14f; canvas.drawText(l, M + 14f, y - 1f, p) }
                y += 3f
            }
        }

        fun table(t: ReportTable) {
            heading(t.title)
            val hp = paint(f.semi, 7.8f, SOFT).apply { letterSpacing = 0.06f }
            val cp = paint(f.body, 9.5f, INK); val first = paint(f.medium, 9.5f, INK)
            val xs = FloatArray(t.widths.size); var acc = M
            t.widths.forEachIndexed { i, share -> xs[i] = acc; acc += w * share }
            fun head() {
                need(22f)
                t.head.forEachIndexed { i, h -> canvas.drawText(h.uppercase(), xs[i], y + 11f, hp) }
                y += 17f
                canvas.drawLine(M, y, PAGE_W - M, y, Paint().apply { color = SOFT; strokeWidth = 0.7f })
            }
            head()
            for (row in t.rows) {
                val cells = row.mapIndexed { i, c -> wrap(c, if (i == 0) first else cp, w * t.widths[i] - 8f) }
                val h = cells.maxOf { it.size } * 12.5f + 8f
                if (y + h > BOTTOM) { newPage(); y += 6f; head() }
                cells.forEachIndexed { i, ls -> ls.forEachIndexed { k, l -> canvas.drawText(l, xs[i], y + 14.5f + k * 12.5f, if (i == 0) first else cp) } }
                y += h
                canvas.drawLine(M, y, PAGE_W - M, y, rule)
            }
            t.note?.let { y += 3f; lines(it, paint(f.body, 8.2f, SOFT), M, w, 11.5f) }
        }
        r.tables.forEach(::table)

        if (r.notes.isNotEmpty()) {
            heading("Notes")
            val dp = paint(f.medium, 9.5f, INK); val np = paint(f.body, 9.5f, INK)
            for ((d, n) in r.notes) {
                val ls = wrap(n, np, w - 86f)
                need(13f + 5f)
                ls.forEachIndexed { i, l ->
                    need(13f); y += 13f
                    if (i == 0) canvas.drawText(d, M, y - 1f, dp)
                    canvas.drawText(l, M + 86f, y - 1f, np)
                }
                y += 5f
            }
        }

        if (r.isEmpty) { y += 18f; lines("Nothing has been logged in this time.", paint(f.body, 10.5f, SOFT), M, w, 15f) }
        else if (r.tables.isEmpty() && r.notes.isEmpty() && r.counts.isEmpty()) {
            y += 18f
            lines("${r.loggedDays} ${if (r.loggedDays == 1) "day was" else "days were"} logged in this time. Nothing logged falls under the headings above.", paint(f.body, 10.5f, SOFT), M, w, 15f)
        }

        footer(); sink.finish()
        return page
    }

    private class Counting : Sink {
        private val scratch = Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))
        override fun start() = scratch
        override fun finish() {}
    }

    /** The report as a PDF file. */
    fun pdf(context: Context, r: Report): ByteArray {
        val total = draw(context, r, Counting(), 0)
        val doc = PdfDocument()
        var current: PdfDocument.Page? = null
        var n = 0
        draw(context, r, object : Sink {
            override fun start(): Canvas { n++; current = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, n).create()); return current!!.canvas }
            override fun finish() { doc.finishPage(current) }
        }, total)
        val out = ByteArrayOutputStream()
        doc.writeTo(out); doc.close()
        return out.toByteArray()
    }

    /** The same pages as pictures, for the preview on screen. */
    fun pages(context: Context, r: Report, scale: Float = 2f): List<Bitmap> {
        val total = draw(context, r, Counting(), 0)
        val out = ArrayList<Bitmap>()
        draw(context, r, object : Sink {
            override fun start(): Canvas {
                val b = Bitmap.createBitmap((PAGE_W * scale).toInt(), (PAGE_H * scale).toInt(), Bitmap.Config.ARGB_8888)
                out += b
                return Canvas(b).apply { drawColor(0xFFFFFFFF.toInt()); scale(scale, scale) }
            }
            override fun finish() {}
        }, total)
        return out
    }

    /**
     * A light preview for the screen: the first [maxPages] pages as pictures and the total page count. Later pages are
     * laid out but not drawn, so a long report does not fill the memory. The PDF always has every page.
     */
    fun preview(context: Context, r: Report, scale: Float = 1f, maxPages: Int = 6): Pair<List<Bitmap>, Int> {
        val total = draw(context, r, Counting(), 0)
        val out = ArrayList<Bitmap>()
        val scratch = Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))
        var n = 0
        draw(context, r, object : Sink {
            override fun start(): Canvas {
                n++
                if (n > maxPages) return scratch
                val b = Bitmap.createBitmap((PAGE_W * scale).toInt(), (PAGE_H * scale).toInt(), Bitmap.Config.ARGB_8888)
                out += b
                return Canvas(b).apply { drawColor(0xFFFFFFFF.toInt()); scale(scale, scale) }
            }
            override fun finish() {}
        }, total)
        return out to n
    }

    // ---------------------------------------------------------------- The share card

    const val CARD_W = 1080
    const val CARD_H = 1350

    fun card(context: Context, spec: CardSpec): Bitmap {
        val f = Fonts(context)
        val b = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(0xFFF4EFE9.toInt())
        val card = RectF(60f, 60f, CARD_W - 60f, CARD_H - 60f)
        c.drawRoundRect(card, 72f, 72f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFBF8F5.toInt() })
        c.drawRoundRect(card, 72f, 72f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = LINE; style = Paint.Style.STROKE; strokeWidth = 3f })

        fun centred(text: String, y: Float, p: Paint) = c.drawText(text, (CARD_W - p.measureText(text)) / 2f, y, p)

        centred(spec.heading.uppercase(), 178f, paint(f.semi, 34f, SOFT).apply { letterSpacing = 0.14f })

        val cx = CARD_W / 2f; val cy = 500f; val rad = 232f
        val oval = RectF(cx - rad, cy - rad, cx + rad, cy + rad)
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 34f; color = 0xFFECE5DE.toInt() }
        c.drawArc(oval, 0f, 360f, false, track)
        if (spec.progress > 0f) c.drawArc(oval, -90f, 360f * spec.progress, false, Paint(track).apply { color = ROSE; strokeCap = Paint.Cap.ROUND })
        if (spec.big != null) {
            spec.label?.let { centred(it, cy - 84f, paint(f.semi, 30f, SOFT).apply { letterSpacing = 0.14f }) }
            centred(spec.big, cy + 78f, paint(f.serifMedium, 210f, INK))
        }

        var y = 850f
        spec.lines.forEachIndexed { i, l ->
            val p = if (i == 0) paint(f.serif, 62f, INK) else paint(f.body, 42f, SOFT)
            for (part in wrap(l, p, CARD_W - 240f)) { centred(part, y, p); y += if (i == 0) 74f else 58f }
            y += 6f
        }
        if (spec.note.isNotBlank()) {
            y += 26f
            val p = paint(f.serifMedium, 48f, INK)
            for (part in wrap("“${spec.note}”", p, CARD_W - 260f)) { centred(part, y, p); y += 62f }
        }
        spec.caveat?.let { centred(it, CARD_H - 128f, paint(f.body, 30f, FAINT)) }
        return b
    }

    fun png(b: Bitmap): ByteArray = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}
