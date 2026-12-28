package com.moneytrail.app.ui.accounts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moneytrail.app.ledger.AccountKind
import com.moneytrail.app.ui.AccountItem
import com.moneytrail.app.ui.AmountLine
import com.moneytrail.app.ui.Hint
import com.moneytrail.app.ui.LIST_END
import com.moneytrail.app.ui.LedgerView
import com.moneytrail.app.ui.ScreenTitle
import com.moneytrail.app.ui.accountKindLabel
import com.moneytrail.app.ui.formatDate

@Composable
fun AccountsScreen(view: LedgerView, onEdit: (Long) -> Unit, onCount: (Long) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = LIST_END),
    ) {
        item { ScreenTitle("Accounts") }
        item { AmountLine("Available now", view.balances.availableNow.format(), style = MaterialTheme.typography.titleLarge) }
        item { Hint("A balance is the opening balance plus entries from the opening date. Earlier entries are listed but do not change it.") }
        if (view.accounts.isEmpty()) {
            item { Hint("No accounts yet. Add your bank account and your cash to start.") }
        }
        items(view.accounts, key = { it.account.id }) { item ->
            AccountRow(view, item, onEdit, onCount)
        }
        item {
            OutlinedButton(
                onClick = { onEdit(0) },
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 48.dp),
            ) { Text("Add account") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountRow(view: LedgerView, item: AccountItem, onEdit: (Long) -> Unit, onCount: (Long) -> Unit) {
    val account = item.account
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        AmountLine(account.name, item.balance.format(), style = MaterialTheme.typography.titleMedium)
        val digits = account.last4?.let { ", ends $it" }.orEmpty()
        Hint("${accountKindLabel(account.kind)}$digits, opened ${formatDate(account.openingAt.atZone(view.zone).toLocalDate())}")
        FlowRow {
            OutlinedButton(
                onClick = { onEdit(account.id) },
                modifier = Modifier.padding(end = 8.dp).heightIn(min = 48.dp)
                    .semantics { contentDescription = "Edit ${account.name}" },
            ) { Text("Edit") }
            if (account.kind == AccountKind.CASH) {
                OutlinedButton(
                    onClick = { onCount(account.id) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Count cash") }
            }
        }
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}
