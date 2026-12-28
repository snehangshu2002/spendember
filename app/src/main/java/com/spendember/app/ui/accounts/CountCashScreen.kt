package com.spendember.app.ui.accounts

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.spendember.app.core.Money
import com.spendember.app.ui.AmountField
import com.spendember.app.ui.AmountLine
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.ErrorText
import com.spendember.app.ui.Hint
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.Panel
import com.spendember.app.ui.TaskScreen
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.theme.Tone

@Composable
fun CountCashScreen(model: CountCashViewModel, view: LedgerView, accountId: Long, onClose: () -> Unit) {
    val item = view.accounts.firstOrNull { it.account.id == accountId }
    if (item == null) {
        TaskScreen("Count cash", onClose) { Hint("That account was not found.") }
        return
    }
    val result = model.result
    TaskScreen(
        title = "Count cash",
        onBack = onClose,
        footer = {
            if (result != null) {
                PillButton("Done", onClose, Modifier.fillMaxWidth(), kind = ButtonKind.PRIMARY)
            } else {
                ErrorText(model.error)
                PillButton(
                    if (model.saving) "Saving" else "Save count",
                    { model.save(accountId) },
                    Modifier.fillMaxWidth(),
                    kind = ButtonKind.PRIMARY,
                    enabled = !model.saving,
                )
            }
        },
    ) {
        if (result != null) {
            ResultPanel(result, warning = false)
        } else {
            Panel("Expected") {
                AmountLine(
                    "In ${item.account.name}",
                    item.balance.format(),
                    amountStyle = MaterialTheme.typography.headlineLarge,
                    labelColor = Tone.muted,
                )
            }
            AmountField(model.amount, model::type, "Actually in wallet", large = true)
            val actual = Money.parse(model.amount)
            if (actual == null) {
                Hint("Any difference is saved as unexplained cash, to sort out later.")
            } else {
                val difference = actual - item.balance
                val sign = if (difference.isPositive) "+" else ""
                ResultPanel(
                    if (difference == Money.ZERO) {
                        "Matches, nothing to add"
                    } else {
                        "Difference $sign${difference.format()}, will be saved as unexplained cash"
                    },
                    warning = difference != Money.ZERO,
                )
            }
        }
    }
}

@Composable
private fun ResultPanel(text: String, warning: Boolean) {
    Panel(
        "Result",
        warning = warning,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (warning) Tone.warning else Tone.text,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}
