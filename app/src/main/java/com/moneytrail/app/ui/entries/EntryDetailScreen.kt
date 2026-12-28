package com.moneytrail.app.ui.entries

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.moneytrail.app.ledger.Split
import com.moneytrail.app.ledger.SplitType
import com.moneytrail.app.ui.AmountLine
import com.moneytrail.app.ui.BigAmount
import com.moneytrail.app.ui.EntryKind
import com.moneytrail.app.ui.ErrorText
import com.moneytrail.app.ui.Hint
import com.moneytrail.app.ui.LedgerView
import com.moneytrail.app.ui.ScreenTitle
import com.moneytrail.app.ui.SectionTitle
import com.moneytrail.app.ui.categoryLabel
import com.moneytrail.app.ui.formatDateTime

@Composable
fun EntryDetailScreen(
    view: LedgerView,
    entryId: Long,
    error: String?,
    deleting: Boolean,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: (Long) -> Unit,
) {
    val item = view.entry(entryId)
    if (item == null) {
        // Deleted, so there is nothing left to show.
        LaunchedEffect(entryId) { onBack() }
        return
    }
    val entry = item.entry
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenTitle("Entry", onBack = onBack)
        Text(item.title, style = MaterialTheme.typography.titleLarge)
        BigAmount(entry.amount, MaterialTheme.colorScheme.onSurface, Modifier.padding(vertical = 8.dp))
        Text(item.detail, style = MaterialTheme.typography.bodyLarge)
        Hint(formatDateTime(entry.occurredAt, view.zone))
        entry.payee?.let { Hint("Payee: $it") }
        entry.referenceNo?.let { Hint("Reference: $it") }
        entry.note?.let { Text(it, modifier = Modifier.padding(top = 8.dp)) }

        if (item.kind != EntryKind.TRANSFER) {
            SectionTitle(if (item.splits.size > 1) "Parts" else "Counted as")
            item.splits.forEach { split ->
                AmountLine(partLabel(view, split), split.amount.format())
                HorizontalDivider()
            }
        }

        ErrorText(error)
        if (item.kind == EntryKind.TRANSFER) {
            Hint("To change a transfer, delete it and add it again.")
        } else {
            Button(
                onClick = { onEdit(entry.id) },
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 48.dp),
            ) { Text("Edit") }
        }
        OutlinedButton(
            onClick = { onDelete(entry.id) },
            enabled = !deleting,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp).heightIn(min = 48.dp),
        ) { Text(if (deleting) "Deleting" else "Delete") }
    }
}

private fun partLabel(view: LedgerView, split: Split): String {
    val person = split.personId?.let { view.person(it)?.person?.name }
    val category = view.categories.firstOrNull { it.id == split.categoryId }?.let { categoryLabel(it) }
    val what = when (split.type) {
        SplitType.EXPENSE -> "Spending"
        SplitType.TRANSFER -> "Transfer"
        SplitType.LENT -> "Lent"
        SplitType.BORROWED -> "Borrowed"
        SplitType.REPAYMENT -> "Paid back"
        SplitType.INCOME -> "Received"
        SplitType.UNCLEAR -> "Unclear"
    }
    return listOfNotNull(what, person, category, split.note).joinToString(", ")
}
