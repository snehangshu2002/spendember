package com.spendember.app.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.width
import androidx.glance.text.Text
import com.spendember.app.MainActivity
import com.spendember.app.core.Money
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.LedgerSnapshot
import java.time.Instant
import java.time.ZoneId

/** The line between the two figures, and the space after it. */
private const val GAP = 16f

class TodayWidget : LedgerWidget<Spending>() {
    override val title = "Your"
    override val slanted = "spending"

    override fun read(data: LedgerSnapshot, balances: Balances, lockOn: Boolean): Spending =
        spending(data, balances, Instant.now(), ZoneId.systemDefault())

    @Composable
    override fun Body(model: Spending) {
        val column = (innerWidth() - GAP - MIC_WIDTH - 6f) / 2
        WidgetFrame(title, slanted, onClick = actionStartActivity<MainActivity>()) {
            if (isTall()) {
                Spacer(GlanceModifier.defaultWeight())
                if (model.top.isNotEmpty()) {
                    val most = "Most on " + model.top.joinToString(", ") { (name, amount) -> "$name ${amount.format()}" }
                    Text(most, style = words(fit(most, innerWidth(), 14f), WidgetTone.muted), maxLines = 1)
                    Spacer(GlanceModifier.height(8.dp))
                }
            }
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    Figure("Spent today", model.today, column)
                }
                Spacer(GlanceModifier.width(2.dp).height(if (isTall()) 54.dp else 40.dp).background(WidgetTone.outline))
                Spacer(GlanceModifier.width((GAP - 2f).dp))
                Column(GlanceModifier.defaultWeight()) {
                    Figure("This month", model.month, column)
                }
                Spacer(GlanceModifier.width(6.dp))
                MicButton()
            }
        }
    }
}

@Composable
private fun Figure(label: String, amount: Money, width: Float) {
    val text = amount.format()
    Text(
        label,
        modifier = GlanceModifier.fillMaxWidth(),
        style = words(fit(label, width, 14f), WidgetTone.muted),
        maxLines = 1,
    )
    Text(
        text,
        modifier = GlanceModifier.fillMaxWidth(),
        style = words(fit(text, width, if (isTall()) 26f else 20f), bold = true),
        maxLines = 1,
    )
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}
