package com.spendember.app.ui.entries

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.spendember.app.ui.Art
import com.spendember.app.ui.CARD_GAP
import com.spendember.app.ui.EntryKind
import com.spendember.app.ui.EntryRow
import com.spendember.app.ui.FilterChoice
import com.spendember.app.ui.Hint
import com.spendember.app.ui.InputField
import com.spendember.app.ui.LIST_END
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.LedgerViewModel
import com.spendember.app.ui.PART_GAP
import com.spendember.app.ui.PictureCard
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.RowsCard
import com.spendember.app.ui.SIDE
import com.spendember.app.ui.SectionTitle
import com.spendember.app.ui.arrive
import com.spendember.app.ui.dayLabel
import com.spendember.app.ui.rememberArrival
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
    val clock = rememberArrival()
    val filters = listOf<EntryKind?>(null) + EntryKind.entries

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 12.dp, bottom = LIST_END),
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
                        ink = if (kind == EntryKind.UNCLEAR) Tone.info else Tone.muted,
                    )
                }
            }
        }
        if (days.isEmpty()) {
            item(key = "empty") {
                if (view.entries.isEmpty()) {
                    PictureCard(Art.RECEIPT, Modifier.padding(top = 20.dp)) {
                        SectionTitle("Record your first payment")
                        Hint("Tap Add, or tap the microphone and say it.")
                    }
                } else {
                    Hint("Nothing matches this search and filter.", Modifier.padding(top = 16.dp))
                }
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
        days.forEachIndexed { index, (date, dayEntries) ->
            item(key = "day-$date") {
                Text(
                    dayLabel(date, view.today),
                    style = MaterialTheme.typography.titleSmall,
                    color = Tone.heading,
                    modifier = Modifier.arrive(clock, 1 + index).padding(top = PART_GAP, bottom = CARD_GAP).semantics { heading() },
                )
            }
            item(key = "entries-$date") {
                RowsCard(Modifier.arrive(clock, 1 + index)) {
                    dayEntries.forEachIndexed { row, item -> EntryRow(item, first = row == 0, onClick = { onEntry(item.entry.id) }) }
                }
            }
        }
    }
}
