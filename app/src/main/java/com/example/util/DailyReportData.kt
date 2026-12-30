package com.example.util

import com.example.data.local.*
import java.util.Calendar
import java.util.Locale

enum class Tone { NORMAL, GOOD, BAD, WARN, INFO }

sealed class Block {
    data class Heading(val title: String, val color: String = "") : Block()
    data class Values(val rows: List<Triple<String, String, Tone>>) : Block()
    data class Table(val headers: List<String>, val weights: List<Float>, val rows: List<List<String>>) : Block()
    data class Note(val text: String, val tone: Tone = Tone.NORMAL) : Block()
}

data class ReportInput(
    val storeName: String,
    val sales: List<SaleEntity>,
    val items: List<SaleItemEntity>,
    val products: List<ProductEntity>,
    val customers: List<CustomerEntity>,
    val suppliers: List<SupplierEntity>,
    val registers: List<CashRegisterEntity>,
    val cashMovements: List<CashMovementEntity>,
    val expenses: List<ExpenseEntity>,
    val purchases: List<PurchaseEntity>,
    val purchaseItems: List<PurchaseItemEntity>,
    val stockMovements: List<StockMovementEntity>,
    val invoices: List<InvoiceEntity>,
    val auditLogs: List<AuditLogEntity>,
    val expiredProducts: List<String>,
    val responsible: String,
    val observations: String,
    val withProfit: Boolean,
    val slogan: String = "",
    val city: String = "",
    val phone: String = "",
    val email: String = ""
)

/** Contenu de la page de synthèse : une liste (libellé, valeur) par numéro de cadre. */
data class Dashboard(
    val storeName: String,
    val slogan: String,
    val city: String,
    val phone: String,
    val email: String,
    val date: String,
    val time: String,
    val responsible: String,
    val cards: Map<Int, List<Pair<String, String>>>,
    val saleRows: List<List<String>>,
    val hiddenSaleRows: Int,
    val outNames: List<String>,
    val lowNames: List<String>,
    /** Nom du client et montant qu'il doit, du plus gros au plus petit. */
    val debtorRows: List<Pair<String, String>>
)

data class DailyReport(val number: String, val periodLabel: String, val blocks: List<Block>, val whatsappSummary: String, val dashboard: Dashboard)

object DailyReportBuilder {
    private fun money(v: Double) = Formatters.fcfa(v)

    private fun startOfDay(time: Long) = Calendar.getInstance().apply {
        timeInMillis = time
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }

    private fun Calendar.shifted(field: Int, amount: Int) = (clone() as Calendar).apply { add(field, amount) }.timeInMillis

    fun build(input: ReportInput, dayTime: Long, now: Long = System.currentTimeMillis()): DailyReport {
        val day = startOfDay(dayTime)
        val start = day.timeInMillis
        val end = day.shifted(Calendar.DAY_OF_MONTH, 1)
        fun inDay(t: Long) = t >= start && t < end

        val valid = input.sales.filter { it.status == "VALIDEE" }
        val today = valid.filter { inDay(it.createdAt) }
        val cancelled = input.sales.filter { it.status == "ANNULEE" && inDay(it.createdAt) }
        val itemsBySale = input.items.groupBy { it.saleId }
        val soldItems = today.flatMap { itemsBySale[it.id].orEmpty() }

        fun revenue(from: Long, to: Long) =
            valid.filter { it.createdAt >= from && it.createdAt < to }.sumOf { it.subtotal - it.discountAmount }

        val gross = today.sumOf { it.subtotal }
        val discounts = today.sumOf { it.discountAmount }
        val netRevenue = gross - discounts
        val cost = today.sumOf { it.totalCost }
        val grossProfit = netRevenue - cost
        val expenses = input.expenses.filter { inDay(it.expenseDate) }
        val expenseTotal = expenses.sumOf { it.amount }
        val moves = input.stockMovements.filter { inDay(it.createdAt) }
        val losses = moves.filter { it.type == "PERTE" || it.type == "ENDOMMAGE" }
        val lossValue = losses.sumOf { kotlin.math.abs(it.quantityDelta) * it.unitCost }
        val netProfit = grossProfit - expenseTotal - lossValue
        val margin = if (netRevenue > 0) netProfit / netRevenue * 100 else 0.0

        val weekStart = day.shifted(Calendar.DAY_OF_MONTH, -((day.get(Calendar.DAY_OF_WEEK) + 5) % 7))
        val monthStart = (day.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }.timeInMillis

        val byMethod = today.groupBy { it.paymentMethod }
            .mapValues { (_, list) -> list.sumOf { minOf(it.amountPaid, it.totalAmount) } }
        fun method(vararg keys: String) =
            byMethod.filterKeys { name -> keys.any { name.contains(it, ignoreCase = true) } }.values.sum()

        val active = input.products.filter { it.status == "ACTIF" }
        val out = active.filter { it.stockQuantity <= 0 }
        val low = active.filter { it.stockQuantity in 1..it.minThreshold }

        val registers = input.registers.filter { inDay(it.openedAt) || inDay(it.closedAt) || it.status == "OUVERTE" && it.openedAt < end }
        val closed = registers.filter { it.status == "FERMEE" && inDay(it.closedAt) }
        val open = registers.filter { it !in closed }
        val gap = closed.sumOf { it.discrepancy }

        val number = "RJ-" + java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.FRANCE).format(java.util.Date(now))
        val dateLabel = Formatters.date(start)
        val blocks = mutableListOf<Block>()
        fun heading(t: String) = blocks.add(Block.Heading(t))
        fun values(vararg rows: Triple<String, String, Tone>) = blocks.add(Block.Values(rows.toList()))
        fun row(label: String, value: String, tone: Tone = Tone.NORMAL) = Triple(label, value, tone)
        fun table(headers: List<String>, weights: List<Float>, rows: List<List<String>>, empty: String = "Aucune opération.") {
            if (rows.isEmpty()) blocks.add(Block.Note(empty)) else blocks.add(Block.Table(headers, weights, rows))
        }
        fun signed(v: Double) = if (v < 0) Tone.BAD else Tone.GOOD

        heading("A. Identification")
        values(
            row("Établissement", input.storeName),
            row("Date", dateLabel),
            row("Heure de génération", Formatters.dateTimeWithSeconds(now)),
            row("Responsable", input.responsible.ifBlank { "Non renseigné" }),
            row("Numéro du rapport", number),
            row("Période concernée", "$dateLabel de 00:00 à " + if (now < end) Formatters.time(now) else "23:59")
        )

        heading("B. Tableau de bord")
        values(
            row("Chiffre d'affaires du jour", money(netRevenue), Tone.GOOD),
            row("Chiffre d'affaires de la semaine", money(revenue(weekStart, end))),
            row("Chiffre d'affaires du mois", money(revenue(monthStart, end))),
            row("Nombre de ventes", today.size.toString()),
            row("Clients enregistrés servis", today.map { it.customerId }.filter { it > 0 }.distinct().size.toString()),
            row("Ventes au comptant (client anonyme)", today.count { it.customerId <= 0 }.toString()),
            row("Quantités vendues", soldItems.sumOf { it.quantity }.toString())
        )
        if (input.withProfit) values(
            row("Ventes brutes", money(gross)),
            row("Remises", money(discounts), if (discounts > 0) Tone.WARN else Tone.NORMAL),
            row("Coût des marchandises vendues", money(cost)),
            row("Bénéfice brut", money(grossProfit), signed(grossProfit)),
            row("Charges du jour", money(expenseTotal)),
            row("Pertes de stock (au prix d'achat)", money(lossValue), if (lossValue > 0) Tone.BAD else Tone.NORMAL),
            row("Bénéfice net estimé (brut - charges - pertes)", money(netProfit), signed(netProfit)),
            row("Marge nette", Formatters.percent(margin), signed(margin))
        )
        blocks.add(Block.Note("Montants hors TVA. Les ventes annulées sont exclues.", Tone.INFO))

        heading("C. Détail des ventes")
        table(
            listOf("Vente / heure", "Client / vendeur", "Produit", "Qté x prix", "Total", "Paiement / remise"),
            listOf(1.2f, 1.4f, 1.6f, 1.3f, 1f, 1.2f),
            today.sortedBy { it.createdAt }.flatMap { sale ->
                itemsBySale[sale.id].orEmpty().mapIndexed { i, it ->
                    listOf(
                        "${sale.invoiceNumber} ${Formatters.time(sale.createdAt)}",
                        "${sale.customerName} / ${sale.userName}",
                        it.productName,
                        "${it.quantity} x ${money(it.unitPrice)}",
                        money(it.lineTotal),
                        if (i == 0) sale.paymentMethod + if (sale.discountAmount > 0) " / remise ${money(sale.discountAmount)}" else "" else ""
                    )
                }
            }
        )

        heading("D. Encaissements par mode de paiement")
        val cash = method("Espèces")
        val orange = method("Orange")
        val mtn = method("MTN")
        val bank = method("Virement")
        val others = byMethod.values.sum() - cash - orange - mtn - bank
        values(
            row("Espèces", money(cash)), row("Orange Money", money(orange)), row("MTN MoMo", money(mtn)),
            row("Virements bancaires", money(bank)), row("Autres modes", money(others)),
            row("Total encaissé sur les ventes du jour", money(byMethod.values.sum()), Tone.GOOD)
        )

        heading("E. Caisse")
        table(
            listOf("Ouverte par", "Fonds initial", "Théorique", "Compté", "Écart"),
            listOf(1.5f, 1f, 1f, 1f, 1f),
            registers.map {
                val isClosed = it in closed
                listOf(
                    "${it.openedByName} ${Formatters.dateTime(it.openedAt)}",
                    money(it.openingBalance), money(it.theoreticalBalance),
                    if (isClosed) money(it.actualCountedBalance) else "Non clôturée",
                    if (isClosed) money(it.discrepancy) else "-"
                )
            },
            "Aucune caisse ouverte ce jour."
        )
        table(
            listOf("Heure", "Type", "Motif", "Montant", "Responsable"),
            listOf(0.7f, 0.8f, 2.4f, 1f, 1.1f),
            input.cashMovements.filter { inDay(it.createdAt) }.sortedBy { it.createdAt }
                .map { listOf(Formatters.time(it.createdAt), it.type, it.reason, money(it.amount), it.userName) },
            "Aucun mouvement de caisse."
        )

        heading("F. Achats et approvisionnements")
        val purchases = input.purchases.filter { inDay(it.createdAt) || inDay(it.receivedAt) }
        val purchaseLines = input.purchaseItems.groupBy { it.purchaseId }
        table(
            listOf("Commande / statut", "Fournisseur", "Produit", "Commandé / reçu", "Prix d'achat", "Réception"),
            listOf(1.3f, 1.2f, 1.6f, 1f, 1f, 0.9f),
            purchases.flatMap { p ->
                purchaseLines[p.id].orEmpty().map {
                    listOf("${p.orderNumber} ${p.status}", p.supplierName, it.productName, "${it.orderedQty} / ${it.receivedQty}", money(it.unitCost), Formatters.date(p.receivedAt))
                }
            },
            "Aucun achat ni réception."
        )
        if (purchases.isNotEmpty()) blocks.add(Block.Note("Montants payés et restant à payer aux fournisseurs : Non renseigné (l'application ne les enregistre pas par commande).", Tone.WARN))

        heading("G. État des stocks")
        val after = input.stockMovements.filter { it.createdAt >= end }.groupBy { it.productId }
        table(
            listOf("Produit", "Initial", "Entrées", "Vendus", "Autres sorties", "Final"),
            listOf(2.4f, 1f, 1f, 1f, 1f, 1f),
            moves.groupBy { it.productId }.map { (id, list) ->
                val current = input.products.find { it.id == id }?.stockQuantity
                val final = if (current != null) current - after[id].orEmpty().sumOf { it.quantityDelta }
                else list.maxByOrNull { it.createdAt }!!.newStock
                val entries = list.filter { it.quantityDelta > 0 }.sumOf { it.quantityDelta }
                val sold = -list.filter { it.type == "VENTE" }.sumOf { it.quantityDelta }
                val other = -list.filter { it.quantityDelta < 0 && it.type != "VENTE" }.sumOf { it.quantityDelta }
                listOf(list.first().productName, "${final - list.sumOf { it.quantityDelta }}", "$entries", "$sold", "$other", "$final")
            },
            "Aucun mouvement de stock."
        )
        values(
            row("Produits en stock faible (actuellement)", if (low.isEmpty()) "Aucun" else low.joinToString { "${it.name} (${it.stockQuantity})" }, if (low.isEmpty()) Tone.GOOD else Tone.WARN),
            row("Produits en rupture", if (out.isEmpty()) "Aucun" else out.joinToString { it.name }, if (out.isEmpty()) Tone.GOOD else Tone.BAD),
            row("Produits périmés", if (input.expiredProducts.isEmpty()) "Aucun signalé" else input.expiredProducts.joinToString(), if (input.expiredProducts.isEmpty()) Tone.NORMAL else Tone.BAD),
            row("Produits endommagés ou perdus", if (losses.isEmpty()) "Aucun" else losses.joinToString { "${it.productName} (${kotlin.math.abs(it.quantityDelta)})" }, if (losses.isEmpty()) Tone.NORMAL else Tone.BAD),
            row("Valeur des pertes", money(lossValue), if (lossValue > 0) Tone.BAD else Tone.NORMAL)
        )

        heading("H. Clients et crédits")
        val dayInvoices = input.invoices.filter { inDay(it.createdAt) && it.invoiceType == "FACTURE" && it.status != "ANNULEE" }
        val debtors = input.customers.filter { it.balance > 0 }
        values(
            row("Nouveaux crédits (factures du jour)", money(dayInvoices.sumOf { it.balanceDue })),
            row("Solde total des créances clients", money(debtors.sumOf { it.balance }), if (debtors.isEmpty()) Tone.GOOD else Tone.WARN)
        )
        table(
            listOf("Client débiteur", "Téléphone", "Solde", "Dernière opération"), listOf(2f, 1.3f, 1f, 1.2f),
            debtors.sortedByDescending { it.balance }.map { listOf(it.name, it.phone, money(it.balance), Formatters.date(it.lastTransactionAt)) },
            "Aucun client débiteur."
        )
        val repayments = input.auditLogs.filter { inDay(it.createdAt) && (it.module == "Clients" || it.module == "Facturation") && it.action.contains("a encaissé") }
        table(listOf("Heure", "Remboursement enregistré"), listOf(0.6f, 5f), repayments.map { listOf(Formatters.time(it.createdAt), it.action) }, "Aucun remboursement de crédit.")
        blocks.add(Block.Note("Dates d'échéance : Non renseigné.", Tone.INFO))

        heading("I. Fournisseurs et dettes")
        table(
            listOf("Fournisseur", "Société", "Dette actuelle"), listOf(2f, 2f, 1f),
            input.suppliers.filter { it.debtAmount > 0 }.map { listOf(it.name, it.company, money(it.debtAmount)) },
            "Aucune dette fournisseur enregistrée."
        )
        blocks.add(Block.Note("Nouvelles dettes et paiements fournisseurs du jour : Non renseigné.", Tone.WARN))

        heading("J. Dépenses")
        table(
            listOf("Catégorie", "Description", "Justificatif", "Par", "Montant"), listOf(1.1f, 2.2f, 1f, 1.1f, 1f),
            expenses.map { listOf(it.category, it.description, it.receiptRef.ifBlank { "Non renseigné" }, it.userName, money(it.amount)) },
            "Aucune dépense."
        )
        values(row("Total des dépenses", money(expenseTotal), if (expenseTotal > 0) Tone.WARN else Tone.NORMAL))

        heading("K. Retours et anomalies")
        table(
            listOf("Vente annulée", "Heure", "Vendeur", "Montant"), listOf(1.5f, 1f, 1.5f, 1f),
            cancelled.map { listOf(it.invoiceNumber, Formatters.time(it.createdAt), it.userName, money(it.totalAmount)) },
            "Aucune vente du jour annulée."
        )
        table(
            listOf("Heure", "Produit retourné", "Qté", "Motif"), listOf(0.7f, 2f, 0.5f, 2.3f),
            moves.filter { it.type == "RETOUR_CLIENT" }.map { listOf(Formatters.time(it.createdAt), it.productName, "${it.quantityDelta}", it.reason) },
            "Aucun retour."
        )
        val denied = input.auditLogs.filter { inDay(it.createdAt) && it.newValue == "Bloqué" }
        values(
            row("Écart de caisse", money(gap), if (gap < 0) Tone.BAD else if (gap > 0) Tone.WARN else Tone.GOOD),
            row("Accès refusés (opérations inhabituelles)", denied.size.toString(), if (denied.isEmpty()) Tone.GOOD else Tone.BAD),
            row("Réclamations et observations", input.observations.ifBlank { "Non renseigné" })
        )

        heading("L. Performance des produits")
        val ranking = soldItems.groupBy { it.productName }
            .map { (name, list) -> Triple(name, list.sumOf { it.quantity }, list.sumOf { it.lineTotal } to list.sumOf { it.lineProfit }) }
            .sortedByDescending { it.second }
        values(
            row("Produit le plus vendu", ranking.firstOrNull()?.first ?: "Non renseigné"),
            row("Produit le moins vendu", ranking.lastOrNull()?.first ?: "Non renseigné")
        )
        table(
            listOf("Rang", "Produit", "Qté", "Ventes") + if (input.withProfit) listOf("Bénéfice") else emptyList(),
            listOf(0.5f, 2.5f, 0.7f, 1.1f) + if (input.withProfit) listOf(1.1f) else emptyList(),
            ranking.mapIndexed { i, r ->
                listOf("${i + 1}", r.first, "${r.second}", money(r.third.first)) + if (input.withProfit) listOf(money(r.third.second)) else emptyList()
            }
        )
        val soldIds = soldItems.map { it.productId }.toSet()
        val unsold = active.filter { it.id !in soldIds }
        values(row("Produits non vendus aujourd'hui", if (unsold.isEmpty()) "Aucun" else unsold.joinToString { it.name }))

        heading("M. Performance des employés")
        val logs = input.auditLogs.filter { inDay(it.createdAt) }.sortedBy { it.createdAt }
        val names = (input.sales.filter { inDay(it.createdAt) }.map { it.userName } + logs.map { it.userName }).distinct()
        table(
            listOf("Employé", "Ventes", "Chiffre d'affaires", "Op. de caisse", "Annulations", "Accès refusés"),
            listOf(2f, 0.7f, 1.2f, 0.9f, 0.9f, 0.9f),
            names.map { n ->
                val mine = today.filter { it.userName == n }
                listOf(
                    n, "${mine.size}", money(mine.sumOf { it.subtotal - it.discountAmount }),
                    "${input.cashMovements.count { inDay(it.createdAt) && it.userName == n }}",
                    "${logs.count { it.userName == n && it.action.contains("annul", ignoreCase = true) }}",
                    "${denied.count { it.userName == n }}"
                )
            }
        )

        heading("N. Comparaison des performances")
        fun compare(label: String, current: Double, previous: Double): List<String> {
            val diff = current - previous
            val pct = if (previous > 0) Formatters.percent(diff / previous * 100) else "-"
            return listOf(label, money(current), money(previous), money(diff), pct)
        }
        val previousMonth = (day.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
        val previousMonthStart = (previousMonth.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }.timeInMillis
        table(
            listOf("Période", "Actuelle", "Précédente", "Écart", "Évolution"), listOf(1.8f, 1f, 1f, 1f, 0.8f),
            listOf(
                compare("Jour / veille", netRevenue, revenue(day.shifted(Calendar.DAY_OF_MONTH, -1), start)),
                compare("Semaine (à date)", revenue(weekStart, end), revenue(weekStart - 7 * 86_400_000L, end - 7 * 86_400_000L)),
                compare("Mois (à date)", revenue(monthStart, end), revenue(previousMonthStart, previousMonth.shifted(Calendar.DAY_OF_MONTH, 1)))
            )
        )

        heading("Journal de toutes les opérations du jour")
        table(listOf("Heure", "Employé", "Opération"), listOf(0.6f, 1.1f, 4.3f), logs.map { listOf(Formatters.time(it.createdAt), it.userName, it.action) })

        heading("O. Conclusion et recommandations")
        val problems = mutableListOf<String>()
        val actions = mutableListOf<String>()
        if (out.isNotEmpty()) { problems += "${out.size} produit(s) en rupture"; actions += "Réapprovisionner : ${out.take(5).joinToString { it.name }}." }
        if (low.isNotEmpty()) { problems += "${low.size} stock(s) faible(s)"; actions += "Commander avant rupture : ${low.take(5).joinToString { it.name }}." }
        if (gap != 0.0) { problems += "écart de caisse de ${money(gap)}"; actions += "Justifier l'écart de caisse." }
        if (open.isNotEmpty()) { problems += "caisse non clôturée"; actions += "Compter et clôturer la caisse." }
        if (input.expiredProducts.isNotEmpty()) { problems += "produits périmés"; actions += "Retirer les produits périmés." }
        if (debtors.isNotEmpty()) actions += "Relancer les clients débiteurs (${money(debtors.sumOf { it.balance })})."
        values(
            row("Résultat de la journée", if (today.isEmpty()) "Aucune vente enregistrée." else "${today.size} vente(s) pour ${money(netRevenue)}."),
            row("Situation financière", if (!input.withProfit) "Non affichée (permission bénéfices)." else "Bénéfice net estimé ${money(netProfit)}.", if (input.withProfit) signed(netProfit) else Tone.NORMAL),
            row("Situation de la caisse", if (open.isNotEmpty()) "Caisse encore ouverte." else "Écart total : ${money(gap)}."),
            row("Situation des stocks", "${out.size} rupture(s), ${low.size} stock(s) faible(s)."),
            row("Problèmes détectés", if (problems.isEmpty()) "Aucun" else problems.joinToString(), if (problems.isEmpty()) Tone.GOOD else Tone.BAD),
            row("Actions prioritaires demain", if (actions.isEmpty()) "Aucune action urgente." else actions.joinToString(" "), Tone.INFO)
        )

        val unknown = "Non renseigné"
        fun profit(v: Double) = if (input.withProfit) money(v) else "Masqué"
        fun cashTotal(pick: (CashRegisterEntity) -> Double) = if (registers.isEmpty()) unknown else money(registers.sumOf(pick))
        fun names(list: List<String>) = if (list.isEmpty()) "Aucun" else list.distinct().joinToString()
        val returned = moves.filter { it.type == "RETOUR_CLIENT" }.sumOf { it.quantityDelta }
        val entries = moves.filter { it.quantityDelta > 0 }.sumOf { it.quantityDelta }
        val outputs = -moves.filter { it.quantityDelta < 0 }.sumOf { it.quantityDelta }
        val lost = losses.sumOf { kotlin.math.abs(it.quantityDelta) }
        val yesterday = revenue(day.shifted(Calendar.DAY_OF_MONTH, -1), start)
        val evolution = if (yesterday > 0) (if (netRevenue >= yesterday) "+" else "") + Formatters.percent((netRevenue - yesterday) / yesterday * 100) else "-"
        fun category(vararg keys: String) = expenses.filter { e -> keys.any { e.category.contains(it, ignoreCase = true) } }
        val transport = category("Transport")
        val power = category("lectricit")
        val water = expenses.filter { it.category.equals("Eau", ignoreCase = true) }
        val staff = category("Salaire", "Personnel")
        val upkeep = category("Entretien", "Maintenance")
        val otherExpenses = expenseTotal - (transport + power + water + staff + upkeep).sumOf { it.amount }
        val cashState = when {
            registers.isEmpty() -> unknown
            open.isNotEmpty() -> "Non clôturée"
            gap != 0.0 -> "Écart"
            else -> "Conforme"
        }
        val allSaleRows = today.sortedBy { it.createdAt }.flatMap { sale -> itemsBySale[sale.id].orEmpty().map { it to sale.paymentMethod } }
        val cards = mapOf(
            1 to listOf(
                "CA du jour" to money(netRevenue), "CA de la semaine" to money(revenue(weekStart, end)),
                "CA du mois" to money(revenue(monthStart, end)), "Bénéfice brut" to profit(grossProfit),
                "Bénéfice net estimé" to profit(netProfit), "Nombre de ventes" to "${today.size}",
                "Clients enregistrés servis" to "${today.map { it.customerId }.filter { it > 0 }.distinct().size}",
                "Quantité vendue" to "${soldItems.sumOf { it.quantity }}"
            ),
            2 to listOf("Total des ventes" to money(netRevenue), "Remises accordées" to money(discounts), "Articles retournés" to "$returned"),
            3 to listOf(
                "Espèces" to money(cash), "Orange Money" to money(orange), "MTN Mobile Money" to money(mtn),
                "Virement bancaire" to money(bank), "Autres paiements" to money(others),
                "TOTAL ENCAISSÉ" to money(byMethod.values.sum()), "Ventes à crédit" to money(dayInvoices.sumOf { it.balanceDue }),
                "Impayés (total)" to money(input.invoices.filter { it.invoiceType == "FACTURE" && it.status != "ANNULEE" }.sumOf { it.balanceDue })
            ),
            4 to listOf(
                "Ventes en espèces" to cashTotal { it.totalSalesCash }, "Autres entrées" to cashTotal { it.totalCashIn },
                "Total entrées" to cashTotal { it.totalSalesCash + it.totalCashIn },
                "Dépenses de caisse" to cashTotal { it.totalExpenses }, "Retraits et sorties" to cashTotal { it.totalCashOut },
                "Total sorties" to cashTotal { it.totalExpenses + it.totalCashOut }
            ),
            5 to listOf(
                "Produits achetés" to names(purchases.flatMap { p -> purchaseLines[p.id].orEmpty().map { it.productName } }),
                "Quantités réceptionnées" to "${moves.filter { it.type == "RECEPTION" }.sumOf { it.quantityDelta }}",
                "Fournisseurs concernés" to names(purchases.map { it.supplierName }),
                "Montant des commandes" to money(purchases.sumOf { it.totalAmount }),
                "Achats payés" to unknown, "Reste à payer" to unknown
            ),
            6 to listOf(
                "Produits disponibles" to "${active.size - out.size}", "Stock faible" to "${low.size}",
                "En rupture" to "${out.size}", "Entrées en stock" to "$entries", "Sorties de stock" to "$outputs",
                "Pertes ou endommagés" to if (lost == 0) "Aucun" else "$lost"
            ) + (out + low).take(3).map { "surveiller" to "${it.name} : ${it.stockQuantity}" },
            7 to listOf(
                "Clients débiteurs" to "${debtors.size}", "Nouveaux crédits" to money(dayInvoices.sumOf { it.balanceDue }),
                "Règlements reçus" to "${repayments.size}", "Créances restantes" to money(debtors.sumOf { it.balance }),
                "Clients concernés" to names(debtors.map { it.name })
            ),
            8 to listOf(
                "Fournisseurs à payer" to "${input.suppliers.count { it.debtAmount > 0 }}", "Nouvelles dettes" to unknown,
                "Dettes réglées" to unknown, "Dettes restantes" to money(input.suppliers.sumOf { it.debtAmount })
            ),
            9 to listOf(
                "Transport" to money(transport.sumOf { it.amount }), "Électricité" to money(power.sumOf { it.amount }),
                "Eau" to money(water.sumOf { it.amount }), "Personnel" to money(staff.sumOf { it.amount }),
                "Entretien" to money(upkeep.sumOf { it.amount }), "Autres charges" to money(otherExpenses),
                "TOTAL" to money(expenseTotal)
            ),
            10 to listOf(
                "Ventes annulées" to "${cancelled.size}", "Valeur annulée" to money(cancelled.sumOf { it.totalAmount }),
                "Produits retournés" to "$returned", "Remboursements" to unknown, "Produits perdus" to "$lost"
            ),
            11 to listOf(
                "CA net" to money(netRevenue), "Coût des marchandises" to profit(cost), "BÉNÉFICE BRUT" to profit(grossProfit),
                "Charges d'exploitation" to money(expenseTotal), "Pertes de stock" to money(lossValue),
                "BÉNÉFICE NET" to profit(netProfit), "Marge nette" to if (input.withProfit) Formatters.percent(margin) else "Masqué"
            ),
            12 to listOf(
                "Solde initial" to cashTotal { it.openingBalance }, "Total des entrées" to cashTotal { it.totalSalesCash + it.totalCashIn },
                "Total des sorties" to cashTotal { it.totalExpenses + it.totalCashOut }, "Solde théorique" to cashTotal { it.theoreticalBalance },
                "Argent compté" to if (closed.isEmpty()) unknown else money(closed.sumOf { it.actualCountedBalance }),
                "ÉCART DE CAISSE" to if (closed.isEmpty()) unknown else money(gap), "Situation" to cashState
            ),
            13 to listOf(
                "Ventes d'aujourd'hui" to money(netRevenue), "Ventes de la veille" to money(yesterday), "Évolution" to evolution,
                "Meilleur produit" to (ranking.firstOrNull()?.first ?: "Aucun"), "Moins vendu" to (ranking.lastOrNull()?.first ?: "Aucun")
            ),
            14 to listOf(
                "Anomalies" to if (problems.isEmpty()) "Aucune" else problems.joinToString(),
                "Observations" to input.observations.ifBlank { unknown },
                "Accès refusés" to "${denied.size}"
            ),
            15 to (actions.ifEmpty { listOf("Aucune action urgente.") }).take(4).mapIndexed { i, a -> "${i + 1}" to a },
            16 to listOf(
                "La journée est" to when { today.isEmpty() -> "Sans vente"; problems.isEmpty() -> "Bonne"; else -> "À surveiller" },
                "Chiffre d'affaires" to money(netRevenue), "Bénéfice net" to profit(netProfit),
                "Stocks" to if (out.isEmpty() && low.isEmpty()) "Stable" else "À réapprovisionner", "Caisse" to cashState
            )
        )
        val dashboard = Dashboard(
            input.storeName, input.slogan, input.city, input.phone, input.email, dateLabel, Formatters.time(now),
            input.responsible.ifBlank { unknown }, cards,
            allSaleRows.take(5).mapIndexed { i, (item, method) ->
                listOf("${i + 1}", item.productName, "${item.quantity}", money(item.unitPrice), money(item.lineTotal), method)
            },
            (allSaleRows.size - 5).coerceAtLeast(0),
            out.map { it.name },
            low.sortedBy { it.stockQuantity }.map { "${it.name} : ${it.stockQuantity}" },
            debtors.sortedByDescending { it.balance }.map { it.name to money(it.balance) }
        )

        // Listes nominatives placées juste après la synthèse : rien n'est tronqué.
        val highlights = mutableListOf<Block>()
        fun list(title: String, color: String, headers: List<String>, weights: List<Float>, rows: List<List<String>>, empty: String) {
            highlights.add(Block.Heading("$title (${rows.size})", color))
            highlights.add(if (rows.isEmpty()) Block.Note(empty, Tone.GOOD) else Block.Table(headers, weights, rows))
        }
        fun supplierName(id: Long) = input.suppliers.find { it.id == id }?.name ?: unknown
        list(
            "Produits en rupture de stock", "#F0143C", listOf("Produit", "Catégorie", "Seuil", "Fournisseur", "Prix de vente"),
            listOf(2.2f, 1.3f, 0.6f, 1.4f, 1.1f),
            out.sortedBy { it.name }.map { listOf(it.name, it.categoryName, "${it.minThreshold}", supplierName(it.supplierId), money(it.sellingPrice)) },
            "Aucun produit en rupture."
        )
        list(
            "Produits en stock faible", "#FF6A00", listOf("Produit", "Reste", "Seuil", "Catégorie", "Fournisseur"),
            listOf(2.4f, 0.7f, 0.7f, 1.3f, 1.4f),
            low.sortedBy { it.stockQuantity }.map { listOf(it.name, "${it.stockQuantity}", "${it.minThreshold}", it.categoryName, supplierName(it.supplierId)) },
            "Aucun produit en stock faible."
        )
        list(
            "Clients ayant des dettes", "#8B2CF5", listOf("Client", "Téléphone", "Montant dû", "Dernière opération"),
            listOf(2.2f, 1.4f, 1.2f, 1.2f),
            debtors.sortedByDescending { it.balance }.map {
                listOf(it.name, it.phone, money(it.balance), if (it.lastTransactionAt > 0) Formatters.date(it.lastTransactionAt) else unknown)
            },
            "Aucun client ne doit d'argent."
        )
        list(
            "Fournisseurs à payer", "#E6007E", listOf("Fournisseur", "Société", "Téléphone", "Montant dû"),
            listOf(1.8f, 1.8f, 1.3f, 1.1f),
            input.suppliers.filter { it.debtAmount > 0 }.sortedByDescending { it.debtAmount }
                .map { listOf(it.name, it.company, it.phone, money(it.debtAmount)) },
            "Aucune dette fournisseur enregistrée."
        )
        list(
            "Produits vendus aujourd'hui", "#00A844", listOf("Produit", "Quantité", "Montant", "Stock restant"),
            listOf(2.8f, 0.9f, 1.3f, 1f),
            soldItems.groupBy { it.productId to it.productName }.entries.sortedByDescending { e -> e.value.sumOf { it.lineTotal } }
                .map { (key, lines) ->
                    listOf(
                        key.second, "${lines.sumOf { it.quantity }}", money(lines.sumOf { it.lineTotal }),
                        input.products.find { it.id == key.first }?.stockQuantity?.toString() ?: unknown
                    )
                },
            "Aucun produit vendu."
        )
        highlights.add(Block.Heading("Valeur du stock", "#0091EA"))
        highlights.add(
            Block.Values(
                listOfNotNull(
                    Triple("Produits actifs", "${active.size}", Tone.NORMAL),
                    Triple("Articles en rayon", "${active.sumOf { it.stockQuantity.coerceAtLeast(0) }}", Tone.NORMAL),
                    Triple("Valeur au prix de vente", money(active.sumOf { it.stockQuantity.coerceAtLeast(0) * it.sellingPrice }), Tone.GOOD),
                    if (input.withProfit) Triple("Valeur au prix d'achat", money(active.sumOf { it.stockQuantity.coerceAtLeast(0) * it.purchasePrice }), Tone.INFO) else null
                )
            )
        )
        blocks.addAll(0, highlights)

        val summary = buildString {
            appendLine("🏢 *RAPPORT JOURNALIER — ${input.storeName}*")
            appendLine("📅 Date : $dateLabel")
            appendLine("━━━━━━━━━━━━━━")
            appendLine("💰 Ventes : ${money(netRevenue)}")
            if (input.withProfit) {
                appendLine("📈 Bénéfice brut : ${money(grossProfit)}")
                appendLine("🏆 Bénéfice net estimé : ${money(netProfit)}")
            }
            appendLine("🛒 Nombre de ventes : ${today.size}")
            appendLine("━━━━━━━━━━━━━━")
            appendLine("💵 Espèces : ${money(cash)}")
            appendLine("📱 Orange Money : ${money(orange)}")
            appendLine("📱 MTN MoMo : ${money(mtn)}")
            appendLine("💸 Dépenses : ${money(expenseTotal)}")
            appendLine("━━━━━━━━━━━━━━")
            appendLine("🟢 Produits disponibles : ${active.size - out.size}")
            appendLine("🟠 Stocks faibles : ${low.size}")
            appendLine("🔴 Ruptures : ${out.size}")
            appendLine("━━━━━━━━━━━━━━")
            if (closed.isNotEmpty()) {
                appendLine("⚖️ Solde théorique : ${money(closed.sumOf { it.theoreticalBalance })}")
                appendLine("Solde réel : ${money(closed.sumOf { it.actualCountedBalance })}")
                appendLine("Écart : ${money(gap)}")
            }
            if (open.isNotEmpty()) appendLine("⚠️ Caisse non clôturée")
            appendLine("📎 Rapport PDF détaillé joint.")
            append("✍️ Responsable : ${input.responsible.ifBlank { "Non renseigné" }}")
        }
        return DailyReport(number, dateLabel, blocks, summary, dashboard)
    }
}
