package com.spendember.app.ui

import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spendember.app.core.Money
import com.spendember.app.ledger.Direction
import com.spendember.app.ui.theme.CardShape
import com.spendember.app.ui.theme.FieldShape
import com.spendember.app.ui.theme.PillShape
import com.spendember.app.ui.theme.Tone
import com.spendember.app.ui.theme.asAmount
import com.spendember.app.ui.theme.setDarkTheme
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// The parts every screen is built from. Cards are soft fills without lines; only main buttons have an
// outline and a hard shadow.

/** Room at the end of a tab's list so the add button never covers the last row. */
val LIST_END = 96.dp

// ---------- Headers and page frames ----------

/** The name and the light or dark switch at the top of the tabs. */
@Composable
fun AppHeader() {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            buildAnnotatedString {
                append("spend")
                withStyle(ACCENT_WORD.copy(color = Tone.accentText)) { append("ember") }
            },
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.weight(1f).clearAndSetSemantics { contentDescription = "Spendember"; heading() },
        )
        IconButton(
            icon = if (dark) Icons.Sun else Icons.Moon,
            description = if (dark) "Use light colours" else "Use dark colours",
            onClick = { setDarkTheme(context, !dark) },
        )
    }
}

/** The one word in a title that leans, as in "spend*ember*". */
private val ACCENT_WORD =
    SpanStyle(fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal)

/** A title with a back button, for screens opened from a tab. */
@Composable
fun TaskHeader(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconButton(Icons.Back, "Back", onBack)
        Text(
            title,
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.weight(1f).semantics { heading() },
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
                Modifier.fillMaxWidth().background(Tone.surface).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = footer,
            )
        }
    }
}

// ---------- Text ----------

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.headlineMedium,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = Tone.muted,
        modifier = modifier.padding(bottom = 6.dp),
    )
}

@Composable
fun ErrorText(message: String?, modifier: Modifier = Modifier) {
    if (message == null) return
    Text(
        message,
        color = Tone.danger,
        style = MaterialTheme.typography.bodyMedium,
        modifier = modifier.fillMaxWidth().background(Tone.dangerFill, FieldShape)
            .padding(horizontal = 16.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Something to notice that does not stop anything. */
@Composable
fun Warning(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = Tone.warning,
        modifier = modifier.fillMaxWidth().background(Tone.warningFill, FieldShape)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Tone.muted, modifier = modifier)
}

@Composable
fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Text("Opening your ledger...", color = Tone.muted)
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
    labelColor: Color = Tone.text,
    amountColor: Color = Tone.text,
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
    color: Color = Tone.text,
    textAlign: TextAlign = TextAlign.Start,
) {
    BasicText(
        text = text,
        modifier = modifier.fillMaxWidth(),
        style = MaterialTheme.typography.displayMedium.asAmount()
            .copy(color = color, lineHeight = TextUnit.Unspecified, textAlign = textAlign),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 38.sp),
    )
}

/** How much of something is used, from 0 to 100. The words beside it say the same. */
@Composable
fun Progress(percent: Int, modifier: Modifier = Modifier, color: Color = Tone.accent) {
    Box(modifier.fillMaxWidth().height(8.dp).background(Tone.field, PillShape)) {
        val part = percent.coerceIn(0, 100) / 100f
        if (part > 0f) Box(Modifier.fillMaxWidth(part).fillMaxHeight().background(color, PillShape))
    }
}

// ---------- Panels and rows ----------

/** A soft card. [warning] tints it for something that needs attention. */
@Composable
fun Panel(
    title: String,
    modifier: Modifier = Modifier,
    warning: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth().background(if (warning) Tone.warningFill else Tone.panel, CardShape).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            color = if (warning) Tone.warning else Tone.muted,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

/** Title and detail on the left, amount on the right. Rows leave a small gap, except above the [first]. */
@Composable
fun ListRow(
    title: String,
    detail: String,
    amount: String,
    first: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    amountColor: Color = Tone.text,
    titleColor: Color = Tone.text,
    detailColor: Color = Tone.muted,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(top = if (first) 0.dp else 6.dp)
            .clip(FieldShape).background(Tone.panel)
            .clickable(onClickLabel = "Open details", onClick = onClick)
            .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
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
        titleColor = if (unclear) Tone.warning else Tone.text,
        detailColor = if (unclear) Tone.warning else Tone.muted,
        amountColor = when {
            unclear -> Tone.warning
            sign == "+" -> Tone.income
            item.kind == EntryKind.TRANSFER -> Tone.muted
            else -> Tone.text
        },
    )
}

// ---------- Buttons and choices ----------

enum class ButtonKind { PRIMARY, SECONDARY, ACCENT, DANGER }

private val SHADOW = 3.dp

/** The outlined pill with a hard shadow. Pressing pushes it onto its shadow. */
@Composable
private fun MainFrame(
    onClick: () -> Unit,
    description: String,
    fill: Color,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val line = Tone.outline
    Box(
        modifier
            .clickable(source, indication = null, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { onClick(); true }
            }
            .drawBehind {
                val gap = SHADOW.toPx()
                val face = Size(size.width - gap, size.height - gap)
                drawRoundRect(line, Offset(gap, gap), face, CornerRadius(face.height / 2))
            }
            .padding(end = SHADOW, bottom = SHADOW),
        propagateMinConstraints = true,
    ) {
        val push = if (pressed) SHADOW else 0.dp
        Row(
            Modifier.offset(push, push).heightIn(min = 52.dp).widthIn(min = 52.dp)
                .background(fill, PillShape).border(2.dp, line, PillShape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** The round microphone beside the add button. */
@Composable
fun MicButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    MainFrame(onClick, "Add by voice", Tone.panel, modifier) {
        Icon(Icons.Mic, contentDescription = null, tint = Tone.text)
    }
}

/** A small round button with only an icon. */
@Composable
fun IconButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.size(48.dp).clip(PillShape).background(Tone.panel).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = Tone.text)
    }
}

/** Use [description] when the label alone does not say enough. */
@Composable
fun PillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.SECONDARY,
    enabled: Boolean = true,
    description: String = label,
    icon: ImageVector? = null,
) {
    if (kind == ButtonKind.PRIMARY && enabled) {
        MainFrame(onClick, description, Tone.accent, modifier) {
            if (icon != null) Icon(icon, contentDescription = null, tint = Tone.onAccent)
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Tone.onAccent,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
        return
    }
    val (fill, ink) = when {
        !enabled -> Tone.field to Tone.muted
        kind == ButtonKind.ACCENT -> Tone.accentFill to Tone.accentText
        kind == ButtonKind.DANGER -> Tone.dangerFill to Tone.danger
        else -> Tone.field to Tone.text
    }
    Row(
        modifier.heightIn(min = 48.dp).clip(PillShape).background(fill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = ink)
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.clearAndSetSemantics { contentDescription = description },
        )
    }
}

/** What is chosen turns orange and, with [tick], also gets a tick. */
@Composable
private fun ChoiceBox(
    text: String,
    selected: Boolean,
    modifier: Modifier,
    ink: Color = Tone.text,
    tick: Boolean = true,
) {
    Row(
        modifier.heightIn(min = 48.dp).background(if (selected) Tone.accentFill else Tone.field)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected && tick) Icon(Icons.Check, null, Modifier.size(18.dp), tint = Tone.accentText)
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Tone.accentText else ink,
        )
    }
}

/** A name that can be switched on and off, such as a person in a split. */
@Composable
fun ToggleChoice(label: String, selected: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    ChoiceBox(label, selected, modifier.clip(FieldShape).toggleable(selected, role = Role.Checkbox) { onToggle() })
}

/** One of a row of filters. */
@Composable
fun FilterChoice(label: String, selected: Boolean, onSelect: () -> Unit, ink: Color = Tone.muted) {
    ChoiceBox(
        text = label,
        selected = selected,
        modifier = Modifier.clip(PillShape).selectable(selected, role = Role.RadioButton, onClick = onSelect),
        ink = ink,
        tick = false,
    )
}

/**
 * Pick one. With [columns] above zero the options form an even grid,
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
            text = label(option),
            selected = chosen,
            modifier = frame.clip(FieldShape).selectable(chosen, role = Role.RadioButton) { onSelect(option) },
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
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(FieldShape).background(Tone.field)
                .clickable(role = Role.Button, onClickLabel = "Change", onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                value,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.semantics { contentDescription = "$label: $value" },
            )
        }
    }
}

@Composable
private fun DialogButton(label: String, onClick: () -> Unit) {
    TextButton(onClick) { Text(label, color = Tone.accentText, style = MaterialTheme.typography.labelLarge) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(date: LocalDate, onPick: (LocalDate) -> Unit, onClose: () -> Unit) {
    // The picker works in UTC days.
    val picker = rememberDatePickerState(initialSelectedDateMillis = date.toEpochDay() * 86_400_000L)
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            DialogButton("Set date") {
                picker.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(Math.floorDiv(it, 86_400_000L))) }
                onClose()
            }
        },
        dismissButton = { DialogButton("Cancel", onClose) },
    ) {
        DatePicker(state = picker)
    }
}

@Composable
fun DateButton(label: String, date: LocalDate, onPick: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    PickerField(label, formatDate(date), { open = true }, modifier)
    if (open) DateDialog(date, onPick, onClose = { open = false })
}

/** A date that may stay empty. The picker starts at [suggestion]. */
@Composable
fun OptionalDateButton(
    label: String,
    date: LocalDate?,
    suggestion: LocalDate,
    onPick: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PickerField(label, date?.let { formatDate(it) } ?: "No date", { open = true }, Modifier.weight(1f))
        if (date != null) IconButton(Icons.Close, "Clear date", { onPick(null) })
    }
    if (open) DateDialog(date ?: suggestion, onPick, onClose = { open = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeButton(time: LocalTime, onPick: (LocalTime) -> Unit, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val pattern = if (is24Hour) "HH:mm" else "h:mm a"
    PickerField("Time", DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH).format(time), { open = true }, modifier)
    if (open) {
        val picker = rememberTimePickerState(time.hour, time.minute, is24Hour)
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Set time") },
            text = { TimeInput(state = picker) },
            confirmButton = {
                DialogButton("Set time") {
                    onPick(LocalTime.of(picker.hour, picker.minute))
                    open = false
                }
            },
            dismissButton = { DialogButton("Cancel") { open = false } },
        )
    }
}
