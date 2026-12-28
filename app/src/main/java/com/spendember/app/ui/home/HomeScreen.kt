package com.spendember.app.ui.home

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.spendember.app.core.Money
import com.spendember.app.ledger.BudgetStatus
import com.spendember.app.ledger.DueDirection
import com.spendember.app.ledger.DueStatus
import com.spendember.app.ledger.Repeating
import com.spendember.app.ledger.SafeToSpend
import com.spendember.app.ui.AmountLine
import com.spendember.app.ui.BigAmount
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.ChoiceRow
import com.spendember.app.ui.EntryRow
import com.spendember.app.ui.Hint
import com.spendember.app.ui.Icons
import com.spendember.app.ui.LIST_END
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.LedgerViewModel
import com.spendember.app.ui.Panel
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.SectionTitle
import com.spendember.app.ui.dayCount
import com.spendember.app.ui.formatDate
import com.spendember.app.ui.theme.CardShape
import com.spendember.app.ui.theme.Tone
import com.spendember.app.ui.theme.asAmount

@Composable
fun HomeScreen(
    view: LedgerView,
    model: LedgerViewModel,
    onEntry: (Long) -> Unit,
    onPeople: () -> Unit,
    onPerson: (Long) -> Unit,
    onPlan: () -> Unit,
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
                    Hint("Add your bank account and your cash to see what you have.")
                    PillButton("Add account", onAddAccount, kind = ButtonKind.ACCENT)
                }
            }
        }
        item { Available(balances.availableNow) }
        items(view.repeatsDue, key = { "repeat-${it.id}" }) { RepeatCard(it, view, model) }
        items(view.lateDues, key = { "late-${it.due.id}" }) { late ->
            LateRow(late, onClick = { onPerson(late.person.id) })
        }
        item { SafePanel(view.safe, onPlan) }
        items(view.budgets.filter { it.isOver || it.isClose }, key = { "budget-${it.category.id}" }) {
            BudgetWarning(it, onPlan)
        }
        // Laid out as a sum: what is coming, what is owed, and what is left after both.
        item {
            Panel("Dues") {
                DueLine(
                    "To receive",
                    "+" + balances.toReceive.format(),
                    if (balances.toReceive.isPositive) Tone.income else Tone.muted,
                    onPeople,
                )
                DueLine(
                    "To pay",
                    "−" + balances.toPay.format(),
                    if (balances.toPay.isPositive) Tone.warning else Tone.muted,
                    onPeople,
                )
                AmountLine(
                    "After dues",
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
                SectionTitle("Recent", Modifier.padding(bottom = 8.dp))
                if (view.entries.isEmpty()) {
                    Hint("Nothing recorded yet. Tap add after your next payment.")
                }
                view.entries.take(5).forEachIndexed { index, item ->
                    EntryRow(item, first = index == 0, onClick = { onEntry(item.entry.id) })
                }
            }
        }
    }
}

/** The one orange card: the number the app is opened for. */
@Composable
private fun Available(amount: Money) {
    Column(
        Modifier.fillMaxWidth().background(Tone.accent, CardShape).padding(20.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("Available now", style = MaterialTheme.typography.labelMedium, color = Tone.onAccent)
        BigAmount(amount.format(), color = Tone.onAccent)
        Text("Banks, wallets and cash", style = MaterialTheme.typography.bodyMedium, color = Tone.onAccent)
    }
}

@Composable
private fun SafePanel(safe: SafeToSpend?, onPlan: () -> Unit) {
    if (safe == null) {
        Panel("Safe to spend") {
            Hint("Tell the app when your salary comes, and it shows what you can spend each day until then.")
            PillButton("Set salary day", onPlan, kind = ButtonKind.ACCENT)
        }
        return
    }
    Panel("Safe to spend", Modifier.clip(CardShape).clickable(onClickLabel = "Open plan", onClick = onPlan)) {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Text(
                "${safe.perDay.format()} a day",
                style = MaterialTheme.typography.displaySmall.asAmount(),
                color = if (safe.left.isPositive) Tone.text else Tone.danger,
            )
            Hint(
                if (safe.left.isPositive) "Lasts until your salary on ${formatDate(safe.payday)}, ${dayCount(safe.days)}"
                else "What you owe and your coming bills use up everything until ${formatDate(safe.payday)}",
            )
        }
    }
}

/** A suggested entry. Nothing is saved until it is confirmed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepeatCard(item: Repeating, view: LedgerView, model: LedgerViewModel) {
    val accounts = view.accounts.map { it.account }
    var picked by rememberSaveable(item.id) { mutableStateOf<Long?>(null) }
    val fixed = item.accountId?.takeIf { id -> accounts.any { it.id == id } }
    val account = fixed ?: picked
    Panel(if (item.nextOn < view.today) "Was due ${formatDate(item.nextOn)}" else "Due today") {
        AmountLine(
            item.name,
            item.amount.format(),
            labelStyle = MaterialTheme.typography.titleMedium,
            amountStyle = MaterialTheme.typography.headlineMedium,
        )
        if (fixed != null) {
            Hint("From ${accounts.first { it.id == fixed }.name}")
        } else {
            ChoiceRow(
                options = accounts,
                selected = accounts.firstOrNull { it.id == picked },
                label = { it.name },
                onSelect = { picked = it.id },
                columns = 2,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PillButton(
                "I paid it",
                { if (account != null) model.confirmRepeat(item, account) },
                kind = ButtonKind.ACCENT,
                enabled = account != null,
                description = "I paid ${item.name}",
            )
            PillButton("Skip", { model.skipRepeat(item) }, description = "Skip ${item.name} this time")
        }
    }
}

@Composable
private fun LateRow(late: DueStatus, onClick: () -> Unit) {
    val name = late.person.name
    val amount = late.remaining.format()
    AttentionRow(
        if (late.due.direction == DueDirection.TO_RECEIVE) "$name is late with $amount" else "You are late with $amount for $name",
        "Expected by ${late.due.expectedOn?.let { formatDate(it) }}",
        "Open $name",
        onClick,
    )
}

@Composable
private fun BudgetWarning(budget: BudgetStatus, onClick: () -> Unit) {
    val name = budget.category.name
    AttentionRow(
        if (budget.isOver) "$name is over budget" else "$name budget is almost used",
        if (budget.isOver) "${(-budget.left).format()} more than ${budget.limit.format()} this month"
        else "${budget.left.format()} left of ${budget.limit.format()} this month",
        "Open plan",
        onClick,
    )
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
    Panel("Spending") {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = if (stacked) 1 else 2,
        ) {
            Spent("Today", today, Alignment.Start)
            Spent("This month", month, if (stacked) Alignment.Start else Alignment.End)
        }
    }
}

@Composable
private fun Spent(label: String, amount: Money, alignment: Alignment.Horizontal) {
    Column(Modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = alignment) {
        Hint(label)
        Text(amount.format(), style = MaterialTheme.typography.headlineMedium.asAmount(), color = Tone.text)
    }
}

@Composable
private fun ReviewRow(count: Int, onClick: () -> Unit) = AttentionRow(
    if (count == 1) "1 entry needs review" else "$count entries need review",
    "Say what these payments were",
    "Review",
    onClick,
)

/** Something that needs a look. Tapping it goes there. */
@Composable
private fun AttentionRow(title: String, detail: String, action: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(CardShape).background(Tone.warningFill)
            .clickable(onClickLabel = action, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Tone.warning)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = Tone.warning)
        }
        Icon(Icons.Forward, contentDescription = null, tint = Tone.warning)
    }
}
