package com.spendember.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.Alignment
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.width
import androidx.glance.text.Text
import com.spendember.app.MainActivity
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.Category
import com.spendember.app.ledger.Direction
import com.spendember.app.ledger.Entry
import com.spendember.app.ledger.LedgerSnapshot
import com.spendember.app.ledger.likelyCategories
import com.spendember.app.lock.appLock
import kotlinx.coroutines.flow.first

private val ENTRY = ActionParameters.Key<Long>("entry")
private val CATEGORY = ActionParameters.Key<Long>("category")

/** From this height the edges are as high as in the app, and the buttons stand at the bottom. */
private val TITLED = 216.dp

/** The most the number of unclear entries may take of the height. */
private const val STATE_HEIGHT = 24f

/** Font sizes. */
private const val STATE = 13f
private const val PAYEE = 14f
private const val AMOUNT = 18f
private const val TALL_AMOUNT = 32f

data class ReviewModel(val count: Int, val newest: Entry?, val categories: List<Category>)

private data class ReviewChoice(val label: String, val description: String, val action: Action)

class NeedsReviewWidget : LedgerWidget<ReviewModel>() {
    override val title = "Needs review"

    override fun read(data: LedgerSnapshot, balances: Balances, lockOn: Boolean): ReviewModel {
        val newest = newestUnclear(balances)
        return ReviewModel(
            count = balances.unclear.size,
            newest = newest,
            categories = if (newest != null && canCategorise(newest, balances.splitsOf(newest.id))) {
                likelyCategories(data, balances, newest, most = 2)
            } else {
                emptyList()
            },
        )
    }

    @Composable
    override fun Body(model: ReviewModel) {
        val newest = model.newest
        WidgetFrame(tall = isTall(TITLED), onClick = if (newest == null) actionStartActivity<MainActivity>() else null) {
            val state = if (newest == null) "All clear" else "${model.count} unclear"
            TitleRow(title, endWidth = innerWidth() / 2) {
                Text(
                    state,
                    style = words(
                        fit(state, innerWidth() / 2, STATE, STATE_HEIGHT),
                        if (newest == null) WidgetTone.muted else WidgetTone.info,
                        bold = true,
                    ),
                    maxLines = 1,
                )
            }
            if (newest != null) Unclear(newest, model.categories)
        }
    }
}

/** The newest unclear entry and what can be done with it. */
@Composable
private fun ColumnScope.Unclear(newest: Entry, categories: List<Category>) {
    val context = LocalContext.current
    val across = if (LocalSize.current.width >= 420.dp) 4 else 2
    val column = (innerWidth() - 4f * (across - 1)) / across
    val sign = if (newest.direction == Direction.IN) "+" else "−"
    val payee = newest.payee?.takeIf { it.isNotBlank() } ?: "No name"

    val open = actionStartActivity(MainActivity.editEntryIntent(context, newest.id))
    // With a large font setting the names get smaller, not shorter.
    val letters = lettersIn(column - BUTTON_EDGE, fontScale = 1f)
    val spendingChoices = categories.map { category ->
        ReviewChoice(
            shorten(category.name, letters),
            "Mark $payee as ${category.name}",
            actionRunCallback<CategoriseAction>(actionParametersOf(ENTRY to newest.id, CATEGORY to category.id)),
        )
    }
    val choices = spendingChoices + listOf(
        ReviewChoice("Lent", "Open $payee to mark as lent", open),
        ReviewChoice("Other", "Open $payee to sort it", open),
    )
    val lines = choices.chunked(across)
    val tall = isTall(TITLED)
    val amount = sign + newest.amount.format()
    val title = minOf(linesHeight(fontScale(), STATE), STATE_HEIGHT) + TITLE_GAP
    val room = innerHeight(tall) - title - lines.size * 52f
    val payeeHeight = linesHeight(fontScale(), PAYEE)
    if (room - payeeHeight >= linesHeight(fontScale(), AMOUNT)) {
        Amount(amount, fit(amount, innerWidth(), TALL_AMOUNT, room - payeeHeight))
        Text(payee, style = words(PAYEE, WidgetTone.muted), maxLines = 1)
    } else {
        // The amount comes first, so that a long name can never push it out.
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Amount(amount, fit(amount, innerWidth() * 0.6f, AMOUNT, room))
            Spacer(GlanceModifier.width(8.dp))
            Text(
                payee,
                modifier = GlanceModifier.defaultWeight(),
                style = words(PAYEE * squeeze(room, fontScale(), PAYEE), WidgetTone.muted),
                maxLines = 1,
            )
        }
    }
    Spacer(if (tall) GlanceModifier.defaultWeight() else GlanceModifier.height(4.dp))
    lines.forEachIndexed { index, line ->
        if (index > 0) Spacer(GlanceModifier.height(4.dp))
        Row(GlanceModifier.fillMaxWidth()) {
            line.forEachIndexed { position, choice ->
                if (position > 0) Spacer(GlanceModifier.width(4.dp))
                WidgetButton(
                    label = choice.label,
                    description = choice.description,
                    onClick = choice.action,
                    width = column,
                    modifier = GlanceModifier.defaultWeight(),
                    sizedFor = choices.maxBy { it.label.length }.label,
                )
            }
        }
    }
}

class NeedsReviewWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NeedsReviewWidget()
}

/** Turns the newest unclear entry into spending of one category, if it is still unclear. */
class CategoriseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        quietly {
            val entryId = parameters[ENTRY] ?: return@quietly
            val category = parameters[CATEGORY] ?: return@quietly
            // A widget drawn before the app lock was turned on: sort nothing, only redraw it as locked.
            if (context.appLock.isOn) {
                NeedsReviewWidget().update(context, glanceId)
                return@quietly
            }
            val graph = context.graph
            graph.ensureReady()
            val data = graph.store.snapshot.first()
            val balances = Balances(data)
            val entry = balances.unclear.firstOrNull { it.id == entryId }
            if (entry != null) {
                val splits = balances.splitsOf(entry.id)
                if (canCategorise(entry, splits)) {
                    graph.writer.edit(entry.id, asExpense(entry, splits.single(), category))
                }
            }
            NeedsReviewWidget().update(context, glanceId)
        }
    }
}
