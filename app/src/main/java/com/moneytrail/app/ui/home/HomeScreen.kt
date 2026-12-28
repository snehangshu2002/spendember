package com.moneytrail.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moneytrail.app.core.Money
import com.moneytrail.app.ui.AmountLine
import com.moneytrail.app.ui.BigAmount
import com.moneytrail.app.ui.EntryRow
import com.moneytrail.app.ui.Hint
import com.moneytrail.app.ui.LIST_END
import com.moneytrail.app.ui.LedgerView
import com.moneytrail.app.ui.ScreenTitle
import com.moneytrail.app.ui.SectionTitle
import com.moneytrail.app.ui.theme.LocalKhataColors

@Composable
fun HomeScreen(
    view: LedgerView,
    onEntry: (Long) -> Unit,
    onPeople: () -> Unit,
    onUnclear: () -> Unit,
    onAddAccount: () -> Unit,
) {
    val balances = view.balances
    val unclear = balances.unclear.size
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = LIST_END),
    ) {
        item { ScreenTitle("MoneyTrail") }
        if (view.accounts.isEmpty()) {
            item {
                Column(Modifier.padding(bottom = 16.dp)) {
                    Text("Add your bank account and your cash to see what you have.")
                    Button(onClick = onAddAccount, modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) {
                        Text("Add account")
                    }
                }
            }
        }
        item { Cover(balances.availableNow) }
        // Laid out as a sum: in hand, plus what is coming, minus what is owed.
        item {
            Column(Modifier.padding(top = 8.dp)) {
                AmountLine(
                    "To receive",
                    "+" + balances.toReceive.format(),
                    Modifier.clickable(onClickLabel = "Open people", onClick = onPeople),
                )
                AmountLine(
                    "To pay",
                    "−" + balances.toPay.format(),
                    Modifier.clickable(onClickLabel = "Open people", onClick = onPeople),
                )
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.onSurface)
                AmountLine("After dues", balances.afterDues.format(), style = MaterialTheme.typography.titleLarge)
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.onSurface)
                HorizontalDivider(Modifier.padding(top = 3.dp), color = MaterialTheme.colorScheme.onSurface)
            }
        }
        item { SectionTitle("Spending") }
        item {
            Column {
                AmountLine("Spent today", view.spentToday.format())
                HorizontalDivider()
                AmountLine("Spent this month", view.spentThisMonth.format())
                HorizontalDivider()
            }
        }
        if (unclear > 0) {
            item {
                OutlinedButton(
                    onClick = onUnclear,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 48.dp),
                ) {
                    Text(if (unclear == 1) "? 1 unclear entry. Review" else "? $unclear unclear entries. Review")
                }
            }
        }
        item { SectionTitle("Recent entries") }
        if (view.entries.isEmpty()) {
            item { Hint("Nothing recorded yet. Tap Add entry after your next payment.") }
        }
        items(view.entries.take(5), key = { it.entry.id }) { item ->
            EntryRow(item, onClick = { onEntry(item.entry.id) })
        }
    }
}

/** The cloth cover of a khata, with its stitched spine, holding the one number that matters. */
@Composable
private fun Cover(availableNow: Money) {
    val colors = LocalKhataColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .background(
                colors.cover,
                RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 20.dp, bottomEnd = 20.dp),
            )
            .drawBehind {
                val x = 14.dp.toPx()
                drawLine(
                    color = colors.thread,
                    start = Offset(x, 10.dp.toPx()),
                    end = Offset(x, size.height - 10.dp.toPx()),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx())),
                )
            }
            .semantics(mergeDescendants = true) {}
            .padding(start = 32.dp, end = 20.dp, top = 20.dp, bottom = 20.dp),
    ) {
        Text("Available now", style = MaterialTheme.typography.titleMedium, color = colors.onCover)
        BigAmount(availableNow, colors.onCover, Modifier.padding(vertical = 4.dp))
        Text("In banks, wallets and cash", style = MaterialTheme.typography.bodyMedium, color = colors.onCover)
    }
}
