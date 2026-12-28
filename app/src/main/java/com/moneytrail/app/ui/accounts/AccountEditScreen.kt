package com.moneytrail.app.ui.accounts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.moneytrail.app.ledger.AccountKind
import com.moneytrail.app.ui.AmountField
import com.moneytrail.app.ui.ButtonKind
import com.moneytrail.app.ui.ChoiceRow
import com.moneytrail.app.ui.DateButton
import com.moneytrail.app.ui.ErrorText
import com.moneytrail.app.ui.FieldLabel
import com.moneytrail.app.ui.Hint
import com.moneytrail.app.ui.LedgerView
import com.moneytrail.app.ui.Loading
import com.moneytrail.app.ui.TaskScreen
import com.moneytrail.app.ui.TermButton
import com.moneytrail.app.ui.TermField
import com.moneytrail.app.ui.accountKindLabel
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
        title = if (form.accountId == 0L) "new account" else "edit account",
        onBack = onClose,
        footer = {
            ErrorText(model.error)
            TermButton(
                if (model.saving) "saving" else "save",
                { model.save(view) },
                Modifier.fillMaxWidth(),
                kind = ButtonKind.PRIMARY,
                enabled = !model.saving && !model.done,
            )
        },
    ) {
        TermField(
            value = form.name,
            onValueChange = { text -> model.update { it.copy(name = text) } },
            label = "name, for example SBI or Wallet",
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        )
        Column {
            FieldLabel("kind")
            ChoiceRow(
                options = AccountKind.entries,
                selected = form.kind,
                label = { accountKindLabel(it) },
                onSelect = { kind -> model.update { it.copy(kind = kind) } },
            )
        }
        if (form.kind != AccountKind.CASH) {
            TermField(
                value = form.last4,
                onValueChange = { text -> model.update { it.copy(last4 = text.filter { c -> c in '0'..'9' }.take(4)) } },
                label = "last 4 digits (optional)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        AmountField(form.opening, { text -> model.update { it.copy(opening = text) } }, "opening balance")
        DateButton(
            "opening date",
            LocalDate.parse(form.openingDate),
            { date -> model.update { it.copy(openingDate = date.toString()) } },
        )
        Hint("enter what the account held at the start of this day. entries before this date do not change the balance.")
    }
}
