package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

object QuickActions {
    fun scanBarcode(context: Context, onCode: (String) -> Unit) {
        GmsBarcodeScanning.getClient(context).startScan()
            .addOnSuccessListener { code -> code.rawValue?.let(onCode) }
            .addOnFailureListener { toast(context, "Scanner indisponible. Réessayez avec Internet.") }
    }

    /** Ouvre la discussion avec le message prérempli ; l'envoi reste au vendeur. */
    fun whatsApp(context: Context, phone: String, text: String): Boolean {
        val digits = phone.filter { it.isDigit() }.removePrefix("00")
        if (digits.length < 9) {
            toast(context, "Numéro du client manquant ou incomplet.")
            return false
        }
        val number = if (digits.length == 9) "237$digits" else digits
        return start(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$number?text=${Uri.encode(text)}")))
    }

    fun shareText(context: Context, text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        start(context, Intent.createChooser(send, "Partager"))
    }

    private fun start(context: Context, intent: Intent): Boolean =
        runCatching { context.startActivity(intent) }
            .onFailure { toast(context, "Aucune application disponible.") }
            .isSuccess

    private fun toast(context: Context, text: String) =
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
}
