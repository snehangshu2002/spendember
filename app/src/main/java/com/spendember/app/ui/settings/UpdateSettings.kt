package com.spendember.app.ui.settings

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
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
import com.spendember.app.ui.SectionTitle
import com.spendember.app.ui.ToggleChoice
import com.spendember.app.update.UpdateState
import com.spendember.app.update.Updater
import com.spendember.app.update.downloadIntent

/** Which version this is, a newer one from GitHub, and whether to look for it every day. */
@Composable
internal fun UpdateSettings(updater: Updater, onCheck: () -> Unit) {
    val context = LocalContext.current
    val askToNotify = rememberNotificationRequest()
    val lock = rememberAppLock()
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
        updater.newer?.let { release ->
            PillButton(
                "Download version ${release.version} (${release.bytes / 1_000_000} MB)",
                {
                    try {
                        lock.startTrip()
                        context.startActivity(downloadIntent(release))
                    } catch (e: ActivityNotFoundException) {
                        lock.cancelTrip()
                        updater.failed("There is no browser on this phone to download it with.")
                    }
                },
                Modifier.fillMaxWidth(),
                kind = ButtonKind.ACCENT,
            )
            Hint("Your browser downloads it. Open the file there to install it. Your entries stay as they are.")
        }
        when (val state = updater.state) {
            is UpdateState.Failed -> ErrorText(state.message)
            UpdateState.UpToDate -> Hint("You have the newest version.")
            UpdateState.Checking, UpdateState.Idle -> Unit
        }
        val checking = updater.state == UpdateState.Checking
        PillButton(if (checking) "Checking" else "Check for updates", onCheck, Modifier.fillMaxWidth(), enabled = !checking)
    }
}
