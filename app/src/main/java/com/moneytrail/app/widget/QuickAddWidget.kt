package com.moneytrail.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalGlanceId
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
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
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.Text
import com.moneytrail.app.MainActivity
import com.moneytrail.app.ledger.Balances
import com.moneytrail.app.ledger.LedgerSnapshot
import com.moneytrail.app.ledger.PostResult
import com.moneytrail.app.ledger.Source
import com.moneytrail.app.ui.theme.Term
import java.time.Instant
import kotlinx.coroutines.flow.first

// Widget state holds only tap generations and the id of the entry that can be undone.
private val UNDO_ENTRY = longPreferencesKey("undoEntry")
private fun generationKey(itemId: String) = longPreferencesKey("tapGeneration.$itemId")
private val ITEM = ActionParameters.Key<String>("item")

data class QuickAddModel(
    val hasCash: Boolean,
    /** Payee of each live entry made by a widget, to name the one that can be undone. */
    val added: Map<Long, String>,
)

private data class Choice(val label: String, val description: String, val action: Action, val accent: Boolean)

class QuickAddWidget : LedgerWidget<QuickAddModel>() {
    override val title = "quick add"

    override fun read(data: LedgerSnapshot, balances: Balances) = QuickAddModel(
        hasCash = cashAccount(data) != null,
        added = balances.liveEntries.filter { it.source == Source.WIDGET }
            .associate { it.id to it.payee.orEmpty() },
    )

    @Composable
    override fun Body(model: QuickAddModel) {
        val context = LocalContext.current
        val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(LocalGlanceId.current)
        val undoName = currentState(UNDO_ENTRY)?.let { model.added[it] }?.lowercase()

        // Without a cash account there is nothing to save into, so every button opens the app.
        val openApp = actionStartActivity<MainActivity>()
        val choices = FAVOURITES.map { item ->
            Choice(
                label = "${item.name.lowercase()} ${item.price.format()}",
                description = "Add ${item.name}, ${item.price.paise / 100} rupees",
                action = if (model.hasCash) {
                    actionRunCallback<QuickAddAction>(actionParametersOf(ITEM to item.id))
                } else {
                    openApp
                },
                accent = false,
            )
        } + Choice(
            label = "custom",
            description = "Add another amount",
            action = if (model.hasCash) {
                actionStartActivity(QuickEntryActivity.intent(context, widgetId = widgetId))
            } else {
                openApp
            },
            accent = true,
        )

        val column = (innerWidth() - 4f) / 2
        WidgetFrame(title) {
            choices.chunked(2).forEachIndexed { index, line ->
                if (index > 0) Spacer(GlanceModifier.height(4.dp))
                Row(GlanceModifier.fillMaxWidth()) {
                    line.forEachIndexed { position, choice ->
                        if (position > 0) Spacer(GlanceModifier.width(4.dp))
                        WidgetButton(
                            label = choice.label,
                            description = choice.description,
                            onClick = choice.action,
                            width = column,
                            modifier = GlanceModifier.defaultWeight(),
                            accent = choice.accent,
                        )
                    }
                    if (line.size == 1) {
                        Spacer(GlanceModifier.width(4.dp))
                        Spacer(GlanceModifier.defaultWeight())
                    }
                }
            }
            if (undoName != null) {
                Spacer(GlanceModifier.height(4.dp))
                UndoRow(undoName)
            }
        }
    }
}

@Composable
private fun UndoRow(name: String) {
    // 50dp with the border, so that the undo target inside keeps 48dp.
    Box(GlanceModifier.fillMaxWidth().height(50.dp).fill(Term.border).padding(1.dp)) {
        Row(
            GlanceModifier.fillMaxSize().fill(Term.surface).padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val added = "$name added"
            Text(
                added,
                modifier = GlanceModifier.defaultWeight(),
                style = mono(fit(added, innerWidth() - 108f, 14f)),
                maxLines = 1,
            )
            Box(
                GlanceModifier.width(96.dp).fillMaxHeight().clickable(actionRunCallback<UndoAction>())
                    .semantics { contentDescription = "Undo $name" },
                contentAlignment = Alignment.Center,
            ) {
                Text("[ undo ]", style = mono(14f, Term.green, bold = true), maxLines = 1)
            }
        }
    }
}

class QuickAddWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickAddWidget()
}

/** Saves one favourite from cash, without opening any screen. */
class QuickAddAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        quietly {
            val item = FAVOURITES.firstOrNull { it.id == parameters[ITEM] } ?: return@quietly
            val graph = context.graph
            graph.ensureReady()
            val data = graph.store.snapshot.first()
            val cash = cashAccount(data) ?: return@quietly
            val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)

            val now = System.currentTimeMillis()
            var generation = now
            updateAppWidgetState(context, glanceId) { prefs ->
                generation = tapGeneration(prefs[generationKey(item.id)], now)
                prefs[generationKey(item.id)] = generation
                prefs.remove(UNDO_ENTRY)
            }
            val result = graph.writer.post(
                cashExpense(
                    cashId = cash.id,
                    amount = item.price,
                    categoryId = categoryId(data, item.category),
                    key = quickAddKey(widgetId, item.id, generation),
                    at = Instant.ofEpochMilli(now),
                    payee = item.name,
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
                FAVOURITES.forEach { prefs.remove(generationKey(it.id)) }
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
