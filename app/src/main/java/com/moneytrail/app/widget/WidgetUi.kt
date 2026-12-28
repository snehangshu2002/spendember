package com.moneytrail.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.moneytrail.app.AppGraph
import com.moneytrail.app.MainActivity
import com.moneytrail.app.MoneyTrailApp
import com.moneytrail.app.ledger.Balances
import com.moneytrail.app.ledger.LedgerSnapshot
import com.moneytrail.app.ui.theme.Term
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

internal val Context.graph: AppGraph get() = (applicationContext as MoneyTrailApp).graph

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
        // The widget keeps what it showed, or says "open MoneyTrail" at its next update.
    }
}

/**
 * What every widget does: opens the ledger, follows it while running, and shows no number at all
 * when it cannot be read. Nothing from the ledger is stored outside the encrypted database.
 */
abstract class LedgerWidget<T : Any> : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    protected abstract val title: String

    /** Picks out what this widget shows. */
    protected abstract fun read(data: LedgerSnapshot, balances: Balances): T

    @Composable
    protected abstract fun Body(model: T)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val graph = context.graph
        // Null means the ledger could not be read.
        val models: Flow<T?> = flow<T?> {
            graph.ensureReady()
            emitAll(graph.store.snapshot.map { read(it, Balances(it)) })
        }.catch { emit(null) }.flowOn(Dispatchers.IO)
        val first = models.first()
        provideContent {
            val model by models.collectAsState(first)
            val current = model
            if (current == null) OpenApp(title) else Body(current)
        }
    }
}

// ---------- The terminal look ----------

/** Below this height the frame gets thinner, so that the buttons still fit. */
private val COMPACT_BELOW = 204.dp

@Composable
internal fun isCompact(): Boolean = LocalSize.current.height < COMPACT_BELOW

/** The width left inside the frame. */
@Composable
internal fun innerWidth(): Float = LocalSize.current.width.value - if (isCompact()) 26f else 34f

/** The height the frame takes for itself. */
@Composable
internal fun frameHeight(): Float = if (isCompact()) 25f else 43f

internal fun mono(size: Float, color: Color = Term.text, bold: Boolean = false, align: TextAlign? = null) =
    TextStyle(
        color = ColorProvider(color),
        fontSize = size.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
        fontFamily = FontFamily.Monospace,
        textAlign = align,
    )

/** [fitSp] with the phone's font size setting. */
@Composable
internal fun fit(text: String, widthDp: Float, maxSp: Float): Float =
    fitSp(text, widthDp, maxSp, LocalContext.current.resources.configuration.fontScale)

internal fun GlanceModifier.fill(color: Color): GlanceModifier = background(ColorProvider(color))

/** A square box with its title set into the top border, like a terminal window. */
@Composable
internal fun WidgetFrame(
    title: String,
    warning: Boolean = false,
    onClick: Action? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val compact = isCompact()
    val body = GlanceModifier.fillMaxSize().fill(Term.panel).padding(
        start = 10.dp,
        top = if (compact) 6.dp else 12.dp,
        end = 10.dp,
        bottom = if (compact) 4.dp else 8.dp,
    )
    // The space outside keeps the square corners clear of the launcher's rounding.
    Box(GlanceModifier.fillMaxSize().fill(Term.surface).padding(if (compact) 2.dp else 6.dp)) {
        Box(GlanceModifier.fillMaxSize().padding(top = 9.dp)) {
            // The border is the outer box showing around the inner one.
            Box(GlanceModifier.fillMaxSize().fill(if (warning) Term.amber else Term.border).padding(1.dp)) {
                Column(
                    modifier = if (onClick == null) body else body.clickable(onClick),
                    // From the top, so that buttons never move under a finger when a line is added below them.
                    verticalAlignment = Alignment.Top,
                    content = content,
                )
            }
        }
        Box(GlanceModifier.padding(start = 10.dp)) {
            Text(
                "┌─ $title ─┐",
                modifier = GlanceModifier.fill(Term.panel).padding(horizontal = 4.dp)
                    .semantics { contentDescription = title },
                style = mono(14f, if (warning) Term.amber else Term.muted),
                maxLines = 1,
            )
        }
    }
}

/** "[ label ]", at least 48dp high. [width] is what it gets, so that the label is never cut. */
@Composable
internal fun WidgetButton(
    label: String,
    description: String,
    onClick: Action,
    width: Float,
    modifier: GlanceModifier,
    accent: Boolean = false,
) {
    val text = "[ $label ]"
    Box(
        modifier.height(48.dp).fill(if (accent) Term.green else Term.border).padding(1.dp)
            .clickable(onClick).semantics { contentDescription = description },
    ) {
        Box(GlanceModifier.fillMaxSize().fill(Term.surface), contentAlignment = Alignment.Center) {
            Text(
                text,
                style = mono(fit(text, width - 4f, 14f), if (accent) Term.green else Term.text),
                maxLines = 1,
            )
        }
    }
}

/** Shown instead of any number when the ledger cannot be read. */
@Composable
private fun OpenApp(title: String) {
    WidgetFrame(title, onClick = actionStartActivity<MainActivity>()) {
        Text(
            "open MoneyTrail",
            modifier = GlanceModifier.fillMaxWidth(),
            style = mono(14f, Term.green, align = TextAlign.Center),
        )
    }
}
