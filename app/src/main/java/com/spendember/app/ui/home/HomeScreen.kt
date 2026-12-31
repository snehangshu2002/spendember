package com.spendember.app.ui.home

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
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spendember.app.backup.BackupController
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
import com.spendember.app.ui.CardFan
import com.spendember.app.ui.ChoiceRow
import com.spendember.app.ui.EntryRow
import com.spendember.app.ui.Hint
import com.spendember.app.ui.Icons
import com.spendember.app.ui.LIST_END
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.LedgerViewModel
import com.spendember.app.ui.ListRow
import com.spendember.app.ui.PART_GAP
import com.spendember.app.ui.Panel
import com.spendember.app.ui.PictureCard
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.PlayfulCoin
import com.spendember.app.ui.RowMark
import com.spendember.app.ui.RowsCard
import com.spendember.app.ui.SIDE
import com.spendember.app.ui.SafeGauge
import com.spendember.app.ui.SectionTitle
import com.spendember.app.ui.Slab
import com.spendember.app.ui.accountKindLabel
import com.spendember.app.ui.backup.BackupDueCard
import com.spendember.app.ui.backup.RestoredCard
import com.spendember.app.ui.dayCount
import com.spendember.app.ui.emberGlow
import com.spendember.app.ui.formatDate
import com.spendember.app.ui.lineAbove
import com.spendember.app.ui.rememberCounted
import com.spendember.app.ui.signed
import com.spendember.app.ui.theme.PillShape
import com.spendember.app.ui.theme.Tone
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
    onAccounts: () -> Unit,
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
        item { Available(view, onReports, onAccounts) }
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
                RowsCard(side) {
                    view.lateDues.forEachIndexed { index, late -> LateRow(late, first = index == 0, onClick = { onPerson(late.person.id) }) }
                    budgets.forEachIndexed { index, budget ->
                        BudgetWarning(budget, first = index == 0 && view.lateDues.isEmpty(), onPlan)
                    }
                    if (unclear > 0) ReviewRow(unclear, first = view.lateDues.isEmpty() && budgets.isEmpty(), onUnclear)
                }
            }
        }
        item { Box(side) { SafePanel(view.safe, onPlan) } }
        view.summary?.let { summary -> item(key = summary.id) { SummaryCard(summary, view, model, side) } }
        // Laid out as a sum: what is coming, what is owed, and what is left after both.
        item {
            Panel("Your dues", side) {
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
                    PictureCard(Art.RECEIPT) {
                        SectionTitle("Record your first payment")
                        Hint("Tap Add after your next payment, or tap the microphone and say it.")
                    }
                    // On a new phone, the old ledger can come back instead.
                    if (view.data.entries.isEmpty()) {
                        PillButton("Restore a backup", onRestore, Modifier.padding(top = 12.dp))
                    }
                    return@Column
                }
                SectionTitle("Recent entries", Modifier.padding(bottom = 10.dp))
                RowsCard {
                    view.entries.take(5).forEachIndexed { index, item ->
                        EntryRow(item, first = index == 0, onClick = { onEntry(item.entry.id) })
                    }
                }
            }
        }
    }
}

/** The number the app is opened for, what is spent of it, and the accounts it lies in. */
@Composable
private fun Available(view: LedgerView, onReports: () -> Unit, onAccounts: () -> Unit) {
    val amount = view.balances.availableNow
    val large = LocalDensity.current.fontScale > 1.3f
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.padding(horizontal = SIDE).padding(top = 14.dp)
                .clearAndSetSemantics { contentDescription = "Available now ${amount.format()}, banks, wallets and cash" },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Available now", style = MaterialTheme.typography.bodyLarge, color = Tone.muted)
            BigAmount(rememberCounted(amount).format(), textAlign = TextAlign.Center, size = 56.sp)
        }
        // What was spent, and the way into the reports about it.
        Row(
            Modifier.padding(horizontal = SIDE).clip(PillShape)
                .clickable(onClickLabel = "Open reports", role = Role.Button, onClick = onReports)
                .heightIn(min = 48.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                "${view.spentToday.format()} spent today, ${view.spentThisMonth.format()} this month",
                Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = Tone.accentText,
                textAlign = TextAlign.Center,
            )
            Icon(Icons.Forward, contentDescription = null, Modifier.size(18.dp), tint = Tone.accentText)
        }
        when {
            view.accounts.isEmpty() -> Box(
                Modifier.fillMaxWidth().emberGlow(reach = 0.6f).padding(vertical = 28.dp),
                contentAlignment = Alignment.Center,
            ) { PlayfulCoin(148.dp) }
            // Large text needs the whole width.
            large -> RowsCard(Modifier.padding(horizontal = SIDE).padding(top = 12.dp)) {
                view.accounts.forEachIndexed { index, item ->
                    ListRow(
                        item.account.name, accountKindLabel(item.account.kind), item.balance.format(),
                        first = index == 0, onClick = onAccounts,
                    )
                }
            }
            else -> CardFan(view.accounts, onAccounts)
        }
    }
}

@Composable
private fun SafePanel(safe: SafeToSpend?, onPlan: () -> Unit) {
    if (safe == null) {
        PictureCard(Art.CALENDAR) {
            SectionTitle("Safe to spend")
            Hint("Set your salary day to see what you can spend each day until then.")
            PillButton("Set salary day", onPlan, kind = ButtonKind.ACCENT)
        }
        return
    }
    Slab(onClick = onPlan, action = "Open plan") {
        SectionTitle("Safe to spend")
        SafeGauge(safe)
        Hint(
            if (safe.left.isPositive) "Lasts ${dayCount(safe.days)}, until your salary on ${formatDate(safe.payday)}. " +
                "${safe.left.format()} is left after dues and repeating payments."
            else "What you owe and your coming bills use up everything until ${formatDate(safe.payday)}",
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
private fun LateRow(late: DueStatus, first: Boolean, onClick: () -> Unit) {
    val name = late.person.name
    val amount = late.remaining.format()
    AttentionRow(
        if (late.due.direction == DueDirection.TO_RECEIVE) "$name is late with $amount" else "You are late with $amount for $name",
        "Expected by ${late.due.expectedOn?.let { formatDate(it) }}",
        "Open $name",
        Icons.People,
        first,
        onClick,
    )
}

@Composable
private fun BudgetWarning(budget: BudgetStatus, first: Boolean, onClick: () -> Unit) {
    val name = budget.category.name
    AttentionRow(
        if (budget.isOver) "$name is over budget" else "$name budget is almost used",
        if (budget.isOver) "${(-budget.left).format()} more than ${budget.limit.format()} this month"
        else "${budget.left.format()} left of ${budget.limit.format()} this month",
        "Open plan",
        Icons.Reports,
        first,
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
private fun ReviewRow(count: Int, first: Boolean, onClick: () -> Unit) = AttentionRow(
    if (count == 1) "1 entry needs review" else "$count entries need review",
    if (count == 1) "Say what this payment was" else "Say what these payments were",
    "Review",
    Icons.Unclear,
    first,
    onClick,
)

/** Something that needs a look. Tapping it goes there. */
@Composable
private fun AttentionRow(title: String, detail: String, action: String, icon: ImageVector, first: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().lineAbove(!first).clickable(onClickLabel = action, role = Role.Button, onClick = onClick)
            .heightIn(min = 72.dp).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RowMark(Tone.warning, Tone.warningFill, icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Tone.text)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = Tone.warning)
        }
        Icon(Icons.Forward, contentDescription = null, Modifier.size(20.dp), tint = Tone.muted)
    }
}
