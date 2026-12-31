package com.spendember.app.ui.entries

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spendember.app.ledger.Split
import com.spendember.app.ledger.SplitType
import com.spendember.app.ui.AmountLine
import com.spendember.app.ui.BigAmount
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.EntryKind
import com.spendember.app.ui.EntryMark
import com.spendember.app.ui.ErrorText
import com.spendember.app.ui.Hint
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.Panel
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.Slab
import com.spendember.app.ui.TaskScreen
import com.spendember.app.ui.emberGlow
import com.spendember.app.ui.formatDateTime
import com.spendember.app.ui.signOf
import com.spendember.app.ui.theme.Tone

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
    val transfer = item.kind == EntryKind.TRANSFER
    val only = item.splits.singleOrNull()
    val sign = signOf(item)
    TaskScreen("Entry details", onBack) {
        Column(
            Modifier.fillMaxWidth().emberGlow(Offset(0.5f, 0.55f), reach = 0.36f).padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            EntryMark(item)
            Text(
                item.title,
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp).semantics { heading() },
            )
            BigAmount(
                sign + entry.amount.format(),
                color = when {
                    item.kind == EntryKind.UNCLEAR -> Tone.warning
                    sign == "+" -> Tone.income
                    transfer -> Tone.muted
                    else -> Tone.text
                },
                textAlign = TextAlign.Center,
                size = 52.sp,
            )
            // The detail line starts with the kind of entry.
            Text(item.detail.substringBefore(","), style = MaterialTheme.typography.bodyLarge, color = Tone.muted)
        }
        Slab(gap = 14.dp) {
            when {
                // Both accounts of a transfer are in its title.
                item.partnerId != null -> DetailLine("Account", item.title)
                entry.accountId == null -> DetailLine("Paid by", item.accountName.removePrefix("paid by "))
                else -> DetailLine("Account", item.accountName)
            }
            DetailLine("Date", formatDateTime(entry.occurredAt, view.zone))
            val categories = item.splits
                .mapNotNull { split -> view.categories.firstOrNull { it.id == split.categoryId }?.name }
                .distinct()
            if (categories.isNotEmpty()) DetailLine("Category", categories.joinToString())
            // With parts, each person is named in the parts panel.
            only?.personId?.let { view.person(it)?.person?.name }?.let { DetailLine("Person", it) }
            entry.payee?.takeIf { it.isNotBlank() && it != item.title }?.let { DetailLine("Payee", it) }
            entry.referenceNo?.let { DetailLine("Reference", it) }
            entry.note?.let { DetailLine("Note", it) }
            only?.note?.takeIf { it != entry.note }?.let { DetailLine("Note", it) }
        }

        if (!transfer && item.splits.size > 1) {
            Panel("Parts") {
                item.splits.forEach { split ->
                    AmountLine(
                        partLabel(view, split),
                        split.amount.format(),
                        amountColor = if (split.type == SplitType.LENT) Tone.warning else Tone.text,
                    )
                }
            }
        }

        ErrorText(error)
        if (transfer) Hint("To change a transfer, delete it and add it again.")
        val edit: @Composable (Modifier) -> Unit = { modifier ->
            PillButton("Edit", { onEdit(entry.id) }, modifier)
        }
        val delete: @Composable (Modifier) -> Unit = { modifier ->
            PillButton(
                if (deleting) "Deleting" else "Delete",
                { onDelete(entry.id) },
                modifier,
                kind = ButtonKind.DANGER,
                enabled = !deleting,
            )
        }
        if (transfer || LocalDensity.current.fontScale > 1.3f) {
            if (!transfer) edit(Modifier.fillMaxWidth())
            delete(Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                edit(Modifier.weight(1f))
                delete(Modifier.weight(1f))
            }
        }
    }
}

/** A muted label with plain text, which moves to its own line when the two do not fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailLine(label: String, value: String) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = Tone.muted,
            modifier = Modifier.padding(end = 16.dp),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
    }
}

private fun partLabel(view: LedgerView, split: Split): String {
    val person = split.personId?.let { view.person(it)?.person?.name }
    val category = view.categories.firstOrNull { it.id == split.categoryId }?.name
    val what = when (split.type) {
        SplitType.EXPENSE -> "Spending"
        SplitType.TRANSFER -> "Transfer"
        SplitType.LENT -> "Lent"
        SplitType.BORROWED -> "Borrowed"
        SplitType.REPAYMENT -> "Paid back"
        SplitType.INCOME -> "Received"
        SplitType.UNCLEAR -> "Unclear"
    }
    return listOfNotNull(listOfNotNull(what, person).joinToString(" "), category, split.note).joinToString(", ")
}
