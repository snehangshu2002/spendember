package com.spendember.app.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.spendember.app.core.Money
import com.spendember.app.ledger.Category
import com.spendember.app.ledger.QuickButton
import com.spendember.app.ledger.buttonSuggestions
import com.spendember.app.ledger.usualCategory
import com.spendember.app.ui.AmountField
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.ChoiceRow
import com.spendember.app.ui.ErrorText
import com.spendember.app.ui.FieldLabel
import com.spendember.app.ui.Hint
import com.spendember.app.ui.Icons
import com.spendember.app.ui.InputField
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.ListRow
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.RowsCard
import com.spendember.app.ui.SectionTitle
import com.spendember.app.ui.Stamped
import com.spendember.app.ui.TaskScreen
import com.spendember.app.ui.asInput
import com.spendember.app.voice.categoryOf
import com.spendember.app.widget.cashAccount
import com.spendember.app.widget.spendingAccounts
import java.time.Instant

private fun detailOf(button: QuickButton, view: LedgerView): String = listOfNotNull(
    view.categories.firstOrNull { it.id == button.categoryId }?.name,
    view.data.accounts.firstOrNull { it.id == button.accountId }?.name ?: "Cash",
).joinToString(", ")

private fun priceOf(button: QuickButton) = button.price?.format() ?: "Asks"

/** The user's own buttons, and what could become one. */
@Composable
fun ButtonsScreen(
    view: LedgerView,
    /** Zero makes a new one. */
    onButton: (Long) -> Unit,
    onAccept: (QuickButton) -> Unit,
    onHide: (QuickButton) -> Unit,
    onClose: () -> Unit,
) {
    val suggestions = remember(view) { buttonSuggestions(view.data, view.balances, Instant.now()) }
    TaskScreen("Widget buttons", onClose) {
        Hint("These are on the Quick add widget. With a price, one tap saves. Without one, it asks for the amount.")
        if (view.data.buttons.isNotEmpty()) {
            RowsCard {
                view.data.buttons.forEachIndexed { index, button ->
                    ListRow(
                        title = button.name,
                        detail = detailOf(button, view),
                        amount = priceOf(button),
                        first = index == 0,
                        onClick = { onButton(button.id) },
                    )
                }
            }
        }
        PillButton("Add a button", { onButton(0) }, Modifier.fillMaxWidth(), kind = ButtonKind.ACCENT, icon = Icons.Plus)
        if (suggestions.isNotEmpty()) {
            SectionTitle("You often", leaning = "buy")
            suggestions.forEach { item ->
                Stamped {
                    Text(item.name, style = MaterialTheme.typography.titleMedium)
                    Hint("${priceOf(item)}, ${detailOf(item, view)}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton("Add button", { onAccept(item) }, kind = ButtonKind.ACCENT, description = "Add a button for ${item.name}")
                        PillButton("Not this", { onHide(item) }, description = "Do not suggest ${item.name}")
                    }
                }
            }
        } else if (view.data.buttons.isEmpty()) {
            Hint("Anything you save three times is suggested here.")
        }
    }
}

@Composable
fun ButtonScreen(model: PlanViewModel, view: LedgerView, id: Long, onMove: (Boolean) -> Unit, onClose: () -> Unit) {
    LaunchedEffect(model.done) { if (model.done) onClose() }
    val buttons = view.data.buttons
    val saved = buttons.firstOrNull { it.id == id }
    var name by rememberSaveable { mutableStateOf(saved?.name.orEmpty()) }
    var price by rememberSaveable { mutableStateOf(saved?.price?.asInput().orEmpty()) }
    var picked by rememberSaveable { mutableStateOf(saved?.categoryId) }
    // Until a category is tapped, the name decides.
    var touched by rememberSaveable { mutableStateOf(saved?.categoryId != null) }
    val categoryId = if (touched) picked else usualCategory(view.balances, name) ?: categoryOf(name, view.categories)?.id
    var accountId by rememberSaveable { mutableStateOf(saved?.accountId ?: cashAccount(view.data)?.id) }

    fun save() {
        val money = Money.parse(price)?.takeIf { it.isPositive }
        when {
            name.isBlank() -> model.error = "Enter a name"
            price.isNotBlank() && money == null -> model.error = "Enter a price above zero, or leave it empty"
            buttons.any { it.id != id && it.name.equals(name.trim(), ignoreCase = true) } ->
                model.error = "There is already a button with this name"
            else -> model.save { it.saveButton(QuickButton(id, name, money, categoryId, accountId)) }
        }
    }

    TaskScreen(
        if (id == 0L) "New button" else "Button",
        onClose,
        footer = {
            ErrorText(model.error)
            PillButton(
                if (model.saving) "Saving" else "Save",
                { save() },
                Modifier.fillMaxWidth(),
                kind = ButtonKind.PRIMARY,
                enabled = !model.saving && !model.done,
            )
        },
    ) {
        InputField(
            value = name,
            onValueChange = { name = it; model.error = null },
            label = "Name, for example Coffee",
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        AmountField(price, { price = it; model.error = null }, "Price (leave empty to be asked each time)")
        Column {
            FieldLabel("Category (optional)")
            ChoiceRow<Category>(
                options = view.categories,
                selected = view.categories.firstOrNull { it.id == categoryId },
                label = { it.name },
                onSelect = {
                    picked = if (categoryId == it.id) null else it.id
                    touched = true
                },
            )
        }
        Column {
            FieldLabel("Paid from")
            val accounts = spendingAccounts(view.data)
            ChoiceRow(
                options = accounts,
                selected = accounts.firstOrNull { it.id == accountId },
                label = { it.name },
                onSelect = { accountId = it.id },
                columns = 2,
            )
        }
        if (saved != null) {
            val place = buttons.indexOf(saved)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Move earlier", { onMove(true) }, enabled = place > 0)
                PillButton("Move later", { onMove(false) }, enabled = place < buttons.lastIndex)
            }
            Hint("Place ${place + 1} of ${buttons.size}")
            PillButton("Remove button", { model.save { it.deleteButton(id) } }, kind = ButtonKind.DANGER)
        }
    }
}
