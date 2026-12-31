package com.spendember.app.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.spendember.app.MainActivity
import com.spendember.app.SpendemberApp
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.LedgerSnapshot
import com.spendember.app.lock.HoldBackUntilLocked
import com.spendember.app.lock.LockedPart
import com.spendember.app.lock.rememberAppLock
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.ChoiceRow
import com.spendember.app.ui.ErrorText
import com.spendember.app.ui.FieldLabel
import com.spendember.app.ui.FilterChoice
import com.spendember.app.ui.Hint
import com.spendember.app.ui.IconButton
import com.spendember.app.ui.Icons
import com.spendember.app.ui.InputField
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.ToggleChoice
import com.spendember.app.ui.theme.CardShape
import com.spendember.app.ui.theme.FieldShape
import com.spendember.app.ui.theme.PillShape
import com.spendember.app.ui.theme.SpendemberTheme
import com.spendember.app.ui.theme.Tone
import com.spendember.app.ui.theme.asAmount
import com.spendember.app.ui.voice.VoiceActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The small box the widgets open over the home screen: money spent, or, with a person, money
 * received from them.
 */
class QuickEntryActivity : ComponentActivity() {
    private val model by viewModels<QuickEntryViewModel>()
    private var keyboardOpen by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) clearWidgetUndo()
        setContent {
            SpendemberTheme {
                HoldBackUntilLocked()
                QuickEntry(model, keyboardOpen, onClose = ::finish, onOpenApp = ::openApp)
            }
        }
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        window.setGravity(Gravity.BOTTOM)
        // The window makes room for the keyboard itself and does not tell its content, so this asks the window.
        ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { view, insets ->
            keyboardOpen = insets.isVisible(WindowInsetsCompat.Type.ime())
            ViewCompat.onApplyWindowInsets(view, insets)
        }
    }

    private fun openApp() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private fun clearWidgetUndo() {
        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, 0)
        if (widgetId == 0) return
        val app = application as SpendemberApp
        app.scope.launch { quietly { clearUndo(app, widgetId) } }
    }

    companion object {
        const val EXTRA_PERSON_ID = "personId"
        const val EXTRA_BUTTON_ID = "buttonId"
        private const val EXTRA_WIDGET_ID = "widgetId"

        /** [personId] opens "received" for them; [widgetId] is the quick add widget that asked, by [buttonId] if not 0. */
        fun intent(context: Context, personId: Long? = null, widgetId: Int = 0, buttonId: Long = 0): Intent =
            Intent(context, QuickEntryActivity::class.java)
                // Each tap starts a fresh pop-up.
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                // Keeps the widget buttons' pending intents apart. Ids only, never names or amounts.
                .setData(Uri.parse("spendember://quick/${personId ?: 0}/$widgetId/$buttonId"))
                .apply {
                    if (personId != null) putExtra(EXTRA_PERSON_ID, personId)
                    putExtra(EXTRA_WIDGET_ID, widgetId)
                    putExtra(EXTRA_BUTTON_ID, buttonId)
                }
    }
}

@Composable
private fun QuickEntry(model: QuickEntryViewModel, keyboardOpen: Boolean, onClose: () -> Unit, onOpenApp: () -> Unit) {
    LaunchedEffect(model.done) {
        if (model.done) onClose()
    }
    val title = if (model.personId == null) "Quick add" else "Received"
    // Money received shows who owes what, so it waits for the unlock. Spending does not.
    val hidden = model.personId != null && rememberAppLock().locked
    Surface(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        shape = CardShape,
        color = Tone.surface,
        contentColor = Tone.text,
        border = BorderStroke(1.dp, Tone.outline),
    ) {
        // Save stays in sight, however long the rest is.
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                IconButton(Icons.Close, "Close", onClose)
            }

            val data = model.data
            val personId = model.personId
            when {
                model.failed -> {
                    Hint("Your ledger could not be opened here.")
                    PillButton("Open Spendember", onOpenApp, Modifier.fillMaxWidth())
                }
                data == null -> Hint("Opening your ledger")
                hidden -> LockedPart("This shows what is owed to you, so it needs your fingerprint or PIN.")
                personId == null -> SpendingForm(model, data, keyboardOpen, onOpenApp)
                else -> ReceivedForm(model, data, personId)
            }
        }
        if (model.data != null && !model.failed && !hidden) SaveButton(model)
        }
    }
}

@Composable
private fun SpendingForm(model: QuickEntryViewModel, data: LedgerSnapshot, keyboardOpen: Boolean, onOpenApp: () -> Unit) {
    if (cashAccount(data) == null) {
        // Nothing to save into: the app can set up an account.
        LaunchedEffect(Unit) { onOpenApp() }
        return
    }
    val context = LocalContext.current
    // Hears it, and either fills in this box or, for a loan and the like, saves it itself.
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == VoiceActivity.SAVED) model.savedElsewhere()
        VoiceActivity.spokenIn(result.data)?.let { model.fill(it) }
    }
    if (data.buttons.isNotEmpty()) {
        Choices {
            data.buttons.forEach { button ->
                FilterChoice(
                    label = button.name,
                    selected = model.name.equals(button.name, ignoreCase = true),
                    onSelect = { model.choose(button, data) },
                    ink = Tone.text,
                )
            }
        }
    }
    // The keys come right after the amount, so that it can be typed as soon as the box opens, also on a short screen.
    AmountBox(model.amount)
    // The phone's keyboard needs the room, so that the field being typed in stays in sight.
    if (!keyboardOpen) Pad(model)
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        InputField(
            value = model.line,
            onValueChange = { model.line = it },
            label = "In one line, typed or spoken",
            modifier = Modifier.weight(1f),
            placeholder = "Biryani 180 from bank",
        )
        if (model.line.isBlank()) {
            IconButton(Icons.Mic, "Say it", { voice.launch(VoiceActivity.fillIntent(context)) })
        } else {
            IconButton(Icons.Check, "Fill in", { model.read { words -> voice.launch(VoiceActivity.fillIntent(context, words)) } })
        }
    }
    InputField(
        value = model.name,
        onValueChange = { model.rename(it) },
        label = "What was it (optional)",
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
    FieldLabel(data.categories.firstOrNull { it.id == model.categoryId }?.let { "Category: ${it.name}" } ?: "Category (optional)")
    Choices {
        data.categories.filter { it.parentId == null }.forEach { category ->
            FilterChoice(
                label = category.name,
                selected = model.categoryId == category.id,
                onSelect = { model.chooseCategory(category.id) },
            )
        }
    }
    val accounts = spendingAccounts(data)
    if (accounts.size > 1) {
        Column {
            FieldLabel("Paid from")
            Choices {
                accounts.forEach { account ->
                    FilterChoice(account.name, account.id == model.chosenAccount(accounts)?.id, { model.chooseAccount(account.id) }, Tone.text)
                }
            }
        }
    }
    ToggleChoice("Save as a widget button", model.keep, { model.keepAsButton(!model.keep) }, Modifier.fillMaxWidth())
    if (model.keep) {
        ChoiceRow(
            options = listOf(true, false),
            selected = model.fixedPrice,
            label = { if (it) "Always this price" else "Ask each time" },
            onSelect = { model.fixPrice(it) },
            columns = 2,
        )
    }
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
            Text("Received from ${due.name}", style = MaterialTheme.typography.titleMedium)
            Text(
                due.amount.format() + if (due.late) " late" else " due",
                style = MaterialTheme.typography.bodyMedium.asAmount(),
                color = if (due.late) Tone.danger else Tone.warning,
            )
        }
    }
    AmountBox(model.amount)
    val accounts = repaymentAccounts(data)
    Column {
        FieldLabel("Into which account")
        ChoiceRow(
            options = accounts,
            selected = model.chosenAccount(accounts),
            label = { it.name },
            onSelect = { model.chooseAccount(it.id) },
            columns = 2,
        )
    }
    Pad(model)
}

/** One line of choices that scrolls sideways. */
@Composable
private fun Choices(content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    content = content,
)

/** The typed amount with a blinking cursor. */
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
    val style = MaterialTheme.typography.displayMedium
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .background(Tone.field, FieldShape).border(1.5.dp, Tone.accent, FieldShape)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clearAndSetSemantics {
                contentDescription = "Amount ${amount.ifEmpty { "0" }} rupees"
                liveRegion = LiveRegionMode.Polite
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("₹", style = style, fontSize = style.fontSize * 0.72f, color = Tone.muted, modifier = Modifier.padding(end = 8.dp))
        BasicText(
            text = buildAnnotatedString {
                append(amount)
                withStyle(SpanStyle(color = if (cursorOn) Tone.accentText else Color.Transparent)) { append("|") }
            },
            modifier = Modifier.weight(1f),
            style = style.copy(color = Tone.text, textAlign = TextAlign.End, lineHeight = TextUnit.Unspecified),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 38.sp),
        )
    }
}

@Composable
private fun Pad(model: QuickEntryViewModel) {
    val gap = Arrangement.spacedBy(8.dp)
    Column(Modifier.fillMaxWidth(), verticalArrangement = gap) {
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", ".", "0", BACKSPACE).chunked(3).forEach { line ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) {
                line.forEach { key -> PadKey(key, { model.press(key) }, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SaveButton(model: QuickEntryViewModel) {
    ErrorText(model.error)
    PillButton(
        label = "Save",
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
        modifier.heightIn(min = 56.dp).clip(PillShape).background(Tone.field).border(1.dp, Tone.fieldEdge, PillShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            key,
            style = if (back) MaterialTheme.typography.labelLarge else MaterialTheme.typography.headlineMedium,
            color = if (back) Tone.muted else Tone.text,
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
