package com.spendember.app.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.spendember.app.MainActivity
import com.spendember.app.R
import com.spendember.app.SpendemberApp
import java.util.concurrent.TimeUnit

private const val WORK = "updates"
private const val CHANNEL = "updates"

/** Looks now and then once a day, only on Wi-Fi. Android remembers this after a restart. */
internal fun scheduleUpdates(context: Context) {
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        WORK,
        ExistingPeriodicWorkPolicy.KEEP,
        PeriodicWorkRequestBuilder<UpdateWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
            .build(),
    )
}

internal fun cancelUpdates(context: Context) {
    WorkManager.getInstance(context).cancelUniqueWork(WORK)
}

/** Downloads a newer version and tells the user it can be installed. Tomorrow is soon enough after a failure. */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val updater = (applicationContext as SpendemberApp).graph.updater
        val version = updater.checkAndDownload() ?: return Result.success()
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (manager.areNotificationsEnabled()) {
            show(applicationContext, manager, version)
            updater.told(version)
        }
        return Result.success()
    }
}

private fun show(context: Context, manager: NotificationManager, version: String) {
    manager.createNotificationChannel(NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_LOW))
    val open = PendingIntent.getActivity(
        context, 0, MainActivity.settingsIntent(context), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    manager.notify(
        2,
        Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Spendember $version is ready")
            .setContentText("Open Settings to install it")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build(),
    )
}
