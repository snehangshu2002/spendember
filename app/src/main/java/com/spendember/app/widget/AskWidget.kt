package com.spendember.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.width
import androidx.glance.text.Text
import com.spendember.app.ui.voice.VoiceActivity

private val TYPE_FROM = 250.dp
private const val TYPE_WIDTH = 72f

/** One microphone to add, ask or change something. It reads nothing from the ledger, so it shows nothing private. */
class AskWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent { Ask() }
}

@Composable
private fun Ask() {
    val context = LocalContext.current
    val typing = LocalSize.current.width >= TYPE_FROM
    val room = innerWidth() - MIC_WIDTH - 8f - if (typing) TYPE_WIDTH + 6f else 0f
    WidgetFrame("Say it", "or ask", onClick = actionStartActivity(VoiceActivity.widgetIntent(context))) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight()) {
                val lines = if (isCompact()) listOf("Say it", "or ask") else listOf("Add, ask", "or change")
                lines.forEachIndexed { index, line ->
                    Text(line, style = words(fit(line, room, 16f), if (index == 0) WidgetTone.text else WidgetTone.muted, bold = index == 0), maxLines = 1)
                }
            }
            Spacer(GlanceModifier.width(8.dp))
            if (typing) {
                WidgetButton(
                    label = "Type",
                    description = "Type instead of speaking",
                    onClick = actionStartActivity(VoiceActivity.widgetIntent(context, typing = true)),
                    width = TYPE_WIDTH,
                    modifier = GlanceModifier.width(TYPE_WIDTH.dp),
                )
                Spacer(GlanceModifier.width(6.dp))
            }
            MicButton()
        }
    }
}

class AskWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AskWidget()
}
