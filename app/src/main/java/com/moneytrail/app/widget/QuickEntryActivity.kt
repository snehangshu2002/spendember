package com.moneytrail.app.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moneytrail.app.MainActivity
import com.moneytrail.app.MoneyTrailApp
import com.moneytrail.app.ledger.Balances
import com.moneytrail.app.ledger.LedgerSnapshot
import com.moneytrail.app.ui.ButtonKind
import com.moneytrail.app.ui.ChoiceRow
import com.moneytrail.app.ui.ErrorText
import com.moneytrail.app.ui.FieldLabel
import com.moneytrail.app.ui.FilterChoice
import com.moneytrail.app.ui.Hint
import com.moneytrail.app.ui.TermButton
import com.moneytrail.app.ui.TermDivider
import com.moneytrail.app.ui.theme.MoneyTrailTheme
import com.moneytrail.app.ui.theme.Square
import com.moneytrail.app.ui.theme.Term
import com.moneytrail.app.ui.theme.asAmount
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The small box the widgets open over the home screen: cash spent, or, with a person, money
 * received from them.
 */
class QuickEntryActivity : ComponentActivity() {
    private val model by viewModels<QuickEntryViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Before any content, so that amounts never reach a screenshot.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        if (savedInstanceState == null) clearWidgetUndo()
        setContent {
            MoneyTrailTheme {
                QuickEntry(model, onClose = ::finish, onOpenApp = ::openApp)
            }
        }
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        window.setGravity(Gravity.BOTTOM)
    }

    private fun openApp() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private fun clearWidgetUndo() {
        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, 0)
        if (widgetId == 0) return
        val app = application as MoneyTrailApp
        app.scope.launch { quietly { clearUndo(app, widgetId) } }
    }

    companion object {
        const val EXTRA_PERSON_ID = "personId"
        private const val EXTRA_WIDGET_ID = "widgetId"

        /** [personId] opens "received" for them; [widgetId] is the quick add widget that asked. */
        fun intent(context: Context, personId: Long? = null, widgetId: Int = 0): Intent =
            Intent(context, QuickEntryActivity::class.java)
                // Each tap starts a fresh pop-up.
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                // Keeps the widget buttons' pending intents apart. Ids only, never names or amounts.
                .setData(Uri.parse("moneytrail://quick/${personId ?: 0}/$widgetId"))
                .apply {
                    if (personId != null) putExtra(EXTRA_PERSON_ID, personId)
                    putExtra(EXTRA_WIDGET_ID, widgetId)
                }
    }
}

@Composable
private fun QuickEntry(model: QuickEntryViewModel, onClose: () -> Unit, onOpenApp: () -> Unit) {
    LaunchedEffect(model.done) {
        if (model.done) onClose()
    }
    val title = if (model.personId == null) "quick add" else "received"
    Surface(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        shape = Square,
        color = Term.panel,
        contentColor = Term.text,
        border = BorderStroke(1.dp, Term.green),
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "┌─ $title ─────┐",
                    style = MaterialTheme.typography.titleMedium,
                    color = Term.green,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                        .clearAndSetSemantics { contentDescription = title; heading() },
                )
                TermButton("x", onClose, description = "Close")
            }
            TermDivider()

            val data = model.data
            val personId = model.personId
            when {
                model.failed -> {
                    Hint("Your ledger could not be opened here.")
                    TermButton("open MoneyTrail", onOpenApp, Modifier.fillMaxWidth())
                }
                data == null -> Hint("opening your ledger...")
                personId == null -> SpendingForm(model, data, onOpenApp)
                else -> ReceivedForm(model, data, personId)
            }
        }
    }
}

@Composable
private fun SpendingForm(model: QuickEntryViewModel, data: LedgerSnapshot, onOpenApp: () -> Unit) {
    if (cashAccount(data) == null) {
        // Nothing to save into: the app can set up an account.
        LaunchedEffect(Unit) { onOpenApp() }
        return
    }
    AmountBox(model.amount)
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        data.categories.filter { it.parentId == null }.forEach { category ->
            FilterChoice(
                label = category.name.lowercase(),
                selected = model.categoryId == category.id,
                onSelect = { model.chooseCategory(category.id) },
            )
        }
    }
    PadAndSave(model)
}

@Composable
private fun ReceivedForm(model: QuickEntryViewModel, data: LedgerSnapshot, personId: Long) {
    val due = remember(data) { receivables(Balances(data)).firstOrNull { it.personId == personId } }
    // Saving a full repayment leaves nothing due for a moment before the pop-up closes.
    if (due == null && !model.saving && !model.done) {
        Hint("Nothing is due from this person.")
        return
    }
    if (due != null) {
        Column {
            Text("received from ${due.name}", style = MaterialTheme.typography.titleMedium)
            Text(
                "${due.amount.format()} due",
                style = MaterialTheme.typography.bodyMedium.asAmount(),
                color = Term.amber,
            )
        }
    }
    AmountBox(model.amount)
    val accounts = repaymentAccounts(data)
    Column {
        FieldLabel("into which account")
        ChoiceRow(
            options = accounts,
            selected = model.chosenAccount(accounts),
            label = { it.name },
            onSelect = { model.chooseAccount(it.id) },
            columns = 2,
        )
    }
    PadAndSave(model)
}

/** The typed amount with a blinking block cursor. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AmountBox(amount: String) {
    var cursorOn by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(530)
            cursorOn = !cursorOn
        }
    }
    val style = MaterialTheme.typography.displayMedium.asAmount()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .background(Term.surface, Square).border(1.dp, Term.green, Square)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clearAndSetSemantics {
                contentDescription = "Amount ${amount.ifEmpty { "0" }} rupees"
                liveRegion = LiveRegionMode.Polite
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("₹", style = style, color = Term.muted, modifier = Modifier.padding(end = 8.dp))
        BasicText(
            text = buildAnnotatedString {
                append(amount)
                withStyle(SpanStyle(color = if (cursorOn) Term.green else Color.Transparent)) { append("█") }
            },
            modifier = Modifier.weight(1f),
            style = style.copy(color = Term.text, textAlign = TextAlign.End, lineHeight = TextUnit.Unspecified),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 32.sp),
        )
    }
}

@Composable
private fun PadAndSave(model: QuickEntryViewModel) {
    val gap = Arrangement.spacedBy(8.dp)
    Column(Modifier.fillMaxWidth(), verticalArrangement = gap) {
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", ".", "0", BACKSPACE).chunked(3).forEach { line ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) {
                line.forEach { key -> PadKey(key, { model.press(key) }, Modifier.weight(1f)) }
            }
        }
    }
    ErrorText(model.error)
    TermButton(
        label = "save",
        onClick = { model.save() },
        modifier = Modifier.fillMaxWidth(),
        kind = ButtonKind.PRIMARY,
        enabled = !model.saving,
    )
}

@Composable
private fun PadKey(key: String, onClick: () -> Unit, modifier: Modifier) {
    val back = key == BACKSPACE
    Box(
        modifier.heightIn(min = 48.dp).background(Term.surface, Square).border(1.dp, Term.border, Square)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            key,
            style = if (back) MaterialTheme.typography.labelLarge else MaterialTheme.typography.headlineMedium,
            color = if (back) Term.muted else Term.text,
            modifier = Modifier.clearAndSetSemantics {
                contentDescription = when (key) {
                    BACKSPACE -> "Backspace"
                    "." -> "Decimal point"
                    else -> key
                }
            },
        )
    }
}
