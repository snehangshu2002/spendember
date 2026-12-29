package com.spendember.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.spendember.app.lock.rememberAppLock
import com.spendember.app.reminder.rememberNotificationRequest
import com.spendember.app.ui.AmountLine
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.ErrorText
import com.spendember.app.ui.Hint
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.Progress
import com.spendember.app.ui.SectionTitle
import com.spendember.app.ui.ToggleChoice
import com.spendember.app.update.Release
import com.spendember.app.update.UpdateState
import com.spendember.app.update.Updater
import com.spendember.app.update.downloadIntent

/** Which version this is, a newer one from GitHub, and whether to look for it every day. */
@Composable
internal fun UpdateSettings(updater: Updater, onCheck: () -> Unit, onDownload: (Release) -> Unit) {
    val context = LocalContext.current
    val askToNotify = rememberNotificationRequest()
    val lock = rememberAppLock()
    fun open(intent: Intent, problem: String) {
        try {
            lock.startTrip()
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            lock.cancelTrip()
            updater.failed(problem)
        }
    }
    fun install() {
        val intent = updater.installIntent()
        if (intent == null) updater.failed("The downloaded file is gone. Check for updates again.")
        else open(intent, "This phone does not let apps be installed this way. Use the browser instead.")
    }
    // The installer opens by itself, but only if the user waited here for the download.
    var waiting by remember { mutableStateOf(false) }
    LaunchedEffect(updater.ready, updater.state) {
        if (waiting && updater.state !is UpdateState.Downloading) {
            waiting = false
            if (updater.state == UpdateState.Idle && updater.ready != null) install()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("App", leaning = "updates")
        AmountLine("Installed version", updater.installed)
        ToggleChoice(
            "Check for updates every day",
            updater.automatic,
            {
                updater.automatic = !updater.automatic
                if (updater.automatic) askToNotify()
            },
            Modifier.fillMaxWidth(),
        )
        Hint("Looks on GitHub once a day and tells you about a new version. Nothing about you is sent.")
        val state = updater.state
        val newer = updater.newer
        if (state is UpdateState.Downloading) {
            Progress((state.part * 100).toInt())
            Hint("Downloading version ${state.release.version}, ${(state.part * 100).toInt()}%")
        } else if (newer != null) {
            if (updater.ready == newer.version) {
                PillButton("Install version ${newer.version}", ::install, Modifier.fillMaxWidth(), kind = ButtonKind.ACCENT)
                Hint("Downloaded and checked. Android asks before it installs. Your entries stay as they are.")
            } else {
                PillButton(
                    "Update to version ${newer.version} (${newer.bytes / 1_000_000} MB)",
                    {
                        // Set first: the download starts at once.
                        waiting = true
                        onDownload(newer)
                    },
                    Modifier.fillMaxWidth(),
                    kind = ButtonKind.ACCENT,
                )
                Hint("Downloads it here, then Android asks you to install it. The first time, allow Spendember to install its update.")
            }
            PillButton(
                "Use the browser instead",
                { open(downloadIntent(newer), "There is no browser on this phone to download it with.") },
                Modifier.fillMaxWidth(),
            )
        }
        when (state) {
            is UpdateState.Failed -> ErrorText(state.message)
            UpdateState.UpToDate -> Hint("You have the newest version.")
            else -> Unit
        }
        if (state !is UpdateState.Downloading) {
            val checking = state == UpdateState.Checking
            PillButton(if (checking) "Checking" else "Check for updates", onCheck, Modifier.fillMaxWidth(), enabled = !checking)
        }
    }
}
