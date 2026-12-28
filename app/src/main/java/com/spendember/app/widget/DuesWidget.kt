package com.spendember.app.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.Text
import com.spendember.app.MainActivity
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.LedgerSnapshot

private const val BUTTON_WIDTH = 116f

/** One row and the gap above it. */
private const val ROW_HEIGHT = 54f

class DuesWidget : LedgerWidget<List<Receivable>>() {
    override val title = "Who owes"
    override val slanted = "you"

    override fun read(data: LedgerSnapshot, balances: Balances, lockOn: Boolean): List<Receivable> = receivables(balances)

    @Composable
    override fun Body(model: List<Receivable>) {
        val context = LocalContext.current
        // At most 10 children fit in a widget column.
        val fits = ((LocalSize.current.height.value - frameHeight()) / ROW_HEIGHT).toInt().coerceIn(2, 8)
        val room = innerWidth() - BUTTON_WIDTH - 8f
        WidgetFrame(title, slanted, onClick = if (model.isEmpty()) actionStartActivity<MainActivity>() else null) {
            if (model.isEmpty()) {
                Text("No dues", style = words(14f, WidgetTone.muted))
            }
            // The last row is for the microphone, and says how many people are left out.
            val people = model.take(fits - 1)
            people.forEachIndexed { index, due ->
                Column(GlanceModifier.fillMaxWidth()) {
                    if (index > 0) {
                        Spacer(GlanceModifier.height(2.dp))
                        Spacer(GlanceModifier.fillMaxWidth().height(1.dp).background(WidgetTone.line))
                        Spacer(GlanceModifier.height(3.dp))
                    }
                    Row(
                        GlanceModifier.fillMaxWidth().height(48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(GlanceModifier.defaultWeight()) {
                            Text(due.name, style = words(16f, bold = true), maxLines = 1)
                            val amount = due.amount.format()
                            Text(
                                amount,
                                style = words(fit(amount, room, 14f), WidgetTone.warning, bold = true),
                                maxLines = 1,
                            )
                        }
                        Spacer(GlanceModifier.width(8.dp))
                        WidgetButton(
                            label = "Received",
                            description = "Record money received from ${due.name}",
                            onClick = actionStartActivity(
                                QuickEntryActivity.intent(context, personId = due.personId),
                            ),
                            width = BUTTON_WIDTH,
                            modifier = GlanceModifier.width(BUTTON_WIDTH.dp),
                            accent = true,
                        )
                    }
                }
            }
            val more = model.size - people.size
            Row(
                GlanceModifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (more > 0) "and $more more" else "",
                    modifier = GlanceModifier.defaultWeight(),
                    style = words(14f, WidgetTone.muted),
                    maxLines = 1,
                )
                MicButton()
            }
        }
    }
}

class DuesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DuesWidget()
}
