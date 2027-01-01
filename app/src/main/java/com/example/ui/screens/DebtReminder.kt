package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.CustomerEntity
import com.example.util.Formatters
import com.example.util.QuickActions

/** Réglages et historique des relances, gardés sur ce téléphone. */
object DebtReminder {
    private const val PREFS = "debt_reminders"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun lastReminder(context: Context, customerId: Long): Long = prefs(context).getLong("last_$customerId", 0L)

    fun markReminded(context: Context, customerId: Long) =
        prefs(context).edit().putLong("last_$customerId", System.currentTimeMillis()).apply()

    fun paymentNumber(context: Context): String = prefs(context).getString("pay", "").orEmpty()

    fun savePaymentNumber(context: Context, value: String) = prefs(context).edit().putString("pay", value.trim()).apply()

    fun message(name: String, amount: Double, store: String, payment: String, firm: Boolean): String {
        val due = Formatters.fcfa(amount)
        val from = if (store.isBlank()) "" else " chez $store"
        val body = if (firm) {
            "Bonjour $name, votre dette de $due$from n'est pas encore réglée. Merci de la payer au plus tôt."
        } else {
            "Bonjour $name, j'espère que vous allez bien. Petit rappel : il vous reste $due à régler$from. Merci."
        }
        val pay = if (payment.isBlank()) "" else "\nPaiement Mobile Money : ${payment.trim()}"
        val signature = if (store.isBlank()) "" else "\n— $store"
        return body + pay + signature
    }
}

@Composable
fun ReminderDialog(customer: CustomerEntity, storeName: String, onSent: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var firm by remember(customer.id) { mutableStateOf(false) }
    var payment by remember(customer.id) { mutableStateOf(DebtReminder.paymentNumber(context)) }
    // Le texte se recalcule tant que le ton ou le numéro changent, puis reste modifiable à la main.
    var text by remember(customer.id, firm, payment) {
        mutableStateOf(DebtReminder.message(customer.name, customer.balance, storeName, payment, firm))
    }
    val hasPhone = customer.phone.count { it.isDigit() } >= 9

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Relancer ${customer.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Dette : ${Formatters.fcfa(customer.balance)}", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !firm, onClick = { firm = false }, label = { Text("Poli") })
                    FilterChip(selected = firm, onClick = { firm = true }, label = { Text("Ferme") })
                }
                OutlinedTextField(payment, { payment = it }, label = { Text("Votre numéro Mobile Money") }, singleLine = true)
                OutlinedTextField(text, { text = it }, label = { Text("Message") }, minLines = 4)
                if (!hasPhone) Text("Numéro du client manquant ou incomplet.", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(
                enabled = hasPhone && text.isNotBlank(),
                onClick = {
                    DebtReminder.savePaymentNumber(context, payment)
                    if (QuickActions.whatsApp(context, customer.phone, text)) {
                        DebtReminder.markReminded(context, customer.id)
                        onSent()
                    }
                }
            ) { Text("Ouvrir WhatsApp") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Annuler") } }
    )
}

@Composable
fun DebtorsDialog(debtors: List<CustomerEntity>, version: Int, onRemind: (CustomerEntity) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Dettes : ${Formatters.fcfa(debtors.sumOf { it.balance })}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                debtors.forEach { c ->
                    val last = remember(c.id, version) { DebtReminder.lastReminder(context, c.id) }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.name, fontWeight = FontWeight.Bold)
                            Text(Formatters.fcfa(c.balance))
                            if (last > 0) Text("Relancé le ${Formatters.date(last)}", style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(onClick = { onRemind(c) }) { Text("Relancer") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Fermer") } }
    )
}

/** Après un encaissement : proposer d'envoyer au client la confirmation de son paiement. */
@Composable
fun ReceiptDialog(customer: CustomerEntity, paid: Double, storeName: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val rest = (customer.balance - paid).coerceAtLeast(0.0)
    val signature = if (storeName.isBlank()) "" else "\n— $storeName"
    val text = "Bonjour ${customer.name}, nous avons reçu votre paiement de ${Formatters.fcfa(paid)}. " +
        (if (rest > 0) "Il reste ${Formatters.fcfa(rest)} à régler." else "Votre dette est entièrement soldée.") +
        " Merci." + signature
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Envoyer un reçu ?") },
        text = { Text(text) },
        confirmButton = {
            Button(onClick = { if (QuickActions.whatsApp(context, customer.phone, text)) onClose() }) { Text("Ouvrir WhatsApp") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Non merci") } }
    )
}
