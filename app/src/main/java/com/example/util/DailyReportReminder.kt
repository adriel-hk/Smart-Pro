package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** Rappel quotidien : Android ne permet pas d'envoyer seul un message WhatsApp, on prévient le responsable. */
class DailyReportReminder(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()
        val manager = c.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel("rapport", "Rapport journalier", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val open = c.packageManager.getLaunchIntentForPackage(c.packageName)?.let {
            PendingIntent.getActivity(c, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        manager.notify(
            1002,
            NotificationCompat.Builder(c, "rapport")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Rapport journalier à envoyer")
                .setContentText("Clôturez la caisse puis envoyez le rapport au patron.")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        )
        return Result.success()
    }

    companion object {
        private const val NAME = "rapport_journalier"

        fun schedule(c: Context, hour: Int) {
            val now = Calendar.getInstance()
            val next = (now.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                if (!after(now)) add(Calendar.DAY_OF_MONTH, 1)
            }
            WorkManager.getInstance(c).enqueueUniquePeriodicWork(
                NAME,
                ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
                PeriodicWorkRequestBuilder<DailyReportReminder>(1, TimeUnit.DAYS)
                    .setInitialDelay(next.timeInMillis - now.timeInMillis, TimeUnit.MILLISECONDS)
                    .build()
            )
        }

        fun cancel(c: Context) {
            WorkManager.getInstance(c).cancelUniqueWork(NAME)
        }
    }
}
