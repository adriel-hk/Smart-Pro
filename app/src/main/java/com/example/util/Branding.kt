package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.io.File

/** Logo importé et informations de facture de l'entreprise, stockés sur ce téléphone. */
object Branding {
    /** Change à chaque import/suppression pour rafraîchir l'affichage Compose. */
    var version by mutableIntStateOf(0)
        private set

    private fun logoFile(context: Context) = File(context.filesDir, "branding/logo.png")
    private fun prefs(context: Context) = context.getSharedPreferences("branding", Context.MODE_PRIVATE)

    fun logo(context: Context): Bitmap? =
        logoFile(context).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) }

    /** Copie l'image choisie, réduite à 1024 px maximum. Retourne false si l'image est illisible. */
    fun importLogo(context: Context, uri: Uri): Boolean = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: return false
        val file = logoFile(context)
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        version++
        true
    }.getOrDefault(false)

    fun removeLogo(context: Context) {
        logoFile(context).delete()
        version++
    }

    fun country(context: Context): String = prefs(context).getString("country", "Cameroun").orEmpty()
    fun services(context: Context): String = prefs(context).getString("services", "").orEmpty()

    fun saveDetails(context: Context, country: String, services: String) {
        prefs(context).edit().putString("country", country).putString("services", services).apply()
    }
}
