package com.moneytrail.app.ui

import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moneytrail.app.core.Money
import com.moneytrail.app.ledger.Direction
import com.moneytrail.app.ui.theme.Square
import com.moneytrail.app.ui.theme.Term
import com.moneytrail.app.ui.theme.asAmount
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// The terminal look, shared by every screen. Decoration such as brackets and box lines is
// hidden from screen readers, which hear the plain words instead.

/** Room at the end of a tab's list so the add button never covers the last row. */
val LIST_END = 96.dp

// ---------- Headers and page frames ----------

private fun Modifier.bottomLine() = drawBehind {
    drawRect(Term.border, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
}

/** The prompt at the top of the four tabs. */
@Composable
fun PromptHeader() {
    Row(
        Modifier.fillMaxWidth().background(Term.surface).bottomLine().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            "moneytrail:~$",
            style = MaterialTheme.typography.headlineMedium,
            color = Term.green,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
                .clearAndSetSemantics { contentDescription = "MoneyTrail"; heading() },
        )
        Text(
            "offline",
            style = MaterialTheme.typography.labelSmall,
            color = Term.muted,
            modifier = Modifier.background(Term.panel, Square).border(1.dp, Term.border, Square)
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/** "$ title" with a back button, for screens opened from a tab. */
@Composable
fun TaskHeader(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Term.surface).bottomLine().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
                .background(Term.panel, Square).border(1.dp, Term.border, Square)
                .clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "<-",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clearAndSetSemantics { contentDescription = "Back" },
            )
        }
        Text(
            "$ $title",
            style = MaterialTheme.typography.headlineMedium,
            color = Term.green,
            modifier = Modifier.weight(1f).clearAndSetSemantics { contentDescription = title; heading() },
        )
    }
}

/** A task screen: header, scrolling content and, if given, an action that stays at the bottom. */
@Composable
fun TaskScreen(
    title: String,
    onBack: () -> Unit,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        TaskHeader(title, onBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
        if (footer != null) {
            Column(
                Modifier.fillMaxWidth().background(Term.surface)
                    .drawBehind { drawRect(Term.border, size = Size(size.width, 1.dp.toPx())) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = footer,
            )
        }
    }
}

// ---------- Text ----------

/** A section heading that looks like a command: "$ recent". */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        "$ $text",
        style = MaterialTheme.typography.titleMedium,
        color = Term.green,
        modifier = modifier.clearAndSetSemantics { contentDescription = text; heading() },
    )
}

@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = Term.muted,
        modifier = modifier.padding(bottom = 6.dp),
    )
}

@Composable
fun ErrorText(message: String?, modifier: Modifier = Modifier) {
    if (message == null) return
    Text(
        "error: " + message.replaceFirstChar { it.lowercase() },
        color = Term.red,
        style = MaterialTheme.typography.bodyMedium,
        modifier = modifier.fillMaxWidth().background(Term.panel, Square).border(1.dp, Term.red, Square)
            .padding(horizontal = 12.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Term.muted, modifier = modifier)
}

@Composable
fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Text("opening your ledger...", color = Term.muted)
    }
}

/** A label with its amount. The amount moves to its own line when the two do not fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AmountLine(
    label: String,
    amount: String,
    modifier: Modifier = Modifier,
    labelStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    amountStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    labelColor: Color = Term.text,
    amountColor: Color = Term.text,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = labelStyle, color = labelColor, modifier = Modifier.padding(end = 16.dp))
        Text(amount, style = amountStyle.asAmount(), color = amountColor, textAlign = TextAlign.End)
    }
}

/** One large amount that shrinks to stay on one line, however large the font setting is. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BigAmount(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Term.text,
    textAlign: TextAlign = TextAlign.Start,
) {
    BasicText(
        text = text,
        modifier = modifier.fillMaxWidth(),
        style = MaterialTheme.typography.displayMedium.asAmount()
            .copy(color = color, lineHeight = TextUnit.Unspecified, textAlign = textAlign),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 32.sp),
    )
}

/** The line above a total. [double] is for the final sum. */
@Composable
fun TermDivider(modifier: Modifier = Modifier, double: Boolean = false) {
    Spacer(
        modifier.fillMaxWidth().height(if (double) 4.dp else 1.dp).drawBehind {
            val line = Size(size.width, 1.dp.toPx())
            drawRect(Term.border, size = line)
            if (double) drawRect(Term.border, Offset(0f, size.height - line.height), line)
        },
    )
}

// ---------- Panels and rows ----------

/** A box with its title set into the top border, like a terminal window. */
@Composable
fun Panel(
    title: String,
    modifier: Modifier = Modifier,
    borderColor: Color = Term.border,
    titleColor: Color = Term.muted,
    content: @Composable ColumnScope.() -> Unit,
) {
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            Text(
                "┌─ $title ─────┐",
                style = MaterialTheme.typography.labelMedium,
                color = titleColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    // Hides the border line behind the title.
                    .drawBehind {
                        drawRect(Term.panel, Offset(0f, size.height / 2 - 1.dp.toPx()), Size(size.width, 3.dp.toPx()))
                    }
                    .padding(horizontal = 8.dp)
                    .clearAndSetSemantics { contentDescription = title; heading() },
            )
            Column(
                Modifier.background(Term.panel, Square).border(1.dp, borderColor, Square)
                    .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        },
    ) { (titlePart, bodyPart), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val inset = 12.dp.roundToPx()
        val legend = titlePart.measure(loose.copy(maxWidth = (constraints.maxWidth - 2 * inset).coerceAtLeast(0)))
        val top = legend.height / 2
        val body = bodyPart.measure(loose.copy(minWidth = constraints.maxWidth))
        layout(constraints.maxWidth, top + body.height) {
            body.place(0, top)
            legend.place(inset, 0)
        }
    }
}

/** Frames one row of a list, so that rows stacked together look like one bordered box. */
fun Modifier.listRow(first: Boolean): Modifier = background(Term.panel).drawBehind {
    val line = 1.dp.toPx()
    drawRect(Term.border, size = Size(line, size.height))
    drawRect(Term.border, Offset(size.width - line, 0f), Size(line, size.height))
    drawRect(Term.border, Offset(0f, size.height - line), Size(size.width, line))
    if (first) drawRect(Term.border, size = Size(size.width, line))
}

/** Title and detail on the left, amount on the right. Stack without gaps; mark the [first]. */
@Composable
fun ListRow(
    title: String,
    detail: String,
    amount: String,
    first: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    amountColor: Color = Term.text,
    titleColor: Color = Term.text,
    detailColor: Color = Term.muted,
) {
    Row(
        modifier = modifier.fillMaxWidth().listRow(first)
            .clickable(onClickLabel = "Open details", onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = detailColor)
        }
        Text(
            amount,
            style = MaterialTheme.typography.bodyLarge.asAmount(),
            color = amountColor,
            textAlign = TextAlign.End,
        )
    }
}

/** "+" or "−" as money joins or leaves what I own; nothing when it does neither. */
fun signOf(item: EntryItem): String = when {
    item.kind == EntryKind.TRANSFER || item.entry.accountId == null -> ""
    item.entry.direction == Direction.IN -> "+"
    else -> "−"
}

@Composable
fun EntryRow(item: EntryItem, first: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val unclear = item.kind == EntryKind.UNCLEAR
    val sign = signOf(item)
    ListRow(
        title = item.title,
        detail = item.detail,
        amount = sign + item.entry.amount.format(),
        first = first,
        onClick = onClick,
        modifier = modifier,
        titleColor = if (unclear) Term.amber else Term.text,
        detailColor = if (unclear) Term.amber else Term.muted,
        amountColor = when {
            unclear -> Term.amber
            sign == "+" -> Term.green
            item.kind == EntryKind.TRANSFER -> Term.muted
            else -> Term.text
        },
    )
}

// ---------- Buttons and choices ----------

enum class ButtonKind { PRIMARY, SECONDARY, ACCENT, DANGER }

/** "[ label ]". Use [description] when the label alone does not say enough. */
@Composable
fun TermButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.SECONDARY,
    enabled: Boolean = true,
    description: String = label,
) {
    val (fill, line, ink) = when {
        !enabled -> Triple(Term.panel, Term.border, Term.muted)
        kind == ButtonKind.PRIMARY -> Triple(Term.green, Term.green, Term.onGreen)
        kind == ButtonKind.ACCENT -> Triple(Term.panel, Term.green, Term.green)
        kind == ButtonKind.DANGER -> Triple(Term.panel, Term.red, Term.red)
        else -> Triple(Term.panel, Term.border, Term.text)
    }
    Box(
        modifier.heightIn(min = 48.dp).background(fill, Square).border(1.dp, line, Square)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "[ $label ]",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (kind == ButtonKind.PRIMARY) FontWeight.Bold else FontWeight.SemiBold,
            color = ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.clearAndSetSemantics { contentDescription = description },
        )
    }
}

@Composable
private fun ChoiceBox(text: String, description: String, selected: Boolean, modifier: Modifier, ink: Color) {
    Box(
        modifier.heightIn(min = 48.dp)
            .background(if (selected) Term.greenFill else Term.panel, Square)
            .border(1.dp, if (selected) Term.green else Term.border, Square)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Term.green else ink,
            modifier = Modifier.clearAndSetSemantics { contentDescription = description },
        )
    }
}

/** "[x] name" that can be switched on and off, such as a person in a split. */
@Composable
fun ToggleChoice(label: String, selected: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    ChoiceBox(
        text = (if (selected) "[x] " else "[ ] ") + label,
        description = label,
        selected = selected,
        modifier = modifier.toggleable(selected, role = Role.Checkbox) { onToggle() },
        ink = Term.text,
    )
}

/** A filter: "[all]" when chosen, "all" when not. */
@Composable
fun FilterChoice(label: String, selected: Boolean, onSelect: () -> Unit, ink: Color = Term.muted) {
    ChoiceBox(
        text = if (selected) "[$label]" else label,
        description = label,
        selected = selected,
        modifier = Modifier.selectable(selected, role = Role.RadioButton, onClick = onSelect),
        ink = ink,
    )
}

/**
 * Pick one: "[x] spent", "[ ] lent". With [columns] above zero the options form an even grid,
 * which becomes one column when the font is set large. Zero lets them wrap.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceRow(
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 0,
) {
    @Composable
    fun Option(option: T, frame: Modifier) {
        val chosen = option == selected
        ChoiceBox(
            text = (if (chosen) "[x] " else "[ ] ") + label(option),
            description = label(option),
            selected = chosen,
            modifier = frame.selectable(chosen, role = Role.RadioButton) { onSelect(option) },
            ink = Term.text,
        )
    }
    val gap = Arrangement.spacedBy(8.dp)
    if (columns <= 0) {
        FlowRow(modifier.fillMaxWidth(), horizontalArrangement = gap, verticalArrangement = gap) {
            options.forEach { Option(it, Modifier) }
        }
        return
    }
    val across = if (LocalDensity.current.fontScale > 1.3f) 1 else columns
    Column(modifier.fillMaxWidth(), verticalArrangement = gap) {
        options.chunked(across).forEach { line ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = gap) {
                line.forEach { Option(it, Modifier.weight(1f).fillMaxHeight()) }
                repeat(across - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// ---------- Date and time ----------

/** Looks like a field, opens a picker. */
@Composable
private fun PickerField(label: String, value: String, onClick: () -> Unit, modifier: Modifier) {
    Column(modifier) {
        FieldLabel(label, Modifier.clearAndSetSemantics {})
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).background(Term.panel, Square)
                .border(1.dp, Term.border, Square)
                .clickable(role = Role.Button, onClickLabel = "Change", onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { contentDescription = "$label: $value" },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateButton(label: String, date: LocalDate, onPick: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    PickerField(label, formatDate(date), { open = true }, modifier)
    if (open) {
        // The picker works in UTC days.
        val picker = rememberDatePickerState(initialSelectedDateMillis = date.toEpochDay() * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(Math.floorDiv(it, 86_400_000L))) }
                    open = false
                }) { Text("[ set date ]") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("[ cancel ]") } },
        ) {
            DatePicker(state = picker)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeButton(time: LocalTime, onPick: (LocalTime) -> Unit, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val pattern = if (is24Hour) "HH:mm" else "h:mm a"
    PickerField("time", DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH).format(time), { open = true }, modifier)
    if (open) {
        val picker = rememberTimePickerState(time.hour, time.minute, is24Hour)
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("$ set time") },
            text = { TimeInput(state = picker) },
            confirmButton = {
                TextButton(onClick = {
                    onPick(LocalTime.of(picker.hour, picker.minute))
                    open = false
                }) { Text("[ set time ]") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("[ cancel ]") } },
        )
    }
}
