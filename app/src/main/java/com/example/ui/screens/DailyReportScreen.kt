package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.security.AppPermission
import com.example.ui.components.PremiumSurfaceCard
import com.example.ui.viewmodel.SmartStoreViewModel
import com.example.util.*
import java.io.File

private fun reportsDir(context: Context) = File(context.filesDir, "documents/rapports")

private fun whatsappDigits(raw: String): String? {
    val digits = raw.filter { it.isDigit() }.removePrefix("00")
    if (digits.length < 9) return null
    return if (digits.length == 9) "237$digits" else digits
}

private fun reportUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

/** Ouvre WhatsApp avec le PDF joint, si possible directement sur la discussion du destinataire. */
private fun sendOnWhatsApp(context: Context, file: File, text: String, phone: String?) {
    val uri = reportUri(context, file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/pdf")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_TEXT, text)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri("rapport", uri)
    if (phone != null) send.putExtra("jid", "$phone@s.whatsapp.net")
    val sent = listOf("com.whatsapp", "com.whatsapp.w4b").any { app ->
        runCatching { context.startActivity(Intent(send).setPackage(app)) }.isSuccess
    }
    if (!sent) {
        runCatching { context.startActivity(Intent.createChooser(send, "Envoyer le rapport")) }
            .onFailure { Toast.makeText(context, "Aucune application disponible.", Toast.LENGTH_LONG).show() }
    }
}

private fun openPdf(context: Context, file: File) {
    val view = Intent(Intent.ACTION_VIEW)
        .setDataAndType(reportUri(context, file), "application/pdf")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(view) }
        .onFailure { Toast.makeText(context, "Aucun lecteur PDF installé.", Toast.LENGTH_LONG).show() }
}

@Composable
fun DailyReportScreen(viewModel: SmartStoreViewModel) {
    if (!viewModel.hasPermission(AppPermission.VIEW_REPORTS)) {
        Text("Vous n'avez pas l'autorisation de consulter les rapports.", Modifier.padding(24.dp))
        return
    }
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val sales by viewModel.sales.collectAsState()
    val saleItems by viewModel.saleItems.collectAsState()
    val products by viewModel.products.collectAsState()
    val customers by viewModel.customers.collectAsState()
    val suppliers by viewModel.suppliers.collectAsState()
    val registers by viewModel.cashRegisters.collectAsState()
    val cashMovements by viewModel.cashMovements.collectAsState()
    val expenses by viewModel.expenses.collectAsState()
    val purchases by viewModel.purchases.collectAsState()
    val purchaseItems by viewModel.purchaseItems.collectAsState()
    val stockMovements by viewModel.stockMovements.collectAsState()
    val invoices by viewModel.invoices.collectAsState()
    val auditLogs by viewModel.auditLogs.collectAsState()

    val prefs = remember { context.getSharedPreferences("daily_report", Context.MODE_PRIVATE) }
    var recipients by remember { mutableStateOf(prefs.getString("recipients", "").orEmpty()) }
    var observations by remember { mutableStateOf("") }
    var hourText by remember { mutableStateOf(prefs.getInt("hour", 21).toString()) }
    var reminder by remember { mutableStateOf(prefs.getBoolean("reminder", false)) }
    var daysAgo by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    // Dernier rapport généré : fichier et résumé WhatsApp.
    var current by remember { mutableStateOf<Pair<File, String>?>(null) }

    val day = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_MONTH, -daysAgo) }.timeInMillis
    val numbers = recipients.split(',', ';', '\n').mapNotNull { whatsappDigits(it) }.distinct()
    val archive = remember(refresh) {
        reportsDir(context).listFiles().orEmpty().filter { it.extension == "pdf" }.sortedByDescending { it.name }
    }

    fun generate() {
        runCatching {
            val report = DailyReportBuilder.build(
                ReportInput(
                    storeName = settings.storeName.ifBlank { "Ma boutique" },
                    sales = sales, items = saleItems, products = products, customers = customers,
                    suppliers = suppliers, registers = registers, cashMovements = cashMovements,
                    expenses = expenses, purchases = purchases, purchaseItems = purchaseItems,
                    stockMovements = stockMovements, invoices = invoices, auditLogs = auditLogs,
                    expiredProducts = ExpiryStore.all(context).filter { it.time < System.currentTimeMillis() }.map { it.name },
                    responsible = uiState.currentUser?.fullName.orEmpty(),
                    observations = observations,
                    withProfit = viewModel.hasPermission(AppPermission.VIEW_PROFITS),
                    slogan = settings.slogan,
                    city = listOf(settings.city, Branding.country(context)).filter { it.isNotBlank() }.joinToString(", "),
                    phone = settings.phone,
                    email = settings.email
                ),
                day
            )
            val file = File(reportsDir(context), "Rapport_${report.number}.pdf")
            file.parentFile?.mkdirs()
            file.outputStream().use { DailyReportPdf.write(it, report, settings.storeName, Branding.logo(context)) }
            file.resolveSibling(file.nameWithoutExtension + ".txt").writeText(report.whatsappSummary)
            current = file to report.whatsappSummary
            refresh++
        }.onFailure { Toast.makeText(context, "Rapport impossible : ${it.message}", Toast.LENGTH_LONG).show() }
    }

    fun setReminder(on: Boolean) {
        val hour = hourText.toIntOrNull()?.coerceIn(0, 23) ?: 21
        hourText = hour.toString()
        reminder = on
        prefs.edit().putBoolean("reminder", on).putInt("hour", hour).apply()
        if (on) DailyReportReminder.schedule(context, hour) else DailyReportReminder.cancel(context)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            PremiumSurfaceCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Rapport journalier", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { daysAgo++; current = null }) { Text("‹ Veille") }
                        Text(Formatters.date(day), fontWeight = FontWeight.Bold)
                        TextButton(onClick = { daysAgo--; current = null }, enabled = daysAgo > 0) { Text("Suivant ›") }
                    }
                    OutlinedTextField(
                        value = recipients,
                        onValueChange = { recipients = it; prefs.edit().putString("recipients", it).apply() },
                        label = { Text("WhatsApp du patron (séparer par des virgules)") },
                        placeholder = { Text("+237 6XX XXX XXX") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = observations,
                        onValueChange = { observations = it; current = null },
                        label = { Text("Observations / réclamations clients") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = { generate() }, modifier = Modifier.fillMaxWidth()) { Text("Générer le rapport PDF") }
                    current?.let { (file, summary) ->
                        OutlinedButton(onClick = { openPdf(context, file) }, modifier = Modifier.fillMaxWidth()) { Text("Aperçu") }
                        if (numbers.isEmpty()) {
                            Button(onClick = { sendOnWhatsApp(context, file, summary, null) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Envoyer sur WhatsApp")
                            }
                        }
                        numbers.forEach { number ->
                            Button(onClick = { sendOnWhatsApp(context, file, summary, number) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Envoyer à +$number")
                            }
                        }
                    }
                }
            }
        }
        item {
            PremiumSurfaceCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Rappel chaque soir", fontWeight = FontWeight.Bold)
                        Switch(checked = reminder, onCheckedChange = {
                            if (it && Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            setReminder(it)
                        })
                    }
                    OutlinedTextField(
                        value = hourText,
                        onValueChange = { hourText = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text("Heure du rappel (0 à 23)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (reminder) TextButton(onClick = { setReminder(true) }) { Text("Appliquer la nouvelle heure") }
                }
            }
        }
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it.filter { c -> c.isDigit() } },
                label = { Text("Archives : chercher une date (AAAAMMJJ, jour de génération)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
        }
        items(archive.filter { search in it.name }, key = { it.name }) { file ->
            var confirmed by remember(file.name) { mutableStateOf(prefs.getBoolean("sent:${file.name}", false)) }
            PremiumSurfaceCard {
                Column(Modifier.padding(14.dp)) {
                    Text(file.nameWithoutExtension.removePrefix("Rapport_"), fontWeight = FontWeight.Bold)
                    Text(if (confirmed) "Envoi confirmé par le responsable" else "Envoi non confirmé", style = MaterialTheme.typography.bodySmall)
                    Row {
                        TextButton(onClick = { openPdf(context, file) }) { Text("Ouvrir") }
                        TextButton(onClick = {
                            val summary = file.resolveSibling(file.nameWithoutExtension + ".txt")
                            sendOnWhatsApp(context, file, if (summary.exists()) summary.readText() else "Rapport journalier", numbers.firstOrNull())
                        }) { Text("Envoyer") }
                        if (!confirmed) TextButton(onClick = {
                            confirmed = true
                            prefs.edit().putBoolean("sent:${file.name}", true).apply()
                        }) { Text("Confirmer l'envoi") }
                    }
                }
            }
        }
    }
}
