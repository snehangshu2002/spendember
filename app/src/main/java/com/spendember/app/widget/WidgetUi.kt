package com.spendember.app.widget

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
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
import androidx.glance.text.FontFamily
import androidx.glance.text.FontStyle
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

    /** The title is a bold word and a slanted one. */
    protected abstract val title: String
    protected abstract val slanted: String

    /** False only for a widget that stays usable with the app lock on, and hides what it must by itself. */
    protected open val hiddenByLock = true

    /** The card it keeps when the lock hides it. */
    internal open val lockedCard: Card get() = Card.PAPER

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
                null -> OpenApp(title, slanted)
                WidgetContent.Locked -> LockedCard(title, slanted, lockedCard)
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
    val outline = tone { it.outline }
    val line = tone { it.line }
    val onAccent = tone { it.onAccent }
    val accentText = tone { it.accentText }
    val warning = tone { it.warning }
}

/** Below this height the title goes, so that the buttons still fit. */
private val COMPACT_BELOW = 216.dp

@Composable
internal fun isCompact(): Boolean = LocalSize.current.height < COMPACT_BELOW

/** Tall enough for large figures, which then stand at the bottom of the card. */
@Composable
internal fun isTall(): Boolean = !isCompact()

/** The width left inside the frame. */
@Composable
internal fun innerWidth(): Float = LocalSize.current.width.value - 2 * SIDE - SHADOW

/** The height the frame takes for itself. */
@Composable
internal fun frameHeight(): Float = SHADOW + if (isCompact()) 2 * COMPACT_EDGE else 2 * EDGE + TITLE

private const val SIDE = 14f
private const val EDGE = 14f
private const val COMPACT_EDGE = 10f
private const val TITLE = 28f

/** The hard shadow and the paper rim, as in the card shapes. */
private const val SHADOW = 6f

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
internal fun fit(text: String, widthDp: Float, maxSp: Float): Float =
    fitSp(text, widthDp, maxSp, LocalContext.current.resources.configuration.fontScale)

/** What a card is made of, and the ink for its title. */
internal enum class Card(@param:DrawableRes val shape: Int) {
    PAPER(R.drawable.widget_card),
    ORANGE(R.drawable.widget_card_orange),
    WARNING(R.drawable.widget_card_warning);

    val ink: ColorProvider
        get() = when (this) {
            PAPER -> WidgetTone.text
            ORANGE -> WidgetTone.onAccent
            WARNING -> WidgetTone.warning
        }
}

/**
 * A card with a pen line and a hard shadow. Its title, a bold word and a slanted one, is left out where
 * there is little room. Widgets can only use the phone's own fonts.
 */
@Composable
internal fun WidgetFrame(
    title: String,
    slanted: String,
    card: Card = Card.PAPER,
    onClick: Action? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val compact = isCompact()
    val edge = if (compact) COMPACT_EDGE else EDGE
    val body = GlanceModifier.fillMaxSize().background(ImageProvider(card.shape))
        .cornerRadius(android.R.dimen.system_app_widget_background_radius)
        .padding(start = SIDE.dp, top = edge.dp, end = (SIDE + SHADOW).dp, bottom = (edge + SHADOW).dp)
    Column(
        modifier = if (onClick == null) body else body.clickable(onClick),
        // From the top, so that buttons never move under a finger when a line is added below them.
        verticalAlignment = if (compact) Alignment.CenterVertically else Alignment.Top,
    ) {
        if (!compact) {
            Row(GlanceModifier.height(TITLE.dp)) {
                Text("$title ", style = words(16f, card.ink, bold = true), maxLines = 1)
                Text(
                    slanted,
                    style = TextStyle(card.ink, 17.sp, fontStyle = FontStyle.Italic, fontFamily = FontFamily.Serif),
                    maxLines = 1,
                )
            }
        }
        content()
    }
}

/**
 * At least 48dp high, with its shadow. [width] is what it gets, so that the label is never cut. Buttons in a row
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
            .clickable(onClick).semantics { contentDescription = description }
            .padding(end = 3.dp, bottom = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = words(fit(sizedFor, width - BUTTON_EDGE, 14f), if (accent) WidgetTone.onAccent else WidgetTone.text, bold = true),
            maxLines = 1,
        )
    }
}

/** What a button's edges and shadow take from its width. */
internal const val BUTTON_EDGE = 19f

internal const val MIC_WIDTH = 51f

/** Opens the voice box over the home screen. */
@Composable
internal fun MicButton() {
    Box(
        GlanceModifier.width(MIC_WIDTH.dp).height(48.dp).cornerRadius(24.dp)
            .background(ImageProvider(R.drawable.widget_button_orange))
            .clickable(actionStartActivity(VoiceActivity.widgetIntent(LocalContext.current)))
            .semantics { contentDescription = "Speak, to add, ask or change something" }
            .padding(end = 3.dp, bottom = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            ImageProvider(R.drawable.widget_mic), contentDescription = null, GlanceModifier.size(22.dp),
            colorFilter = ColorFilter.tint(WidgetTone.onAccent),
        )
    }
}

/** Shown instead of amounts and names while the app lock is on. A tap goes through the lock; adding by voice works. */
@Composable
private fun LockedCard(title: String, slanted: String, card: Card) {
    WidgetFrame(title, slanted, card, onClick = actionStartActivity<MainActivity>()) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val label = "Locked. Tap to open"
            Text(
                label,
                modifier = GlanceModifier.defaultWeight(),
                style = words(fit(label, innerWidth() - MIC_WIDTH - 8f, 14f), card.ink, bold = true),
                maxLines = 1,
            )
            Spacer(GlanceModifier.width(8.dp))
            MicButton()
        }
    }
}

/** Shown instead of any number when the ledger cannot be read. */
@Composable
private fun OpenApp(title: String, slanted: String) {
    WidgetFrame(title, slanted, onClick = actionStartActivity<MainActivity>()) {
        Text("Open Spendember", style = words(14f, WidgetTone.accentText, bold = true))
    }
}
