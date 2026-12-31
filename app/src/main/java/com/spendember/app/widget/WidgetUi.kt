package com.spendember.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider as DayNight
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.spendember.app.AppGraph
import com.spendember.app.MainActivity
import com.spendember.app.R
import com.spendember.app.SpendemberApp
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.LedgerSnapshot
import com.spendember.app.lock.appLock
import com.spendember.app.ui.theme.DarkPalette
import com.spendember.app.ui.theme.LightPalette
import com.spendember.app.ui.theme.Palette
import com.spendember.app.ui.voice.VoiceActivity
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

internal val Context.graph: AppGraph get() = (applicationContext as SpendemberApp).graph

/**
 * Runs widget work that must never crash the app. A failure is not logged, because its message
 * could carry ledger data.
 */
internal suspend fun quietly(block: suspend () -> Unit) {
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // The widget keeps what it showed, or says "open Spendember" at its next update.
    }
}

/**
 * What every widget does: opens the ledger, follows it while running, and shows no number at all
 * when it cannot be read. Nothing from the ledger is stored outside the encrypted database.
 */
abstract class LedgerWidget<T : Any> : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    protected abstract val title: String

    /** False only for a widget that stays usable with the app lock on, and hides what it must by itself. */
    protected open val hiddenByLock = true

    /** Picks out what this widget shows. */
    protected abstract fun read(data: LedgerSnapshot, balances: Balances, lockOn: Boolean): T

    @Composable
    protected abstract fun Body(model: T)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val graph = context.graph
        // Null means the ledger could not be read.
        val models: Flow<WidgetContent<T>?> = flow<WidgetContent<T>?> {
            graph.ensureReady()
            // Also follows the app lock, so a widget that is running changes when the setting does.
            emitAll(
                graph.store.snapshot.combine(context.appLock.onFlow) { data, lockOn ->
                    widgetContent(lockOn, hiddenByLock) { read(data, Balances(data), lockOn) }
                },
            )
        }.catch { emit(null) }.flowOn(Dispatchers.IO)
        val first = models.first()
        provideContent {
            val model by models.collectAsState(first)
            when (val current = model) {
                null -> OpenApp(title)
                WidgetContent.Locked -> LockedCard(title)
                is WidgetContent.Shown -> Body(current.model)
            }
        }
    }
}

// ---------- The look ----------

/** The app's colours, which follow the phone between day and night. */
internal object WidgetTone {
    private fun tone(pick: (Palette) -> Color): ColorProvider = DayNight(pick(LightPalette), pick(DarkPalette))

    val text = tone { it.text }
    val muted = tone { it.muted }
    val faint = tone { it.faint }
    val line = tone { it.line }
    val onAccent = tone { it.onAccent }
    val accentText = tone { it.accentText }
    val warning = tone { it.warning }
    val danger = tone { it.danger }
    val info = tone { it.info }
}

/** From this height there is room for the title above a row of buttons. Lower, everything stands in one row. */
private val TALL = 168.dp

@Composable
internal fun isTall(from: Dp = TALL): Boolean = LocalSize.current.height >= from

/** From this width the edges are as wide as in the app. Narrower, the words need the room. */
private val WIDE = 250.dp

@Composable
private fun side(): Float = if (LocalSize.current.width >= WIDE) EDGE else NARROW_EDGE

/** The size left inside the frame. */
@Composable
internal fun innerWidth(): Float = LocalSize.current.width.value - 2 * side()

@Composable
internal fun innerHeight(tall: Boolean = isTall()): Float = LocalSize.current.height.value - 2 * if (tall) EDGE else LOW_EDGE

private const val EDGE = 16f
private const val NARROW_EDGE = 12f
private const val LOW_EDGE = 10f

@Composable
internal fun fontScale(): Float = LocalContext.current.resources.configuration.fontScale

internal fun words(
    size: Float,
    color: ColorProvider = WidgetTone.text,
    bold: Boolean = false,
) = TextStyle(
    color = color,
    fontSize = size.sp,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
)

/** [fitSp] with the phone's font size setting. */
@Composable
internal fun fit(text: String, widthDp: Float, maxSp: Float, heightDp: Float = Float.MAX_VALUE): Float =
    fitSp(text, widthDp, maxSp, fontScale(), heightDp)

/** A flat card. Without [tall] its content stands in the middle. Widgets can only use the phone's own fonts. */
@Composable
internal fun WidgetFrame(
    tall: Boolean = isTall(),
    onClick: Action? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val edge = if (tall) EDGE else LOW_EDGE
    val body = GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_card))
        .cornerRadius(android.R.dimen.system_app_widget_background_radius)
        .padding(horizontal = side().dp, vertical = edge.dp)
    Column(
        modifier = if (onClick == null) body else body.clickable(onClick),
        // From the top, so that buttons never move under a finger when a line is added below them.
        verticalAlignment = if (tall) Alignment.Top else Alignment.CenterVertically,
        content = content,
    )
}

/** A micro label in capitals: the first of [labels] that fits in [width]. */
@Composable
internal fun MicroLabel(width: Float, vararg labels: String, modifier: GlanceModifier = GlanceModifier) {
    val label = labelFor(labels.toList(), width, fontScale())
    Text(
        label.uppercase(),
        // Some screen readers spell out capitals.
        modifier = modifier.semantics { contentDescription = label },
        style = words(labelSp(label, width, fontScale()), WidgetTone.faint),
        maxLines = 1,
    )
}

/** The title of a tall card, with a gap below it. [end] stands at the other side, and is [endWidth] wide at most. */
@Composable
internal fun TitleRow(title: String, endWidth: Float = 0f, end: @Composable () -> Unit = {}) {
    Row(GlanceModifier.fillMaxWidth().padding(bottom = TITLE_GAP.dp), verticalAlignment = Alignment.CenterVertically) {
        MicroLabel(innerWidth() - endWidth - 8f, title, modifier = GlanceModifier.defaultWeight())
        end()
    }
}

/** What [TitleRow] takes, when nothing at its end is higher. */
@Composable
internal fun titleHeight(): Float = labelHeight(fontScale()) + TITLE_GAP

internal const val TITLE_GAP = 8f

/** [text] with a smaller, quieter rupee sign, so that the figures lead. */
@Composable
internal fun Amount(text: String, size: Float, modifier: GlanceModifier = GlanceModifier, description: String = text) {
    val figures = text.indexOf('₹') + 1
    // Letters of two sizes stand on one line only when the smaller ones are lifted.
    val lift = size * (1 - SIGN) * BELOW_LINE * fontScale()
    Row(modifier.semantics { contentDescription = description }, verticalAlignment = Alignment.Bottom) {
        Text(
            text.take(figures),
            modifier = GlanceModifier.padding(bottom = lift.dp),
            style = words(size * SIGN, WidgetTone.muted, bold = true),
            maxLines = 1,
        )
        Text(text.drop(figures), style = words(size, bold = true), maxLines = 1)
    }
}

private const val SIGN = 0.72f

/** How far a line goes on below its letters, compared to their size. */
private const val BELOW_LINE = 0.27f

/**
 * 48dp high. [width] is what it gets, so that the label is never cut. Buttons in a row
 * share their longest label as [sizedFor], so that their words are equally large.
 */
@Composable
internal fun WidgetButton(
    label: String,
    description: String,
    onClick: Action,
    width: Float,
    modifier: GlanceModifier,
    accent: Boolean = false,
    sizedFor: String = label,
) {
    Box(
        modifier.height(48.dp).cornerRadius(24.dp)
            .background(ImageProvider(if (accent) R.drawable.widget_button_orange else R.drawable.widget_button))
            .clickable(onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = words(fit(sizedFor, width - BUTTON_EDGE, 14f), if (accent) WidgetTone.onAccent else WidgetTone.text, bold = true),
            maxLines = 1,
        )
    }
}

/** What a button's edges take from its width. */
internal const val BUTTON_EDGE = 16f

internal const val MIC_WIDTH = 48f

/** Opens the voice box over the home screen. It is quiet, unless it is what the widget is for. */
@Composable
internal fun MicButton(accent: Boolean = false) {
    Box(
        GlanceModifier.width(MIC_WIDTH.dp).height(48.dp).cornerRadius(24.dp)
            .background(ImageProvider(if (accent) R.drawable.widget_button_orange else R.drawable.widget_button))
            .clickable(actionStartActivity(VoiceActivity.widgetIntent(LocalContext.current)))
            .semantics { contentDescription = "Speak, to add, ask or change something" },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            ImageProvider(R.drawable.widget_mic), contentDescription = null, GlanceModifier.size(22.dp),
            colorFilter = ColorFilter.tint(if (accent) WidgetTone.onAccent else WidgetTone.text),
        )
    }
}

/** Shown instead of amounts and names while the app lock is on. A tap goes through the lock; adding by voice works. */
@Composable
private fun LockedCard(title: String) = Notice(title, "Locked. Tap to open", WidgetTone.text) {
    Spacer(GlanceModifier.width(8.dp))
    MicButton()
}

/** Shown instead of any number when the ledger cannot be read. */
@Composable
private fun OpenApp(title: String) = Notice(title, "Open Spendember", WidgetTone.accentText)

/** [text] in place of the ledger, on a card that opens the app. [end] is as wide as the microphone and its gap. */
@Composable
private fun Notice(title: String, text: String, ink: ColorProvider, end: (@Composable () -> Unit)? = null) {
    val room = innerWidth() - if (end == null) 0f else MIC_WIDTH + 8f
    WidgetFrame(onClick = actionStartActivity<MainActivity>()) {
        if (isTall()) {
            TitleRow(title)
            Spacer(GlanceModifier.defaultWeight())
        }
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight()) {
                if (!isTall()) MicroLabel(room, title)
                val size = fit(text, room, NOTICE, innerHeight() - labelHeight(fontScale()))
                Text(text, style = words(size, ink, bold = true), maxLines = 1)
            }
            end?.invoke()
        }
    }
}

private const val NOTICE = 16f
