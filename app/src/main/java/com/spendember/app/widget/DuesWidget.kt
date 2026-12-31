package com.spendember.app.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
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
import androidx.glance.layout.width
import androidx.glance.text.Text
import com.spendember.app.MainActivity
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.LedgerSnapshot

private const val BUTTON_WIDTH = 100f

/** The row with the title. */
private const val TOP = 48f

/** One row, and what it is with the gap above it. */
private const val ROW = 48f
private const val ROW_HEIGHT = 54f

/** Font sizes. */
private const val NAME = 15f
private const val AMOUNT = 13f

class DuesWidget : LedgerWidget<List<Receivable>>() {
    override val title = "Who owes you"

    override fun read(data: LedgerSnapshot, balances: Balances, lockOn: Boolean): List<Receivable> = receivables(balances)

    @Composable
    override fun Body(model: List<Receivable>) {
        val context = LocalContext.current
        // The first row is for the title and the microphone. At most 10 children fit in a widget column.
        val fits = ((innerHeight() - TOP) / ROW_HEIGHT).toInt().coerceIn(1, 7)
        val room = innerWidth() - BUTTON_WIDTH - 8f
        val shrink = squeeze(ROW, fontScale(), NAME, AMOUNT)
        val people = model.take(fits)
        val more = model.size - people.size
        WidgetFrame(onClick = if (model.isEmpty()) actionStartActivity<MainActivity>() else null) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    val width = innerWidth() - MIC_WIDTH - 8f
                    MicroLabel(width, title)
                    val note = if (model.isEmpty()) "No dues" else if (more > 0) "and $more more" else null
                    if (note != null) {
                        val size = fit(note, width, AMOUNT, TOP - labelHeight(fontScale()))
                        Text(note, style = words(size, WidgetTone.muted), maxLines = 1)
                    }
                }
                MicButton()
            }
            people.forEachIndexed { index, due ->
                Column(GlanceModifier.fillMaxWidth()) {
                    Spacer(GlanceModifier.height(2.dp))
                    Spacer(
                        GlanceModifier.fillMaxWidth().height(1.dp)
                            .let { if (index > 0) it.background(WidgetTone.line) else it },
                    )
                    Spacer(GlanceModifier.height(3.dp))
                    Row(
                        GlanceModifier.fillMaxWidth().height(ROW.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(GlanceModifier.defaultWeight()) {
                            Text(due.name, style = words(NAME * shrink), maxLines = 1)
                            val amount = due.amount.format() + if (due.late) " late" else ""
                            Text(
                                amount,
                                style = words(
                                    fit(amount, room, AMOUNT * shrink),
                                    if (due.late) WidgetTone.danger else WidgetTone.warning,
                                    bold = true,
                                ),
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
