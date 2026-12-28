package com.spendember.app.widget

import androidx.compose.runtime.Composable
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxWidth
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import com.spendember.app.MainActivity
import com.spendember.app.core.Money
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.LedgerSnapshot
import java.time.Instant
import java.time.ZoneId

class TodayWidget : LedgerWidget<Spending>() {
    override val title = "Today"

    override fun read(data: LedgerSnapshot, balances: Balances): Spending =
        spending(balances, Instant.now(), ZoneId.systemDefault())

    @Composable
    override fun Body(model: Spending) {
        val column = innerWidth() / 2
        WidgetFrame(title, onClick = actionStartActivity<MainActivity>()) {
            Row(GlanceModifier.fillMaxWidth()) {
                Column(GlanceModifier.defaultWeight()) {
                    Figure("Spent today", model.today, column, TextAlign.Start)
                }
                Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.End) {
                    Figure("This month", model.month, column, TextAlign.End)
                }
            }
        }
    }
}

@Composable
private fun Figure(label: String, amount: Money, width: Float, align: TextAlign) {
    val text = amount.format()
    Text(
        label,
        modifier = GlanceModifier.fillMaxWidth(),
        style = words(fit(label, width, 14f), WidgetTone.muted, align = align),
        maxLines = 1,
    )
    Text(
        text,
        modifier = GlanceModifier.fillMaxWidth(),
        style = words(fit(text, width, 18f), bold = true, align = align),
        maxLines = 1,
    )
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}
