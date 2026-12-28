package com.spendember.app.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.Hint
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.Stamped

/** Asks, after a restore, whether it was the right one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RestoredCard(backupAt: Long, canGoBack: Boolean, onKeep: () -> Unit, onGoBack: () -> Unit) {
    Stamped {
        Text(
            "Restored from the backup of ${dateOf(backupAt)}. Does everything look right?",
            style = MaterialTheme.typography.titleMedium,
        )
        if (canGoBack) Hint("Going back also removes what you added since restoring.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("Keep it", onKeep, kind = ButtonKind.ACCENT)
            if (canGoBack) PillButton("Go back", onGoBack)
        }
    }
}

@Composable
fun BackupDueCard(never: Boolean, onBackUp: () -> Unit) {
    Stamped {
        Text(
            if (never) "Your ledger has no backup" else "Your backup is over a week old",
            style = MaterialTheme.typography.titleMedium,
        )
        Hint("Without one, a lost or broken phone loses your entries.")
        PillButton("Back up now", onBackUp, kind = ButtonKind.ACCENT)
    }
}
