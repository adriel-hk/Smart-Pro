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

/** Page 1 du rapport, dessinée sur la grille 1024 x 1536 de la maquette. */
object DailyReportSummaryPage {
    private fun hex(v: String) = Color.parseColor(v)
    private val NAVY = hex("#0A1F5C")
    private val ROYAL = hex("#123A9C")
    private val GOLD = hex("#F5B716")
    private val INK = hex("#0A1433")
    private val GREEN = hex("#0B7A2B")
    private val RED = hex("#D20F12")
    private val PURPLE = hex("#3E1284")
    private val ORANGE = hex("#D95A0B")
    private val AMBER = hex("#FFC20E")
    private val BROWN = hex("#6E3D0C")
    private val VIOLET = hex("#5B1699")
    private val SKY = hex("#DCE9FB")
    private val LINE = hex("#C9D6EE")
    private val MINT = hex("#A9EBB4")
    private val BUTTER = hex("#FFE37A")

    fun draw(c: Canvas, d: Dashboard, logo: Bitmap?, number: String) {
        val scale = 842f / 1536f
        c.scale(scale, scale)
        val dx = (595f / scale - 1024f) / 2f

        fun text(color: Int, size: Float, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT, serif: Boolean = false) =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textSize = size
                textAlign = align
                typeface = Typeface.create(if (serif) Typeface.SERIF else Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
            }
        fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        fun stroke(color: Int, width: Float) = fill(color).apply { style = Paint.Style.STROKE; strokeWidth = width }
        fun navy(x0: Float, x1: Float) = fill(NAVY).apply { shader = LinearGradient(x0 + dx, 0f, x1 + dx, 0f, NAVY, ROYAL, Shader.TileMode.CLAMP) }
        fun box(x: Float, y: Float, w: Float, h: Float, p: Paint, r: Float = 6f) = c.drawRoundRect(RectF(x + dx, y, x + dx + w, y + h), r, r, p)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, width: Float = 1.5f) =
            c.drawLine(x1 + dx, y1, x2 + dx, y2, stroke(color, width))
        fun dot(x: Float, y: Float, r: Float, color: Int) = c.drawCircle(x + dx, y, r, fill(color))
        fun shape(color: Int, vararg p: Float): Path {
            val path = Path()
            path.moveTo(p[0] + dx, p[1])
            for (i in 2 until p.size step 2) path.lineTo(p[i] + dx, p[i + 1])
            path.close()
            c.drawPath(path, fill(color))
            return path
        }
        /** Réduit puis abrège avec « … » ; le détail complet figure dans les pages suivantes. */
        fun put(value: String, x: Float, y: Float, p: Paint, max: Float) {
            val smallest = p.textSize * 0.72f
            while (p.measureText(value) > max && p.textSize > smallest) p.textSize -= 0.5f
            var shown = value
            if (p.measureText(shown) > max) {
                while (shown.isNotEmpty() && p.measureText("$shown…") > max) shown = shown.dropLast(1)
                shown = "$shown…"
            }
            c.drawText(shown, x + dx, y, p)
        }
        fun value(n: Int, i: Int) = d.cards[n]?.getOrNull(i)?.second.orEmpty()

        /** Petites icônes vectorielles, centrées sur (x, y), de côté s. */
        fun icon(kind: String, x: Float, y: Float, s: Float, color: Int) {
            val h = s / 2f
            val white = Color.WHITE
            fun r(l: Float, t: Float, w: Float, ht: Float, col: Int = color) = box(x + l * s, y + t * s, w * s, ht * s, fill(col), s * 0.08f)
            fun ln(a: Float, b: Float, e: Float, f: Float, col: Int = color, w: Float = 0.12f) =
                line(x + a * s, y + b * s, x + e * s, y + f * s, col, s * w)
            fun o(a: Float, b: Float, radius: Float, col: Int = color) = dot(x + a * s, y + b * s, radius * s, col)
            when (kind) {
                "calendar" -> { r(-.5f, -.38f, 1f, .88f); r(-.4f, -.14f, .8f, .55f, white); ln(-.25f, -.5f, -.25f, -.3f); ln(.25f, -.5f, .25f, -.3f)
                    for (i in 0..2) { r(-.3f + i * .23f, -.04f, .14f, .14f); r(-.3f + i * .23f, .2f, .14f, .14f) } }
                "money" -> { r(-.5f, -.32f, 1f, .64f); o(0f, 0f, .18f, white); ln(-.36f, -.18f, -.36f, .18f, white, .08f); ln(.36f, -.18f, .36f, .18f, white, .08f) }
                "bag" -> { o(0f, .14f, .36f); shape(color, x - .2f * s, y - .5f * s, x + .2f * s, y - .5f * s, x + .06f * s, y - .2f * s, x - .06f * s, y - .2f * s)
                    put("$", x, y + .28f * s, text(NAVY, s * .42f, true, Paint.Align.CENTER), s) }
                "cart" -> { ln(-.5f, -.4f, -.3f, -.36f); ln(-.3f, -.36f, -.14f, .18f); shape(color, x - .28f * s, y - .24f * s, x + .5f * s, y - .24f * s, x + .36f * s, y + .14f * s, x - .16f * s, y + .14f * s)
                    o(-.1f, .36f, .1f); o(.3f, .36f, .1f) }
                "people" -> { o(-.2f, -.2f, .19f); r(-.48f, .04f, .56f, .42f); o(.26f, -.12f, .15f); r(.14f, .1f, .36f, .36f) }
                "person" -> { o(0f, -.22f, .23f); r(-.34f, .06f, .68f, .42f) }
                "box" -> { shape(color, x - h, y - .2f * s, x, y - .48f * s, x + h, y - .2f * s, x, y + .06f * s)
                    shape(color, x - h, y - .08f * s, x - .04f * s, y + .18f * s, x - .04f * s, y + h, x - h, y + .26f * s)
                    shape(color, x + h, y - .08f * s, x + .04f * s, y + .18f * s, x + .04f * s, y + h, x + h, y + .26f * s) }
                "chart" -> { r(-.45f, .08f, .2f, .4f); r(-.1f, -.1f, .2f, .58f); r(.25f, -.3f, .2f, .78f); ln(-.45f, -.16f, .34f, -.48f, color, .09f) }
                "trophy" -> { shape(color, x - .3f * s, y - .46f * s, x + .3f * s, y - .46f * s, x + .2f * s, y, x, y + .14f * s, x - .2f * s, y)
                    ln(0f, .1f, 0f, .36f); r(-.26f, .34f, .52f, .14f); ln(-.46f, -.34f, -.2f, -.1f, color, .08f); ln(.46f, -.34f, .2f, -.1f, color, .08f) }
                "check" -> { o(0f, 0f, .5f); ln(-.24f, .02f, -.06f, .2f, white, .13f); ln(-.06f, .2f, .26f, -.18f, white, .13f) }
                "minus" -> { o(0f, 0f, .5f); ln(-.24f, 0f, .24f, 0f, white, .15f) }
                "plus" -> { o(0f, 0f, .5f); ln(-.24f, 0f, .24f, 0f, white, .15f); ln(0f, -.24f, 0f, .24f, white, .15f) }
                "warn" -> { shape(color, x, y - h, x + h, y + .42f * s, x - h, y + .42f * s); ln(0f, -.16f, 0f, .14f, white, .12f); o(0f, .28f, .07f, white) }
                "pin" -> { o(0f, -.14f, .34f); shape(color, x - .3f * s, y, x + .3f * s, y, x, y + h); o(0f, -.14f, .13f, white) }
                "phone" -> { o(-.26f, -.3f, .16f); o(.3f, .26f, .16f); ln(-.3f, -.34f, -.14f, -.14f, color, .22f); ln(-.2f, -.22f, .22f, .2f, color, .16f); ln(.14f, .14f, .34f, .3f, color, .22f) }
                "mail" -> { r(-.5f, -.32f, 1f, .66f); ln(-.46f, -.26f, 0f, .08f, white, .08f); ln(0f, .08f, .46f, -.26f, white, .08f) }
                "bank" -> { shape(color, x - h, y - .18f * s, x, y - h, x + h, y - .18f * s); for (i in 0..3) r(-.4f + i * .24f, -.1f, .1f, .42f); r(-.5f, .36f, 1f, .14f) }
                "dots" -> for (i in -1..1) o(i * .34f, 0f, .12f)
                "clock" -> { c.drawCircle(x + dx, y, .44f * s, stroke(color, .11f * s)); ln(0f, -.24f, 0f, 0f, color, .1f); ln(0f, 0f, .18f, .08f, color, .1f) }
                "gear" -> { for (p in listOf(0f to -1f, 1f to 0f, 0f to 1f, -1f to 0f, .7f to .7f, -.7f to .7f, .7f to -.7f, -.7f to -.7f)) o(p.first * .36f, p.second * .36f, .12f); o(0f, 0f, .34f); o(0f, 0f, .14f, NAVY) }
                "back" -> { shape(color, x - h, y - .12f * s, x - .12f * s, y - .42f * s, x - .12f * s, y + .18f * s)
                    ln(-.2f, -.12f, .26f, -.12f, color, .16f); ln(.26f, -.12f, .38f, .08f, color, .16f); ln(.38f, .08f, .24f, .34f, color, .16f); ln(.24f, .34f, -.14f, .34f, color, .16f) }
                "calc" -> { r(-.36f, -.48f, .72f, .96f); r(-.25f, -.37f, .5f, .2f, NAVY); for (i in 0..2) for (j in 0..2) r(-.25f + i * .19f, -.07f + j * .17f, .12f, .11f, NAVY) }
                "bulb" -> { o(0f, -.14f, .3f); r(-.14f, .16f, .28f, .26f); ln(-.1f, .48f, .1f, .48f) }
                "store" -> { shape(color, x - .4f * s, y - .42f * s, x + .4f * s, y - .42f * s, x + h, y - .1f * s, x - h, y - .1f * s); r(-.4f, -.06f, .8f, .52f); r(-.08f, .14f, .2f, .32f, white) }
                "crown" -> shape(color, x - h, y - .2f * s, x - .24f * s, y + .02f * s, x, y - .4f * s, x + .24f * s, y + .02f * s, x + h, y - .2f * s, x + .36f * s, y + .3f * s, x - .36f * s, y + .3f * s)
                "sign" -> { ln(-.5f, .5f, .5f, .5f, color, .05f) }
            }
        }

        fun card(x: Float, y: Float, w: Float, h: Float, color: Int, title: String, kind: String, titleInk: Int = Color.WHITE) {
            box(x, y, w, h, fill(Color.WHITE), 9f)
            box(x, y, w, h, stroke(color, 2f), 9f)
            box(x, y, w, 32f, fill(color), 8f)
            icon(kind, x + 24f, y + 16f, 23f, if (kind == "check") GREEN else titleInk)
            put(title, x + 44f, y + 23f, text(titleInk, if (w < 260f) 14.5f else 17f, true), w - 50f)
        }
        /** Ligne « icône libellé : valeur » ; la valeur finit à right. */
        fun row(kind: String, tint: Int, label: String, v: String, x: Float, right: Float, y: Float, size: Float = 13.5f, ink: Int = INK) {
            if (kind.isNotEmpty()) icon(kind, x + 9f, y - 5f, 15f, tint)
            val start = if (kind.isEmpty()) x else x + 26f
            val vp = text(ink, size, true, Paint.Align.RIGHT)
            val room = (right - start) * 0.55f
            val used = minOf(vp.measureText(v), room)
            put(label, start, y, text(ink, size, true), right - start - used - 6f)
            put(v, right, y, vp, room)
        }

        c.drawRect(dx, 0f, dx + 1024f, 1536f, fill(hex("#F7F9FE")))

        // En-tête : courbe dorée puis aplat bleu nuit
        fun swoosh(color: Int, x0: Float, low: Float, end: Float) {
            val p = Path()
            p.moveTo(x0 + dx, 0f)
            p.lineTo(1024f + dx, 0f)
            p.lineTo(1024f + dx, end)
            p.quadTo(900f + dx, low + 40f, 750f + dx, low)
            p.quadTo(620f + dx, low - 30f, x0 + dx, 0f)
            p.close()
            c.drawPath(p, fill(color))
        }
        swoosh(GOLD, 505f, 138f, 126f)
        swoosh(NAVY, 540f, 118f, 106f)
        put("Gestion   •   Innovation   •   Performance", 800f, 40f, text(Color.WHITE, 21f, true, Paint.Align.CENTER), 420f)
        put("Ensemble vers la réussite !", 808f, 82f, text(GOLD, 25f, true, Paint.Align.CENTER, true), 320f)
        line(690f, 100f, 930f, 90f, GOLD, 4f)

        if (logo != null) {
            val k = minOf(175f / logo.width, 135f / logo.height)
            c.drawBitmap(logo, null, RectF(dx + 20f, 8f, dx + 20f + logo.width * k, 8f + logo.height * k), Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            shape(GOLD, 24f, 132f, 98f, 18f, 120f, 18f, 66f, 96f)
            shape(NAVY, 98f, 18f, 126f, 18f, 172f, 130f, 140f, 130f)
            shape(NAVY, 22f, 134f, 80f, 92f, 150f, 82f, 92f, 108f)
            icon("cart", 160f, 104f, 66f, NAVY)
        }
        val words = d.storeName.uppercase().split(" ")
        val split = if (words.size > 1 && d.storeName.length > 12) maxOf(1, words.size - 2) else words.size
        put(words.take(split).joinToString(" "), 207f, 54f, text(NAVY, 46f, true), 300f)
        put(words.drop(split).joinToString(" "), 207f, 98f, text(NAVY, 42f, true), 360f)
        put(d.slogan.ifBlank { "Votre partenaire de confiance !" }, 215f, 125f, text(NAVY, 20f, serif = true), 340f)
        line(372f, 137f, 470f, 134f, GOLD, 3f)

        // Coordonnées
        fun two(value: String, at: String): List<String> {
            if (value.isBlank()) return listOf("Non renseigné")
            val i = value.indexOf(at)
            return if (i <= 0) listOf(value) else if (at == "@") listOf(value.take(i + 1), value.drop(i + 1)) else listOf(value.take(i).trim(), value.drop(i + 1).trim())
        }
        icon("pin", 47f, 178f, 30f, NAVY)
        icon("phone", 188f, 178f, 30f, NAVY)
        icon("mail", 392f, 178f, 30f, NAVY)
        listOf(Triple(73f, two(d.city, ","), 88f), Triple(213f, two(d.phone, "/"), 146f), Triple(422f, two(d.email, "@"), 190f)).forEach { (x, lines, max) ->
            lines.forEachIndexed { i, l -> put(if (i == 0 && lines.size > 1 && x < 100f) "$l," else l, x, if (lines.size == 1) 184f else 177f + i * 21f, text(INK, 17f, true), max) }
        }
        line(163f, 160f, 163f, 215f, LINE)
        line(364f, 160f, 364f, 215f, LINE)

        box(621f, 154f, 392f, 94f, fill(GOLD), 44f)
        box(625f, 157f, 387f, 88f, navy(625f, 1012f), 42f)
        icon("calc", 686f, 196f, 46f, GOLD)
        put("RAPPORT", 858f, 211f, text(Color.WHITE, 45f, true, Paint.Align.CENTER), 240f)
        put("N° $number", 855f, 236f, text(Color.WHITE, 14f, true, Paint.Align.CENTER), 300f)

        line(0f, 243f, 621f, 243f, GOLD, 5f)
        line(48f, 237f, 621f, 237f, NAVY, 7f)
        box(103f, 251f, 796f, 62f, fill(GOLD), 30f)
        box(103f, 251f, 792f, 58f, navy(103f, 895f), 28f)
        icon("chart", 170f, 281f, 40f, GOLD)
        put("RAPPORT GÉNÉRAL DE GESTION COMMERCIALE", 508f, 280f, text(Color.WHITE, 24f, true, Paint.Align.CENTER), 600f)
        put("—  Rapport journalier détaillé de votre activité commerciale  —", 508f, 301f, text(Color.WHITE, 14f, true, Paint.Align.CENTER), 600f)

        box(12f, 318f, 1000f, 56f, fill(SKY), 10f)
        icon("calendar", 52f, 346f, 34f, NAVY)
        put("DATE : ${d.date}", 85f, 341f, text(INK, 15f, true), 330f)
        put("HEURE DE GÉNÉRATION : ${d.time}", 85f, 363f, text(INK, 15f, true), 330f)
        line(474f, 324f, 474f, 370f, NAVY)
        icon("person", 517f, 346f, 30f, NAVY)
        put("RESPONSABLE : ${d.responsible}", 544f, 349f, text(INK, 14f, true), 200f)
        icon("store", 773f, 347f, 28f, NAVY)
        put("ÉTABLISSEMENT : ${d.storeName}", 797f, 349f, text(INK, 13f, true), 208f)

        // 1. Tableau de bord, en deux colonnes
        card(12f, 385f, 498f, 205f, GREEN, "1. TABLEAU DE BORD GÉNÉRAL", "chart")
        listOf(
            Triple("money", "Chiffre d'affaires du jour :", 0), Triple("calendar", "CA de la semaine :", 1),
            Triple("calendar", "Chiffre d'affaires du mois :", 2), Triple("chart", "Bénéfice brut :", 3), Triple("trophy", "Bénéfice net estimé :", 4)
        ).forEachIndexed { i, (kind, label, index) ->
            val y = floatArrayOf(434f, 467f, 500f, 539f, 574f)[i]
            icon(kind, 37f, y, 22f, if (kind == "calendar") ROYAL else GREEN)
            put(label, 62f, y - 2f, text(INK, 13f, true), 215f)
            put(value(1, index), 62f, y + 13f, text(if (index >= 3) GREEN else ROYAL, 14f, true), 215f)
        }
        line(24f, 516f, 272f, 516f, LINE)
        line(290f, 428f, 290f, 578f, NAVY)
        listOf(Triple("cart", "Nombre de ventes :", 5), Triple("people", "Clients enregistrés servis :", 6), Triple("box", "Quantité totale vendue :", 7))
            .forEachIndexed { i, (kind, label, index) ->
                val y = 447f + i * 53f
                icon(kind, 324f, y, 30f, ROYAL)
                put(label, 352f, y - 6f, text(INK, 13.5f, true), 150f)
                put(value(1, index), 352f, y + 14f, text(INK, 15f, true), 150f)
                if (i < 2) line(308f, y + 27f, 500f, y + 27f, LINE)
            }

        // 2. Ventes : tableau quadrillé
        card(524f, 385f, 488f, 221f, NAVY, "2. DÉTAIL COMPLET DES VENTES", "cart", Color.WHITE)
        box(530f, 422f, 192f, 22f, fill(ROYAL), 10f)
        put("Liste des transactions :", 554f, 438f, text(Color.WHITE, 13f, true), 165f)
        val edges = floatArrayOf(526f, 560f, 656f, 734f, 828f, 915f, 1010f)
        c.drawRect(dx + 526f, 448f, dx + 1010f, 482f, fill(NAVY))
        listOf("#", "Produit", "Quantité", "Prix unitaire", "Montant", "Paiement").forEachIndexed { i, t ->
            put(t, (edges[i] + edges[i + 1]) / 2f, 470f, text(Color.WHITE, 12.5f, true, Paint.Align.CENTER), edges[i + 1] - edges[i] - 4f)
        }
        val sales = d.saleRows.take(3)
        for (r in 0 until maxOf(2, sales.size)) {
            val y = 482f + r * 19f
            sales.getOrNull(r)?.forEachIndexed { i, v ->
                put(v, (edges[i] + edges[i + 1]) / 2f, y + 14f, text(INK, 12f, align = Paint.Align.CENTER), edges[i + 1] - edges[i] - 4f)
            }
            line(526f, y + 19f, 1010f, y + 19f, LINE, 1f)
        }
        val rowsEnd = 482f + maxOf(2, sales.size) * 19f
        edges.forEach { line(it, 448f, it, rowsEnd, LINE, 1f) }
        val extra = d.hiddenSaleRows + d.saleRows.size - sales.size
        if (extra > 0) put("+ $extra autre(s) : voir page 2 et suivantes", 768f, 537f, text(ROYAL, 11f, true, Paint.Align.CENTER), 470f)
        listOf("Total des ventes :" to value(2, 0), "Remises accordées :" to value(2, 1), "Articles retournés :" to value(2, 2)).forEachIndexed { i, (l, v) ->
            val y = 541f + i * 21f
            c.drawRect(dx + 526f, y, dx + 1010f, y + 20f, fill(SKY))
            put(l, 726f, y + 15f, text(INK, 13f, true, Paint.Align.RIGHT), 190f)
            put(v, 920f, y + 15f, text(INK, 13f, true, Paint.Align.CENTER), 170f)
        }

        // 3. Encaissements
        card(12f, 617f, 498f, 200f, PURPLE, "3. RÉPARTITION DES ENCAISSEMENTS", "bag")
        listOf("Espèces :", "Orange Money :", "MTN Mobile Money :", "Virement bancaire :", "Autres paiements :").forEachIndexed { i, label ->
            val y = 672f + i * 28f
            when (i) {
                0 -> icon("money", 41f, y - 5f, 24f, GREEN)
                1 -> { box(29f, y - 15f, 24f, 20f, fill(hex("#FF7900"))); put("OM", 41f, y, text(Color.WHITE, 11f, true, Paint.Align.CENTER), 22f) }
                2 -> { box(29f, y - 15f, 24f, 20f, fill(hex("#FFCB05"))); put("MTN", 41f, y, text(INK, 10f, true, Paint.Align.CENTER), 22f) }
                3 -> icon("bank", 41f, y - 5f, 24f, ROYAL)
                else -> icon("dots", 41f, y - 5f, 24f, ROYAL)
            }
            row("", 0, label, value(3, i), 66f, 296f, y, 14f)
            if (i < 4) line(28f, y + 9f, 300f, y + 9f, LINE, 1f)
        }
        box(320f, 653f, 184f, 88f, navy(320f, 504f), 10f)
        icon("bag", 355f, 692f, 44f, GOLD)
        put("TOTAL", 437f, 677f, text(Color.WHITE, 15f, true, Paint.Align.CENTER), 100f)
        put("ENCAISSÉ", 437f, 695f, text(Color.WHITE, 15f, true, Paint.Align.CENTER), 100f)
        put(value(3, 5), 437f, 727f, text(GOLD, 23f, true, Paint.Align.CENTER), 120f)
        box(320f, 745f, 184f, 28f, stroke(PURPLE, 1.5f))
        put("Ventes à crédit : ${value(3, 6)}", 412f, 764f, text(INK, 13f, true, Paint.Align.CENTER), 176f)
        box(320f, 776f, 184f, 36f, stroke(PURPLE, 1.5f))
        icon("clock", 342f, 794f, 22f, PURPLE)
        put("Impayés (total) :", 362f, 791f, text(INK, 12f, true), 138f)
        put(value(3, 7), 362f, 807f, text(INK, 13f, true), 138f)

        // 4. Caisse
        card(524f, 622f, 488f, 195f, ORANGE, "4. MOUVEMENTS DE CAISSE", "box")
        listOf(Triple(529f, "ENTRÉES :", GREEN), Triple(778f, "SORTIES :", RED)).forEachIndexed { side, (x, title, color) ->
            val w = if (side == 0) 237f else 230f
            box(x, 660f, w, 154f, stroke(color, 1.5f))
            box(x, 660f, w, 24f, fill(color))
            put(title, x + 34f, 677f, text(Color.WHITE, 14f, true), 150f)
            val labels = if (side == 0) listOf("Ventes en espèces :", "Autres entrées :") else listOf("Dépenses de caisse :", "Retraits et sorties :")
            labels.forEachIndexed { i, label ->
                row(if (side == 0) "check" else "minus", color, label, value(4, side * 3 + i), x + 7f, x + w - 8f, 706f + i * 24f, 12.5f)
            }
            box(x, 785f, w, 29f, fill(color))
            row("", 0, if (side == 0) "Total des entrées :" else "Total des sorties :", value(4, side * 3 + 2), x + 14f, x + w - 10f, 805f, 14f, Color.WHITE)
        }

        // 5. Achats
        card(12f, 834f, 498f, 148f, AMBER, "5. ACHATS ET APPROVISIONNEMENTS", "cart", INK)
        listOf("box" to "Produits achetés :", "bag" to "Quantités réceptionnées :", "people" to "Fournisseurs concernés :", "store" to "Montant total des achats :")
            .forEachIndexed { i, (kind, label) -> row(kind, BROWN, label, value(5, i), 27f, 496f, 885f + i * 19f) }
        box(16f, 952f, 240f, 26f, fill(hex("#D7F2C4")))
        row("check", GREEN, "Achats payés :", value(5, 4), 26f, 250f, 970f, 12.5f)
        box(256f, 952f, 250f, 26f, fill(BUTTER))
        row("warn", RED, "Reste à payer :", value(5, 5), 264f, 500f, 970f, 12.5f)

        // 6. Stocks
        card(524f, 834f, 488f, 148f, NAVY, "6. ÉTAT DES STOCKS", "box", Color.WHITE)
        listOf(Triple(GREEN, "Produits disponibles :", 0), Triple(AMBER, "Produits en stock faible :", 1), Triple(RED, "Produits en rupture :", 2))
            .forEachIndexed { i, (color, label, index) ->
                val y = 886f + i * 19f
                dot(542f, y - 5f, 7f, color)
                row("", 0, label, value(6, index), 562f, 750f, y, 13f)
            }
        box(766f, 870f, 242f, 72f, fill(BUTTER))
        put("PRODUITS À SURVEILLER :", 887f, 885f, text(INK, 12.5f, true, Paint.Align.CENTER), 232f)
        val watch = d.outNames.map { "Rupture : $it" to RED } + d.lowNames.map { it to INK }
        if (watch.isEmpty()) put("Aucun produit", 887f, 913f, text(INK, 12.5f, align = Paint.Align.CENTER), 230f)
        val shown = if (watch.size > 3) 2 else watch.size
        watch.take(shown).forEachIndexed { i, (name, color) -> put("${i + 1}. $name", 774f, 902f + i * 16f, text(color, 12.5f, true), 228f) }
        if (watch.size > shown) put("+ ${watch.size - shown} autre(s) en page 2", 774f, 934f, text(ROYAL, 12f, true), 228f)
        line(528f, 944f, 1008f, 944f, LINE, 1f)
        row("plus", ROYAL, "Entrées en stock :", value(6, 3), 532f, 750f, 959f, 12.5f)
        row("plus", ROYAL, "Sorties de stock :", value(6, 4), 772f, 996f, 959f, 12.5f)
        icon("warn", 660f, 971f, 14f, RED)
        put("Pertes ou produits endommagés : ${value(6, 5)}", 674f, 976f, text(RED, 12f, true), 300f)

        // 7. Crédits clients, avec les noms
        card(12f, 996f, 280f, 134f, RED, "7. CRÉDITS ET DETTES CLIENTS", "person")
        put("Débiteurs : ${value(7, 0)}   ·   Nouveaux : ${value(7, 1)}", 22f, 1044f, text(INK, 11.5f, true), 262f)
        val debt = d.debtorRows
        val names = if (debt.size > 4) 3 else debt.size
        debt.take(names).forEachIndexed { i, (name, amount) -> row("person", RED, name, amount, 20f, 282f, 1061f + i * 15f, 12f) }
        if (debt.isEmpty()) put("Aucun client débiteur", 152f, 1080f, text(INK, 12f, align = Paint.Align.CENTER), 260f)
        if (debt.size > names) put("+ ${debt.size - names} autre(s) en page 2", 46f, 1061f + names * 15f, text(ROYAL, 11.5f, true), 236f)
        box(16f, 1110f, 272f, 17f, fill(hex("#FFE1E1")), 3f)
        row("", 0, "Total des créances :", value(7, 3), 24f, 282f, 1123f, 12f, RED)

        card(304f, 996f, 220f, 130f, BROWN, "8. DETTES FOURNISSEURS", "people")
        listOf("Fournisseurs :", "Nouvelles dettes :", "Dettes réglées :", "Dettes restantes :")
            .forEachIndexed { i, l -> row("money", ORANGE, l, value(8, i), 312f, 516f, 1046f + i * 19f, 12f) }
        card(538f, 996f, 222f, 142f, VIOLET, "9. DÉPENSES ET CHARGES", "gear")
        listOf("Transport :", "Électricité :", "Eau :", "Personnel :", "Entretien :", "Autres charges :")
            .forEachIndexed { i, l -> row("dots", ROYAL, l, value(9, i), 546f, 752f, 1043f + i * 14.5f, 12f) }
        box(540f, 1120f, 218f, 16f, fill(SKY), 3f)
        row("", 0, "TOTAL DES CHARGES :", value(9, 6), 548f, 752f, 1133f, 12f)
        card(772f, 996f, 240f, 142f, NAVY, "10. RETOURS ET PERTES", "back", Color.WHITE)
        listOf("Ventes annulées :", "Valeur annulations :", "Produits retournés :", "Remboursements :", "Produits perdus :")
            .forEachIndexed { i, l -> row("box", ORANGE, l, value(10, i), 780f, 1002f, 1047f + i * 19f, 12f) }

        // 11. Résultats
        card(12f, 1148f, 364f, 156f, GREEN, "11. CALCUL DES RÉSULTATS FINANCIERS", "chart")
        fun band(y: Float, h: Float, color: Int, x: Float, w: Float) = c.drawRect(dx + x, y, dx + x + w, y + h, fill(color))
        band(1218f, 19f, MINT, 14f, 360f)
        band(1256f, 27f, BUTTER, 14f, 360f)
        row("money", GREEN, "Chiffre d'affaires net :", value(11, 0), 24f, 364f, 1196f)
        row("money", GREEN, "Coût des marchandises :", value(11, 1), 24f, 364f, 1214f)
        row("check", GREEN, "BÉNÉFICE BRUT :", value(11, 2), 24f, 364f, 1232f, 14f)
        row("minus", ORANGE, "Charges d'exploitation :", value(11, 3), 24f, 364f, 1251f)
        row("trophy", BROWN, "BÉNÉFICE NET ESTIMÉ :", value(11, 5), 24f, 364f, 1275f, 15.5f)
        row("", 0, "Marge nette :  (pertes : ${value(11, 4)})", value(11, 6), 50f, 364f, 1297f, 12.5f)

        // 12. Clôture
        card(392f, 1150f, 294f, 155f, NAVY, "12. CLÔTURE DE CAISSE", "calc", Color.WHITE)
        band(1232f, 16f, SKY, 394f, 290f)
        band(1264f, 17f, RED, 394f, 290f)
        listOf("Solde initial :", "Total des entrées :", "Total des sorties :", "Solde théorique :", "Argent réellement compté :")
            .forEachIndexed { i, l -> row("bank", ROYAL, l, value(12, i), 402f, 678f, 1196f + i * 16.5f, 12f) }
        row("", 0, "ÉCART DE CAISSE :", value(12, 5), 428f, 678f, 1277f, 12.5f, Color.WHITE)
        val state = value(12, 6)
        row("dots", ROYAL, "Situation :", "", 402f, 678f, 1297f, 12.5f)
        icon(if (state == "Conforme") "check" else "warn", 560f, 1292f, 16f, if (state == "Conforme") GREEN else ORANGE)
        put(state, 574f, 1297f, text(if (state == "Conforme") GREEN else ORANGE, 13f, true), 104f)

        // 13. Comparaison
        card(701f, 1149f, 311f, 146f, NAVY, "13. COMPARAISON DES PERFORMANCES", "chart", Color.WHITE)
        listOf("Ventes d'aujourd'hui :", "Ventes de la veille :", "Évolution :", "Meilleur produit :", "Produit le moins vendu :").forEachIndexed { i, l ->
            val v = value(13, i)
            val y = 1196f + i * 21f
            row("box", GREEN, l, "", 712f, 1000f, y, 12.5f)
            put(v, 1000f, y, text(if (i != 2) INK else if (v.startsWith("-") && v.length > 1) RED else GREEN, 13f, true, Paint.Align.RIGHT), 130f)
        }

        // 14 à 16
        card(12f, 1320f, 248f, 112f, NAVY, "14. PROBLÈMES ET OBSERVATIONS", "warn", AMBER)
        listOf("Anomalies", "Observations", "Accès refusés").forEachIndexed { i, l ->
            icon("warn", 27f, 1367f + i * 22f, 13f, AMBER)
            put("$l : ${value(14, i)}", 39f, 1372f + i * 22f, text(INK, 11.5f, true), 214f)
        }
        card(268f, 1320f, 272f, 112f, NAVY, "15. RECOMMANDATIONS", "bulb", AMBER)
        d.cards[15].orEmpty().take(3).forEachIndexed { i, (l, v) -> put("$l.  $v", 278f, 1373f + i * 22f, text(INK, 12f, true), 254f) }
        card(548f, 1320f, 264f, 124f, NAVY, "16. CONCLUSION GÉNÉRALE", "check", Color.WHITE)
        val good = value(16, 0) == "Bonne"
        put("La journée commerciale est :", 558f, 1370f, text(INK, 12.5f, true), 175f)
        put(value(16, 0), 738f, 1370f, text(if (good) GREEN else ORANGE, 13f, true), 70f)
        listOf("Chiffre d'affaires :", "Bénéfice net estimé :", "Situation des stocks :", "Situation de caisse :")
            .forEachIndexed { i, l ->
                val v = value(16, i + 1)
                val ok = i < 2 || v == "Stable" || v == "Conforme"
                row(if (ok) "check" else "warn", if (ok) GREEN else ORANGE, l, v, 558f, 804f, 1388f + i * 16.5f, 12f)
            }

        box(834f, 1306f, 178f, 144f, fill(SKY), 10f)
        put("Rapport établi par :", 923f, 1327f, text(INK, 13f, true, Paint.Align.CENTER), 168f)
        put(d.responsible, 923f, 1344f, text(INK, 13f, true, Paint.Align.CENTER), 168f)
        line(866f, 1402f, 980f, 1402f, INK, 1f)
        box(856f, 1414f, 134f, 27f, fill(NAVY), 10f)
        put("Signature", 923f, 1433f, text(Color.WHITE, 15f, true, Paint.Align.CENTER), 120f)

        // Pied de page : vague dorée sur bleu nuit
        fun wave(color: Int, top: Float) {
            val p = Path()
            p.moveTo(dx, top)
            p.quadTo(220f + dx, top - 8f, 430f + dx, top + 22f)
            p.quadTo(720f + dx, top + 34f, 1024f + dx, top + 4f)
            p.lineTo(1024f + dx, 1536f)
            p.lineTo(dx, 1536f)
            p.close()
            c.drawPath(p, fill(color))
        }
        wave(GOLD, 1448f)
        wave(NAVY, 1455f)
        put("Merci pour votre confiance !", 50f, 1505f, text(Color.WHITE, 26f, true, serif = true), 340f)
        line(120f, 1519f, 320f, 1514f, GOLD, 3f)
        icon("crown", 456f, 1502f, 46f, GOLD)
        put(d.storeName.uppercase(), 605f, 1501f, text(Color.WHITE, 19f, true, Paint.Align.CENTER), 240f)
        put("Toujours à vos côtés !", 605f, 1524f, text(GOLD, 15f, true, Paint.Align.CENTER, true), 230f)
        box(737f, 1472f, 275f, 58f, fill(GOLD), 26f)
        icon("check", 767f, 1501f, 32f, GREEN)
        put("FIN DU RAPPORT JOURNALIER", 891f, 1497f, text(INK, 13.5f, true, Paint.Align.CENTER), 210f)
        put("Destiné à la direction.", 891f, 1516f, text(INK, 12.5f, true, Paint.Align.CENTER), 210f)
    }
}
