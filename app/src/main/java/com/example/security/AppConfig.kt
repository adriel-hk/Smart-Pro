package com.example.security

import android.content.Context
import com.google.firebase.firestore.DocumentSnapshot

/** Réglages modifiables à distance par le super administrateur (document `app_config/current`). */
data class AppConfig(
    val orange1: String = "237693827462",
    val orange2: String = "237699703171",
    val mtn: String = "237683554844",
    val priceBoutique: Long = 5_000L,
    val priceEntreprise: Long = 25_000L,
    val trialDays: Int = 7,
    val maintenance: Boolean = false,
    val maintenanceMessage: String = ""
) {
    fun contacts(): List<Pair<String, String>> =
        listOf("Orange Money" to orange1, "Orange Money" to orange2, "MTN MoMo" to mtn).filter { it.second.isNotBlank() }

    fun toMap(): Map<String, Any> = mapOf(
        "orange1" to orange1, "orange2" to orange2, "mtn" to mtn,
        "priceBoutique" to priceBoutique, "priceEntreprise" to priceEntreprise,
        "trialDays" to trialDays.toLong(), "maintenance" to maintenance, "maintenanceMessage" to maintenanceMessage
    )

    fun save(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("orange1", orange1).putString("orange2", orange2).putString("mtn", mtn)
            .putLong("priceBoutique", priceBoutique).putLong("priceEntreprise", priceEntreprise)
            .putInt("trialDays", trialDays).putBoolean("maintenance", maintenance)
            .putString("maintenanceMessage", maintenanceMessage)
            .apply()
    }

    companion object {
        private const val PREFS = "smart_app_config"

        fun load(context: Context): AppConfig {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val d = AppConfig()
            return AppConfig(
                p.getString("orange1", d.orange1) ?: d.orange1,
                p.getString("orange2", d.orange2) ?: d.orange2,
                p.getString("mtn", d.mtn) ?: d.mtn,
                p.getLong("priceBoutique", d.priceBoutique),
                p.getLong("priceEntreprise", d.priceEntreprise),
                p.getInt("trialDays", d.trialDays),
                p.getBoolean("maintenance", d.maintenance),
                p.getString("maintenanceMessage", "") ?: ""
            )
        }

        fun from(doc: DocumentSnapshot): AppConfig {
            val d = AppConfig()
            if (!doc.exists()) return d
            return AppConfig(
                doc.getString("orange1") ?: d.orange1,
                doc.getString("orange2") ?: d.orange2,
                doc.getString("mtn") ?: d.mtn,
                doc.getLong("priceBoutique") ?: d.priceBoutique,
                doc.getLong("priceEntreprise") ?: d.priceEntreprise,
                (doc.getLong("trialDays") ?: d.trialDays.toLong()).toInt().coerceIn(0, 90),
                doc.getBoolean("maintenance") ?: false,
                doc.getString("maintenanceMessage").orEmpty()
            )
        }
    }
}
