package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

/** 1 point par tranche de 1 000 FCFA achetés ; 100 points = 1 000 FCFA de remise. */
@Composable
fun LoyaltyCard(customerId: Long, totalPurchased: Double) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("loyalty", Context.MODE_PRIVATE) }
    var used by remember(customerId) { mutableIntStateOf(prefs.getInt("$customerId", 0)) }
    val points = ((totalPurchased / 1000).toInt() - used).coerceAtLeast(0)
    Column {
        Text("Points de fidélité : $points")
        if (points >= 100) {
            TextButton(onClick = {
                used += 100
                prefs.edit().putInt("$customerId", used).apply()
            }) { Text("Utiliser 100 points (remise 1 000 FCFA)") }
        }
    }
}
