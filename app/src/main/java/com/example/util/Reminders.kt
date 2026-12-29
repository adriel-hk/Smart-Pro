package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.example.data.local.AppDatabase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class Expiry(val name: String, val time: Long)

object ExpiryStore {
    private fun prefs(c: Context) = c.getSharedPreferences("expiry", Context.MODE_PRIVATE)
    private fun format() = SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).apply { isLenient = false }

    fun parse(text: String): Long? =
        if (!text.matches(Regex("\\d{2}/\\d{2}/\\d{4}"))) null
        else runCatching { format().parse(text)?.time }.getOrNull()

    fun label(time: Long): String = format().format(Date(time))

    fun all(c: Context): List<Expiry> =
        prefs(c).all.mapNotNull { (k, v) -> (v as? Long)?.let { Expiry(k.substringBeforeLast('|'), it) } }
            .sortedBy { it.time }

    private fun key(name: String, time: Long) = "$name|$time"
    fun add(c: Context, name: String, time: Long) = prefs(c).edit().putLong(key(name, time), time).apply()
    fun remove(c: Context, e: Expiry) = prefs(c).edit().remove(key(e.name, e.time)).apply()
    fun soon(c: Context) = all(c).filter { it.time <= System.currentTimeMillis() + TimeUnit.DAYS.toMillis(30) }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        fun count(sql: String): Int = runCatching {
            AppDatabase.getInstance(c).openHelper.readableDatabase.query(sql).use {
                if (it.moveToFirst()) it.getInt(0) else 0
            }
        }.getOrDefault(0)

        val low = count("SELECT COUNT(*) FROM products WHERE stockQuantity <= minThreshold")
        val debts = count("SELECT COUNT(*) FROM customers WHERE balance > 0 AND lastTransactionAt < " +
            "${System.currentTimeMillis() - TimeUnit.DAYS.toMillis(30)}")
        val expiring = ExpiryStore.soon(c).size
        if (low + debts + expiring == 0) return Result.success()

        val manager = c.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel("rappels", "Rappels du magasin", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val text = "Stock bas : $low · Périmés ou bientôt : $expiring · Dettes de plus de 30 jours : $debts"
        manager.notify(
            1001,
            NotificationCompat.Builder(c, "rappels")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Rappels du magasin")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .build()
        )
        return Result.success()
    }

    companion object {
        fun schedule(c: Context) {
            val now = java.util.Calendar.getInstance()
            val next = (now.clone() as java.util.Calendar).apply {
                set(java.util.Calendar.HOUR_OF_DAY, 19)
                set(java.util.Calendar.MINUTE, 0)
                if (!after(now)) add(java.util.Calendar.DAY_OF_MONTH, 1)
            }
            WorkManager.getInstance(c).cancelUniqueWork("rappels")
            WorkManager.getInstance(c).enqueueUniquePeriodicWork(
                "rappels_19h",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
                    .setInitialDelay(next.timeInMillis - now.timeInMillis, TimeUnit.MILLISECONDS)
                    .build()
            )
        }
    }
}
