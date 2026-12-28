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
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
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
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.Text
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.spendember.app.R
import com.spendember.app.core.Money
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.LedgerSnapshot
import com.spendember.app.lock.appLock
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay

// Widget state holds only the time until which the balance may show, never the balance.
private val SHOWN_UNTIL = longPreferencesKey("shownUntil")
private val SHOW = ActionParameters.Key<Boolean>("show")

private const val BUTTON_WIDTH = 64f

/** The coin and the gap after it, where the widget is wide enough. */
private const val COIN = 52f
private val COIN_FROM = 340.dp

class BalanceWidget : LedgerWidget<Money>() {
    override val title = "Available"
    override val slanted = "now"
    override val lockedCard = Card.ORANGE

    override fun read(data: LedgerSnapshot, balances: Balances, lockOn: Boolean): Money = balances.availableNow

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

        val tall = isTall()
        val coin = !tall && LocalSize.current.width >= COIN_FROM
        val text = balanceText(model, shown)
        val toggle = actionRunCallback<ToggleBalanceAction>(actionParametersOf(SHOW to !shown))
        val room = innerWidth() - BUTTON_WIDTH - MIC_WIDTH - 14f - if (coin) COIN else 0f
        WidgetFrame(title, slanted, Card.ORANGE) {
            if (tall) {
                Row(GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                    Image(ImageProvider(R.drawable.coin), contentDescription = null, GlanceModifier.size(72.dp))
                }
                Spacer(GlanceModifier.defaultWeight())
            }
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (coin) {
                    Image(ImageProvider(R.drawable.coin), contentDescription = null, GlanceModifier.size((COIN - 10f).dp))
                    Spacer(GlanceModifier.width(10.dp))
                }
                Text(
                    text,
                    modifier = GlanceModifier.defaultWeight().clickable(toggle)
                        .semantics { contentDescription = if (shown) "Available now $text" else "Balance hidden" },
                    style = words(fit(text, room, if (tall) 32f else 24f), WidgetTone.onAccent, bold = true),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.width(8.dp))
                WidgetButton(
                    label = if (shown) "Hide" else "Show",
                    description = if (shown) "Hide balance" else "Show balance",
                    onClick = toggle,
                    width = BUTTON_WIDTH,
                    modifier = GlanceModifier.width(BUTTON_WIDTH.dp),
                )
                Spacer(GlanceModifier.width(6.dp))
                MicButton()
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
            // With the app lock on, a widget drawn before it cannot show it either.
            val show = parameters[SHOW] == true && !context.appLock.isOn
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
