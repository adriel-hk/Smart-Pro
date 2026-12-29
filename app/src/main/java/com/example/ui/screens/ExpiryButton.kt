package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.util.ExpiryStore
import com.example.util.ReminderWorker

@Composable
fun ExpiryButton() {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf(ExpiryStore.all(context)) }
    var name by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    LaunchedEffect(Unit) { ReminderWorker.schedule(context) }

    OutlinedButton(
        onClick = {
            open = true
            if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
        modifier = Modifier.fillMaxWidth()
    ) { Text("Péremption et rappels (${ExpiryStore.soon(context).size})") }

    if (open) {
        val time = ExpiryStore.parse(date)
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Dates de péremption") },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(name, { name = it }, label = { Text("Produit (et lot)") }, singleLine = true)
                    OutlinedTextField(date, { date = it }, label = { Text("Date JJ/MM/AAAA") }, singleLine = true)
                    Button(
                        enabled = name.isNotBlank() && time != null,
                        onClick = {
                            ExpiryStore.add(context, name.trim(), time!!)
                            items = ExpiryStore.all(context)
                            name = ""
                            date = ""
                        }
                    ) { Text("Ajouter") }
                    items.forEach { e ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${e.name} : ${ExpiryStore.label(e.time)}",
                                color = if (e in ExpiryStore.soon(context)) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                ExpiryStore.remove(context, e)
                                items = ExpiryStore.all(context)
                            }) { Text("Retirer") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Fermer") } }
        )
    }
}
