package com.spendember.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.spendember.app.backup.BackupController
import com.spendember.app.core.Money
import com.spendember.app.ledger.BudgetStatus
import com.spendember.app.ledger.DueDirection
import com.spendember.app.ledger.DueStatus
import com.spendember.app.ledger.Repeating
import com.spendember.app.ledger.SafeToSpend
import com.spendember.app.ledger.backupOverdue
import com.spendember.app.ui.AmountLine
import com.spendember.app.ui.Art
import com.spendember.app.ui.BigAmount
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.ChoiceRow
import com.spendember.app.ui.EntryRow
import com.spendember.app.ui.Hint
import com.spendember.app.ui.Icons
import com.spendember.app.ui.LIST_END
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.LedgerViewModel
import com.spendember.app.ui.PART_GAP
import com.spendember.app.ui.Panel
import com.spendember.app.ui.PictureCard
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.PlayfulCoin
import com.spendember.app.ui.RowsCard
import com.spendember.app.ui.SIDE
import com.spendember.app.ui.SectionTitle
import com.spendember.app.ui.backup.BackupDueCard
import com.spendember.app.ui.backup.RestoredCard
import com.spendember.app.ui.Stamped
import com.spendember.app.ui.dayCount
import com.spendember.app.ui.formatDate
import com.spendember.app.ui.lineAbove
import com.spendember.app.ui.rememberCounted
import com.spendember.app.ui.signed
import com.spendember.app.ui.theme.FieldShape
import com.spendember.app.ui.theme.Tone
import com.spendember.app.ui.theme.asAmount
import java.time.Instant

@Composable
fun HomeScreen(
    view: LedgerView,
    model: LedgerViewModel,
    onEntry: (Long) -> Unit,
    onPeople: () -> Unit,
    onPerson: (Long) -> Unit,
    onPlan: () -> Unit,
    onReports: () -> Unit,
    onUnclear: () -> Unit,
    onAddAccount: () -> Unit,
    backup: BackupController,
    onBackUp: () -> Unit,
    onRestore: () -> Unit,
) {
    val balances = view.balances
    val unclear = balances.unclear.size
    val side = Modifier.padding(horizontal = SIDE)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = LIST_END),
        verticalArrangement = Arrangement.spacedBy(PART_GAP),
    ) {
        item { Box(side) { Available(balances.availableNow, view.spentToday, view.spentThisMonth, onReports) } }
        backup.restored?.let { note ->
            item(key = "restored") {
                Box(side) { RestoredCard(note.backupAt, backup.canGoBack, backup::keep, backup::goBack) }
            }
        }
        val lastBackup = backup.lastBackup
        if (backupOverdue(lastBackup?.let(Instant::ofEpochMilli), view.data.entries, Instant.now())) {
            item(key = "backupDue") { Box(side) { BackupDueCard(never = lastBackup == null, onBackUp) } }
        }
        if (view.accounts.isEmpty()) {
            item {
                Column(side, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Hint("Add your bank account and your cash to see what you have.")
                    PillButton("Add account", onAddAccount, kind = ButtonKind.ACCENT)
                }
            }
        }
        items(view.repeatsDue, key = { "repeat-${it.id}" }) { Box(side) { RepeatCard(it, view, model) } }
        // What needs a look, kept together.
        val budgets = view.budgets.filter { it.isOver || it.isClose }
        if (view.lateDues.isNotEmpty() || budgets.isNotEmpty() || unclear > 0) {
            item {
                Column(side, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    view.lateDues.forEach { late -> LateRow(late, onClick = { onPerson(late.person.id) }) }
                    budgets.forEach { BudgetWarning(it, onPlan) }
                    if (unclear > 0) ReviewRow(unclear, onUnclear)
                }
            }
        }
        item { Box(side) { SafePanel(view.safe, onPlan) } }
        view.summary?.let { summary -> item(key = summary.id) { SummaryCard(summary, view, model, side) } }
        // Laid out as a sum: what is coming, what is owed, and what is left after both.
        item {
            Panel("Your", side, leaning = "dues") {
                Column {
                    DueLine(
                        "To receive",
                        signed("+", balances.toReceive),
                        if (balances.toReceive.isPositive) Tone.income else Tone.muted,
                        onPeople,
                    )
                    DueLine(
                        "To pay",
                        signed("−", balances.toPay),
                        if (balances.toPay.isPositive) Tone.warning else Tone.muted,
                        onPeople,
                    )
                    AmountLine(
                        "After dues",
                        balances.afterDues.format(),
                        Modifier.lineAbove().padding(top = 12.dp),
                        labelStyle = MaterialTheme.typography.titleMedium,
                        amountStyle = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
        item {
            Column(side) {
                if (view.entries.isEmpty()) {
                    PictureCard(Art.RECEIPT, "No entries yet") {
                        SectionTitle("Record your", leaning = "first payment")
                        Hint("Tap Add after your next payment, or tap the microphone and say it.")
                    }
                    // On a new phone, the old ledger can come back instead.
                    if (view.data.entries.isEmpty()) {
                        PillButton("Restore a backup", onRestore, Modifier.padding(top = 12.dp))
                    }
                    return@Column
                }
                SectionTitle("Recent", Modifier.padding(bottom = 10.dp), leaning = "entries")
                RowsCard {
                    view.entries.take(5).forEachIndexed { index, item ->
                        EntryRow(item, first = index == 0, onClick = { onEntry(item.entry.id) })
                    }
                }
            }
        }
    }
}

/** The number the app is opened for, with the coin from the app's icon, and what is spent of it. */
@Composable
private fun Available(amount: Money, today: Money, month: Money, onReports: () -> Unit) {
    val large = LocalDensity.current.fontScale > 1.3f
    val edge = Tone.outline
    Stamped(fill = Tone.accent, depth = 5.dp, padding = 0.dp, gap = 0.dp) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = "Available now ${amount.format()}, banks, wallets and cash" },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Available now", style = MaterialTheme.typography.titleMedium, color = Tone.onAccent)
                BigAmount(rememberCounted(amount).format(), color = Tone.onAccent)
                Text("Banks, wallets and cash", style = MaterialTheme.typography.bodyMedium, color = Tone.onAccent)
            }
            // Large text needs the room more.
            if (!large) PlayfulCoin(108.dp)
        }
        val strip = Modifier.fillMaxWidth().background(Tone.panel)
            .drawBehind { drawLine(edge, Offset.Zero, Offset(size.width, 0f), 2.dp.toPx()) }
        // What was spent, and the way into the reports about it.
        Column(strip.clickable(onClickLabel = "Open reports", role = Role.Button, onClick = onReports)) {
            if (large) {
                Spent("Spent today", today, Modifier)
                Spent("This month", month, Modifier)
            } else {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    Spent("Spent today", today, Modifier.weight(1f))
                    Box(Modifier.width(2.dp).fillMaxHeight().background(edge))
                    Spent("This month", month, Modifier.weight(1f))
                }
            }
            Row(
                Modifier.fillMaxWidth().lineAbove().heightIn(min = 48.dp).padding(start = 20.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("See reports", style = MaterialTheme.typography.labelLarge, color = Tone.accentText, modifier = Modifier.weight(1f))
                Icon(Icons.Forward, contentDescription = null, tint = Tone.accentText)
            }
        }
    }
}

@Composable
private fun Spent(label: String, amount: Money, modifier: Modifier) {
    // Read together with the rest of the strip, which opens the reports.
    Column(modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
        Hint(label)
        Text(amount.format(), style = MaterialTheme.typography.headlineMedium.asAmount(), color = Tone.text)
    }
}

@Composable
private fun SafePanel(safe: SafeToSpend?, onPlan: () -> Unit) {
    if (safe == null) {
        PictureCard(Art.CALENDAR, "Salary day not set") {
            SectionTitle("Safe", leaning = "to spend")
            Hint("Set your salary day to see what you can spend each day until then.")
            PillButton("Set salary day", onPlan, kind = ButtonKind.ACCENT)
        }
        return
    }
    PictureCard(Art.CALENDAR, "Salary on ${formatDate(safe.payday)}", onClick = onPlan, action = "Open plan") {
        SectionTitle("Safe", leaning = "to spend")
        Text(
            "${safe.perDay.format()} a day",
            style = MaterialTheme.typography.displaySmall.asAmount(),
            color = if (safe.left.isPositive) Tone.text else Tone.danger,
        )
        Hint(
            if (safe.left.isPositive) "Lasts ${dayCount(safe.days)}, until your salary"
            else "What you owe and your coming bills use up everything until then",
        )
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

@Composable
private fun ReviewRow(count: Int, onClick: () -> Unit) = AttentionRow(
    if (count == 1) "1 entry needs review" else "$count entries need review",
    if (count == 1) "Say what this payment was" else "Say what these payments were",
    "Review",
    onClick,
)

/** Something that needs a look. Tapping it goes there. */
@Composable
private fun AttentionRow(title: String, detail: String, action: String, onClick: () -> Unit) {
    Stamped(fill = Tone.warningFill, shape = FieldShape, depth = 3.dp, padding = 0.dp, onClick = onClick, action = action) { Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Tone.warning)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = Tone.warning)
        }
        Icon(Icons.Forward, contentDescription = null, tint = Tone.warning)
    } }
}
