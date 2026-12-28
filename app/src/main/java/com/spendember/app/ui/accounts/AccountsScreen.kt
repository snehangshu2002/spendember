package com.spendember.app.ui.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.spendember.app.core.Money
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ui.AccountItem
import com.spendember.app.ui.BigAmount
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.Hint
import com.spendember.app.ui.Icons
import com.spendember.app.ui.LIST_END
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.Panel
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.SectionTitle
import com.spendember.app.ui.accountKindLabel
import com.spendember.app.ui.formatDate
import com.spendember.app.ui.theme.CardShape
import com.spendember.app.ui.theme.Tone
import com.spendember.app.ui.theme.asAmount

@Composable
fun AccountsScreen(view: LedgerView, onEdit: (Long) -> Unit, onCount: (Long) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = LIST_END),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Panel("Total") {
                Column(Modifier.semantics(mergeDescendants = true) {}) {
                    Hint("All accounts")
                    BigAmount(view.balances.availableNow.format())
                }
            }
        }
        item { SectionTitle("Accounts") }
        if (view.accounts.isEmpty()) {
            item { Hint("No accounts yet. Add your bank account and your cash to start.") }
        }
        items(view.accounts, key = { it.account.id }) { item ->
            AccountCard(view, item, onEdit, onCount)
        }
        item { PillButton("Add account", { onEdit(0) }, Modifier.fillMaxWidth(), icon = Icons.Plus) }
        item { Hint("Entries before an account's opening date are listed but do not change its balance.") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountCard(view: LedgerView, item: AccountItem, onEdit: (Long) -> Unit, onCount: (Long) -> Unit) {
    val account = item.account
    Column(
        Modifier.fillMaxWidth().background(Tone.panel, CardShape).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // The balance moves to its own line when it does not fit beside the name.
        FlowRow(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.padding(end = 12.dp)) {
                Text(account.name, style = MaterialTheme.typography.titleMedium, color = Tone.text)
                val digits = account.last4?.let { ", ends $it" }.orEmpty()
                Hint(accountKindLabel(account.kind) + digits)
                Hint("Opened ${formatDate(account.openingAt.atZone(view.zone).toLocalDate())}")
            }
            Text(
                item.balance.format(),
                style = MaterialTheme.typography.headlineLarge.asAmount(),
                color = Tone.text,
                textAlign = TextAlign.End,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PillButton("Edit", { onEdit(account.id) }, description = "Edit ${account.name}")
            if (account.kind == AccountKind.CASH) {
                PillButton(
                    "Count cash",
                    { onCount(account.id) },
                    kind = ButtonKind.ACCENT,
                    description = "Count cash in ${account.name}",
                )
            }
        }
    }
}
