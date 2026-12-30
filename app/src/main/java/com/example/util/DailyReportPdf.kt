package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream

/** Rapport A4 à fond blanc : texte réparti sur plusieurs pages, sans jamais tronquer une ligne. */
object DailyReportPdf {
    private const val W = 595f
    private const val H = 842f
    private const val M = 32f
    private const val BOTTOM = 800f
    private const val LINE = 13f

    private val INK = Color.parseColor("#111827")
    private val GRAY = Color.parseColor("#4B5563")
    private val BLUE = Color.parseColor("#1D4ED8")
    private val SOFT = Color.parseColor("#EFF4FF")
    private val RULE = Color.parseColor("#D1D5DB")

    private val BRIGHT = listOf("#1557FF", "#00A844", "#FF6A00", "#8B2CF5", "#00A6A6", "#E6007E")

    private fun tint(color: Int, amount: Float) = Color.rgb(
        (255 - (255 - Color.red(color)) * amount).toInt(),
        (255 - (255 - Color.green(color)) * amount).toInt(),
        (255 - (255 - Color.blue(color)) * amount).toInt()
    )

    private fun tone(tone: Tone) = Color.parseColor(
        when (tone) {
            Tone.NORMAL -> "#111827"
            Tone.GOOD -> "#15803D"
            Tone.BAD -> "#B91C1C"
            Tone.WARN -> "#C2410C"
            Tone.INFO -> "#6D28D9"
        }
    )

    fun write(out: OutputStream, report: DailyReport, storeName: String, logo: Bitmap?) {
        val doc = PdfDocument()
        var number = 0
        var page: PdfDocument.Page? = null
        lateinit var c: Canvas
        var y = 0f

        fun paint(color: Int, size: Float = 10f, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textSize = size
                textAlign = align
                typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
            }
        fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

        fun wrap(value: String, p: Paint, width: Float): List<String> {
            val lines = mutableListOf<String>()
            var line = ""
            value.replace('\n', ' ').split(' ').forEach { word ->
                var rest = word
                val candidate = if (line.isEmpty()) rest else "$line $rest"
                if (p.measureText(candidate) <= width) {
                    line = candidate
                } else {
                    if (line.isNotEmpty()) lines += line
                    while (rest.length > 1 && p.measureText(rest) > width) {
                        var cut = rest.length - 1
                        while (cut > 1 && p.measureText(rest.substring(0, cut)) > width) cut--
                        lines += rest.substring(0, cut)
                        rest = rest.substring(cut)
                    }
                    line = rest
                }
            }
            lines += line
            return lines
        }

        fun finish() {
            page?.let {
                c.drawLine(M, BOTTOM + 8f, W - M, BOTTOM + 8f, fill(RULE))
                c.drawText("${report.number} · $storeName", M, H - 18f, paint(GRAY, 7.5f))
                c.drawText("Page $number", W - M, H - 18f, paint(GRAY, 7.5f, align = Paint.Align.RIGHT))
                doc.finishPage(it)
            }
            page = null
        }

        fun newPage() {
            finish()
            number++
            val started = doc.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), number).create())
            page = started
            c = started.canvas
            y = M
        }

        fun need(height: Float) {
            if (y + height > BOTTOM) newPage()
        }

        newPage()
        DailyReportSummaryPage.draw(c, report.dashboard, logo, report.number)
        doc.finishPage(page!!)
        page = null
        newPage()
        var accent = BLUE
        var section = 0
        var x = M
        if (logo != null) {
            val scale = minOf(56f / logo.width, 56f / logo.height)
            c.drawBitmap(logo, null, RectF(M, y, M + logo.width * scale, y + logo.height * scale), Paint(Paint.FILTER_BITMAP_FLAG))
            x += 68f
        }
        wrap(storeName.uppercase(), paint(INK, 16f, true), W - M - x).take(2).forEach {
            c.drawText(it, x, y + 18f, paint(INK, 16f, true))
            y += 18f
        }
        c.drawText("RAPPORT JOURNALIER · DIRECTION & CONTRÔLE COMMERCIAL", x, y + 16f, paint(BLUE, 10f, true))
        c.drawText("${report.periodLabel} · ${report.number}", x, y + 30f, paint(GRAY, 9f))
        y = maxOf(y + 38f, M + 62f)
        c.drawRect(M, y, W - M, y + 2f, fill(BLUE))
        y += 10f

        var row = 0
        report.blocks.forEach { block ->
            when (block) {
                is Block.Heading -> {
                    need(70f)
                    y += 8f
                    accent = if (block.color.isNotEmpty()) Color.parseColor(block.color) else BRIGHT[section++ % BRIGHT.size].let { Color.parseColor(it) }
                    c.drawRoundRect(RectF(M, y, W - M, y + 22f), 6f, 6f, fill(accent))
                    c.drawText(block.title.uppercase(), M + 10f, y + 15f, paint(Color.WHITE, 11f, true))
                    y += 27f
                }
                is Block.Note -> {
                    val p = paint(tone(block.tone))
                    wrap(block.text, p, W - 2 * M - 8f).forEach {
                        need(LINE)
                        c.drawText(it, M + 4f, y + 9f, p)
                        y += LINE
                    }
                    y += 4f
                }
                is Block.Values -> {
                    block.rows.forEach { (label, value, t) ->
                        val vp = paint(tone(t), 10f, true)
                        val labels = wrap(label, paint(GRAY), 185f)
                        val values = wrap(value, vp, W - 2 * M - 200f)
                        for (i in 0 until maxOf(labels.size, values.size)) {
                            need(LINE)
                            labels.getOrNull(i)?.let { c.drawText(it, M + 4f, y + 9f, paint(GRAY)) }
                            values.getOrNull(i)?.let { c.drawText(it, M + 196f, y + 9f, vp) }
                            y += LINE
                        }
                        c.drawLine(M, y + 2f, W - M, y + 2f, fill(RULE))
                        y += 5f
                    }
                    y += 3f
                }
                is Block.Table -> {
                    val total = block.weights.sum()
                    val widths = block.weights.map { it / total * (W - 2 * M) }
                    fun drawRow(cells: List<String>, header: Boolean) {
                        val p = paint(INK, 9f, header)
                        val wrapped = cells.mapIndexed { i, cell -> wrap(cell, p, widths[i] - 7f) }
                        var index = 0
                        val count = wrapped.maxOf { it.size }
                        while (index < count) {
                            val room = ((BOTTOM - y - 4f) / LINE).toInt()
                            if (room < 1) {
                                newPage()
                                if (!header) drawRow(block.headers, true)
                                continue
                            }
                            val take = minOf(room, count - index)
                            val height = take * LINE + 4f
                            if (header) c.drawRect(M, y, W - M, y + height, fill(tint(accent, 0.28f)))
                            else if (row % 2 == 1) c.drawRect(M, y, W - M, y + height, fill(tint(accent, 0.09f)))
                            var left = M
                            wrapped.forEachIndexed { i, lines ->
                                lines.drop(index).take(take).forEachIndexed { j, text -> c.drawText(text, left + 3f, y + 10f + j * LINE, p) }
                                left += widths[i]
                            }
                            y += height
                            c.drawLine(M, y, W - M, y, fill(RULE))
                            index += take
                        }
                    }
                    need(40f)
                    row = 0
                    drawRow(block.headers, true)
                    block.rows.forEach { drawRow(it, false); row++ }
                    y += 8f
                }
            }
        }

        need(100f)
        y += 16f
        c.drawText("Signature du responsable", M, y + 10f, paint(INK, 9.5f, true))
        c.drawText("Validation du patron", W - M, y + 10f, paint(INK, 9.5f, true, Paint.Align.RIGHT))
        c.drawLine(M, y + 70f, M + 200f, y + 70f, fill(INK))
        c.drawLine(W - M - 200f, y + 70f, W - M, y + 70f, fill(INK))

        finish()
        doc.writeTo(out)
        doc.close()
    }
}
