package com.moneytrail.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moneytrail.app.core.Money
import com.moneytrail.app.ui.AmountLine
import com.moneytrail.app.ui.BigAmount
import com.moneytrail.app.ui.ButtonKind
import com.moneytrail.app.ui.EntryRow
import com.moneytrail.app.ui.Hint
import com.moneytrail.app.ui.LIST_END
import com.moneytrail.app.ui.LedgerView
import com.moneytrail.app.ui.Panel
import com.moneytrail.app.ui.SectionTitle
import com.moneytrail.app.ui.TermButton
import com.moneytrail.app.ui.TermDivider
import com.moneytrail.app.ui.theme.Square
import com.moneytrail.app.ui.theme.Term
import com.moneytrail.app.ui.theme.asAmount

@Composable
fun HomeScreen(
    view: LedgerView,
    onEntry: (Long) -> Unit,
    onPeople: () -> Unit,
    onUnclear: () -> Unit,
    onAddAccount: () -> Unit,
) {
    val balances = view.balances
    val unclear = balances.unclear.size
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = LIST_END),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (view.accounts.isEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Hint("add your bank account and your cash to see what you have.")
                    TermButton("add account", onAddAccount, kind = ButtonKind.ACCENT)
                }
            }
        }
        item {
            Panel("available now") {
                Column(Modifier.semantics(mergeDescendants = true) {}) {
                    BigAmount(balances.availableNow.format())
                    Hint("banks + wallets + cash")
                }
            }
        }
        // Laid out as a sum: what is coming, what is owed, and what is left after both.
        item {
            Panel("dues") {
                DueLine(
                    "to receive",
                    "+" + balances.toReceive.format(),
                    if (balances.toReceive.isPositive) Term.green else Term.muted,
                    onPeople,
                )
                DueLine(
                    "to pay",
                    "−" + balances.toPay.format(),
                    if (balances.toPay.isPositive) Term.amber else Term.muted,
                    onPeople,
                )
                TermDivider(double = true)
                AmountLine(
                    "after dues",
                    balances.afterDues.format(),
                    labelStyle = MaterialTheme.typography.titleMedium,
                    amountStyle = MaterialTheme.typography.titleMedium,
                )
            }
        }
        item { Spending(view.spentToday, view.spentThisMonth) }
        if (unclear > 0) {
            item { ReviewRow(unclear, onUnclear) }
        }
        item {
            Column {
                SectionTitle("recent", Modifier.padding(bottom = 8.dp))
                if (view.entries.isEmpty()) {
                    Hint("nothing recorded yet. tap add after your next payment.")
                }
                view.entries.take(5).forEachIndexed { index, item ->
                    EntryRow(item, first = index == 0, onClick = { onEntry(item.entry.id) })
                }
            }
        }
    }
}

/** A dues line that opens People. */
@Composable
private fun DueLine(label: String, amount: String, amountColor: Color, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Open people", onClick = onClick).heightIn(min = 48.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        AmountLine(label, amount, amountColor = amountColor)
    }
}

/** Side by side, one below the other when the font is large or the amounts are long. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Spending(today: Money, month: Money) {
    val stacked = LocalDensity.current.fontScale > 1.3f
    Panel("spending") {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = if (stacked) 1 else 2,
        ) {
            Spent("today", today, Alignment.Start)
            Spent("this month", month, if (stacked) Alignment.Start else Alignment.End)
        }
    }
}

@Composable
private fun Spent(label: String, amount: Money, alignment: Alignment.Horizontal) {
    Column(Modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = alignment) {
        Hint(label)
        Text(amount.format(), style = MaterialTheme.typography.headlineMedium.asAmount(), color = Term.text)
    }
}

@Composable
private fun ReviewRow(count: Int, onClick: () -> Unit) {
    val words = if (count == 1) "1 entry needs review" else "$count entries need review"
    Row(
        Modifier.fillMaxWidth().background(Term.panel, Square).border(1.dp, Term.amber, Square)
            .clickable(onClickLabel = "Review", role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "! $words",
            style = MaterialTheme.typography.labelLarge,
            color = Term.amber,
            modifier = Modifier.weight(1f).padding(end = 12.dp).clearAndSetSemantics { contentDescription = words },
        )
        Text(
            "->",
            style = MaterialTheme.typography.labelMedium,
            color = Term.amber,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}
