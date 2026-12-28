package com.moneytrail.app.widget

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
import com.moneytrail.app.MainActivity
import com.moneytrail.app.core.Money
import com.moneytrail.app.ledger.Balances
import com.moneytrail.app.ledger.LedgerSnapshot
import com.moneytrail.app.ui.theme.Term
import java.time.Instant
import java.time.ZoneId

class TodayWidget : LedgerWidget<Spending>() {
    override val title = "today"

    override fun read(data: LedgerSnapshot, balances: Balances): Spending =
        spending(balances, Instant.now(), ZoneId.systemDefault())

    @Composable
    override fun Body(model: Spending) {
        val column = innerWidth() / 2
        WidgetFrame(title, onClick = actionStartActivity<MainActivity>()) {
            Row(GlanceModifier.fillMaxWidth()) {
                Column(GlanceModifier.defaultWeight()) {
                    Figure("spent today", model.today, column, TextAlign.Start)
                }
                Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.End) {
                    Figure("this month", model.month, column, TextAlign.End)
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
        style = mono(fit(label, width, 14f), Term.muted, align = align),
        maxLines = 1,
    )
    Text(
        text,
        modifier = GlanceModifier.fillMaxWidth(),
        style = mono(fit(text, width, 18f), bold = true, align = align),
        maxLines = 1,
    )
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}
