package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.security.ManagedAccount
import com.example.security.SuperAdmin
import com.example.util.Formatters
import kotlinx.coroutines.launch

/** Accès à l'espace super administrateur depuis le menu de la boutique. */
val LocalSuperAdminEntry = staticCompositionLocalOf<(() -> Unit)?> { null }

private const val DAY_MS = 24L * 60L * 60L * 1000L

@Composable
fun SuperAdminScreen(onOpenStore: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var accounts by remember { mutableStateOf<List<ManagedAccount>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var announcement by remember { mutableStateOf("") }
    var toBlock by remember { mutableStateOf<ManagedAccount?>(null) }
    var toExtend by remember { mutableStateOf<ManagedAccount?>(null) }
    var busy by remember { mutableStateOf(false) }

    suspend fun reload() {
        loading = true
        SuperAdmin.loadAccounts(context)
            .onSuccess { accounts = it; message = "" }
            .onFailure { message = "Lecture impossible : vérifiez la connexion et les règles Firestore publiées." }
        loading = false
    }

    fun act(done: String, action: suspend () -> Result<Unit>) {
        scope.launch {
            busy = true
            val result = action()
            if (result.isSuccess) reload()
            message = if (result.isSuccess) done else "Action refusée ou hors connexion."
            busy = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Spacer(Modifier.height(8.dp))
            Text("Super administrateur", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
            OutlinedButton(onClick = onOpenStore, modifier = Modifier.fillMaxWidth()) { Text("Ouvrir ma boutique") }
            TabRow(selectedTabIndex = tab) {
                listOf("Comptes", "Codes", "Annonce").forEachIndexed { i, title ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(title) })
                }
            }
            if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.primary)

            when (tab) {
                0 -> {
                    val now = System.currentTimeMillis()
                    val active = accounts.count { !it.blocked && it.licenseEnd > now }
                    val soon = accounts.count { !it.blocked && it.licenseEnd > now && it.licenseEnd - now <= 3 * DAY_MS }
                    Text("${accounts.size} comptes · $active actifs · $soon expirent sous 3 jours · ${accounts.count { it.blocked }} bloqués")
                    OutlinedTextField(search, { search = it }, label = { Text("Rechercher (boutique, e-mail, ville)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = { scope.launch { reload() } }, enabled = !loading) { Text(if (loading) "Chargement…" else "Actualiser") }
                    val shown = accounts.filter { "${it.storeName} ${it.email} ${it.city}".contains(search.trim(), ignoreCase = true) }
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(shown, key = { it.uid }) { a ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(a.storeName.ifBlank { "Boutique non renseignée" }, fontWeight = FontWeight.Bold)
                                    Text(a.email)
                                    Text(listOf(a.city, a.phone).filter { it.isNotBlank() }.joinToString(" · "))
                                    Text("Dernière activité : " + if (a.lastSeenAt > 0) Formatters.dateTime(a.lastSeenAt) else "inconnue")
                                    Text(
                                        when {
                                            a.blocked -> "⛔ BLOQUÉ"
                                            a.licenseEnd > now -> "✅ ${a.plan} jusqu'au ${Formatters.date(a.licenseEnd)}"
                                            else -> "⚠️ ${a.plan} expiré"
                                        },
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { toExtend = a }, enabled = !busy) { Text("+30 jours") }
                                        OutlinedButton(onClick = { toBlock = a }, enabled = !busy) { Text(if (a.blocked) "Débloquer" else "Bloquer") }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    Text("Chaque code donne 30 jours et ne sert qu'une fois. Copiez-le avant d'en créer un autre.")
                    listOf("BOUTIQUE", "ENTREPRISE").forEach { plan ->
                        Button(
                            onClick = {
                                scope.launch {
                                    busy = true
                                    SuperAdmin.createCode(context, plan)
                                        .onSuccess { code = it; message = "Code créé." }
                                        .onFailure { message = "Création impossible : connexion ou règles Firestore." }
                                    busy = false
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Créer un code $plan") }
                    }
                    if (code.isNotBlank()) {
                        Text(code, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        OutlinedButton(onClick = {
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Votre code d'activation : $code")
                            context.startActivity(Intent.createChooser(send, "Envoyer le code"))
                        }, modifier = Modifier.fillMaxWidth()) { Text("Envoyer le code") }
                    }
                }
                else -> {
                    Text("Le message s'affiche une fois à chaque utilisateur, à sa prochaine connexion à internet.")
                    OutlinedTextField(announcement, { announcement = it.take(500) }, label = { Text("Message") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = { act("Annonce publiée.") { SuperAdmin.publishAnnouncement(context, announcement) } },
                        enabled = !busy && announcement.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Publier à tous") }
                    TextButton(onClick = { act("Annonce retirée.") { SuperAdmin.publishAnnouncement(context, "") } }, enabled = !busy) { Text("Retirer l'annonce") }
                }
            }
        }
    }

    toBlock?.let { a ->
        AlertDialog(
            onDismissRequest = { toBlock = null },
            title = { Text(if (a.blocked) "Débloquer ce compte ?" else "Bloquer ce compte ?") },
            text = { Text("${a.storeName.ifBlank { a.email }}. Effet à la prochaine connexion à internet de l'utilisateur.") },
            confirmButton = { TextButton(onClick = { toBlock = null; act("Compte mis à jour.") { SuperAdmin.setBlocked(context, a, !a.blocked) } }) { Text("Confirmer") } },
            dismissButton = { TextButton(onClick = { toBlock = null }) { Text("Annuler") } }
        )
    }
    toExtend?.let { a ->
        AlertDialog(
            onDismissRequest = { toExtend = null },
            title = { Text("Ajouter 30 jours ?") },
            text = { Text(a.storeName.ifBlank { a.email }) },
            confirmButton = { TextButton(onClick = { toExtend = null; act("Licence prolongée.") { SuperAdmin.extend(context, a, 30) } }) { Text("Confirmer") } },
            dismissButton = { TextButton(onClick = { toExtend = null }) { Text("Annuler") } }
        )
    }
}
