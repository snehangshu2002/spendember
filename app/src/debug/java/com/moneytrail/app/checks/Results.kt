package com.moneytrail.app.checks

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Plain text for the clipboard. Only counts, times, lengths and verdicts. */
suspend fun buildSummary(context: Context, store: CheckStore): String = withContext(Dispatchers.IO) {
    val records = store.smsRecords()
    val delays = records.map { (it.receivedAt - it.sentAt) / 1000 }
    buildString {
        appendLine("MoneyTrail phone checks, ${formatTime(System.currentTimeMillis())}")
        appendLine("Phone: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("HyperOS: ${readProperty("ro.mi.os.version.name").ifEmpty { "not readable" }}")
        appendLine("Build: ${Build.VERSION.INCREMENTAL}")

        appendLine()
        appendLine("SMS: ${store.verdict("sms")}")
        appendLine("RECEIVE_SMS: ${yesNo(store.isGranted(Manifest.permission.RECEIVE_SMS))}")
        appendLine("READ_SMS: ${yesNo(store.isGranted(Manifest.permission.READ_SMS))}")
        appendLine("Test started: ${formatTime(store.number("sms.since"))}")
        appendLine(
            "Received: ${store.number("sms.count")} " +
                "(business ${records.count { it.business }}, phone ${records.count { !it.business }})",
        )
        if (delays.isNotEmpty()) {
            appendLine("Delay in seconds: last ${delays.last()}, longest ${delays.maxOrNull()}")
        }
        appendLine(store.text("sms.inbox").ifEmpty { "Inbox not counted" })

        appendLine()
        appendLine("Speech: ${store.verdict("speech")}")
        appendLine("RECORD_AUDIO: ${yesNo(store.isGranted(Manifest.permission.RECORD_AUDIO))}")
        appendLine("On-device recognition: ${yesNo(onDeviceAvailable(context))}")
        appendLine(store.text("speech.support").ifEmpty { "Languages not checked" })
        LANGUAGES.forEach { tag ->
            val result = store.text("speech.$tag")
            if (result.isNotEmpty()) appendLine("Test $tag: $result")
        }

        appendLine()
        appendLine("Widget pop-up: ${store.verdict("widget")}")
        appendLine("Pinning supported: ${yesNo(AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported)}")
        appendLine("Background counter: ${store.number("widget.count")}")
        appendLine("Pop-up opened: ${store.number("widget.popupCount")} times")
        appendLine("Pop-up last opened: ${formatTime(store.number("widget.popupAt"))}")
    }
}

private fun yesNo(value: Boolean) = if (value) "yes" else "no"

private fun readProperty(name: String): String = runCatching {
    ProcessBuilder("getprop", name).start().inputStream.bufferedReader().use { it.readText().trim() }
}.getOrDefault("")
