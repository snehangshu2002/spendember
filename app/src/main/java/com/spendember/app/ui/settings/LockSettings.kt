package com.spendember.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.spendember.app.lock.LockWait
import com.spendember.app.lock.rememberAppLock
import com.spendember.app.ui.ChoiceRow
import com.spendember.app.ui.ErrorText
import com.spendember.app.ui.FieldLabel
import com.spendember.app.ui.Hint
import com.spendember.app.ui.SectionTitle
import com.spendember.app.ui.ToggleChoice

/** The app lock. Every change to it asks for the fingerprint first. */
@Composable
internal fun LockSettings() {
    val context = LocalContext.current
    val lock = rememberAppLock()
    var noScreenLock by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("App", leaning = "lock")
        ToggleChoice(
            "Lock with fingerprint or PIN",
            lock.isOn,
            {
                val on = !lock.isOn
                noScreenLock = !lock.hasScreenLock
                if (!noScreenLock) lock.ask(context, if (on) "Turn on the app lock" else "Turn off the app lock") { lock.turn(on) }
            },
            Modifier.fillMaxWidth(),
        )
        ErrorText(
            "This phone has no screen lock. Set one in Android's settings first, then turn this on."
                .takeIf { noScreenLock && !lock.hasScreenLock },
        )
        if (lock.isOn) {
            Column {
                FieldLabel("Lock after leaving the app")
                ChoiceRow(
                    options = LockWait.entries,
                    selected = lock.wait,
                    label = { it.label },
                    onSelect = { next ->
                        if (next != lock.wait) lock.ask(context, "Change the app lock") { lock.chooseWait(next) }
                    },
                    columns = 1,
                )
            }
        }
        Hint("It protects the screens. Widgets can still add while the app is locked.")
    }
}
