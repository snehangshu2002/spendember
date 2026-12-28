package com.moneytrail.app.ui.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.moneytrail.app.core.Money
import com.moneytrail.app.ledger.AccountKind
import com.moneytrail.app.ui.AccountItem
import com.moneytrail.app.ui.BigAmount
import com.moneytrail.app.ui.ButtonKind
import com.moneytrail.app.ui.Hint
import com.moneytrail.app.ui.LIST_END
import com.moneytrail.app.ui.LedgerView
import com.moneytrail.app.ui.Panel
import com.moneytrail.app.ui.SectionTitle
import com.moneytrail.app.ui.TermButton
import com.moneytrail.app.ui.TermDivider
import com.moneytrail.app.ui.accountKindLabel
import com.moneytrail.app.ui.formatDate
import com.moneytrail.app.ui.theme.Square
import com.moneytrail.app.ui.theme.Term
import com.moneytrail.app.ui.theme.asAmount

@Composable
fun AccountsScreen(view: LedgerView, onEdit: (Long) -> Unit, onCount: (Long) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = LIST_END),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Panel("total") {
                Column(Modifier.semantics(mergeDescendants = true) {}) {
                    Hint("all accounts")
                    BigAmount(view.balances.availableNow.format(), textAlign = TextAlign.End)
                }
            }
        }
        item { SectionTitle("accounts") }
        if (view.accounts.isEmpty()) {
            item { Hint("no accounts yet. add your bank account and your cash to start.") }
        }
        items(view.accounts, key = { it.account.id }) { item ->
            AccountCard(view, item, onEdit, onCount)
        }
        item { TermButton("+ account", { onEdit(0) }, Modifier.fillMaxWidth(), description = "Add account") }
        item { Hint("entries before an account's opening date are listed but do not change its balance.") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountCard(view: LedgerView, item: AccountItem, onEdit: (Long) -> Unit, onCount: (Long) -> Unit) {
    val account = item.account
    Column(
        Modifier.fillMaxWidth().background(Term.panel, Square).border(1.dp, Term.border, Square).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // The balance moves to its own line when it does not fit beside the name.
        FlowRow(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.padding(end = 12.dp)) {
                Text(account.name, style = MaterialTheme.typography.titleMedium, color = Term.text)
                val digits = account.last4?.let { ", ends $it" }.orEmpty()
                Hint(accountKindLabel(account.kind) + digits)
                Hint("opened ${formatDate(account.openingAt.atZone(view.zone).toLocalDate())}")
            }
            Text(
                item.balance.format(),
                style = MaterialTheme.typography.headlineLarge.asAmount(),
                color = Term.text,
                textAlign = TextAlign.End,
            )
        }
        TermDivider()
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TermButton("edit", { onEdit(account.id) }, description = "Edit ${account.name}")
            if (account.kind == AccountKind.CASH) {
                TermButton(
                    "count cash",
                    { onCount(account.id) },
                    kind = ButtonKind.ACCENT,
                    description = "Count cash in ${account.name}",
                )
            }
        }
    }
}
