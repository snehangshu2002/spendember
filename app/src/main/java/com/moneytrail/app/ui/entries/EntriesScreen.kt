package com.moneytrail.app.ui.entries

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moneytrail.app.ui.ChoiceRow
import com.moneytrail.app.ui.EntryKind
import com.moneytrail.app.ui.EntryRow
import com.moneytrail.app.ui.Hint
import com.moneytrail.app.ui.LIST_END
import com.moneytrail.app.ui.LedgerView
import com.moneytrail.app.ui.LedgerViewModel
import com.moneytrail.app.ui.ScreenTitle
import com.moneytrail.app.ui.dayLabel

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
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = LIST_END),
    ) {
        item { ScreenTitle("Entries") }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { model.query = it },
                label = { Text("Search payee, note, person or category") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            ChoiceRow(
                options = filters,
                selected = filter,
                label = { it?.label ?: "All" },
                onSelect = { model.filter = it },
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (days.isEmpty()) {
            item {
                if (view.entries.isEmpty()) {
                    Hint("No entries yet. Tap Add entry to record the first one.")
                } else {
                    Hint("Nothing matches this search and filter.")
                }
            }
            if (view.entries.isNotEmpty()) {
                item {
                    OutlinedButton(
                        onClick = {
                            model.query = ""
                            model.filter = null
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Show all entries") }
                }
            }
        }
        days.forEach { (date, dayEntries) ->
            item(key = "day-$date") {
                Text(
                    dayLabel(date, view.today),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 20.dp, bottom = 4.dp).semantics { heading() },
                )
            }
            items(dayEntries, key = { it.entry.id }) { item ->
                EntryRow(item, onClick = { onEntry(item.entry.id) })
            }
        }
    }
}
