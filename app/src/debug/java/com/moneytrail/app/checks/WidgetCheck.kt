package com.moneytrail.app.checks

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.glance.Button
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.Text as GlanceText
import androidx.glance.text.TextStyle
import com.moneytrail.app.widget.BalanceWidgetReceiver
import com.moneytrail.app.widget.DuesWidgetReceiver
import com.moneytrail.app.widget.NeedsReviewWidgetReceiver
import com.moneytrail.app.widget.QuickAddWidgetReceiver
import com.moneytrail.app.widget.TodayWidgetReceiver
import kotlinx.coroutines.flow.MutableStateFlow

class CheckWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        counter.value = CheckStore(context).number("widget.count")
        provideContent {
            val count by counter.collectAsState()
            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(GlanceTheme.colors.widgetBackground)
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    GlanceText("Count: $count", style = TextStyle(color = GlanceTheme.colors.onSurface))
                    Spacer(GlanceModifier.height(4.dp))
                    Button(
                        text = "Open pop-up",
                        onClick = actionStartActivity<QuickPopupActivity>(),
                        modifier = GlanceModifier.fillMaxWidth().height(48.dp),
                    )
                    Spacer(GlanceModifier.height(4.dp))
                    Button(
                        text = "Count +1",
                        onClick = actionRunCallback<CountAction>(),
                        modifier = GlanceModifier.fillMaxWidth().height(48.dp),
                    )
                }
            }
        }
    }

    companion object {
        /** Lets a widget that is already running redraw with the new number. */
        val counter = MutableStateFlow(0L)
    }
}

class CheckWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CheckWidget()
}

/** Adds one in the background without opening any screen. */
class CountAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        CheckWidget.counter.value = CheckStore(context).addOne("widget.count")
        CheckWidget().updateAll(context)
    }
}

private val APP_WIDGETS = listOf(
    "balance" to BalanceWidgetReceiver::class.java,
    "quick add" to QuickAddWidgetReceiver::class.java,
    "dues" to DuesWidgetReceiver::class.java,
    "today" to TodayWidgetReceiver::class.java,
    "needs review" to NeedsReviewWidgetReceiver::class.java,
)

@Composable
fun WidgetCheck(store: CheckStore) {
    val context = LocalContext.current
    var pinMessage by remember { mutableStateOf("") }

    CheckCard(
        store = store,
        id = "widget",
        title = "3. Widget pop-up",
        instructions = "1. Add the widget to the home screen.\n" +
            "2. Swipe this app out of recent apps.\n" +
            "3. Tap Open pop-up. A small box with a number field and keyboard should show over the home screen.\n" +
            "4. Tap Count +1. The number should change and no screen should open.\n" +
            "5. Restart the phone and try both buttons again before opening the app.",
    ) {
        fun add(receiver: Class<*>) {
            val manager = AppWidgetManager.getInstance(context)
            val asked = manager.isRequestPinAppWidgetSupported && manager.requestPinAppWidget(
                ComponentName(context, receiver),
                null,
                null,
            )
            pinMessage = if (asked) {
                "Confirm on screen. If nothing appears, add it by hand."
            } else {
                "This launcher cannot add it from here. Add it by hand."
            }
        }
        ActionButton("Add widget to home screen") { add(CheckWidgetReceiver::class.java) }
        Text("The app's own widgets:")
        APP_WIDGETS.forEach { (name, receiver) -> ActionButton("Add $name") { add(receiver) } }
        if (pinMessage.isNotEmpty()) Text(pinMessage)
        Text("By hand: long-press the home screen, open Widgets, find MoneyTrail.")
        Text("Background counter: ${store.number("widget.count")}")
        Text(
            "Pop-up opened ${store.number("widget.popupCount")} times, " +
                "last: ${formatTime(store.number("widget.popupAt"))}",
        )
        Text(
            "Pop-up does not open? In App info, under other permissions, look for " +
                "\"Open new windows while running in the background\". Also turn on Autostart. " +
                "These names may differ by HyperOS version.",
        )
        ActionButton("Open App info") { openAppInfo(context) }
    }
}
