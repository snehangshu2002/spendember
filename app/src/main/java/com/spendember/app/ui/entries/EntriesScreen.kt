package com.spendember.app.ui.entries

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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.spendember.app.ui.EntryKind
import com.spendember.app.ui.EntryRow
import com.spendember.app.ui.FilterChoice
import com.spendember.app.ui.Hint
import com.spendember.app.ui.InputField
import com.spendember.app.ui.LIST_END
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.LedgerViewModel
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.dayLabel
import com.spendember.app.ui.theme.Tone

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
            InputField(
                value = query,
                onValueChange = { model.query = it },
                label = "Search entries",
                placeholder = "Search name, note or category",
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
                        label = kind?.label ?: "All",
                        selected = kind == filter,
                        onSelect = { model.filter = kind },
                        ink = if (kind == EntryKind.UNCLEAR) Tone.warning else Tone.muted,
                    )
                }
            }
        }
        if (days.isEmpty()) {
            item(key = "empty") {
                Hint(
                    if (view.entries.isEmpty()) {
                        "No entries yet. Use the add button to record the first one."
                    } else {
                        "Nothing matches this search and filter."
                    },
                    Modifier.padding(top = 16.dp),
                )
            }
            if (view.entries.isNotEmpty()) {
                item(key = "show-all") {
                    PillButton(
                        label = "Show all entries",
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
                Text(
                    dayLabel(date, view.today),
                    style = MaterialTheme.typography.labelMedium,
                    color = Tone.muted,
                    modifier = Modifier.padding(top = 20.dp, bottom = 8.dp).semantics { heading() },
                )
            }
            itemsIndexed(dayEntries, key = { _, item -> item.entry.id }) { index, item ->
                EntryRow(item, first = index == 0, onClick = { onEntry(item.entry.id) })
            }
        }
    }
}
