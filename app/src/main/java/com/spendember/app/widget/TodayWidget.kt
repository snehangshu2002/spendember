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
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.LedgerSnapshot
import java.time.Instant
import java.time.ZoneId

/** The line between the two figures, and the space after it. */
private const val GAP = 16f
private const val FIGURE = 20f
private const val TALL_FIGURE = 28f

/** The line on what most was spent on, and the space after it. */
private const val MOST = 13f
private const val MOST_GAP = 12f

class TodayWidget : LedgerWidget<Spending>() {
    override val title = "Your spending"

    override fun read(data: LedgerSnapshot, balances: Balances, lockOn: Boolean): Spending =
        spending(data, balances, Instant.now(), ZoneId.systemDefault())

    @Composable
    override fun Body(model: Spending) {
        val tall = isTall()
        // The microphone stands beside the title, or beside the figures where there is no title.
        val column = (innerWidth() - GAP - if (tall) 0f else MIC_WIDTH + 6f) / 2
        // What is left for the two figures and the line above them.
        val low = innerHeight() - if (tall) MIC_WIDTH + TITLE_GAP else 0f
        val hasRoom = tall && low >= labelHeight(fontScale()) + linesHeight(fontScale(), MOST, FIGURE) + MOST_GAP
        val most = if (hasRoom) mostLine(model.top, innerWidth(), fontScale()) else null
        val height = low - labelHeight(fontScale()) - if (most == null) 0f else linesHeight(fontScale(), MOST) + MOST_GAP
        val largest = if (tall) TALL_FIGURE else FIGURE
        // Both as large as the longer one can be.
        val size = listOf(model.today, model.month).minOf { fit(it.format(), column, largest, height) }
        WidgetFrame(onClick = actionStartActivity<MainActivity>()) {
            if (tall) {
                TitleRow(title, MIC_WIDTH) { MicButton() }
                Spacer(GlanceModifier.defaultWeight())
                if (most != null) {
                    Text(most, style = words(fit(most, innerWidth(), MOST), WidgetTone.muted), maxLines = 1)
                    Spacer(GlanceModifier.height(MOST_GAP.dp))
                }
            }
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    MicroLabel(column, "Spent today", "Today")
                    Amount(model.today.format(), size)
                }
                Spacer(GlanceModifier.width(1.dp).height(40.dp).background(WidgetTone.line))
                Spacer(GlanceModifier.width((GAP - 1f).dp))
                Column(GlanceModifier.defaultWeight()) {
                    MicroLabel(column, "This month", "Month")
                    Amount(model.month.format(), size)
                }
                if (!tall) {
                    Spacer(GlanceModifier.width(6.dp))
                    MicButton()
                }
            }
        }
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}
