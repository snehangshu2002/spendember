package com.spendember.app.ui.backup

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.spendember.app.backup.BackupController
import com.spendember.app.backup.Restorable
import com.spendember.app.backup.RestoreState
import com.spendember.app.core.Money
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.LedgerSnapshot
import com.spendember.app.lock.rememberAppLock
import com.spendember.app.ui.AmountLine
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.ChoiceRow
import com.spendember.app.ui.ErrorText
import com.spendember.app.ui.Hint
import com.spendember.app.ui.InputField
import com.spendember.app.ui.Panel
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.TaskScreen
import com.spendember.app.ui.Warning

/**
 * Picks a backup, opens it, shows what is in it and only then replaces the ledger. [phone] is what is here
 * now; it is null when the key is lost and it cannot be read.
 */
@Composable
fun RestoreScreen(
    controller: BackupController,
    model: BackupViewModel,
    phone: LedgerSnapshot?,
    lostKey: Boolean,
    onClose: () -> Unit,
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) {
            model.forget()
            controller.pick(it)
        }
    }
    // The type of a .mtbak file is not known to file apps, so all files are offered.
    val lock = rememberAppLock()
    fun choose() {
        lock.startTrip()
        picker.launch(arrayOf("*/*"))
    }
    fun close() {
        if (controller.replacing) return
        model.forget()
        controller.cancelRestore()
        onClose()
    }
    BackHandler(onBack = ::close)

    when (val state = controller.restore) {
        RestoreState.Pick -> TaskScreen(
            "Restore",
            ::close,
            footer = { PillButton("Choose the file", ::choose, Modifier.fillMaxWidth(), kind = ButtonKind.PRIMARY) },
        ) {
            Hint("Choose a backup file. Its name ends in .mtbak. Nothing changes until you confirm.")
        }
        is RestoreState.Working -> TaskScreen("Restore", ::close) {
            Text(state.text, style = MaterialTheme.typography.titleMedium)
        }
        is RestoreState.Failed -> TaskScreen(
            "Restore",
            ::close,
            footer = { PillButton("Choose another file", ::choose, Modifier.fillMaxWidth(), kind = ButtonKind.PRIMARY) },
        ) {
            ErrorText(state.message)
        }
        is RestoreState.Locked -> TaskScreen(
            "Restore",
            ::close,
            footer = {
                PillButton(
                    "Open",
                    { controller.unlock(state.backup, model.secret, model.useCode) },
                    Modifier.fillMaxWidth(),
                    kind = ButtonKind.PRIMARY,
                    enabled = model.secret.isNotBlank(),
                )
            },
        ) {
            Hint("Backup from ${dateOf(state.backup.header.createdAt)}")
            ChoiceRow(
                options = listOf(false, true),
                selected = model.useCode,
                label = { if (it) "Spare code" else "Passphrase" },
                onSelect = {
                    model.useCode = it
                    model.secret = ""
                },
                columns = 2,
            )
            InputField(
                model.secret,
                { model.secret = it },
                if (model.useCode) "Spare code" else "Passphrase",
                keyboardOptions = SECRET_KEYBOARD,
                visualTransformation = if (model.useCode) VisualTransformation.None else PasswordVisualTransformation(),
            )
            ErrorText(state.error)
        }
        is RestoreState.Preview -> TaskScreen(
            "Restore",
            ::close,
            footer = {
                PillButton(
                    "Replace what is on this phone",
                    { controller.replace(state.backup, lostKey) },
                    Modifier.fillMaxWidth(),
                    kind = ButtonKind.PRIMARY,
                )
                PillButton("Cancel", ::close, Modifier.fillMaxWidth())
            },
        ) {
            Preview(state.backup, phone)
            if (lostKey) {
                Hint("The ledger that cannot be opened is kept on this phone, untouched.")
            } else {
                Warning("This replaces your ledger. You can go back from Home until you choose to keep it.")
            }
            ErrorText(state.error)
        }
    }
}

private fun balancesByName(data: LedgerSnapshot): Map<String, Money> {
    val balances = Balances(data)
    return data.accounts.filter { it.archivedAt == null }.groupBy { it.name }
        .mapValues { (_, accounts) -> accounts.fold(Money.ZERO) { sum, it -> sum + balances.ofAccount(it) } }
}

@Composable
private fun Preview(backup: Restorable, phone: LedgerSnapshot?) {
    val there = balancesByName(backup.data)
    val here = phone?.let(::balancesByName)
    Panel("Backup", leaning = "from ${dateOf(backup.createdAt)}") {
        AmountLine("Entries in the backup", Balances(backup.data).liveEntries.size.toString())
        if (phone != null) AmountLine("Entries on this phone", Balances(phone).liveEntries.size.toString())
    }
    (there.keys + here?.keys.orEmpty()).forEach { name ->
        Panel(name) {
            AmountLine("In the backup", there[name]?.format() ?: "No account")
            if (here != null) AmountLine("On this phone", here[name]?.format() ?: "No account")
        }
    }
}
