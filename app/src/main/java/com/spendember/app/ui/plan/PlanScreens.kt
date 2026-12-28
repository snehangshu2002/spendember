package com.spendember.app.ui.plan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.spendember.app.core.Money
import com.spendember.app.ledger.BudgetStatus
import com.spendember.app.ledger.Category
import com.spendember.app.ledger.Every
import com.spendember.app.ledger.Repeating
import com.spendember.app.ledger.SafeToSpend
import com.spendember.app.reminder.rememberNotificationRequest
import com.spendember.app.ui.AmountField
import com.spendember.app.ui.AmountLine
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.ChoiceRow
import com.spendember.app.ui.DateButton
import com.spendember.app.ui.ErrorText
import com.spendember.app.ui.FieldLabel
import com.spendember.app.ui.FilterChoice
import com.spendember.app.ui.Hint
import com.spendember.app.ui.Icons
import com.spendember.app.ui.InputField
import com.spendember.app.ui.LIST_END
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.ListRow
import com.spendember.app.ui.Panel
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.Progress
import com.spendember.app.ui.SectionTitle
import com.spendember.app.ui.TaskScreen
import com.spendember.app.ui.asInput
import com.spendember.app.ui.dayCount
import com.spendember.app.ui.formatDate
import com.spendember.app.ui.theme.CardShape
import com.spendember.app.ui.theme.Tone
import com.spendember.app.ui.theme.asAmount
import java.time.LocalDate

private val GAP = Arrangement.spacedBy(8.dp)

private fun everyLabel(every: Every) = when (every) {
    Every.WEEK -> "Every week"
    Every.MONTH -> "Every month"
    Every.YEAR -> "Every year"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanScreen(
    view: LedgerView,
    onSalaryDay: () -> Unit,
    onBudget: (Long) -> Unit,
    /** Zero adds a new one. */
    onRepeat: (Long) -> Unit,
) {
    val repeating = view.data.repeating.sortedBy { it.nextOn }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = LIST_END),
    ) {
        item { SafeToSpendPanel(view.safe, onSalaryDay) }

        item { SectionTitle("Budgets this month", Modifier.padding(top = 24.dp, bottom = 8.dp)) }
        if (view.budgets.isEmpty()) {
            item { Hint("Choose a category to set how much you want to spend on it each month.") }
        }
        items(view.budgets, key = { "budget-${it.category.id}" }) { budget ->
            BudgetCard(budget, onClick = { onBudget(budget.category.id) })
        }
        val without = view.categories.filter { category -> view.budgets.none { it.category.id == category.id } }
        item {
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = GAP, verticalArrangement = GAP) {
                without.forEach { category ->
                    PillButton(
                        category.name,
                        { onBudget(category.id) },
                        icon = Icons.Plus,
                        description = "Add a budget for ${category.name}",
                    )
                }
            }
        }

        item { SectionTitle("Repeating", Modifier.padding(top = 24.dp, bottom = 8.dp)) }
        if (repeating.isEmpty()) {
            item { Hint("Rent, recharge or subscriptions. On the day, Home asks if you paid. Nothing is saved by itself.") }
        }
        itemsIndexed(repeating, key = { _, item -> "repeat-${item.id}" }) { index, item ->
            ListRow(
                title = item.name,
                detail = "${everyLabel(item.every)}, next ${formatDate(item.nextOn)}",
                amount = item.amount.format(),
                first = index == 0,
                onClick = { onRepeat(item.id) },
            )
        }
        item {
            PillButton(
                "Add repeating entry",
                { onRepeat(0) },
                Modifier.fillMaxWidth().padding(top = 8.dp),
                icon = Icons.Plus,
            )
        }
    }
}

/** The figure, and the sum it comes from. */
@Composable
private fun SafeToSpendPanel(safe: SafeToSpend?, onSalaryDay: () -> Unit) {
    Panel("Safe to spend") {
        if (safe == null) {
            Hint("Tell the app when your salary comes, and it shows what you can spend each day until then.")
            PillButton("Set salary day", onSalaryDay, kind = ButtonKind.ACCENT)
            return@Panel
        }
        Text(
            "${safe.perDay.format()} a day",
            style = MaterialTheme.typography.displaySmall.asAmount(),
            color = if (safe.left.isPositive) Tone.text else Tone.danger,
        )
        AmountLine("Available now", safe.available.format())
        AmountLine("What you owe", "−" + safe.toPay.format())
        AmountLine("Repeating before your salary", "−" + safe.upcoming.format())
        AmountLine(
            "Left for ${dayCount(safe.days)}",
            safe.left.format(),
            labelStyle = MaterialTheme.typography.titleMedium,
            amountColor = if (safe.left.isPositive) Tone.text else Tone.danger,
        )
        Hint("Next salary ${formatDate(safe.payday)}. Money still owed to you is not counted.")
        PillButton("Change salary day", onSalaryDay)
    }
}

@Composable
private fun BudgetCard(budget: BudgetStatus, onClick: () -> Unit) {
    val color = when {
        budget.isOver -> Tone.danger
        budget.isClose -> Tone.warning
        else -> Tone.text
    }
    Panel(
        budget.category.name,
        Modifier.padding(bottom = 6.dp).clip(CardShape).clickable(onClickLabel = "Change budget", onClick = onClick),
    ) {
        AmountLine(
            if (budget.isOver) "${(-budget.left).format()} over" else "${budget.left.format()} left",
            "${budget.spent.format()} of ${budget.limit.format()}",
            labelStyle = MaterialTheme.typography.titleMedium,
            amountStyle = MaterialTheme.typography.bodyMedium,
            labelColor = color,
        )
        Progress(budget.percent, color = if (budget.isOver) Tone.danger else Tone.accent)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SalaryDayScreen(view: LedgerView, onPick: (Int?) -> Unit, onClose: () -> Unit) {
    TaskScreen("Salary day", onClose) {
        Hint("On which day of the month does your salary come? In a shorter month, the last day is used.")
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = GAP, verticalArrangement = GAP) {
            (1..31).forEach { day ->
                FilterChoice(
                    label = day.toString(),
                    selected = day == view.data.salaryDay,
                    onSelect = {
                        onPick(day)
                        onClose()
                    },
                    ink = Tone.text,
                )
            }
        }
        if (view.data.salaryDay != null) {
            PillButton("Remove salary day", {
                onPick(null)
                onClose()
            })
        }
    }
}

@Composable
fun BudgetScreen(model: PlanViewModel, view: LedgerView, categoryId: Long, onClose: () -> Unit) {
    LaunchedEffect(model.done) { if (model.done) onClose() }
    val category = view.categories.firstOrNull { it.id == categoryId }
    if (category == null) {
        TaskScreen("Budget", onClose) { Hint("That category was not found.") }
        return
    }
    val saved = view.data.budgets.firstOrNull { it.categoryId == categoryId }?.limit
    var amount by rememberSaveable { mutableStateOf(saved?.asInput().orEmpty()) }
    TaskScreen(
        "${category.name} budget",
        onClose,
        footer = {
            ErrorText(model.error)
            PillButton(
                if (model.saving) "Saving" else "Save",
                {
                    val limit = Money.parse(amount)?.takeIf { it.isPositive }
                    if (limit == null) model.error = "Enter an amount above zero"
                    else model.save { it.setBudget(categoryId, limit) }
                },
                Modifier.fillMaxWidth(),
                kind = ButtonKind.PRIMARY,
                enabled = !model.saving && !model.done,
            )
        },
    ) {
        AmountField(
            amount,
            {
                amount = it
                model.error = null
            },
            "Most to spend each month",
            large = true,
        )
        Hint("Home warns you at ${BudgetStatus.CLOSE_PERCENT}% and when it is used up. A new month starts at zero.")
        if (saved != null) {
            PillButton("Remove budget", { model.save { it.setBudget(categoryId, null) } }, kind = ButtonKind.DANGER)
        }
    }
}

@Composable
fun RepeatScreen(model: PlanViewModel, view: LedgerView, id: Long, onClose: () -> Unit) {
    LaunchedEffect(model.done) { if (model.done) onClose() }
    val saved = view.data.repeating.firstOrNull { it.id == id }
    var name by rememberSaveable { mutableStateOf(saved?.name.orEmpty()) }
    var amount by rememberSaveable { mutableStateOf(saved?.amount?.asInput().orEmpty()) }
    var every by rememberSaveable { mutableStateOf(saved?.every ?: Every.MONTH) }
    var nextOn by rememberSaveable { mutableStateOf((saved?.nextOn ?: view.today).toString()) }
    var categoryId by rememberSaveable { mutableStateOf(saved?.categoryId) }
    var accountId by rememberSaveable { mutableStateOf(saved?.accountId) }
    val askToNotify = rememberNotificationRequest()

    fun save() {
        val money = Money.parse(amount)?.takeIf { it.isPositive }
        when {
            name.isBlank() -> model.error = "Enter a name"
            money == null -> model.error = "Enter an amount above zero"
            else -> {
                val next = LocalDate.parse(nextOn)
                // An unchanged date keeps counting from the first one, so "the 31st" is not lost.
                val start = saved?.takeIf { it.nextOn == next && it.every == every }?.startOn ?: next
                model.save {
                    it.saveRepeating(Repeating(id, name.trim(), money, categoryId, accountId, every, start, next))
                }
            }
        }
    }

    TaskScreen(
        if (id == 0L) "New repeating entry" else "Repeating entry",
        onClose,
        footer = {
            ErrorText(model.error)
            PillButton(
                if (model.saving) "Saving" else "Save",
                {
                    askToNotify()
                    save()
                },
                Modifier.fillMaxWidth(),
                kind = ButtonKind.PRIMARY,
                enabled = !model.saving && !model.done,
            )
        },
    ) {
        AmountField(amount, { amount = it; model.error = null }, "Amount", large = true)
        InputField(
            value = name,
            onValueChange = { name = it; model.error = null },
            label = "Name, for example Rent or Recharge",
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Column {
            FieldLabel("How often")
            ChoiceRow(Every.entries, every, ::everyLabel, { every = it }, columns = 1)
        }
        DateButton("Next date", LocalDate.parse(nextOn), { nextOn = it.toString() }, Modifier.fillMaxWidth())
        Column {
            FieldLabel("Category (optional)")
            ChoiceRow<Category>(
                options = view.categories,
                selected = view.categories.firstOrNull { it.id == categoryId },
                label = { it.name },
                onSelect = { categoryId = if (categoryId == it.id) null else it.id },
            )
        }
        Column {
            FieldLabel("Account (optional, or choose it each time)")
            val accounts = view.accounts.map { it.account }
            ChoiceRow(
                options = accounts,
                selected = accounts.firstOrNull { it.id == accountId },
                label = { it.name },
                onSelect = { accountId = if (accountId == it.id) null else it.id },
                columns = 2,
            )
        }
        if (saved != null) {
            PillButton("Stop repeating", { model.save { it.deleteRepeating(id) } }, kind = ButtonKind.DANGER)
        }
    }
}
