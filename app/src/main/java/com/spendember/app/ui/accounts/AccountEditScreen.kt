package com.spendember.app.ui.accounts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ui.AmountField
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.ChoiceRow
import com.spendember.app.ui.DateButton
import com.spendember.app.ui.ErrorText
import com.spendember.app.ui.FieldLabel
import com.spendember.app.ui.Hint
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.Loading
import com.spendember.app.ui.TaskScreen
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.InputField
import com.spendember.app.ui.accountKindLabel
import java.time.LocalDate

@Composable
fun AccountEditScreen(model: AccountViewModel, view: LedgerView, accountId: Long, onClose: () -> Unit) {
    LaunchedEffect(Unit) { model.start(view, accountId) }
    LaunchedEffect(model.done) { if (model.done) onClose() }
    val form = model.form
    if (form == null) {
        Loading()
        return
    }
    TaskScreen(
        title = if (form.accountId == 0L) "New account" else "Edit account",
        onBack = onClose,
        footer = {
            ErrorText(model.error)
            PillButton(
                if (model.saving) "Saving" else "Save",
                { model.save(view) },
                Modifier.fillMaxWidth(),
                kind = ButtonKind.PRIMARY,
                enabled = !model.saving && !model.done,
            )
        },
    ) {
        InputField(
            value = form.name,
            onValueChange = { text -> model.update { it.copy(name = text) } },
            label = "Name, for example SBI or Wallet",
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        )
        Column {
            FieldLabel("Kind")
            ChoiceRow(
                options = AccountKind.entries,
                selected = form.kind,
                label = { accountKindLabel(it) },
                onSelect = { kind -> model.update { it.copy(kind = kind) } },
            )
        }
        if (form.kind != AccountKind.CASH) {
            InputField(
                value = form.last4,
                onValueChange = { text -> model.update { it.copy(last4 = text.filter { c -> c in '0'..'9' }.take(4)) } },
                label = "Last 4 digits (optional)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        AmountField(form.opening, { text -> model.update { it.copy(opening = text) } }, "Opening balance")
        DateButton(
            "Opening date",
            LocalDate.parse(form.openingDate),
            { date -> model.update { it.copy(openingDate = date.toString()) } },
        )
        Hint("Enter what the account held at the start of this day. Entries before this date do not change the balance.")
    }
}
