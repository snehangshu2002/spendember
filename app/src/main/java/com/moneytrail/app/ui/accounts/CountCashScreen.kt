package com.moneytrail.app.ui.accounts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moneytrail.app.ui.AmountField
import com.moneytrail.app.ui.AmountLine
import com.moneytrail.app.ui.ErrorText
import com.moneytrail.app.ui.Hint
import com.moneytrail.app.ui.LedgerView
import com.moneytrail.app.ui.ScreenTitle

@Composable
fun CountCashScreen(model: CountCashViewModel, view: LedgerView, accountId: Long, onClose: () -> Unit) {
    val item = view.accounts.firstOrNull { it.account.id == accountId }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenTitle("Count cash", onBack = onClose)
        if (item == null) {
            Hint("That account was not found.")
            return@Column
        }
        val result = model.result
        if (result != null) {
            Text(
                result,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(vertical = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
            Button(onClick = onClose, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Done") }
            return@Column
        }
        AmountLine("The app expects, in ${item.account.name}", item.balance.format())
        AmountField(model.amount, model::type, "Cash you counted")
        Hint("Any difference is saved as an unclear entry called Unexplained cash, so you can sort it out later.")
        ErrorText(model.error)
        Button(
            onClick = { model.save(accountId) },
            enabled = !model.saving,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 24.dp).heightIn(min = 56.dp),
        ) { Text(if (model.saving) "Saving" else "Save count") }
    }
}
