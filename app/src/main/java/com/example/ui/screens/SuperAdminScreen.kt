@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.security.ActivationCode
import com.example.security.AdminData
import com.example.security.AppConfig
import com.example.security.ManagedAccount
import com.example.security.SuperAdmin
import com.example.util.Formatters
import kotlinx.coroutines.launch

/** Accès à l'espace super administrateur depuis le menu de la boutique. */
val LocalSuperAdminEntry = staticCompositionLocalOf<(() -> Unit)?> { null }

private const val DAY_MS = 24L * 60L * 60L * 1000L

private val Navy = Color(0xFF0A1F5C)
private val Royal = Color(0xFF1446D8)
private val Gold = Color(0xFFF5B716)
private val Green = Color(0xFF0B8A3A)
private val Red = Color(0xFFD20F12)
private val Orange = Color(0xFFD95A0B)
private val Purple = Color(0xFF6D28D9)
private val Teal = Color(0xFF00838F)

private val FILTERS = listOf("Tous", "Actifs", "Payants", "Essais", "Bientôt expirés", "Expirés", "Bloqués", "Inactifs")

private fun ManagedAccount.isActive(now: Long) = !blocked && licenseEnd > now
private fun ManagedAccount.isPaying(now: Long) = !blocked && paidEnd > now
private fun ManagedAccount.expiresSoon(now: Long) = isActive(now) && licenseEnd - now <= 3 * DAY_MS
private fun ManagedAccount.title() = storeName.ifBlank { email }

private fun ManagedAccount.matches(filter: String, now: Long) = when (filter) {
    "Actifs" -> isActive(now)
    "Payants" -> isPaying(now)
    "Essais" -> isActive(now) && paidPlan.isEmpty()
    "Bientôt expirés" -> expiresSoon(now)
    "Expirés" -> !blocked && licenseEnd <= now
    "Bloqués" -> blocked
    "Inactifs" -> lastSeenAt < now - 7 * DAY_MS
    else -> true
}

private fun open(context: Context, uri: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }
}

private fun share(context: Context, text: String, title: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(Intent.createChooser(send, title)) }
}

/** Numéro au format international attendu par WhatsApp. */
private fun international(phone: String): String {
    val digits = phone.filter { it.isDigit() }.removePrefix("00")
    return if (digits.length == 9) "237$digits" else digits
}

private fun csv(accounts: List<ManagedAccount>): String {
    fun cell(v: String): String {
        // Un tableur ne doit pas exécuter une valeur saisie par un client comme une formule.
        val safe = if (v.firstOrNull() in listOf('=', '+', '-', '@')) "'$v" else v
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }
    val rows = accounts.map {
        listOf(it.storeName, it.email, it.city, it.phone, it.plan, if (it.licenseEnd > 0) Formatters.date(it.licenseEnd) else "", if (it.blocked) "oui" else "non")
            .joinToString(";") { v -> cell(v) }
    }
    return (listOf("Boutique;E-mail;Ville;Téléphone;Formule;Fin;Bloqué") + rows).joinToString("\n")
}

@Composable
fun SuperAdminScreen(onOpenStore: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var section by remember { mutableIntStateOf(0) }
    var data by remember { mutableStateOf<AdminData?>(null) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("Tous") }
    var selected by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        loading = true
        message = ""
        SuperAdmin.load(context)
            .onSuccess { data = it; message = "" }
            .onFailure {
                val detail = it.message.orEmpty()
                message = when {
                    "PERMISSION_DENIED" in detail -> "Accès refusé par Firestore : publiez les règles dans la base (default).\n$detail"
                    "Timed out" in detail -> "Connexion trop lente. Touchez ↻ pour réessayer."
                    else -> "Lecture impossible : $detail"
                }
            }
        loading = false
    }

    /** Exécute une action, la note au journal puis recharge. */
    fun act(done: String, journal: String, action: suspend () -> Result<Unit>) {
        scope.launch {
            busy = true
            if (action().isSuccess) {
                SuperAdmin.log(context, journal)
                reload()
                message = done
            } else {
                message = "Action refusée ou hors connexion."
            }
            busy = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    val sections = listOf(
        "Accueil" to Icons.Rounded.Dashboard,
        "Clients" to Icons.Rounded.People,
        "Codes" to Icons.Rounded.VpnKey,
        "Messages" to Icons.Rounded.Campaign,
        "Réglages" to Icons.Rounded.Settings
    )

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar {
                sections.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = section == i,
                        onClick = { section = i },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, maxLines = 1) }
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Navy, Royal))).statusBarsPadding().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Super administrateur", color = Color.White, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleLarge)
                        Text(sections[section].first, color = Gold, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { scope.launch { reload() } }, enabled = !loading) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Actualiser", tint = Color.White)
                    }
                    IconButton(onClick = onOpenStore) {
                        Icon(Icons.Rounded.Storefront, contentDescription = "Ouvrir ma boutique", tint = Color.White)
                    }
                }
            }
            if (loading || busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (message.isNotBlank()) Text(message, Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.primary)

            val d = data
            if (d != null) {
                Box(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                    when (section) {
                        0 -> HomeSection(d, onFilter = { filter = it; section = 1 }, onSelect = { selected = it })
                        1 -> ClientsSection(d.accounts, filter, { filter = it }, onSelect = { selected = it })
                        2 -> CodesSection(d, busy, ::act)
                        3 -> MessagesSection(d, busy, ::act)
                        else -> SettingsSection(d, busy, ::act)
                    }
                }
            }
        }
    }

    val account = data?.accounts?.find { it.uid == selected }
    if (account != null) ClientDialog(account, busy, onClose = { selected = null }, act = ::act)
}

private typealias Act = (String, String, suspend () -> Result<Unit>) -> Unit

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontWeight = FontWeight.Bold, color = Navy, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun Tile(label: String, value: String, color: Color, modifier: Modifier, onClick: () -> Unit = {}) {
    Card(onClick = onClick, modifier = modifier, colors = CardDefaults.cardColors(containerColor = color), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(value, color = Color.White, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
            Text(label, color = Color.White, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun HomeSection(d: AdminData, onFilter: (String) -> Unit, onSelect: (String) -> Unit) {
    val now = System.currentTimeMillis()
    fun count(filter: String) = d.accounts.count { it.matches(filter, now) }
    val revenue = d.accounts.filter { it.isPaying(now) }
        .sumOf { if (it.paidPlan == "ENTREPRISE") d.config.priceEntreprise else d.config.priceBoutique }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (d.config.maintenance) Text("⚠️ Mode maintenance activé : les clients sont bloqués.", color = Red, fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = Navy), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Valeur mensuelle estimée des licences actives", color = Color.White)
                Text(Formatters.fcfa(revenue.toDouble()), color = Gold, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.headlineMedium)
            }
        }
        listOf(
            listOf(Triple("Comptes", "Tous", Royal), Triple("Actifs", "Actifs", Green)),
            listOf(Triple("Payants", "Payants", Teal), Triple("En essai", "Essais", Purple)),
            listOf(Triple("Expirent sous 3 jours", "Bientôt expirés", Orange), Triple("Expirés", "Expirés", Red)),
            listOf(Triple("Bloqués", "Bloqués", Color(0xFF374151)), Triple("Inactifs depuis 7 jours", "Inactifs", Color(0xFF8D5A12)))
        ).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (label, filter, color) -> Tile(label, "${count(filter)}", color, Modifier.weight(1f)) { onFilter(filter) } }
            }
        }
        SectionTitle("À relancer")
        val follow = d.accounts.filter { it.expiresSoon(now) }.sortedBy { it.licenseEnd }
        if (follow.isEmpty()) Text("Aucune licence n'expire dans les 3 jours.")
        follow.take(5).forEach { a -> AccountRow(a, now) { onSelect(a.uid) } }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun AccountRow(a: ManagedAccount, now: Long, onClick: () -> Unit) {
    val (status, color) = when {
        a.blocked -> "Bloqué" to Red
        a.licenseEnd <= now -> "${a.plan} expiré" to Red
        a.expiresSoon(now) -> "${a.plan} · fin le ${Formatters.date(a.licenseEnd)}" to Orange
        else -> "${a.plan} · fin le ${Formatters.date(a.licenseEnd)}" to Green
    }
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp), shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(5.dp).height(48.dp).background(color, RoundedCornerShape(3.dp)))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(a.title(), fontWeight = FontWeight.Bold, maxLines = 1)
                Text(listOf(a.email, a.city).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                Text(status, color = color, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = "Détails")
        }
    }
}

@Composable
private fun ClientsSection(accounts: List<ManagedAccount>, filter: String, onFilter: (String) -> Unit, onSelect: (String) -> Unit) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf("Activité") }
    val now = System.currentTimeMillis()
    val shown = accounts
        .filter { it.matches(filter, now) && "${it.storeName} ${it.email} ${it.city} ${it.phone}".contains(search.trim(), ignoreCase = true) }
        .let { list ->
            when (sort) {
                "Nom" -> list.sortedBy { it.title().lowercase() }
                "Échéance" -> list.sortedBy { it.licenseEnd }
                else -> list.sortedByDescending { it.lastSeenAt }
            }
        }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(search, { search = it }, placeholder = { Text("Nom, e-mail, ville, téléphone") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FILTERS.forEach { f ->
                if (f == filter) Button(onClick = { onFilter(f) }) { Text(f) } else OutlinedButton(onClick = { onFilter(f) }) { Text(f) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${shown.size} client(s)", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            TextButton(onClick = { sort = when (sort) { "Activité" -> "Nom"; "Nom" -> "Échéance"; else -> "Activité" } }) { Text("Tri : $sort") }
            IconButton(onClick = { share(context, csv(shown), "Exporter les clients") }, enabled = shown.isNotEmpty()) {
                Icon(Icons.Rounded.Share, contentDescription = "Exporter la liste")
            }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.uid }) { a -> AccountRow(a, now) { onSelect(a.uid) } }
        }
    }
}

@Composable
private fun ClientDialog(a: ManagedAccount, busy: Boolean, onClose: () -> Unit, act: Act) {
    val context = LocalContext.current
    var note by remember(a.uid) { mutableStateOf(a.note) }
    var confirm by remember(a.uid) { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    val now = System.currentTimeMillis()

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(a.title()) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(a.email)
                if (a.city.isNotBlank()) Text(a.city)
                if (a.phone.isNotBlank()) Text(a.phone)
                Text("Dernière activité : " + if (a.lastSeenAt > 0) Formatters.dateTime(a.lastSeenAt) else "inconnue")
                Text(
                    when {
                        a.blocked -> "Compte bloqué"
                        a.licenseEnd > now -> "${a.plan} jusqu'au ${Formatters.date(a.licenseEnd)}"
                        else -> "${a.plan} expiré"
                    },
                    fontWeight = FontWeight.Bold, color = if (a.isActive(now)) Green else Red
                )
                SectionTitle("Contacter")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val number = international(a.phone)
                    OutlinedButton(onClick = {
                        open(context, "https://wa.me/$number?text=" + Uri.encode("Bonjour ${a.title()}, au sujet de votre licence Smart Store."))
                    }, enabled = number.isNotEmpty()) { Text("WhatsApp") }
                    OutlinedButton(onClick = { open(context, "tel:+$number") }, enabled = number.isNotEmpty()) { Text("Appeler") }
                    OutlinedButton(onClick = { open(context, "mailto:${a.email}") }) { Text("E-mail") }
                }
                SectionTitle("Ajouter du temps")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(7, 30, 90).forEach { days ->
                        Button(onClick = {
                            confirm = "Ajouter $days jours à ${a.title()} ?" to {
                                act("Licence prolongée.", "+$days jours : ${a.title()}") { SuperAdmin.extend(context, a, days) }
                            }
                        }, enabled = !busy) { Text("+$days j") }
                    }
                }
                if (a.extraUntil > now) {
                    TextButton(onClick = {
                        confirm = "Retirer la prolongation de ${a.title()} ?" to {
                            act("Prolongation retirée.", "Prolongation retirée : ${a.title()}") { SuperAdmin.removeExtension(context, a) }
                        }
                    }, enabled = !busy) { Text("Retirer la prolongation") }
                }
                SectionTitle("Note privée")
                OutlinedTextField(note, { note = it.take(500) }, placeholder = { Text("Paiement, suivi…") }, modifier = Modifier.fillMaxWidth())
                OutlinedButton(
                    onClick = { act("Note enregistrée.", "Note modifiée : ${a.title()}") { SuperAdmin.saveNote(context, a, note) } },
                    enabled = !busy && note != a.note
                ) { Text("Enregistrer la note") }
                SectionTitle("Accès")
                Button(
                    onClick = {
                        val verb = if (a.blocked) "Débloquer" else "Bloquer"
                        confirm = "$verb ${a.title()} ?" to {
                            act("Compte mis à jour.", "$verb : ${a.title()}") { SuperAdmin.setBlocked(context, a, !a.blocked) }
                        }
                    },
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = if (a.blocked) Green else Red),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (a.blocked) "Débloquer le compte" else "Bloquer le compte") }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Fermer") } }
    )

    confirm?.let { (question, action) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Confirmation") },
            text = { Text(question) },
            confirmButton = { TextButton(onClick = { confirm = null; action() }) { Text("Confirmer") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Annuler") } }
        )
    }
}

@Composable
private fun CodesSection(d: AdminData, busy: Boolean, act: Act) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf("") }
    var created by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<ActivationCode?>(null) }

    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Nouveau code (30 jours, usage unique)")
                OutlinedTextField(note, { note = it.take(80) }, placeholder = { Text("Pour quel client ? (facultatif)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("BOUTIQUE" to Green, "ENTREPRISE" to Royal).forEach { (plan, color) ->
                        Button(
                            onClick = {
                                scope.launch {
                                    creating = true
                                    SuperAdmin.createCode(context, plan, note)
                                        .onSuccess {
                                            created = it
                                            error = ""
                                            SuperAdmin.log(context, "Code $plan créé ${note.trim()}")
                                        }
                                        .onFailure { error = "Création impossible : connexion ou règles Firestore." }
                                    creating = false
                                }
                            },
                            enabled = !creating && !busy,
                            colors = ButtonDefaults.buttonColors(containerColor = color),
                            modifier = Modifier.weight(1f)
                        ) { Text(plan) }
                    }
                }
                if (error.isNotBlank()) Text(error, color = Red)
                if (created.isNotBlank()) {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3C4)), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text("Notez ce code, il ne sera plus affiché :")
                            Text(created, fontWeight = FontWeight.ExtraBold, color = Navy)
                            Button(onClick = { share(context, "Votre code d'activation Smart Store : $created", "Envoyer le code") }) { Text("Envoyer") }
                        }
                    }
                }
                SectionTitle("Historique · ${d.codes.count { it.usedBy.isEmpty() }} code(s) non utilisé(s)")
                Text("Touchez ↻ en haut pour voir les codes qui viennent d'être créés.", style = MaterialTheme.typography.bodySmall)
            }
        }
        items(d.codes, key = { it.hash }) { c ->
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${c.plan} · ${c.note.ifBlank { "sans nom" }}", fontWeight = FontWeight.Bold)
                        if (c.createdAt > 0) Text("Créé le ${Formatters.date(c.createdAt)}", style = MaterialTheme.typography.bodySmall)
                        Text(if (c.usedBy.isEmpty()) "Non utilisé" else "Utilisé par ${c.usedBy}", color = if (c.usedBy.isEmpty()) Orange else Green, style = MaterialTheme.typography.bodySmall)
                    }
                    if (c.usedBy.isEmpty()) {
                        IconButton(onClick = { toDelete = c }, enabled = !busy) { Icon(Icons.Rounded.Delete, contentDescription = "Supprimer", tint = Red) }
                    }
                }
            }
        }
    }

    toDelete?.let { c ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Supprimer ce code ?") },
            text = { Text("Le code ${c.plan} (${c.note.ifBlank { "sans nom" }}) ne pourra plus être activé.") },
            confirmButton = { TextButton(onClick = { toDelete = null; act("Code supprimé.", "Code supprimé ${c.note}") { SuperAdmin.deleteCode(context, c) } }) { Text("Supprimer") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Annuler") } }
        )
    }
}

@Composable
private fun MessagesSection(d: AdminData, busy: Boolean, act: Act) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle("Annonce en cours")
        Text(d.announcement.ifBlank { "Aucune annonce." })
        SectionTitle("Modèles")
        listOf(
            "Nouvelle version disponible. Mettez votre application à jour.",
            "Pensez à renouveler votre licence avant son expiration.",
            "Une maintenance est prévue bientôt. Synchronisez vos ventes."
        ).forEach { model -> OutlinedButton(onClick = { text = model }, modifier = Modifier.fillMaxWidth()) { Text(model) } }
        OutlinedTextField(text, { text = it.take(500) }, label = { Text("Message à tous") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = { act("Annonce publiée.", "Annonce publiée") { SuperAdmin.publishAnnouncement(context, text) } },
            enabled = !busy && text.isNotBlank(), modifier = Modifier.fillMaxWidth()
        ) { Text("Publier") }
        TextButton(
            onClick = { act("Annonce retirée.", "Annonce retirée") { SuperAdmin.publishAnnouncement(context, "") } },
            enabled = !busy && d.announcement.isNotBlank()
        ) { Text("Retirer l'annonce") }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(value, { onChange(it.filter { c -> c.isDigit() }.take(15)) }, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
}

@Composable
private fun SettingsSection(d: AdminData, busy: Boolean, act: Act) {
    val context = LocalContext.current
    val c = d.config
    var orange1 by remember(c) { mutableStateOf(c.orange1) }
    var orange2 by remember(c) { mutableStateOf(c.orange2) }
    var mtn by remember(c) { mutableStateOf(c.mtn) }
    var priceBoutique by remember(c) { mutableStateOf("${c.priceBoutique}") }
    var priceEntreprise by remember(c) { mutableStateOf("${c.priceEntreprise}") }
    var trial by remember(c) { mutableStateOf("${c.trialDays}") }
    var maintenanceText by remember(c) { mutableStateOf(c.maintenanceMessage) }
    var confirmMaintenance by remember { mutableStateOf(false) }

    fun edited() = AppConfig(
        orange1, orange2, mtn,
        priceBoutique.toLongOrNull() ?: c.priceBoutique, priceEntreprise.toLongOrNull() ?: c.priceEntreprise,
        (trial.toIntOrNull() ?: c.trialDays).coerceIn(0, 90), c.maintenance, maintenanceText.trim().take(300)
    )

    fun save(config: AppConfig, journal: String) = act("Réglages enregistrés.", journal) { SuperAdmin.saveConfig(context, config) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Numéros de paiement (avec 237)")
        Field(orange1, { orange1 = it }, "Orange Money 1")
        Field(orange2, { orange2 = it }, "Orange Money 2")
        Field(mtn, { mtn = it }, "MTN MoMo")
        SectionTitle("Tarifs affichés (FCFA par mois)")
        Field(priceBoutique, { priceBoutique = it }, "BOUTIQUE")
        Field(priceEntreprise, { priceEntreprise = it }, "ENTREPRISE")
        SectionTitle("Essai gratuit")
        Field(trial, { trial = it }, "Durée en jours (0 à 90)")
        Text("La durée s'applique aussi aux essais en cours.", style = MaterialTheme.typography.bodySmall)
        SectionTitle("Maintenance")
        OutlinedTextField(maintenanceText, { maintenanceText = it.take(300) }, label = { Text("Message affiché aux clients") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = { save(edited(), "Réglages modifiés") }, enabled = !busy && edited() != c, modifier = Modifier.fillMaxWidth()) {
            Text("Enregistrer les réglages")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Mode maintenance", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Switch(checked = c.maintenance, enabled = !busy, onCheckedChange = { on ->
                if (on) confirmMaintenance = true else save(edited().copy(maintenance = false), "Maintenance désactivée")
            })
        }
        SectionTitle("Journal des actions")
        if (d.logs.isEmpty()) Text("Aucune action enregistrée.")
        d.logs.forEach { Text("${if (it.at > 0) Formatters.dateTime(it.at) else "…"} · ${it.action}", style = MaterialTheme.typography.bodySmall) }
        SectionTitle("Compte")
        Text(SuperAdmin.EMAIL, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(16.dp))
    }

    if (confirmMaintenance) {
        AlertDialog(
            onDismissRequest = { confirmMaintenance = false },
            title = { Text("Bloquer tous les clients ?") },
            text = { Text("Personne d'autre que vous ne pourra utiliser l'application tant que la maintenance reste activée.") },
            confirmButton = { TextButton(onClick = { confirmMaintenance = false; save(edited().copy(maintenance = true), "Maintenance activée") }) { Text("Activer") } },
            dismissButton = { TextButton(onClick = { confirmMaintenance = false }) { Text("Annuler") } }
        )
    }
}
