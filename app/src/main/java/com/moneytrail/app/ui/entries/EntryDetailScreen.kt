package com.moneytrail.app.ui.entries

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.moneytrail.app.ledger.Split
import com.moneytrail.app.ledger.SplitType
import com.moneytrail.app.ui.AmountLine
import com.moneytrail.app.ui.BigAmount
import com.moneytrail.app.ui.ButtonKind
import com.moneytrail.app.ui.EntryKind
import com.moneytrail.app.ui.ErrorText
import com.moneytrail.app.ui.Hint
import com.moneytrail.app.ui.LedgerView
import com.moneytrail.app.ui.Panel
import com.moneytrail.app.ui.TaskScreen
import com.moneytrail.app.ui.TermButton
import com.moneytrail.app.ui.TermDivider
import com.moneytrail.app.ui.formatDateTime
import com.moneytrail.app.ui.signOf
import com.moneytrail.app.ui.theme.Term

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
    TaskScreen("entry details", onBack) {
        Panel(item.title) {
            // The detail line starts with the kind of entry.
            Text(item.detail.substringBefore(","), style = MaterialTheme.typography.bodyMedium, color = Term.muted)
            BigAmount(
                sign + entry.amount.format(),
                color = when {
                    item.kind == EntryKind.UNCLEAR -> Term.amber
                    sign == "+" -> Term.green
                    transfer -> Term.muted
                    else -> Term.text
                },
                textAlign = TextAlign.End,
            )
            TermDivider()
            when {
                // Both accounts of a transfer are in its title.
                item.partnerId != null -> DetailLine("account", item.title)
                entry.accountId == null -> DetailLine("paid by", item.accountName.removePrefix("paid by "))
                else -> DetailLine("account", item.accountName)
            }
            DetailLine("date", formatDateTime(entry.occurredAt, view.zone))
            val categories = item.splits
                .mapNotNull { split -> view.categories.firstOrNull { it.id == split.categoryId }?.name }
                .distinct()
            if (categories.isNotEmpty()) DetailLine("category", categories.joinToString())
            // With parts, each person is named in the parts panel.
            only?.personId?.let { view.person(it)?.person?.name }?.let { DetailLine("person", it) }
            entry.payee?.takeIf { it.isNotBlank() && it != item.title }?.let { DetailLine("payee", it) }
            entry.referenceNo?.let { DetailLine("reference", it) }
            entry.note?.let { DetailLine("note", it) }
            only?.note?.takeIf { it != entry.note }?.let { DetailLine("note", it) }
        }

        if (!transfer && item.splits.size > 1) {
            Panel("parts") {
                item.splits.forEachIndexed { index, split ->
                    if (index > 0) TermDivider()
                    Row(Modifier.padding(vertical = 4.dp)) {
                        Text(
                            if (index == item.splits.lastIndex) "└─ " else "├─ ",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Term.muted,
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                        AmountLine(
                            partLabel(view, split),
                            split.amount.format(),
                            modifier = Modifier.weight(1f),
                            amountStyle = MaterialTheme.typography.bodyMedium,
                            amountColor = if (split.type == SplitType.LENT) Term.amber else Term.text,
                        )
                    }
                }
            }
        }

        ErrorText(error)
        if (transfer) Hint("to change a transfer, delete it and add it again.")
        val edit: @Composable (Modifier) -> Unit = { modifier ->
            TermButton("edit", { onEdit(entry.id) }, modifier)
        }
        val delete: @Composable (Modifier) -> Unit = { modifier ->
            TermButton(
                if (deleting) "deleting" else "delete",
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
            color = Term.muted,
            modifier = Modifier.padding(end = 16.dp),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
    }
}

private fun partLabel(view: LedgerView, split: Split): String {
    val person = split.personId?.let { view.person(it)?.person?.name }
    val category = view.categories.firstOrNull { it.id == split.categoryId }?.name
    val what = when (split.type) {
        SplitType.EXPENSE -> "spending"
        SplitType.TRANSFER -> "transfer"
        SplitType.LENT -> "lent"
        SplitType.BORROWED -> "borrowed"
        SplitType.REPAYMENT -> "paid back"
        SplitType.INCOME -> "received"
        SplitType.UNCLEAR -> "unclear"
    }
    return listOfNotNull(listOfNotNull(what, person).joinToString(" "), category, split.note).joinToString(", ")
}
