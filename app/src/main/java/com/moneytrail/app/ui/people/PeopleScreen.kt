package com.moneytrail.app.ui.people

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.moneytrail.app.ui.AmountLine
import com.moneytrail.app.ui.Hint
import com.moneytrail.app.ui.LIST_END
import com.moneytrail.app.ui.LedgerView
import com.moneytrail.app.ui.PersonItem
import com.moneytrail.app.ui.ScreenTitle
import com.moneytrail.app.ui.SectionTitle
import com.moneytrail.app.ui.formatDate
import com.moneytrail.app.ui.theme.asAmount

@Composable
fun PeopleScreen(view: LedgerView, onPerson: (Long) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = LIST_END),
    ) {
        item { ScreenTitle("People") }
        if (view.people.isEmpty()) {
            item { Hint("Nobody yet. A person appears here when you add money lent, borrowed or shared.") }
        }
        items(view.people, key = { it.person.id }) { item ->
            PersonRow(item, onClick = { onPerson(item.person.id) })
        }
    }
}

@Composable
private fun PersonRow(item: PersonItem, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Open history", onClick = onClick)) {
        Column(Modifier.heightIn(min = 56.dp).padding(vertical = 10.dp)) {
            Text(item.person.name, style = MaterialTheme.typography.titleMedium)
            val status = buildList {
                if (item.toReceive.isPositive) add("Owes you ${item.toReceive.format()}")
                if (item.toPay.isPositive) add("You owe ${item.toPay.format()}")
            }.ifEmpty { listOf("Nothing due") }
            status.forEach { Text(it, style = MaterialTheme.typography.bodyLarge.asAmount()) }
        }
        HorizontalDivider()
    }
}

@Composable
fun PersonScreen(
    view: LedgerView,
    personId: Long,
    onBack: () -> Unit,
    onEntry: (Long) -> Unit,
    /** "in" when they pay me back, "out" when I pay them back. */
    onPaidBack: (String) -> Unit,
) {
    val found = view.person(personId)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
    ) {
        item { ScreenTitle(found?.person?.name ?: "Person", onBack = onBack) }
        if (found == null) {
            item { Hint("That person was not found.") }
            return@LazyColumn
        }
        item {
            Column {
                AmountLine("To receive", found.toReceive.format())
                HorizontalDivider()
                AmountLine("To pay", found.toPay.format())
                HorizontalDivider()
                if (found.toReceive.isPositive) {
                    Button(
                        onClick = { onPaidBack("in") },
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 48.dp),
                    ) { Text("Mark paid back to you") }
                }
                if (found.toPay.isPositive) {
                    Button(
                        onClick = { onPaidBack("out") },
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 48.dp),
                    ) { Text("Mark that you paid back") }
                }
            }
        }
        item { SectionTitle("History") }
        if (found.history.isEmpty()) {
            item { Hint("No entries with this person.") }
        }
        items(found.history, key = { it.splitId }) { event ->
            Column(Modifier.clickable(onClickLabel = "Open entry") { onEntry(event.entryId) }) {
                AmountLine(event.text, event.amount.format())
                val date = formatDate(event.at.atZone(view.zone).toLocalDate())
                Hint(event.stillDue?.let { "$date, ${it.format()} still due" } ?: date)
                HorizontalDivider()
            }
        }
    }
}
