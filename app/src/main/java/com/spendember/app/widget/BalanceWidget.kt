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
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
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

private const val BUTTON_WIDTH = 56f
private const val AMOUNT = 24f
private const val TALL_AMOUNT = 40f

/** The app's mark and the gap after it, where the widget is wide enough. */
private const val MARK = 52f
private val MARK_FROM = 320.dp
private const val TALL_MARK = 32f

class BalanceWidget : LedgerWidget<Money>() {
    override val title = "Available now"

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

        val text = balanceText(model, shown)
        val toggle = actionRunCallback<ToggleBalanceAction>(actionParametersOf(SHOW to !shown))
        val description = if (shown) "Available now $text" else "Balance hidden"

        @Composable
        fun Toggle(width: Float, modifier: GlanceModifier) = WidgetButton(
            label = if (shown) "Hide" else "Show",
            description = if (shown) "Hide balance" else "Show balance",
            onClick = toggle,
            width = width,
            modifier = modifier,
        )
        WidgetFrame {
            if (isTall()) {
                TitleRow(title, TALL_MARK) { Mark(TALL_MARK) }
                Spacer(GlanceModifier.defaultWeight())
                val room = innerHeight() - TALL_MARK - TITLE_GAP - 8f - 48f
                Amount(
                    text, fit(text, innerWidth(), TALL_AMOUNT, room),
                    GlanceModifier.fillMaxWidth().clickable(toggle), description,
                )
                Spacer(GlanceModifier.height(8.dp))
                Row(GlanceModifier.fillMaxWidth()) {
                    Toggle(innerWidth() - MIC_WIDTH - 8f, GlanceModifier.defaultWeight())
                    Spacer(GlanceModifier.width(8.dp))
                    MicButton()
                }
            } else {
                val mark = LocalSize.current.width >= MARK_FROM
                val room = innerWidth() - BUTTON_WIDTH - MIC_WIDTH - 14f - if (mark) MARK else 0f
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (mark) {
                        Mark(MARK - 12f)
                        Spacer(GlanceModifier.width(12.dp))
                    }
                    Column(
                        GlanceModifier.defaultWeight().clickable(toggle).semantics { contentDescription = description },
                    ) {
                        MicroLabel(room, title, "Balance")
                        Amount(text, fit(text, room, AMOUNT, innerHeight() - labelHeight(fontScale())))
                    }
                    Spacer(GlanceModifier.width(8.dp))
                    Toggle(BUTTON_WIDTH, GlanceModifier.width(BUTTON_WIDTH.dp))
                    Spacer(GlanceModifier.width(6.dp))
                    MicButton()
                }
            }
        }
    }
}

@Composable
private fun Mark(size: Float) =
    Image(ImageProvider(R.drawable.widget_mark), contentDescription = null, GlanceModifier.size(size.dp))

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
