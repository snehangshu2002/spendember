package com.moneytrail.app.ui.accounts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.moneytrail.app.ledger.AccountKind
import com.moneytrail.app.ui.AmountField
import com.moneytrail.app.ui.ChoiceRow
import com.moneytrail.app.ui.DateButton
import com.moneytrail.app.ui.ErrorText
import com.moneytrail.app.ui.Hint
import com.moneytrail.app.ui.LedgerView
import com.moneytrail.app.ui.Loading
import com.moneytrail.app.ui.ScreenTitle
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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenTitle(if (form.accountId == 0L) "New account" else "Edit account", onBack = onClose)
        OutlinedTextField(
            value = form.name,
            onValueChange = { text -> model.update { it.copy(name = text) } },
            label = { Text("Name, for example SBI or Wallet") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )
        Text("Kind", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
        ChoiceRow(
            options = AccountKind.entries,
            selected = form.kind,
            label = { accountKindLabel(it) },
            onSelect = { kind -> model.update { it.copy(kind = kind) } },
        )
        if (form.kind != AccountKind.CASH) {
            OutlinedTextField(
                value = form.last4,
                onValueChange = { text -> model.update { it.copy(last4 = text.filter { c -> c in '0'..'9' }.take(4)) } },
                label = { Text("Last 4 digits (optional)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
        AmountField(
            form.opening,
            { text -> model.update { it.copy(opening = text) } },
            "Opening balance",
            Modifier.padding(top = 8.dp),
        )
        DateButton(
            "Opening date",
            LocalDate.parse(form.openingDate),
            { date -> model.update { it.copy(openingDate = date.toString()) } },
            Modifier.padding(top = 8.dp),
        )
        Hint("Enter what the account held at the start of this day. Entries before this date do not change the balance.")
        ErrorText(model.error)
        Button(
            onClick = { model.save(view) },
            enabled = !model.saving && !model.done,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 24.dp).heightIn(min = 56.dp),
        ) { Text(if (model.saving) "Saving" else "Save") }
    }
}
