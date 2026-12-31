package com.spendember.app.ui.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spendember.app.core.total
import com.spendember.app.ledger.DueDirection
import com.spendember.app.ui.AmountLine
import com.spendember.app.ui.Art
import com.spendember.app.ui.BigAmount
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.CARD_GAP
import com.spendember.app.ui.Hint
import com.spendember.app.ui.Icons
import com.spendember.app.ui.LIST_END
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.ListRow
import com.spendember.app.ui.PART_GAP
import com.spendember.app.ui.Panel
import com.spendember.app.ui.PersonItem
import com.spendember.app.ui.PictureCard
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.Progress
import com.spendember.app.ui.RowMark
import com.spendember.app.ui.RowsCard
import com.spendember.app.ui.SIDE
import com.spendember.app.ui.SectionTitle
import com.spendember.app.ui.Slab
import com.spendember.app.ui.TaskScreen
import com.spendember.app.ui.Warning
import com.spendember.app.ui.arrive
import com.spendember.app.ui.formatDate
import com.spendember.app.ui.rememberArrival
import com.spendember.app.ui.signed
import com.spendember.app.ui.theme.Tone

@Composable
fun PeopleScreen(view: LedgerView, onPerson: (Long) -> Unit) {
    val clock = rememberArrival()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 12.dp, bottom = LIST_END),
    ) {
        if (view.people.isEmpty()) {
            item {
                PictureCard(Art.PEOPLE) {
                    SectionTitle("Who owes whom")
                    Hint("A person appears here when you add money lent, borrowed or shared.")
                }
            }
        } else {
            item { Box(Modifier.arrive(clock, 0).padding(bottom = PART_GAP)) { DuesTotal(view) } }
        }
        if (view.people.isNotEmpty()) {
            item {
                RowsCard(Modifier.arrive(clock, 1)) {
                    view.people.forEachIndexed { index, item ->
                        PersonRow(
                            item,
                            late = view.lateDues.any { it.person.id == item.person.id },
                            first = index == 0,
                            onClick = { onPerson(item.person.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DuesTotal(view: LedgerView) {
    val toPay = view.balances.toPay
    val receive: @Composable (Modifier) -> Unit = { modifier ->
        Total("To receive", signed("+", view.balances.toReceive), Tone.income, Icons.In, modifier)
    }
    val pay: @Composable (Modifier) -> Unit = { modifier ->
        Total("To pay", signed("−", toPay), if (toPay.isPositive) Tone.warning else Tone.muted, Icons.Out, modifier)
    }
    if (LocalDensity.current.fontScale > 1.3f) {
        Column(verticalArrangement = Arrangement.spacedBy(CARD_GAP)) {
            receive(Modifier)
            pay(Modifier)
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(CARD_GAP)) {
            receive(Modifier.weight(1f))
            pay(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Total(label: String, amount: String, color: Color, icon: ImageVector, modifier: Modifier) {
    Slab(modifier.semantics(mergeDescendants = true) {}, gap = 4.dp) {
        RowMark(color, icon = icon)
        Text(label, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = Tone.muted)
        BigAmount(amount, color = color, size = 26.sp)
    }
}

@Composable
private fun PersonRow(item: PersonItem, late: Boolean, first: Boolean, onClick: () -> Unit) {
    val owesYou = item.toReceive.isPositive
    val youOwe = item.toPay.isPositive
    // With dues both ways, each amount sits beside its own words.
    val both = owesYou && youOwe
    ListRow(
        title = item.person.name,
        detail = when {
            both -> "Owes you +${item.toReceive.format()}\nYou owe −${item.toPay.format()}"
            owesYou -> if (late) "Owes you, late" else "Owes you"
            youOwe -> if (late) "You owe, late" else "You owe"
            else -> "Settled"
        },
        amount = when {
            both -> ""
            owesYou -> "+" + item.toReceive.format()
            youOwe -> "−" + item.toPay.format()
            else -> "₹0"
        },
        first = first,
        onClick = onClick,
        amountColor = when {
            late -> Tone.danger
            owesYou -> Tone.income
            youOwe -> Tone.warning
            else -> Tone.muted
        },
        detailColor = if (late) Tone.danger else if (both) Tone.warning else Tone.muted,
        mark = { RowMark(Tone.text, letter = item.person.name.trim().take(1).uppercase()) },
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
                    PillButton(
                        label = "Mark paid back",
                        onClick = { onPaidBack("in") },
                        modifier = Modifier.fillMaxWidth(),
                        kind = ButtonKind.PRIMARY,
                        description = "Mark paid back to you",
                    )
                }
                if (found.toPay.isPositive) {
                    PillButton(
                        label = "Mark that you paid back",
                        onClick = { onPaidBack("out") },
                        modifier = Modifier.fillMaxWidth(),
                        kind = ButtonKind.PRIMARY,
                    )
                }
            }
        } else {
            null
        }

    TaskScreen(found?.person?.name ?: "Person", onBack, footer) {
        if (found == null) {
            Hint("That person was not found.")
            return@TaskScreen
        }
        DueDirection.entries.forEach { DuePanel(view, personId, it) }
        SectionTitle("History")
        if (found.history.isEmpty()) {
            Hint("No entries with this person.")
        }
        if (found.history.isNotEmpty()) RowsCard {
            found.history.forEachIndexed { index, event ->
                val date = formatDate(event.at.atZone(view.zone).toLocalDate())
                val due = event.stillDue
                ListRow(
                    title = event.text,
                    detail = if (due == null) date else "$date, ${due.format()} still due",
                    amount = event.sign + event.amount.format(),
                    first = index == 0,
                    onClick = { onEntry(event.entryId) },
                    amountColor = when {
                        due != null -> Tone.warning
                        event.sign == "+" -> Tone.income
                        else -> Tone.text
                    },
                    detailColor = if (due != null) Tone.warning else Tone.muted,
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
    val receiving = direction == DueDirection.TO_RECEIVE
    Panel(if (receiving) "Owes you" else "You owe") {
        AmountLine("Original", original.format(), labelColor = Tone.muted)
        AmountLine(
            "Paid",
            signed(if (receiving) "+" else "−", paid),
            labelColor = Tone.muted,
            amountColor = if (receiving) Tone.income else Tone.text,
        )
        AmountLine(
            "Left",
            left.format(),
            labelStyle = MaterialTheme.typography.titleMedium,
            amountStyle = MaterialTheme.typography.headlineLarge,
            amountColor = if (left.isPositive) Tone.warning else Tone.muted,
        )
        Progress(percent)
        Hint("$percent% paid back")
        val expected = dues.filter { it.remaining.isPositive }.mapNotNull { it.due.expectedOn }.minOrNull()
        if (expected != null) {
            if (expected < view.today) Warning("Late. This was expected by ${formatDate(expected)}.")
            else Hint("Expected by ${formatDate(expected)}")
        }
    }
}
