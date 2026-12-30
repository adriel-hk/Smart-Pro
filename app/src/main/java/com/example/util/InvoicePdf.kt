package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.local.InvoiceEntity
import com.example.data.local.SaleItemEntity
import com.example.data.local.StoreSettingsEntity
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.io.OutputStream
import java.util.Locale

/** Modèle de facture A4 bleu nuit et or. Les coordonnées sont exprimées sur une page de 826 x 1169. */
object InvoicePdf {
    private const val W = 826f
    private const val H = 1169f
    private const val BOTTOM = 1050f

    private val NAVY = Color.parseColor("#0C1E4A")
    private val BLUE = Color.parseColor("#173C8C")
    private val GOLD = Color.parseColor("#D4A62A")
    private val GOLD_LIGHT = Color.parseColor("#F7DF8E")
    private val INK = Color.parseColor("#0C1E3C")
    private val RED = Color.parseColor("#B42318")
    private val STAMP = Color.parseColor("#1C3FAA")

    fun write(
        out: OutputStream,
        settings: StoreSettingsEntity,
        invoice: InvoiceEntity,
        items: List<SaleItemEntity>,
        logo: Bitmap?,
        country: String,
        services: String,
        changeGiven: Double? = null
    ) {
        val doc = PdfDocument()
        val storeName = settings.storeName.ifBlank { "Ma boutique" }
        val issuer = invoice.issuedByName.ifBlank { "—" }
        val slogan = settings.slogan.trim()
        var pageNumber = 0
        var page: PdfDocument.Page? = null
        lateinit var c: Canvas

        fun text(color: Int, size: Float, bold: Boolean = false, serif: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textSize = size
                textAlign = align
                typeface = Typeface.create(if (serif) Typeface.SERIF else Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
            }
        fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        fun stroke(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = width
        }
        fun gradient(x0: Float, x1: Float, from: Int, to: Int) = fill(from).apply {
            shader = LinearGradient(x0, 0f, x1, 0f, from, to, Shader.TileMode.CLAMP)
        }
        fun navy(x0: Float = 0f, x1: Float = W) = gradient(x0, x1, NAVY, BLUE)

        /** Réduit la police puis coupe avec « … » pour que le texte tienne dans la largeur. */
        fun draw(value: String, x: Float, y: Float, paint: Paint, maxWidth: Float) {
            val smallest = paint.textSize * 0.7f
            while (paint.measureText(value) > maxWidth && paint.textSize > smallest) paint.textSize -= 0.5f
            var shown = value
            if (paint.measureText(shown) > maxWidth) {
                while (shown.isNotEmpty() && paint.measureText("$shown…") > maxWidth) shown = shown.dropLast(1)
                shown = "$shown…"
            }
            c.drawText(shown, x, y, paint)
        }

        fun wave(path: Path, top: Float, middle: Float): Path = path.apply {
            moveTo(0f, top)
            quadTo(W / 2f, middle, W, top - 8f)
        }

        fun drawFooter() {
            val gold = wave(Path(), 1072f, 1112f)
            gold.lineTo(W, H)
            gold.lineTo(0f, H)
            gold.close()
            c.drawPath(gold, fill(GOLD))
            val blue = wave(Path(), 1090f, 1130f)
            blue.lineTo(W, H)
            blue.lineTo(0f, H)
            blue.close()
            c.drawPath(blue, navy())
            val motto = if (slogan.isBlank()) "$storeName !" else "$storeName, ${slogan.replaceFirstChar { it.lowercase() }} !"
            draw(motto, 365f, 1138f, text(Color.WHITE, 17f, serif = true, align = Paint.Align.CENTER), 620f)
            draw(
                "Émis par $issuer · ${Formatters.dateTimeWithSeconds(invoice.createdAt)} · Page $pageNumber",
                365f, 1157f, text(Color.parseColor("#C7D2FE"), 10f, align = Paint.Align.CENTER), 620f
            )
            c.drawRoundRect(RectF(720f, 1094f, 782f, 1156f), 8f, 8f, fill(Color.WHITE))
            val data = "$storeName|${invoice.invoiceNumber}|${Formatters.date(invoice.createdAt)}|${Formatters.fcfa(invoice.totalTtc)}"
            runCatching { QRCodeWriter().encode(data, BarcodeFormat.QR_CODE, 58, 58) }.getOrNull()?.let { qr ->
                val dot = fill(NAVY).apply { isAntiAlias = false }
                for (qx in 0 until qr.width) for (qy in 0 until qr.height) {
                    if (qr[qx, qy]) c.drawRect(722f + qx, 1096f + qy, 723f + qx, 1097f + qy, dot)
                }
            }
        }

        fun finish() {
            page?.let {
                drawFooter()
                doc.finishPage(it)
            }
            page = null
        }

        fun newPage(): Float {
            finish()
            pageNumber++
            val started = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
            page = started
            c = started.canvas
            c.scale(595f / W, 842f / H)
            if (pageNumber == 1) return 0f
            c.drawRect(0f, 0f, W, 64f, navy())
            c.drawRect(0f, 64f, W, 68f, fill(GOLD))
            draw(storeName.uppercase(), 45f, 41f, text(Color.WHITE, 22f, true, true), 500f)
            draw("N° ${invoice.invoiceNumber}", W - 45f, 41f, text(Color.WHITE, 14f, true, align = Paint.Align.RIGHT), 200f)
            return 95f
        }

        fun drawHeader() {
            val band = Path()
            band.moveTo(0f, 0f)
            band.lineTo(W, 0f)
            band.lineTo(W, 190f)
            band.quadTo(W / 2f, 240f, 0f, 198f)
            band.close()
            c.drawPath(band, navy())
            c.drawCircle(715f, 85f, 100f, fill(Color.argb(30, 255, 255, 255)))
            c.drawCircle(645f, 165f, 88f, fill(Color.argb(22, 255, 255, 255)))
            val curve = Path()
            curve.moveTo(0f, 194f)
            curve.quadTo(W / 2f, 236f, W, 186f)
            c.drawPath(curve, stroke(GOLD, 13f))

            val box = RectF(45f, 40f, 138f, 132f)
            c.drawRoundRect(box, 18f, 18f, fill(Color.WHITE))
            c.drawRoundRect(box, 18f, 18f, stroke(GOLD, 3f))
            if (logo != null) {
                val scale = minOf(80f / logo.width, 80f / logo.height)
                val lw = logo.width * scale
                val lh = logo.height * scale
                c.drawBitmap(logo, null, RectF(box.centerX() - lw / 2f, box.centerY() - lh / 2f, box.centerX() + lw / 2f, box.centerY() + lh / 2f), Paint(Paint.FILTER_BITMAP_FLAG))
            } else {
                c.drawText(storeName.take(1).uppercase(), box.centerX(), box.centerY() + 17f, text(NAVY, 48f, true, true, Paint.Align.CENTER))
            }

            val words = storeName.uppercase().split(" ")
            if (words.size > 1 && storeName.length > 14) {
                draw(words.first(), 159f, 72f, text(Color.WHITE, 40f, true, true), 500f)
                draw(words.drop(1).joinToString(" "), 159f, 118f, text(GOLD, 40f, true, true), 560f)
            } else {
                draw(storeName.uppercase(), 159f, 100f, text(Color.WHITE, 40f, true, true), 560f)
            }
            if (slogan.isNotBlank()) draw(slogan, 159f, 146f, text(Color.WHITE, 15f, serif = true), 500f)
            if (services.isNotBlank()) {
                c.drawRoundRect(RectF(128f, 161f, 586f, 192f), 16f, 16f, gradient(128f, 586f, GOLD_LIGHT, GOLD))
                draw(services, 357f, 182f, text(NAVY, 15f, true, true, Paint.Align.CENTER), 430f)
            }
        }

        fun infoLines(list: List<Pair<String, String>>, x: Float, maxWidth: Float) {
            list.forEachIndexed { i, (label, value) ->
                val y = 258f + i * 25f
                c.drawCircle(x + 5f, y - 5f, 4.5f, fill(GOLD))
                var offset = x + 19f
                if (label.isNotEmpty()) {
                    val regular = text(INK, 14f)
                    c.drawText("$label : ", offset, y, regular)
                    offset += regular.measureText("$label : ")
                }
                draw(value, offset, y, text(INK, 14f, true), x + maxWidth - offset)
            }
        }

        fun labelledBox(title: String, left: Float, right: Float, lines: List<String>) {
            c.drawRoundRect(RectF(left, 492f, right, 618f), 14f, 14f, stroke(NAVY, 2f))
            val label = text(Color.WHITE, 15f, true, true)
            val labelWidth = label.measureText(title) + 62f
            c.drawRoundRect(RectF(left, 478f, left + labelWidth, 511f), 17f, 17f, navy(left, left + labelWidth))
            c.drawCircle(left + 20f, 494f, 7f, fill(GOLD))
            c.drawText(title, left + 36f, 500f, label)
            lines.take(4).forEachIndexed { i, line -> draw(line, left + 20f, 537f + i * 23f, text(INK, 14f), right - left - 34f) }
        }

        fun tableHeader(y: Float): Float {
            c.drawRoundRect(RectF(45f, y, 782f, y + 35f), 9f, 9f, navy(45f, 782f))
            val centered = text(Color.WHITE, 14f, true, true, Paint.Align.CENTER)
            val right = text(Color.WHITE, 14f, true, true, Paint.Align.RIGHT)
            c.drawText("N°", 71f, y + 22f, centered)
            c.drawText("Désignation", 247f, y + 22f, centered)
            c.drawText("Quantité", 484f, y + 22f, right)
            c.drawText("Prix Unitaire", 632f, y + 22f, right)
            c.drawText("Montant", 772f, y + 22f, right)
            return y + 35f
        }

        fun row(y: Float, number: String, name: String, quantity: String, unit: String, total: String) {
            val line = stroke(NAVY, 1f)
            c.drawRect(45f, y, 782f, y + 32f, line)
            listOf(97f, 399f, 495f, 642f).forEach { c.drawLine(it, y, it, y + 32f, line) }
            c.drawText(number, 71f, y + 21f, text(INK, 13.5f, align = Paint.Align.CENTER))
            draw(name, 106f, y + 21f, text(INK, 13.5f), 286f)
            val right = text(INK, 13.5f, align = Paint.Align.RIGHT)
            c.drawText(quantity, 484f, y + 21f, right)
            draw(unit, 632f, y + 21f, text(INK, 13.5f, align = Paint.Align.RIGHT), 130f)
            draw(total, 772f, y + 21f, text(INK, 13.5f, align = Paint.Align.RIGHT), 122f)
        }

        newPage()
        drawHeader()
        infoLines(
            listOf(
                "Structure" to storeName,
                "Facturé par" to issuer,
                "Lieu" to listOf(settings.location, settings.address).filter { it.isNotBlank() }.distinct().joinToString(", ")
            ).filter { it.second.isNotBlank() },
            45f, 350f
        )
        c.drawLine(407f, 244f, 407f, 341f, stroke(Color.parseColor("#D1D5DB"), 1f))
        infoLines(
            listOf("Pays" to country, "Ville" to settings.city, "" to settings.phone, "" to settings.email)
                .filter { it.second.isNotBlank() },
            433f, 350f
        )

        val title = invoice.invoiceType.uppercase()
        val pill = RectF(154f, 364f, 672f, 453f)
        c.drawRoundRect(pill, 44f, 44f, navy(154f, 672f))
        c.drawRoundRect(pill, 44f, 44f, stroke(GOLD, 3f))
        draw(title, 413f, 407f, text(Color.WHITE, 42f, true, true, Paint.Align.CENTER), 440f)
        val number = text(Color.WHITE, 17f, true, align = Paint.Align.CENTER)
        val numberText = "N° ${invoice.invoiceNumber}"
        val half = minOf(number.measureText(numberText), 250f) / 2f + 14f
        draw(numberText, 413f, 438f, number, 250f)
        c.drawLine(185f, 432f, 413f - half, 432f, stroke(GOLD, 2f))
        c.drawLine(413f + half, 432f, 641f, 432f, stroke(GOLD, 2f))

        val status = when (invoice.status) {
            "PAYEE" -> "Payée"
            "PARTIELLE" -> "Partielle"
            "IMPAYEE" -> "Impayée"
            "ANNULEE" -> "Annulée"
            "PROFORMA" -> "Proforma"
            else -> invoice.status
        }
        labelledBox(
            "Informations du Client", 45f, 487f,
            listOf(
                "Nom : ${invoice.customerName.ifBlank { "Client Comptant" }}",
                if (invoice.customerPhone.isNotBlank()) "Téléphone : ${invoice.customerPhone}" else "",
                if (invoice.customerAddress.isNotBlank()) "Adresse : ${invoice.customerAddress}" else ""
            ).filter { it.isNotBlank() }
        )
        labelledBox(
            "Date et Heure", 507f, 782f,
            listOf("Date : ${Formatters.date(invoice.createdAt)}", "Heure : ${Formatters.time(invoice.createdAt)}", "Statut : $status")
        )

        var y = tableHeader(641f)
        if (items.isEmpty()) {
            row(y, "1", "Prestation directe", "1", Formatters.fcfa(invoice.subtotalHt), Formatters.fcfa(invoice.subtotalHt))
            y += 32f
        }
        items.forEachIndexed { i, item ->
            if (y + 32f > BOTTOM) y = tableHeader(newPage())
            row(y, "${i + 1}", item.productName, "${item.quantity}", Formatters.fcfa(item.unitPrice), Formatters.fcfa(item.lineTotal))
            y += 32f
        }

        // Totaux et mode de paiement
        val totals = mutableListOf("Sous-total" to Formatters.fcfa(invoice.subtotalHt))
        if (invoice.discountAmount > 0.0) totals += "Remise" to "- ${Formatters.fcfa(invoice.discountAmount)}"
        if (invoice.taxRate > 0.0) {
            val rate = String.format(Locale.FRANCE, "%.2f", invoice.taxRate).trimEnd('0').trimEnd(',')
            totals += "TVA ($rate%)" to Formatters.fcfa(invoice.taxAmount)
        }
        val grandIndex = totals.size
        totals += "TOTAL À PAYER" to Formatters.fcfa(invoice.totalTtc)
        totals += "Montant payé" to Formatters.fcfa(invoice.amountPaid)
        totals += "Reste à payer" to Formatters.fcfa(invoice.balanceDue)

        if (y + 20f + totals.size * 30f > BOTTOM) y = newPage()
        y += 20f
        totals.forEachIndexed { i, (label, value) ->
            val top = y + i * 30f
            val grand = i == grandIndex
            c.drawRect(389f, top, 594f, top + 30f, if (grand) gradient(389f, 594f, GOLD_LIGHT, GOLD) else navy(389f, 594f))
            c.drawRect(594f, top, 782f, top + 30f, fill(if (grand) GOLD else Color.WHITE))
            c.drawRect(389f, top, 782f, top + 30f, stroke(NAVY, 1f))
            draw(label, 491f, top + 20f, text(if (grand) NAVY else Color.WHITE, 14f, true, true, Paint.Align.CENTER), 195f)
            val color = if (label == "Reste à payer" && invoice.balanceDue >= 0.5) RED else INK
            draw(value, 688f, top + 20f, text(color, if (grand) 17f else 14f, grand, align = Paint.Align.CENTER), 178f)
        }
        val card = RectF(45f, y, 364f, y + 120f)
        c.drawRoundRect(card, 14f, 14f, gradient(45f, 364f, GOLD_LIGHT, GOLD))
        c.drawRoundRect(card, 14f, 14f, stroke(GOLD, 1.5f))
        c.drawRoundRect(RectF(61f, y + 17f, 92f, y + 38f), 4f, 4f, fill(NAVY))
        c.drawRect(61f, y + 23f, 92f, y + 27f, fill(GOLD))
        c.drawText("Mode de paiement", 103f, y + 35f, text(NAVY, 17f, true, true))
        val change = if (changeGiven != null && changeGiven >= 0.5) " · Monnaie rendue : ${Formatters.fcfa(changeGiven)}" else ""
        draw(invoice.paymentMethod + change, 63f, y + 62f, text(INK, 13.5f, true), 285f)
        val accepted = settings.enabledPaymentMethods.split(",").map { it.trim() }.filter { it.isNotBlank() }
        var line = "Acceptés :"
        val wrapped = mutableListOf<String>()
        val small = text(INK, 12f)
        accepted.forEach { method ->
            if (small.measureText("$line $method |") > 290f) {
                wrapped += line
                line = method
            } else {
                line = if (line.endsWith(":")) "$line $method" else "$line | $method"
            }
        }
        wrapped += line
        wrapped.take(3).forEachIndexed { i, value -> draw(value, 63f, y + 82f + i * 15f, small, 290f) }
        y += maxOf(totals.size * 30f, 120f)

        // Remerciement, signatures et cachet
        if (y + 142f > 1062f) y = newPage()
        val thanks = text(Color.parseColor("#1B2A7A"), 27f).apply { typeface = Typeface.create("cursive", Typeface.NORMAL) }
        draw(settings.receiptFooter.ifBlank { "Merci pour votre achat !" }, 52f, y + 34f, thanks, 720f)
        val top = y + 46f
        val heading = text(INK, 17f, true, true, Paint.Align.CENTER)
        val name = text(INK, 14f, align = Paint.Align.CENTER)
        c.drawText("Signature du Facturant", 168f, top + 24f, heading)
        draw(issuer, 168f, top + 45f, name, 230f)
        c.drawText("Signature du Client", 658f, top + 24f, heading)
        c.drawText("Bon pour accord", 658f, top + 45f, name)
        c.drawLine(50f, top + 98f, 286f, top + 98f, stroke(NAVY, 2f))
        c.drawLine(540f, top + 98f, 776f, top + 98f, stroke(NAVY, 2f))

        val cx = 413f
        val cy = top + 54f
        c.drawCircle(cx, cy, 52f, stroke(STAMP, 3f))
        c.drawCircle(cx, cy, 47f, stroke(STAMP, 1.2f))
        c.drawCircle(cx, cy, 19f, stroke(STAMP, 1.2f))
        c.drawText(storeName.take(1).uppercase(), cx, cy + 12f, text(STAMP, 34f, true, true, Paint.Align.CENTER))
        fun arc(value: String, radius: Float, start: Float, sweep: Float, size: Float) {
            val paint = text(STAMP, size, true, true, Paint.Align.CENTER)
            val available = (Math.PI * radius * Math.abs(sweep) / 180.0).toFloat()
            var shown = value
            while (paint.measureText(shown) > available && paint.textSize > 6f) paint.textSize -= 0.5f
            while (paint.measureText(shown) > available && shown.length > 1) shown = shown.dropLast(1)
            val path = Path()
            path.addArc(RectF(cx - radius, cy - radius, cx + radius, cy + radius), start, sweep)
            c.drawTextOnPath(shown, path, 0f, 0f, paint)
        }
        arc(storeName.uppercase(), 35f, 160f, 220f, 10f)
        arc("Qualité • Service • Satisfaction", 42f, 160f, -140f, 8f)

        finish()
        doc.writeTo(out)
        doc.close()
    }
}
