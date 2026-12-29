package com.example.util

import android.content.Context
import com.example.data.local.AppDatabase

object DaySummary {
    /** Bénéfice (si autorisé) et écarts de caisse depuis minuit. */
    fun extra(context: Context, withProfit: Boolean): String {
        val start = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        fun sum(sql: String): Double? = runCatching {
            AppDatabase.getInstance(context).openHelper.readableDatabase.query(sql).use {
                if (it.moveToFirst()) it.getDouble(0) else 0.0
            }
        }.getOrNull()

        val profit = if (withProfit) {
            sum("SELECT COALESCE(SUM(profit),0) FROM sales WHERE status = 'VALIDEE' AND createdAt >= $start")
        } else null
        val gap = sum("SELECT COALESCE(SUM(discrepancy),0) FROM cash_registers WHERE status = 'FERMEE' AND closedAt >= $start")

        return (profit?.let { "\nBénéfice du jour : ${Formatters.fcfa(it)}" } ?: "") +
            (gap?.let { "\nÉcart de caisse (caisses clôturées) : ${Formatters.fcfa(it)}" } ?: "")
    }
}
