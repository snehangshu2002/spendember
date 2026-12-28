package com.moneytrail.app.checks

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Records only time, length, part count and the kind of sender. */
class CheckSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)?.filterNotNull().orEmpty()
        val first = parts.firstOrNull() ?: return
        CheckStore(context).addSms(
            SmsRecord(
                receivedAt = System.currentTimeMillis(),
                sentAt = first.timestampMillis,
                length = parts.sumOf { it.messageBody?.length ?: 0 },
                parts = parts.size,
                business = isBusiness(first.originatingAddress),
            ),
        )
    }
}

private fun isBusiness(sender: String?): Boolean = sender?.any { it.isLetter() } == true

private fun senderKind(business: Boolean) = if (business) "business sender" else "phone number"

private class InboxMessage(val date: Long, val sentAt: Long, val length: Int, val business: Boolean)

private fun readInbox(context: Context, from: Long): List<InboxMessage> {
    val columns = arrayOf(
        Telephony.TextBasedSmsColumns.ADDRESS,
        Telephony.TextBasedSmsColumns.DATE,
        Telephony.TextBasedSmsColumns.DATE_SENT,
        Telephony.TextBasedSmsColumns.BODY,
    )
    val cursor = context.contentResolver.query(
        Telephony.Sms.Inbox.CONTENT_URI,
        columns,
        "${Telephony.TextBasedSmsColumns.DATE} >= ?",
        arrayOf(from.toString()),
        "${Telephony.TextBasedSmsColumns.DATE} DESC",
    ) ?: error("The inbox did not answer")
    return cursor.use { c ->
        buildList {
            while (c.moveToNext()) {
                add(
                    InboxMessage(
                        date = c.getLong(1),
                        sentAt = c.getLong(2),
                        length = c.getString(3)?.length ?: 0,
                        business = isBusiness(c.getString(0)),
                    ),
                )
            }
        }
    }
}

/** Counts the last 7 days and finds inbox messages the receiver never saw. */
private fun compareInbox(context: Context, store: CheckStore): String {
    val now = System.currentTimeMillis()
    val weekAgo = now - 7L * 24 * 60 * 60 * 1000
    val inbox = readInbox(context, weekAgo)
    val summary = StringBuilder()
    summary.append(
        "Inbox, last 7 days: ${inbox.size} " +
            "(business ${inbox.count { it.business }}, phone ${inbox.count { !it.business }})",
    )

    val since = store.number("sms.since")
    if (since == 0L) return summary.toString()

    val from = maxOf(since, weekAgo)
    val recent = inbox.filter { it.date >= from }
    val unmatched = store.smsRecords().toMutableList()
    val missed = recent.filter { message ->
        val index = unmatched.indexOfFirst { record ->
            (message.sentAt > 0 && abs(record.sentAt - message.sentAt) < 1000) ||
                (abs(record.receivedAt - message.date) < 120_000 && record.length == message.length)
        }
        if (index >= 0) unmatched.removeAt(index)
        index < 0
    }
    summary.append("\nSince ${formatTime(from)}: in inbox ${recent.size}, ")
    summary.append("seen by app ${recent.size - missed.size}, missed ${missed.size}")
    missed.take(5).forEach {
        summary.append("\nMissed: ${formatTime(it.date)}, ${senderKind(it.business)}, length ${it.length}")
    }
    return summary.toString()
}

@Composable
fun SmsCheck(store: CheckStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val canReceive = store.isGranted(Manifest.permission.RECEIVE_SMS)
    val canRead = store.isGranted(Manifest.permission.READ_SMS)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        store.putText("sms.asked", "yes")
        if (store.isGranted(Manifest.permission.RECEIVE_SMS) && store.number("sms.since") == 0L) {
            store.putNumber("sms.since", System.currentTimeMillis())
        }
    }

    CheckCard(
        store = store,
        id = "sms",
        title = "1. SMS",
        instructions = "1. Tap Allow SMS.\n" +
            "2. App open: get an SMS from another phone. The count should go up.\n" +
            "3. Swiped away: swipe the app out of recent apps, get an SMS, then open this screen.\n" +
            "4. Reboot: restart and unlock the phone, do not open the app, get an SMS, then open this screen.\n" +
            "5. Tap Count inbox. Missed should be 0.\n" +
            "Chat (RCS) messages are not SMS. Turn chat off on the sending phone.",
    ) {
        Text("Receive: ${if (canReceive) "allowed" else "not allowed"}. Read: ${if (canRead) "allowed" else "not allowed"}.")
        if (!canReceive || !canRead) {
            ActionButton("Allow SMS") {
                launcher.launch(arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS))
            }
            if (store.text("sms.asked").isNotEmpty()) {
                Text(
                    "Denied, or no question appeared? Open App info, tap the three-dot menu, " +
                        "then Allow restricted settings. Then allow SMS under Permissions.",
                )
                ActionButton("Open App info") { openAppInfo(context) }
            }
        }

        val records = store.smsRecords()
        Text("Received by this app: ${store.number("sms.count")} (test started ${formatTime(store.number("sms.since"))})")
        val last = records.lastOrNull()
        if (last != null) {
            Text(
                "Last: ${formatTime(last.receivedAt)}, ${senderKind(last.business)}, " +
                    "length ${last.length}, parts ${last.parts}, " +
                    "delay ${(last.receivedAt - last.sentAt) / 1000} s after sending",
            )
        }

        ActionButton("Count inbox", enabled = canRead) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { compareInbox(context, store) }
                        .getOrElse { "Inbox count failed: ${it.javaClass.simpleName}" }
                }
                store.putText("sms.inbox", result)
            }
        }
        val inbox = store.text("sms.inbox")
        if (inbox.isNotEmpty()) Text(inbox)
        Text(
            "Messages missing? In App info, check other permissions for service or verification " +
                "messages, and Autostart. Names may differ by HyperOS version.",
        )
        ActionButton("Start SMS test again") { store.restartSmsTest() }
    }
}
