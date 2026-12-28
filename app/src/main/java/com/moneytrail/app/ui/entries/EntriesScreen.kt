package com.moneytrail.app.ui.entries

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.dp
import com.moneytrail.app.ui.EntryKind
import com.moneytrail.app.ui.EntryRow
import com.moneytrail.app.ui.FilterChoice
import com.moneytrail.app.ui.Hint
import com.moneytrail.app.ui.LIST_END
import com.moneytrail.app.ui.LedgerView
import com.moneytrail.app.ui.LedgerViewModel
import com.moneytrail.app.ui.TermButton
import com.moneytrail.app.ui.TermField
import com.moneytrail.app.ui.dayLabel
import com.moneytrail.app.ui.theme.Term

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntriesScreen(view: LedgerView, model: LedgerViewModel, onEntry: (Long) -> Unit) {
    val query = model.query
    val filter = model.filter
    val days = remember(view, query, filter) {
        val words = query.trim()
        view.entries
            .filter { (filter == null || filter in it.kinds) && (words.isEmpty() || it.searchText.contains(words, ignoreCase = true)) }
            .groupBy { it.date }
            .toList()
    }
    val filters = listOf<EntryKind?>(null) + EntryKind.entries

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = LIST_END),
    ) {
        item(key = "search") {
            TermField(
                value = query,
                onValueChange = { model.query = it },
                label = "Search entries",
                placeholder = "search name, note or category",
                prefix = "grep:",
                prefixColor = Term.green,
                showLabel = false,
            )
        }
        item(key = "filters") {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                filters.forEach { kind ->
                    FilterChoice(
                        label = kind?.label ?: "all",
                        selected = kind == filter,
                        onSelect = { model.filter = kind },
                        ink = if (kind == EntryKind.UNCLEAR) Term.amber else Term.muted,
                    )
                }
            }
        }
        if (days.isEmpty()) {
            item(key = "empty") {
                Hint(
                    if (view.entries.isEmpty()) {
                        "no entries yet. use the add button to record the first one."
                    } else {
                        "nothing matches this search and filter."
                    },
                    Modifier.padding(top = 16.dp),
                )
            }
            if (view.entries.isNotEmpty()) {
                item(key = "show-all") {
                    TermButton(
                        label = "show all entries",
                        onClick = {
                            model.query = ""
                            model.filter = null
                        },
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
        days.forEach { (date, dayEntries) ->
            item(key = "day-$date") {
                val day = dayLabel(date, view.today)
                Text(
                    "── $day ──",
                    style = MaterialTheme.typography.labelMedium,
                    color = Term.muted,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                        .clearAndSetSemantics { contentDescription = day; heading() },
                )
            }
            itemsIndexed(dayEntries, key = { _, item -> item.entry.id }) { index, item ->
                EntryRow(item, first = index == 0, onClick = { onEntry(item.entry.id) })
            }
        }
    }
}
