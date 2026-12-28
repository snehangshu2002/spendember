package com.spendember.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.Text
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.spendember.app.core.Money
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.LedgerSnapshot
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay

// Widget state holds only the time until which the balance may show, never the balance.
private val SHOWN_UNTIL = longPreferencesKey("shownUntil")
private val SHOW = ActionParameters.Key<Boolean>("show")

private const val BUTTON_WIDTH = 84f

class BalanceWidget : LedgerWidget<Money>() {
    override val title = "Balance"

    override fun read(data: LedgerSnapshot, balances: Balances): Money = balances.availableNow

    @Composable
    override fun Body(model: Money) {
        val until = currentState(SHOWN_UNTIL) ?: 0L
        var expired by remember(until) { mutableStateOf(false) }
        val shown = !expired && isShown(until, System.currentTimeMillis())
        // Hides again while this session is still running. HideBalanceWorker covers the rest.
        LaunchedEffect(until) {
            delay(until - System.currentTimeMillis())
            expired = true
        }

        val text = balanceText(model, shown)
        val toggle = actionRunCallback<ToggleBalanceAction>(actionParametersOf(SHOW to !shown))
        val room = innerWidth() - BUTTON_WIDTH - 8f
        WidgetFrame(title) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text,
                    modifier = GlanceModifier.defaultWeight().clickable(toggle)
                        .semantics { contentDescription = if (shown) "Available now $text" else "Balance hidden" },
                    style = words(fit(text, room, 22f), bold = true),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.width(8.dp))
                WidgetButton(
                    label = if (shown) "Hide" else "Show",
                    description = if (shown) "Hide balance" else "Show balance",
                    onClick = toggle,
                    width = BUTTON_WIDTH,
                    modifier = GlanceModifier.width(BUTTON_WIDTH.dp),
                    accent = true,
                )
            }
        }
    }
}

class BalanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BalanceWidget()
}

class ToggleBalanceAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        quietly {
            // The button says what it does, so a late "hide" tap can never show the balance.
            val show = parameters[SHOW] == true
            updateAppWidgetState(context, glanceId) { prefs ->
                if (show) {
                    prefs[SHOWN_UNTIL] = System.currentTimeMillis() + SHOW_MILLIS
                } else {
                    prefs.remove(SHOWN_UNTIL)
                }
            }
            BalanceWidget().update(context, glanceId)
            if (show) {
                WorkManager.getInstance(context).enqueueUniqueWork(
                    "widget.hideBalance",
                    ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<HideBalanceWorker>()
                        .setInitialDelay(SHOW_MILLIS + 500, TimeUnit.MILLISECONDS)
                        .build(),
                )
            }
        }
    }
}

/** Forgets "show" once its time is over, which also makes a running widget redraw. */
internal suspend fun hideExpiredBalances(context: Context) {
    val now = System.currentTimeMillis()
    GlanceAppWidgetManager(context).getGlanceIds(BalanceWidget::class.java).forEach { id ->
        updateAppWidgetState(context, id) { prefs ->
            val until = prefs[SHOWN_UNTIL]
            if (until != null && !isShown(until, now)) prefs.remove(SHOWN_UNTIL)
        }
    }
}

class HideBalanceWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        quietly {
            hideExpiredBalances(applicationContext)
            BalanceWidget().updateAll(applicationContext)
        }
        return Result.success()
    }
}
