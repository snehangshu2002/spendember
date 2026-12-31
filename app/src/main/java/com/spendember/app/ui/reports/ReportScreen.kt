package com.spendember.app.ui.reports

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spendember.app.core.Money
import com.spendember.app.ledger.CategoryAmount
import com.spendember.app.ledger.PeriodKind
import com.spendember.app.ledger.PeriodSpent
import com.spendember.app.ledger.Report
import com.spendember.app.ledger.reportFor
import com.spendember.app.lock.rememberAppLock
import com.spendember.app.report.ReportExporter
import com.spendember.app.report.ReportFormat
import com.spendember.app.report.barLabel
import com.spendember.app.report.changeText
import com.spendember.app.report.periodAmount
import com.spendember.app.report.periodTitle
import com.spendember.app.report.reportFileName
import com.spendember.app.report.shareText
import com.spendember.app.report.unclearLines
import com.spendember.app.ui.AmountLine
import com.spendember.app.ui.BigAmount
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.CARD_EDGE
import com.spendember.app.ui.CARD_GAP
import com.spendember.app.ui.ChoiceRow
import com.spendember.app.ui.EASE
import com.spendember.app.ui.GROW
import com.spendember.app.ui.Hint
import com.spendember.app.ui.IconButton
import com.spendember.app.ui.Icons
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.Panel
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.Progress
import com.spendember.app.ui.Ring
import com.spendember.app.ui.RowsCard
import com.spendember.app.ui.SectionTitle
import com.spendember.app.ui.TaskScreen
import com.spendember.app.ui.chartColor
import com.spendember.app.ui.lineAbove
import com.spendember.app.ui.rememberCounted
import com.spendember.app.ui.rememberEntrance
import com.spendember.app.ui.stagger
import com.spendember.app.ui.touchable
import com.spendember.app.ui.theme.Tone
import com.spendember.app.ui.theme.asAmount
import java.time.YearMonth
import kotlin.math.roundToInt

/** What the entries screen lists, besides a category id. */
const val NO_CATEGORY_LINE = "none"
const val UNCLEAR_LINE = "unclear"

/** What was spent in a month or from salary to salary. [onLine] opens the entries behind one figure. */
@Composable
fun ReportScreen(
    view: LedgerView,
    exporter: ReportExporter,
    onLine: (PeriodKind, YearMonth, String) -> Unit,
    onSalaryDay: () -> Unit,
    onClose: () -> Unit,
) {
    var chosenKind by rememberSaveable { mutableStateOf(PeriodKind.MONTH) }
    // The month the chosen period starts in. Null follows the current one.
    var chosenStart by rememberSaveable { mutableStateOf<String?>(null) }
    val kind = if (view.data.salaryDay == null) PeriodKind.MONTH else chosenKind
    val report = remember(view, kind, chosenStart) {
        reportFor(view.data, view.balances, kind, chosenStart?.let(YearMonth::parse), view.today, view.zone)
    }
    fun choose(back: Int) {
        chosenStart = if (back <= 0) null else report.period.start.plusMonths((report.back - back).toLong()).toString()
    }

    TaskScreen("Reports", onClose) {
        if (view.data.salaryDay == null) {
            Hint("These are calendar months. Set your salary day to also see salary to salary.")
            PillButton("Set salary day", onSalaryDay)
        } else {
            ChoiceRow(
                options = PeriodKind.entries,
                selected = kind,
                label = { if (it == PeriodKind.MONTH) "Month" else "Salary to salary" },
                onSelect = { chosenKind = it },
                columns = 2,
            )
        }

        PeriodPicker(report, onEarlier = { choose(report.back + 1) }, onLater = { choose(report.back - 1) })
        Totals(report, onUnclear = { onLine(kind, report.period.start, UNCLEAR_LINE) })

        Panel("Six periods") {
            val at = report.six.indexOf(report.chosen)
            Bars(report, onChoose = { item -> choose(report.back + at - report.six.indexOf(item)) })
        }

        if (report.categories.isNotEmpty()) {
            val slices = report.categories.filter { it.amount.isPositive }
            Column(verticalArrangement = Arrangement.spacedBy(CARD_GAP)) {
                SectionTitle("By category")
                CategoryRing(report, slices)
                RowsCard {
                    report.categories.forEachIndexed { index, category ->
                        // A category with only refunds has no slice.
                        val slice = slices.indexOf(category)
                        CategoryRow(category, index, if (slice >= 0) chartColor(slice) else Tone.track) {
                            onLine(kind, report.period.start, category.categoryId?.toString() ?: NO_CATEGORY_LINE)
                        }
                    }
                }
            }
        } else if (report.chosen.recorded) {
            Hint("No spending in this period.")
        }

        Export(view, report, exporter)
    }
}

@Composable
private fun PeriodPicker(report: Report, onEarlier: () -> Unit, onLater: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // The space stays when there is no button, so that the title does not move.
        Box(Modifier.size(48.dp)) {
            if (report.hasEarlier) IconButton(Icons.Back, "Previous period", onEarlier)
        }
        Text(
            periodTitle(report.period),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        Box(Modifier.size(48.dp)) {
            if (report.hasLater) IconButton(Icons.Forward, "Next period", onLater)
        }
    }
}

@Composable
private fun Totals(report: Report, onUnclear: () -> Unit) {
    Panel(if (report.chosen.current) "Spent so far" else "Spent") {
        if (report.chosen.recorded) {
            BigAmount(rememberCounted(report.spent).format())
        }
        Hint(changeText(report))
        if (report.chosen.recorded) {
            val lines = unclearLines(report)
            val words = lines.joinToString { (label, amount) -> "$label ${amount.format()}" } + ", not counted as spending"
            Box(
                Modifier.fillMaxWidth().lineAbove()
                    .touchable("Show unclear entries", Role.Button, onUnclear)
                    .semantics { contentDescription = words }
                    .heightIn(min = 56.dp).padding(top = 10.dp),
            ) {
                // Read as one, by the words above.
                Column(Modifier.clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    lines.forEach { (label, amount) ->
                        val ink = if (amount == Money.ZERO) Tone.muted else Tone.info
                        AmountLine(label, amount.format(), labelColor = ink, amountColor = ink)
                    }
                    Hint("Not counted as spending. Tap to see the entries.")
                }
            }
        }
    }
}

/** Six periods as bars. With large text there is no room side by side, so they lie below each other. */
@Composable
private fun Bars(report: Report, onChoose: (PeriodSpent) -> Unit) {
    val most = report.six.maxOf { it.spent.paise }.coerceAtLeast(1)
    // Only for drawing: how long a bar is, from 0 to 1.
    fun part(item: PeriodSpent): Float = (item.spent.paise.coerceAtLeast(0).toFloat() / most.toFloat()).coerceIn(0f, 1f)

    fun frame(item: PeriodSpent, modifier: Modifier): Modifier {
        val words = periodTitle(item.period) + (if (item.current) ", so far" else "") + ", " + periodAmount(item)
        return modifier.selectable(item == report.chosen, role = Role.RadioButton) { onChoose(item) }
            .semantics { contentDescription = words }
    }

    if (LocalDensity.current.fontScale > 1.3f) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            report.six.forEach { item ->
                Column(frame(item, Modifier.fillMaxWidth()).heightIn(min = 48.dp)) {
                    Column(Modifier.clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AmountLine(
                            barLabel(item.period) + if (item.current) ", so far" else "",
                            periodAmount(item),
                            labelStyle = chosenStyle(item == report.chosen),
                        )
                        if (part(item) > 0f) Bar(item == report.chosen, Modifier.fillMaxWidth(part(item)).height(14.dp))
                    }
                }
            }
        }
    } else {
        val at by animateFloatAsState(report.six.indexOf(report.chosen).toFloat(), GROW, label = "at")
        val line by animateFloatAsState((report.six.indexOf(report.chosen) % 2).toFloat(), GROW, label = "line")
        val fill = Tone.accentFill
        val edge = Tone.accentEdge
        val grid = Tone.text.copy(alpha = 0.05f)
        Row(
            Modifier.fillMaxWidth().selectableGroup().drawBehind {
                val dashes = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                repeat(4) { rule ->
                    val y = (LABEL * 2 + 8.dp + PLOT * (rule / 3f)).toPx()
                    drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = dashes)
                }
                // The bubble around the chosen amount slides to the bar that is touched.
                val gap = BAR_GAP.toPx()
                val wide = (size.width - gap * (report.six.size - 1)) / report.six.size
                val bubble = Size(labelWidth(wide, gap), LABEL.toPx())
                val corner = Offset(labelStart(at, report.six.lastIndex, wide, gap), line * LABEL.toPx())
                val round = CornerRadius(8.dp.toPx())
                drawRoundRect(fill, corner, bubble, round)
                drawRoundRect(edge, corner, bubble, round, style = Stroke(1.dp.toPx()))
            },
            horizontalArrangement = Arrangement.spacedBy(BAR_GAP),
        ) {
            report.six.forEachIndexed { index, item ->
                Box(frame(item, Modifier.weight(1f))) {
                    Column(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
                        val chosen = item == report.chosen
                        val grown by rememberEntrance(80 + stagger(index), GROW)
                        val part by animateFloatAsState(part(item), GROW, label = "part")
                        val low = index % 2
                        Box(
                            Modifier.fillMaxWidth().padding(top = LABEL * low, bottom = LABEL * (1 - low))
                                .labelOver(index, report.six.lastIndex).padding(horizontal = 4.dp),
                            Alignment.Center,
                        ) {
                            SmallText(if (item.recorded) item.spent.format() else "No data", chosen)
                        }
                        Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp).height(PLOT), Alignment.BottomCenter) {
                            if (part > 0f) Bar(chosen, Modifier.fillMaxWidth(0.6f).height((PLOT * part * grown).coerceIn(0.dp, PLOT)))
                        }
                        SmallText(barLabel(item.period), chosen)
                        SmallText(if (item.current) "so far" else " ", chosen)
                    }
                }
            }
        }
    }
    if (report.six.any { !it.recorded }) Hint("Nothing is recorded before your first entry.")
}

/** The height of a line of amounts over the bars, and of the bars. */
private val LABEL = 26.dp
private val PLOT = 144.dp
private val BAR_GAP = 4.dp

// An amount does not fit over a bar that is a sixth of a phone wide. So every second one stands a line lower, and each
// has the room of almost two bars. The first and the last stay inside the card.

private fun labelWidth(wide: Float, gap: Float): Float = (wide * 2.5f + gap) * 2 / 3

private fun labelStart(at: Float, last: Int, wide: Float, gap: Float): Float {
    val label = labelWidth(wide, gap)
    return (at * (wide + gap) + (wide - label) / 2).coerceIn(0f, last * (wide + gap) + wide - label)
}

/** Lays an amount out over the bar at [index], wider than the bar itself. */
private fun Modifier.labelOver(index: Int, last: Int): Modifier = layout { measurable, constraints ->
    val wide = constraints.maxWidth
    val gap = BAR_GAP.toPx()
    val label = measurable.measure(Constraints.fixed(labelWidth(wide.toFloat(), gap).toInt(), LABEL.roundToPx()))
    layout(wide, label.height) {
        label.place((labelStart(index.toFloat(), last, wide.toFloat(), gap) - index * (wide + gap)).roundToInt(), 0)
    }
}

private val BAR = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)

/** The chosen bar is ember, and its words are bold. */
@Composable
private fun Bar(chosen: Boolean, modifier: Modifier) {
    val color by animateColorAsState(if (chosen) Tone.accent else Tone.track, tween(180, easing = EASE), label = "bar")
    Box(modifier.background(color, BAR))
}

@Composable
private fun chosenStyle(chosen: Boolean) = MaterialTheme.typography.bodyMedium
    .copy(fontWeight = if (chosen) FontWeight.ExtraBold else FontWeight.Normal)

/** One line that shrinks to the width of its bar. */
@Composable
private fun SmallText(text: String, chosen: Boolean, ink: Color = if (chosen) Tone.text else Tone.muted) {
    BasicText(
        text,
        Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.labelMedium.asAmount().copy(
            color = ink,
            fontWeight = if (chosen) FontWeight.ExtraBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
        ),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = 13.sp),
    )
}

/** Where the money went, as a ring. The rows below say the same, so it is not read aloud. */
@Composable
private fun CategoryRing(report: Report, parts: List<CategoryAmount>) {
    // Large text does not fit inside.
    if (parts.isEmpty() || LocalDensity.current.fontScale > 1.3f) return
    var chosen by rememberSaveable(report.period.start.toString(), report.period.kind) { mutableIntStateOf(0) }
    val index = chosen.coerceAtMost(parts.lastIndex)
    val category = parts[index]
    Ring(parts.map { it.amount.paise.toFloat() }, index, { chosen = it }, Modifier.clearAndSetSemantics {}) {
        Text(
            category.name,
            style = MaterialTheme.typography.bodyMedium,
            color = Tone.muted,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        BigAmount(category.amount.format(), textAlign = TextAlign.Center, size = 24.sp)
        category.share?.let { Text("$it%", style = MaterialTheme.typography.titleMedium, color = Tone.heading) }
    }
}

@Composable
private fun CategoryRow(category: CategoryAmount, index: Int, color: Color, onClick: () -> Unit) {
    val words = "${category.name}, ${category.amount.format()}, ${shareText(category)}"
    Box(
        Modifier.fillMaxWidth().lineAbove(index > 0)
            .touchable("Show entries", Role.Button, onClick)
            .semantics { contentDescription = words }
            .heightIn(min = 68.dp).padding(horizontal = CARD_EDGE, vertical = 12.dp),
    ) {
        // Read as one, by the words above.
        Column(Modifier.clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AmountLine(category.name, category.amount.format(), labelStyle = MaterialTheme.typography.titleMedium)
            category.share?.let { Progress(it, color = color, delayMs = 120 + stagger(index)) }
            Hint(shareText(category))
        }
    }
}

@Composable
private fun Export(view: LedgerView, report: Report, exporter: ReportExporter) {
    // The format being warned about, and what was asked for while the file picker is open.
    var warning by rememberSaveable { mutableStateOf<ReportFormat?>(null) }
    var kind by rememberSaveable { mutableStateOf(PeriodKind.MONTH) }
    var start by rememberSaveable { mutableStateOf("") }
    val lock = rememberAppLock()
    fun save(target: Uri?, format: ReportFormat) {
        if (target != null) exporter.save(target, format, view.data, kind, YearMonth.parse(start), view.zone)
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ReportFormat.CSV.mime)) {
        save(it, ReportFormat.CSV)
    }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ReportFormat.PDF.mime)) {
        save(it, ReportFormat.PDF)
    }

    if (report.chosen.recorded) {
        Panel("Save a copy") {
            Hint("Of the period shown above. CSV has its entries, PDF has this report.")
            ReportFormat.entries.forEach { format ->
                PillButton(
                    "Save as ${format.label}",
                    { warning = format },
                    Modifier.fillMaxWidth(),
                    enabled = !exporter.saving,
                )
            }
            if (exporter.saving) Hint("Saving the file. You can leave this screen.")
        }
    }

    warning?.let { format ->
        AlertDialog(
            onDismissRequest = { warning = null },
            title = { Text("This file is not locked") },
            text = { Text("Anyone who has the file can read it. Keep it somewhere private.") },
            confirmButton = {
                PillButton(
                    "Choose where to save",
                    {
                        // A second tap, before the dialog is gone, must not open two pickers.
                        if (warning != null) {
                            warning = null
                            kind = report.period.kind
                            start = report.period.start.toString()
                            lock.startTrip()
                            val picker = if (format == ReportFormat.CSV) csv else pdf
                            picker.launch(reportFileName(report.period, format))
                        }
                    },
                    kind = ButtonKind.PRIMARY,
                )
            },
            dismissButton = { PillButton("Cancel", { warning = null }) },
        )
    }
}
