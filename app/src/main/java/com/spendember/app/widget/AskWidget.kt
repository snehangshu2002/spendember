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
    val tall = isTall()
    WidgetFrame(onClick = actionStartActivity(VoiceActivity.widgetIntent(context))) {
        if (tall) {
            TitleRow("Say it or ask")
            Spacer(GlanceModifier.defaultWeight())
        }
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight()) {
                val (first, second) = if (tall) "Add, ask" to "or change" else "Say it" to "or ask"
                val large = if (tall) 20f else 16f
                val small = if (tall) 16f else 14f
                val shrink = squeeze(innerHeight() - if (tall) titleHeight() else 0f, fontScale(), large, small)
                Text(first, style = words(fit(first, room, large * shrink), bold = true), maxLines = 1)
                Text(second, style = words(fit(second, room, small * shrink), WidgetTone.muted), maxLines = 1)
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
            MicButton(accent = true)
        }
    }
}

class AskWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AskWidget()
}
