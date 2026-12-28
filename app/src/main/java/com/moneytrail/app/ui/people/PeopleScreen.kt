package com.moneytrail.app.ui.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moneytrail.app.core.total
import com.moneytrail.app.ledger.DueDirection
import com.moneytrail.app.ui.AmountLine
import com.moneytrail.app.ui.ButtonKind
import com.moneytrail.app.ui.Hint
import com.moneytrail.app.ui.LIST_END
import com.moneytrail.app.ui.LedgerView
import com.moneytrail.app.ui.ListRow
import com.moneytrail.app.ui.Panel
import com.moneytrail.app.ui.PersonItem
import com.moneytrail.app.ui.SectionTitle
import com.moneytrail.app.ui.TaskScreen
import com.moneytrail.app.ui.TermButton
import com.moneytrail.app.ui.TermDivider
import com.moneytrail.app.ui.formatDate
import com.moneytrail.app.ui.theme.Term
import com.moneytrail.app.ui.theme.asAmount

@Composable
fun PeopleScreen(view: LedgerView, onPerson: (Long) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = LIST_END),
    ) {
        if (view.people.isEmpty()) {
            item { Hint("nobody yet. a person appears here when you add money lent, borrowed or shared.") }
        } else {
            item { DuesTotal(view) }
            item { SectionTitle("people", Modifier.padding(top = 16.dp, bottom = 8.dp)) }
        }
        itemsIndexed(view.people, key = { _, item -> item.person.id }) { index, item ->
            PersonRow(item, first = index == 0, onClick = { onPerson(item.person.id) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DuesTotal(view: LedgerView) {
    val toPay = view.balances.toPay
    Panel("dues total") {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Total("to receive", "+" + view.balances.toReceive.format(), Term.green, Alignment.Start)
            Total("to pay", "−" + toPay.format(), if (toPay.isPositive) Term.amber else Term.muted, Alignment.End)
        }
    }
}

@Composable
private fun Total(label: String, amount: String, color: Color, align: Alignment.Horizontal) {
    Column(Modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = align) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Term.muted)
        Text(amount, style = MaterialTheme.typography.headlineLarge.asAmount(), color = color)
    }
}

@Composable
private fun PersonRow(item: PersonItem, first: Boolean, onClick: () -> Unit) {
    val owesYou = item.toReceive.isPositive
    val youOwe = item.toPay.isPositive
    // With dues both ways, each amount sits beside its own words.
    val both = owesYou && youOwe
    ListRow(
        title = item.person.name,
        detail = when {
            both -> "owes you +${item.toReceive.format()}\nyou owe −${item.toPay.format()}"
            owesYou -> "owes you"
            youOwe -> "you owe"
            else -> "settled"
        },
        amount = when {
            both -> ""
            owesYou -> "+" + item.toReceive.format()
            youOwe -> "−" + item.toPay.format()
            else -> "₹0"
        },
        first = first,
        onClick = onClick,
        amountColor = if (owesYou || youOwe) Term.amber else Term.muted,
        detailColor = if (both) Term.amber else Term.muted,
    )
}

@Composable
fun PersonScreen(
    view: LedgerView,
    personId: Long,
    onBack: () -> Unit,
    onEntry: (Long) -> Unit,
    /** "in" when they pay me back, "out" when I pay them back. */
    onPaidBack: (String) -> Unit,
) {
    val found = view.person(personId)
    val footer: (@Composable ColumnScope.() -> Unit)? =
        if (found != null && (found.toReceive.isPositive || found.toPay.isPositive)) {
            {
                if (found.toReceive.isPositive) {
                    TermButton(
                        label = "mark paid back",
                        onClick = { onPaidBack("in") },
                        modifier = Modifier.fillMaxWidth(),
                        kind = ButtonKind.PRIMARY,
                        description = "mark paid back to you",
                    )
                }
                if (found.toPay.isPositive) {
                    TermButton(
                        label = "mark that you paid back",
                        onClick = { onPaidBack("out") },
                        modifier = Modifier.fillMaxWidth(),
                        kind = ButtonKind.PRIMARY,
                    )
                }
            }
        } else {
            null
        }

    TaskScreen(found?.person?.name ?: "person", onBack, footer) {
        if (found == null) {
            Hint("that person was not found.")
            return@TaskScreen
        }
        DueDirection.entries.forEach { DuePanel(view, personId, it) }
        SectionTitle("history")
        if (found.history.isEmpty()) {
            Hint("no entries with this person.")
        }
        Column {
            found.history.forEachIndexed { index, event ->
                val date = formatDate(event.at.atZone(view.zone).toLocalDate())
                val due = event.stillDue
                ListRow(
                    title = event.text.lowercase(),
                    detail = if (due == null) date else "$date, ${due.format()} still due",
                    amount = event.sign + event.amount.format(),
                    first = index == 0,
                    onClick = { onEntry(event.entryId) },
                    amountColor = when {
                        due != null -> Term.amber
                        event.sign == "+" -> Term.green
                        else -> Term.text
                    },
                    detailColor = if (due != null) Term.amber else Term.muted,
                )
            }
        }
    }
}

/** What was lent or borrowed, what has been paid and what is left, in one direction. */
@Composable
private fun DuePanel(view: LedgerView, personId: Long, direction: DueDirection) {
    val dues = view.balances.dues.filter { it.due.personId == personId && it.due.direction == direction }
    if (dues.isEmpty()) return
    val original = dues.map { it.due.original }.total()
    val left = dues.map { it.remaining }.total()
    val paid = original - left
    val percent = if (original.isPositive) (paid.paise * 100 / original.paise).toInt().coerceIn(0, 100) else 0
    val cells = percent * 20 / 100
    val receiving = direction == DueDirection.TO_RECEIVE
    Panel(if (receiving) "owes you" else "you owe") {
        AmountLine("original", original.format(), labelColor = Term.muted)
        AmountLine(
            "paid",
            (if (receiving) "+" else "−") + paid.format(),
            labelColor = Term.muted,
            amountColor = if (receiving) Term.green else Term.text,
        )
        TermDivider()
        AmountLine(
            "left",
            left.format(),
            labelStyle = MaterialTheme.typography.titleMedium,
            amountStyle = MaterialTheme.typography.headlineLarge,
            amountColor = if (left.isPositive) Term.amber else Term.muted,
        )
        Text(
            "[" + "#".repeat(cells) + "-".repeat(20 - cells) + "] $percent%",
            style = MaterialTheme.typography.bodyMedium,
            color = Term.green,
            modifier = Modifier.clearAndSetSemantics { contentDescription = "$percent percent paid back" },
        )
    }
}
