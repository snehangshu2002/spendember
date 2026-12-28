package com.spendember.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.spendember.app.backup.BackupController
import com.spendember.app.reminder.rememberNotificationRequest
import com.spendember.app.ui.AmountLine
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.Hint
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.SectionTitle
import com.spendember.app.ui.backup.dateOf

@Composable
internal fun BackupSettings(backup: BackupController, onBackUp: () -> Unit, onRestore: () -> Unit, onChange: () -> Unit) {
    val askToNotify = rememberNotificationRequest()
    LaunchedEffect(Unit) { backup.checkSetUp() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("Backup", leaning = "and restore")
        AmountLine("Last backup", backup.lastBackup?.let(::dateOf) ?: "Never")
        Hint("A locked file of your ledger, saved where you choose.")
        PillButton(
            "Back up now",
            {
                // For the reminder when the backup gets old.
                askToNotify()
                onBackUp()
            },
            Modifier.fillMaxWidth(),
            kind = ButtonKind.ACCENT,
        )
        PillButton("Restore a backup", onRestore, Modifier.fillMaxWidth())
        if (backup.isSetUp == true) {
            PillButton("Change passphrase and code", onChange, Modifier.fillMaxWidth())
        }
    }
}
