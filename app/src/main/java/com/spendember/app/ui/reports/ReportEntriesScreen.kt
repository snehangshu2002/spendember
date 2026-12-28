package com.spendember.app.ui.reports

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.spendember.app.core.total
import com.spendember.app.ledger.Direction
import com.spendember.app.ledger.PeriodKind
import com.spendember.app.ledger.entriesBehind
import com.spendember.app.ledger.periodStarting
import com.spendember.app.ledger.unclearBehind
import com.spendember.app.report.periodTitle
import com.spendember.app.ui.AmountLine
import com.spendember.app.ui.Hint
import com.spendember.app.ui.LIST_END
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.ListRow
import com.spendember.app.ui.RowsCard
import com.spendember.app.ui.SIDE
import com.spendember.app.ui.TaskHeader
import com.spendember.app.ui.dayLabel
import com.spendember.app.ui.theme.Tone
import java.time.YearMonth

/** The entries behind one figure of a report, each with only the part that is in the figure. */
@Composable
fun ReportEntriesScreen(
    view: LedgerView,
    kind: PeriodKind,
    start: YearMonth,
    line: String,
    onEntry: (Long) -> Unit,
    onClose: () -> Unit,
) {
    val unclear = line == UNCLEAR_LINE
    val categoryId = line.toLongOrNull()
    val period = periodStarting(start, kind, view.data.salaryDay)
    val behind = remember(view, period, line) {
        if (unclear) unclearBehind(view.balances, period, view.zone)
        else entriesBehind(view.balances, period, view.zone, categoryId)
    }
    val days = behind.mapNotNull { part -> view.entry(part.entry.id)?.let { it to part.amount } }
        .groupBy { it.first.date }.toList()
    val title = when {
        unclear -> "Unclear"
        categoryId == null -> "No category"
        else -> view.categories.firstOrNull { it.id == categoryId }?.name ?: "Category"
    }

    Column(Modifier.fillMaxSize()) {
        TaskHeader(title, onClose)
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 12.dp, bottom = LIST_END),
        ) {
            item(key = "total") {
                Column {
                    Hint(periodTitle(period))
                    // Money out and money in are not added together.
                    if (unclear) {
                        Direction.entries.forEach { way ->
                            val amounts = behind.filter { it.entry.direction == way }.map { it.amount }
                            if (amounts.isNotEmpty()) {
                                AmountLine(if (way == Direction.OUT) "Money out" else "Money in", amounts.total().format())
                            }
                        }
                    } else {
                        AmountLine("Counted as spending", behind.map { it.amount }.total().format())
                    }
                    if (behind.isEmpty()) Hint("No entries here.", Modifier.padding(top = 16.dp))
                }
            }
            days.forEach { (date, entries) ->
                item(key = "day-$date") {
                    Text(
                        dayLabel(date, view.today),
                        style = MaterialTheme.typography.titleSmall,
                        color = Tone.muted,
                        modifier = Modifier.padding(top = 24.dp, bottom = 10.dp).semantics { heading() },
                    )
                }
                item(key = "entries-$date") {
                    RowsCard {
                        entries.forEachIndexed { index, (item, amount) ->
                            val sign = if (!unclear) "" else if (item.entry.direction == Direction.IN) "+" else "−"
                            val whole = item.entry.amount
                            val partOf = if (amount == whole || amount == -whole) "" else ", part of ${whole.format()}"
                            ListRow(
                                title = item.title,
                                detail = item.detail + partOf,
                                amount = sign + amount.format(),
                                first = index == 0,
                                onClick = { onEntry(item.entry.id) },
                                amountColor = if (unclear) Tone.warning else Tone.text,
                            )
                        }
                    }
                }
            }
        }
    }
}
