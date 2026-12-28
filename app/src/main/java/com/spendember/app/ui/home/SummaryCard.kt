package com.spendember.app.ui.home

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.spendember.app.ledger.Summary
import com.spendember.app.ui.AmountLine
import com.spendember.app.ui.Hint
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.LedgerViewModel
import com.spendember.app.ui.Panel
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.theme.Tone

/** The last finished week or month. The figures are the app's own; the chosen model may put them into words. */
@Composable
internal fun SummaryCard(summary: Summary, view: LedgerView, model: LedgerViewModel, modifier: Modifier) {
    LaunchedEffect(summary.id) { model.writeSummary(summary) }
    val written = view.data.summaries.text?.takeIf { view.data.summaries.writtenFor == summary.id }
    val month = summary.id.startsWith("month")
    Panel(if (month) summary.title else "Last", modifier, leaning = if (month) "in short" else "week") {
        AmountLine(
            "You spent", summary.spent.format(),
            labelStyle = MaterialTheme.typography.titleMedium, amountStyle = MaterialTheme.typography.headlineMedium,
        )
        if (summary.spentBefore.isPositive) {
            AmountLine(if (month) "The month before" else "The week before", summary.spentBefore.format(), labelColor = Tone.muted)
        }
        summary.top.forEach { (name, amount) -> AmountLine(name, amount.format()) }
        // The first fact and the top categories are already in the lines above.
        val text = written ?: summary.facts.drop(1).filterNot { it.startsWith("Most went to") }.joinToString(" ")
        if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.bodyLarge)
        summary.tip?.let { Hint("Tip: $it") }
        if (written != null) Hint("Written by your AI model from figures the app counted.")
        PillButton("Got it", { model.closeSummary(summary.id) }, Modifier.fillMaxWidth(), description = "Close this summary")
    }
}
