package com.spendember.app.ui.settings

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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

/** Which version this is, a newer one from GitHub, and whether to look for it every day. */
@Composable
internal fun UpdateSettings(updater: Updater, onCheck: () -> Unit, onDownload: (Release) -> Unit) {
    val context = LocalContext.current
    val askToNotify = rememberNotificationRequest()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("App", leaning = "updates")
        AmountLine("Installed version", updater.installed)
        ToggleChoice(
            "Update automatically",
            updater.automatic,
            {
                updater.automatic = !updater.automatic
                if (updater.automatic) askToNotify()
            },
            Modifier.fillMaxWidth(),
        )
        Hint(
            "Looks on GitHub once a day and downloads a new version on Wi-Fi. Android asks you before it is installed. " +
                "Nothing about you is sent, and your entries stay as they are.",
        )
        updater.ready?.let { version ->
            PillButton(
                "Install version $version",
                {
                    try {
                        updater.installIntent()?.let(context::startActivity)
                            ?: updater.failed("The downloaded file is gone. Check for updates again.")
                    } catch (e: ActivityNotFoundException) {
                        updater.failed("This phone does not let apps be installed this way.")
                    }
                },
                Modifier.fillMaxWidth(),
                kind = ButtonKind.ACCENT,
            )
            Hint("The first time, Android asks you to allow installs from Spendember.")
        }
        when (val state = updater.state) {
            is UpdateState.Downloading -> {
                Progress((state.part * 100).toInt())
                Hint("Downloading version ${state.release.version}")
            }
            is UpdateState.Available -> PillButton(
                "Download version ${state.release.version} (${state.release.bytes / 1_000_000} MB)",
                { onDownload(state.release) },
                Modifier.fillMaxWidth(),
                kind = ButtonKind.ACCENT,
            )
            is UpdateState.Failed -> ErrorText(state.message)
            UpdateState.UpToDate -> Hint("You have the newest version.")
            UpdateState.Checking, UpdateState.Idle -> Unit
        }
        if (updater.state !is UpdateState.Downloading) {
            val checking = updater.state == UpdateState.Checking
            PillButton(if (checking) "Checking" else "Check for updates", onCheck, Modifier.fillMaxWidth(), enabled = !checking)
        }
    }
}
