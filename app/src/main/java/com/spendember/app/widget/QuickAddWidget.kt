package com.spendember.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalGlanceId
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.Text
import com.spendember.app.MainActivity
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.buttonSuggestions
import com.spendember.app.ledger.LedgerSnapshot
import com.spendember.app.ledger.PostResult
import com.spendember.app.ledger.QuickButton
import com.spendember.app.ledger.Source
import com.spendember.app.ui.voice.VoiceActivity
import java.time.Instant
import kotlinx.coroutines.flow.first

// Widget state holds only tap generations and the id of the entry that can be undone.
private val UNDO_ENTRY = longPreferencesKey("undoEntry")
private const val GENERATION = "tapGeneration."
private fun generationKey(buttonId: Long) = longPreferencesKey("$GENERATION$buttonId")
private val BUTTON = ActionParameters.Key<Long>("button")
private val NAME = ActionParameters.Key<String>("name")

/** A row of buttons and the gap above it. */
private const val ROW = 52f

/** At most 10 children fit in a widget column, and each row but the first brings a gap. */
private const val MOST_ROWS = 5

data class QuickAddModel(
    val hasCash: Boolean,
    val buttons: List<QuickButton>,
    /** Buttons that need no question first. */
    val atOnce: Set<Long>,
    val suggestion: QuickButton?,
    /** Payee of each live entry made by a widget, to name the one that can be undone. */
    val added: Map<Long, String>,
)

private data class Choice(val label: String, val description: String, val action: Action, val accent: Boolean = false)

class QuickAddWidget : LedgerWidget<QuickAddModel>() {
    override val title = "Quick"
    override val slanted = "add"

    override fun read(data: LedgerSnapshot, balances: Balances) = QuickAddModel(
        hasCash = cashAccount(data) != null,
        buttons = data.buttons,
        atOnce = data.buttons.filter { savesAtOnce(it, data) }.map { it.id }.toSet(),
        suggestion = buttonSuggestions(data, balances, Instant.now(), most = 1).firstOrNull(),
        added = balances.liveEntries.filter { it.source == Source.WIDGET }
            .associate { it.id to it.payee.orEmpty() },
    )

    @Composable
    override fun Body(model: QuickAddModel) {
        val context = LocalContext.current
        val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(LocalGlanceId.current)
        val undoName = currentState(UNDO_ENTRY)?.let { model.added[it] }
        val fontScale = context.resources.configuration.fontScale

        // Without a cash account there is nothing to save into, so every button opens the app.
        val openApp = actionStartActivity<MainActivity>()
        fun box(buttonId: Long = 0) = if (!model.hasCash) openApp else {
            actionStartActivity(QuickEntryActivity.intent(context, widgetId = widgetId, buttonId = buttonId))
        }
        val inner = innerWidth()
        fun labelRoom(across: Int) = columnWidth(inner, across) - BUTTON_EDGE
        val across = buttonsAcross(model.buttons) { lettersIn(labelRoom(it), fontScale) }
        // One row for Custom and Speak, and one for the line at the bottom.
        val rows = ((LocalSize.current.height.value - frameHeight() - 2 * ROW + 4f) / ROW).toInt().coerceIn(1, MOST_ROWS)
        val own = model.buttons.take(rows * across).map { button ->
            val price = button.price
            Choice(
                label = buttonLabel(button.name, price, lettersIn(labelRoom(across), fontScale)),
                description = if (price == null) "Add ${button.name} and enter the amount" else "Add ${button.name}, ${price.format()}",
                action = if (button.id in model.atOnce) {
                    actionRunCallback<QuickAddAction>(actionParametersOf(BUTTON to button.id))
                } else {
                    box(button.id)
                },
            )
        }
        val first = Choice(
            "Add your first button", "Make a button for something you often buy",
            actionStartActivity(MainActivity.buttonsIntent(context)),
        )
        val others = listOf(
            Choice("Custom", "Add another amount", box()),
            Choice("Speak", "Speak, to add, ask or change something", actionStartActivity(VoiceActivity.widgetIntent(context)), accent = true),
        )

        WidgetFrame(title, slanted) {
            Column(GlanceModifier.fillMaxWidth()) {
                (if (own.isEmpty()) listOf(listOf(first)) else own.chunked(across)).forEachIndexed { index, line ->
                    if (index > 0) Spacer(GlanceModifier.height(4.dp))
                    ButtonRow(line, if (own.isEmpty()) 1 else across)
                }
            }
            Spacer(GlanceModifier.height(4.dp))
            ButtonRow(others, 2)
            if (undoName != null) {
                Spacer(GlanceModifier.height(4.dp))
                LineWithButton("$undoName added", "Undo", "Undo $undoName", actionRunCallback<UndoAction>())
            } else if (model.suggestion != null) {
                val name = model.suggestion.name
                Spacer(GlanceModifier.height(4.dp))
                LineWithButton(
                    "$name often?", "Add button", "Make a button for $name",
                    actionRunCallback<AddSuggestionAction>(actionParametersOf(NAME to name)),
                )
            }
        }
    }
}

private fun columnWidth(width: Float, across: Int) = (width - 4f * (across - 1)) / across

/** Equal columns. A last row with fewer buttons keeps their width. */
@Composable
private fun ButtonRow(line: List<Choice>, across: Int) {
    val longest = line.maxBy { it.label.length }.label
    Row(GlanceModifier.fillMaxWidth()) {
        repeat(across) { position ->
            if (position > 0) Spacer(GlanceModifier.width(4.dp))
            val choice = line.getOrNull(position)
            if (choice == null) {
                Spacer(GlanceModifier.defaultWeight())
            } else {
                WidgetButton(
                    label = choice.label,
                    description = choice.description,
                    onClick = choice.action,
                    width = columnWidth(innerWidth(), across),
                    modifier = GlanceModifier.defaultWeight(),
                    accent = choice.accent,
                    sizedFor = longest,
                )
            }
        }
    }
}

@Composable
private fun LineWithButton(text: String, label: String, description: String, onClick: Action) {
    val width = if (label.length > 5) 116f else 96f
    val room = innerWidth() - width - 12f
    val shown = shorten(text, lettersIn(room, LocalContext.current.resources.configuration.fontScale))
    Row(
        GlanceModifier.fillMaxWidth().height(48.dp).padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            shown,
            modifier = GlanceModifier.defaultWeight(),
            style = words(fit(shown, room, 14f)),
            maxLines = 1,
        )
        WidgetButton(
            label = label,
            description = description,
            onClick = onClick,
            width = width,
            modifier = GlanceModifier.width(width.dp),
        )
    }
}

class QuickAddWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickAddWidget()
}

/** Saves what one button stands for, without opening any screen. */
class QuickAddAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        quietly {
            val graph = context.graph
            graph.ensureReady()
            val data = graph.store.snapshot.first()
            // The button may have changed since the widget was drawn. Then only the redraw is right.
            val button = data.buttons.firstOrNull { it.id == parameters[BUTTON] }
            val price = button?.price
            val account = button?.let { accountOf(it, data) }
            if (button == null || price == null || account == null) {
                QuickAddWidget().update(context, glanceId)
                return@quietly
            }
            val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)

            val now = System.currentTimeMillis()
            var generation = now
            updateAppWidgetState(context, glanceId) { prefs ->
                generation = tapGeneration(prefs[generationKey(button.id)], now)
                prefs[generationKey(button.id)] = generation
                prefs.remove(UNDO_ENTRY)
            }
            val result = graph.writer.post(
                quickExpense(
                    accountId = account.id,
                    amount = price,
                    categoryId = button.categoryId,
                    key = quickAddKey(widgetId, button.id.toString(), generation),
                    at = Instant.ofEpochMilli(now),
                    payee = button.name,
                ),
            )
            val entryId = when (result) {
                is PostResult.Posted -> result.entryId
                // The second tap of a double tap: offer to undo the entry the first one made.
                is PostResult.Duplicate -> result.entryId
                is PostResult.Rejected -> null
            }
            if (entryId != null) {
                updateAppWidgetState(context, glanceId) { prefs -> prefs[UNDO_ENTRY] = entryId }
            }
            QuickAddWidget().update(context, glanceId)
        }
    }
}

/** Turns something bought often into a button. */
class AddSuggestionAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        quietly {
            val graph = context.graph
            graph.ensureReady()
            val data = graph.store.snapshot.first()
            buttonSuggestions(data, Balances(data), Instant.now()).firstOrNull { it.name == parameters[NAME] }
                ?.let { graph.writer.saveButton(it) }
            QuickAddWidget().update(context, glanceId)
        }
    }
}

class UndoAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        quietly {
            val state = getAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId)
            val entryId = state[UNDO_ENTRY] ?: return@quietly
            val graph = context.graph
            graph.ensureReady()
            graph.writer.delete(entryId)
            updateAppWidgetState(context, glanceId) { prefs ->
                prefs.remove(UNDO_ENTRY)
                // The next tap is a new one, not a repeat of the entry just removed.
                prefs.asMap().keys.filter { it.name.startsWith(GENERATION) }.forEach { prefs.remove(it) }
            }
            QuickAddWidget().update(context, glanceId)
        }
    }
}

/** Opening the pop-up is the next action, so the undo row goes. */
internal suspend fun clearUndo(context: Context, widgetId: Int) {
    val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(widgetId)
    updateAppWidgetState(context, glanceId) { prefs -> prefs.remove(UNDO_ENTRY) }
    QuickAddWidget().update(context, glanceId)
}
