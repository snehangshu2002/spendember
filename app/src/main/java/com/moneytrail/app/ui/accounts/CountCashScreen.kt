package com.moneytrail.app.ui.accounts

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.moneytrail.app.core.Money
import com.moneytrail.app.ui.AmountField
import com.moneytrail.app.ui.AmountLine
import com.moneytrail.app.ui.ButtonKind
import com.moneytrail.app.ui.ErrorText
import com.moneytrail.app.ui.Hint
import com.moneytrail.app.ui.LedgerView
import com.moneytrail.app.ui.Panel
import com.moneytrail.app.ui.TaskScreen
import com.moneytrail.app.ui.TermButton
import com.moneytrail.app.ui.theme.Term

@Composable
fun CountCashScreen(model: CountCashViewModel, view: LedgerView, accountId: Long, onClose: () -> Unit) {
    val item = view.accounts.firstOrNull { it.account.id == accountId }
    if (item == null) {
        TaskScreen("count cash", onClose) { Hint("that account was not found.") }
        return
    }
    val result = model.result
    TaskScreen(
        title = "count cash",
        onBack = onClose,
        footer = {
            if (result != null) {
                TermButton("done", onClose, Modifier.fillMaxWidth(), kind = ButtonKind.PRIMARY)
            } else {
                ErrorText(model.error)
                TermButton(
                    if (model.saving) "saving" else "save count",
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
            Panel("expected") {
                AmountLine(
                    "in ${item.account.name}",
                    item.balance.format(),
                    amountStyle = MaterialTheme.typography.headlineLarge,
                    labelColor = Term.muted,
                )
            }
            AmountField(model.amount, model::type, "actually in wallet", large = true)
            val actual = Money.parse(model.amount)
            if (actual == null) {
                Hint("any difference is saved as unexplained cash, to sort out later.")
            } else {
                val difference = actual - item.balance
                val sign = if (difference.isPositive) "+" else ""
                ResultPanel(
                    if (difference == Money.ZERO) {
                        "matches, nothing to add"
                    } else {
                        "difference $sign${difference.format()}, will be saved as unexplained cash"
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
        "result",
        borderColor = if (warning) Term.amber else Term.border,
        titleColor = if (warning) Term.amber else Term.muted,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (warning) Term.amber else Term.text,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}
