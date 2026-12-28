package com.moneytrail.app.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.width
import androidx.glance.text.Text
import com.moneytrail.app.MainActivity
import com.moneytrail.app.ledger.Balances
import com.moneytrail.app.ledger.LedgerSnapshot
import com.moneytrail.app.ui.theme.Term

private const val BUTTON_WIDTH = 116f

/** One row and its dividing line. */
private const val ROW_HEIGHT = 49f

class DuesWidget : LedgerWidget<List<Receivable>>() {
    override val title = "dues"

    override fun read(data: LedgerSnapshot, balances: Balances): List<Receivable> = receivables(balances)

    @Composable
    override fun Body(model: List<Receivable>) {
        val context = LocalContext.current
        // At most 10 children fit in a widget column.
        val fits = ((LocalSize.current.height.value - frameHeight()) / ROW_HEIGHT).toInt().coerceIn(2, 8)
        val room = innerWidth() - BUTTON_WIDTH - 8f
        WidgetFrame(title, onClick = if (model.isEmpty()) actionStartActivity<MainActivity>() else null) {
            if (model.isEmpty()) {
                Text("no dues", style = mono(14f, Term.muted))
            }
            model.take(fits).forEachIndexed { index, due ->
                Column(GlanceModifier.fillMaxWidth()) {
                    if (index > 0) Spacer(GlanceModifier.fillMaxWidth().height(1.dp).fill(Term.border))
                    Row(
                        GlanceModifier.fillMaxWidth().height(48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(GlanceModifier.defaultWeight()) {
                            Text(due.name, style = mono(16f, bold = true), maxLines = 1)
                            val amount = due.amount.format()
                            Text(
                                amount,
                                style = mono(fit(amount, room, 14f), Term.amber, bold = true),
                                maxLines = 1,
                            )
                        }
                        Spacer(GlanceModifier.width(8.dp))
                        WidgetButton(
                            label = "received",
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
        }
    }
}

class DuesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DuesWidget()
}
