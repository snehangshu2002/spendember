package com.spendember.app.reminder

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.spendember.app.MainActivity
import com.spendember.app.SpendemberApp
import com.spendember.app.R
import com.spendember.app.backup.BackupService
import com.spendember.app.ledger.backupOverdue
import com.spendember.app.ledger.LedgerSnapshot
import com.spendember.app.ledger.Reminder
import com.spendember.app.ledger.reminderFor
import com.spendember.app.ledger.reminderLines
import com.spendember.app.lock.appLock
import com.spendember.app.lock.rememberAppLock
import com.spendember.app.widget.quietly
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

private const val CHANNEL = "dues"
internal const val PREFS = "reminders"
private const val LAST_CHECKED = "lastChecked"
private const val BACKUP_CHANNEL = "backup"
private const val BACKUP_NOTIFIED = "backupNotifiedAfter"
private const val BACKUP_NOTIFICATION = 2
private const val DUES_NOTIFICATION = 1
private val MORNING = LocalTime.of(9, 0)

/** Looks once a day, in the morning. Safe to call on every start. */
fun scheduleReminders(context: Context) {
    val now = ZonedDateTime.now()
    val today = now.with(MORNING)
    val first = if (today > now) today else today.plusDays(1)
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        "reminders",
        ExistingPeriodicWorkPolicy.KEEP,
        PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS).setInitialDelay(Duration.between(now, first)).build(),
    )
}

/** Tells about late dues, repeating entries and an old backup, each one once. */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        quietly {
            val graph = (applicationContext as SpendemberApp).graph
            graph.ensureReady()
            val data = graph.store.snapshot.first()
            remind(applicationContext, data, LocalDate.now())
            remindBackup(applicationContext, data, BackupService.lastBackupAt(applicationContext), Instant.now())
        }
        return Result.success()
    }
}

internal fun remind(context: Context, data: LedgerSnapshot, today: LocalDate) {
    val manager = context.getSystemService(NotificationManager::class.java)
    // Not marked as checked, so nothing is missed if notifications are allowed later.
    if (!manager.areNotificationsEnabled()) return
    // Only a date is kept outside the encrypted ledger.
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val last = prefs.getString(LAST_CHECKED, null)?.let { LocalDate.parse(it) }
    val reminder = reminderFor(data, last, today)
    if (!reminder.isEmpty) show(context, manager, reminder)
    prefs.edit { putString(LAST_CHECKED, today.toString()) }
}

/** Takes down the reminder about dues, which may name people. */
internal fun clearReminder(context: Context) =
    context.getSystemService(NotificationManager::class.java).cancel(DUES_NOTIFICATION)

private fun show(context: Context, manager: NotificationManager, reminder: Reminder) {
    manager.createNotificationChannel(
        NotificationChannel(CHANNEL, "Dues and repeating entries", NotificationManager.IMPORTANCE_DEFAULT),
    )
    val lines = reminderLines(reminder, hideNames = context.appLock.isOn)
    val open = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    fun builder() = Notification.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle("Spendember")
        .setContentIntent(open)
        .setAutoCancel(true)
    // Names stay off a locked screen, and amounts are never shown.
    val locked = builder().setContentText("Something is due").build()
    manager.notify(
        DUES_NOTIFICATION,
        builder()
            .setContentText(lines.first() + if (lines.size > 1) ", and ${lines.size - 1} more" else "")
            .setStyle(Notification.BigTextStyle().bigText(lines.joinToString("\n")))
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(locked)
            .build(),
    )
}

/** Once for each time the backup gets old: not again until another backup was made and it got old too. */
internal fun remindBackup(context: Context, data: LedgerSnapshot, lastBackup: Long?, now: Instant) {
    val manager = context.getSystemService(NotificationManager::class.java)
    if (!manager.areNotificationsEnabled()) return
    if (!backupOverdue(lastBackup?.let(Instant::ofEpochMilli), data.entries, now)) return
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val period = lastBackup ?: 0L
    if (prefs.getLong(BACKUP_NOTIFIED, -1) == period) return
    manager.createNotificationChannel(
        NotificationChannel(BACKUP_CHANNEL, "Backup", NotificationManager.IMPORTANCE_DEFAULT),
    )
    val open = PendingIntent.getActivity(
        context,
        BACKUP_NOTIFICATION,
        MainActivity.settingsIntent(context),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    manager.notify(
        BACKUP_NOTIFICATION,
        Notification.Builder(context, BACKUP_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Spendember")
            .setContentText("Time to back up your ledger")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build(),
    )
    prefs.edit { putLong(BACKUP_NOTIFIED, period) }
}

/** Asks to show notifications, if that is still needed. Android stops asking after two refusals. */
@Composable
fun rememberNotificationRequest(): () -> Unit {
    val context = LocalContext.current
    val lock = rememberAppLock()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    return {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            lock.startTrip()
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
