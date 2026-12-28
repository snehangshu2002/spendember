package com.spendember.app.checks

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.mutableIntStateOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What the SMS receiver saw. No body and no sender number is ever kept. */
data class SmsRecord(
    val receivedAt: Long,
    val sentAt: Long,
    val length: Int,
    val parts: Int,
    val business: Boolean,
)

/**
 * Debug-only results. Every read subscribes to [version], so a Compose screen
 * updates when the receiver or the widget writes something.
 */
class CheckStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("debug_phone_checks", Context.MODE_PRIVATE)

    fun text(key: String): String {
        version.intValue
        return prefs.getString(key, "").orEmpty()
    }

    fun number(key: String): Long {
        version.intValue
        return prefs.getLong(key, 0L)
    }

    fun putText(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
        refresh()
    }

    fun putNumber(key: String, value: Long) {
        prefs.edit().putLong(key, value).apply()
        refresh()
    }

    fun addOne(key: String): Long = synchronized(lock) {
        val next = prefs.getLong(key, 0L) + 1
        putNumber(key, next)
        next
    }

    fun verdict(check: String): String = text("verdict.$check").ifEmpty { "Not tested" }

    fun isGranted(permission: String): Boolean {
        version.intValue
        return app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    }

    fun smsRecords(): List<SmsRecord> = text("sms.log").lines().mapNotNull { line ->
        val f = line.split(',')
        if (f.size != 5) return@mapNotNull null
        SmsRecord(
            receivedAt = f[0].toLongOrNull() ?: return@mapNotNull null,
            sentAt = f[1].toLongOrNull() ?: return@mapNotNull null,
            length = f[2].toIntOrNull() ?: return@mapNotNull null,
            parts = f[3].toIntOrNull() ?: return@mapNotNull null,
            business = f[4].toBoolean(),
        )
    }

    fun addSms(r: SmsRecord) = synchronized(lock) {
        val line = "${r.receivedAt},${r.sentAt},${r.length},${r.parts},${r.business}"
        val old = text("sms.log").lines().filter { it.isNotBlank() }
        putText("sms.log", (old + line).takeLast(500).joinToString("\n"))
        addOne("sms.count")
    }

    fun restartSmsTest() = synchronized(lock) {
        prefs.edit()
            .remove("sms.log")
            .remove("sms.count")
            .remove("sms.inbox")
            .putLong("sms.since", System.currentTimeMillis())
            .apply()
        refresh()
    }

    companion object {
        private val lock = Any()
        private val version = mutableIntStateOf(0)

        fun refresh() {
            version.intValue++
        }
    }
}

fun formatTime(millis: Long): String =
    if (millis == 0L) "never" else SimpleDateFormat("d MMM HH:mm:ss", Locale.US).format(Date(millis))
