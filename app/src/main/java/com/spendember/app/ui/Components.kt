package com.spendember.app.ui

import android.text.format.DateFormat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spendember.app.core.Money
import com.spendember.app.ledger.Direction
import com.spendember.app.ui.theme.CardShape
import com.spendember.app.ui.theme.FieldShape
import com.spendember.app.ui.theme.Leaning
import com.spendember.app.ui.theme.PillShape
import com.spendember.app.ui.theme.Tone
import com.spendember.app.ui.theme.asAmount
import com.spendember.app.ui.theme.setDarkTheme
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

// The parts every screen is built from: paper cards with a pen line around them and a hard shadow.
// Pressing a card or a button pushes it onto its shadow.

/** Room at the end of a tab's list so the add button never covers the last row. */
val LIST_END = 96.dp

/** Space at the sides of every screen. */
val SIDE = 20.dp

/** Space between the parts of a screen. */
val PART_GAP = 24.dp

// ---------- Headers and page frames ----------

/**
 * The top of the sections. Home has the app's name, the others "Your" and their own. The titles slide with
 * the pages, following [position], as in 1.5 for halfway between the second and the third.
 */
@Composable
fun AppHeader(position: () -> Float, onSettings: () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    Row(
        Modifier.fillMaxWidth().padding(start = SIDE, end = SIDE - 2.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val near by remember {
            derivedStateOf { floor(position()).toInt()..ceil(position()).toInt() }
        }
        Box(Modifier.weight(1f)) {
            Tab.entries.filter { it.ordinal in near }.forEach { tab ->
                key(tab) {
                    val slide = Modifier.graphicsLayer {
                        val away = tab.ordinal - position()
                        translationX = away * size.width
                        alpha = (1f - abs(away) * 1.4f).coerceIn(0f, 1f)
                    }
                    // As wide as the header, so that two titles never touch.
                    Box(slide.fillMaxWidth()) {
                        if (tab == Tab.HOME) Wordmark("spend", "ember", "Spendember", size = 32.dp, underline = true)
                        else Wordmark("Your ", tab.label.lowercase(), tab.label, size = 32.dp, leaningInk = Tone.text)
                    }
                }
            }
        }
        IconButton(Icons.Settings, "Settings", onSettings)
        Spacer(Modifier.width(10.dp))
        IconButton(
            icon = if (dark) Icons.Sun else Icons.Moon,
            description = if (dark) "Use light colours" else "Use dark colours",
            onClick = { setDarkTheme(context, !dark) },
        )
    }
}

/** A title with a back button, for screens opened from a tab. */
@Composable
fun TaskHeader(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = SIDE, end = SIDE, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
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
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = SIDE, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            content = content,
        )
        if (footer != null) {
            Column(
                Modifier.fillMaxWidth().background(Tone.surface).padding(horizontal = SIDE, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = footer,
            )
        }
    }
}

// ---------- Text ----------

/** [leaning] is the end of the title, set in the slanted type. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, leaning: String = "") {
    Text(
        buildAnnotatedString {
            append(text)
            if (leaning.isNotEmpty()) withStyle(Leaning) { append(" $leaning") }
        },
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
        modifier = modifier.fillMaxWidth().background(Tone.dangerFill, FieldShape).border(1.5.dp, Tone.danger, FieldShape)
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
        modifier = modifier.fillMaxWidth().background(Tone.warningFill, FieldShape).border(1.5.dp, Tone.warning, FieldShape)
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
        Text("Opening your ledger", color = Tone.muted)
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
        autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 40.sp),
    )
}

/** How much of something is used, from 0 to 100. The words beside it say the same. */
@Composable
fun Progress(percent: Int, modifier: Modifier = Modifier, color: Color = Tone.accent) {
    val grown by rememberEntrance(200, tween(800))
    val part by animateFloatAsState(percent.coerceIn(0, 100) / 100f, label = "progress")
    Box(
        modifier.fillMaxWidth().height(14.dp).clip(PillShape).background(Tone.field).border(1.5.dp, Tone.outline, PillShape),
    ) {
        if (percent > 0) Box(Modifier.fillMaxWidth(part * grown).fillMaxHeight().background(color).border(1.5.dp, Tone.outline))
    }
}

// ---------- Panels and rows ----------

/**
 * A paper card with a pen line and a hard shadow. It pops up when it first appears and, with [onClick],
 * is pushed onto its shadow by a finger.
 */
@Composable
fun Stamped(
    modifier: Modifier = Modifier,
    fill: Color = Tone.panel,
    shape: RoundedCornerShape = CardShape,
    depth: Dp = 4.dp,
    padding: Dp = 18.dp,
    gap: Dp = 8.dp,
    onClick: (() -> Unit)? = null,
    action: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val push by animateFloatAsState(if (pressed) 1f else 0f, spring(stiffness = 1500f), label = "push")
    val risen by rememberEntrance()
    val line = Tone.outline
    Box(modifier.fillMaxWidth().hardShadow(line, depth, shape).padding(end = depth, bottom = depth)) {
        Column(
            Modifier.fillMaxWidth()
                .graphicsLayer {
                    val down = depth.toPx() * (push + 1f - risen)
                    translationX = down
                    translationY = down
                }
                .clip(shape).background(fill).border(2.dp, line, shape)
                .then(
                    if (onClick == null) Modifier
                    else Modifier.clickable(source, indication = null, onClickLabel = action, role = Role.Button, onClick = onClick),
                )
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(gap),
            content = content,
        )
    }
}

private fun Modifier.hardShadow(color: Color, depth: Dp, shape: RoundedCornerShape): Modifier = drawBehind {
    val gap = depth.toPx()
    val face = Size(size.width - gap, size.height - gap)
    translate(gap, gap) { drawOutline(shape.createOutline(face, layoutDirection, this), color) }
}

/** A card with a title. [leaning] is the end of the title, set in the slanted type. */
@Composable
fun Panel(
    title: String,
    modifier: Modifier = Modifier,
    leaning: String = "",
    content: @Composable ColumnScope.() -> Unit,
) {
    Stamped(modifier) {
        SectionTitle(title, leaning = leaning)
        content()
    }
}

/** A card with a picture on top. [note] is a small line above its content. */
@Composable
fun PictureCard(
    art: Art,
    note: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    action: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Stamped(modifier, padding = 0.dp, gap = 0.dp, onClick = onClick, action = action) {
        PictureBand(art)
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(note, style = MaterialTheme.typography.labelSmall, color = Tone.muted)
            content()
        }
    }
}

/** Rows that share one card. */
@Composable
fun RowsCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Stamped(modifier, padding = 0.dp, gap = 0.dp, content = content)

/** A thin line along the top edge, between one row and the next. */
@Composable
fun Modifier.lineAbove(show: Boolean = true): Modifier {
    val color = Tone.line
    return if (!show) this else drawBehind { drawLine(color, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
}

/** Title and detail on the left, amount on the right. A thin line parts the rows. Goes in a [RowsCard]. */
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
        modifier = modifier.fillMaxWidth().lineAbove(!first)
            .clickable(onClickLabel = "Open details", onClick = onClick)
            .heightIn(min = 68.dp).padding(horizontal = 18.dp, vertical = 12.dp),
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

/** The amount with its [sign], which nothing at all does not need. */
fun signed(sign: String, amount: Money): String = if (amount == Money.ZERO) amount.format() else sign + amount.format()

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

/** A button with a pen line and a hard shadow. Pressing pushes it onto its shadow. */
@Composable
private fun MainFrame(
    onClick: () -> Unit,
    description: String,
    fill: Color,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    depth: Dp = 3.dp,
    side: Dp = 14.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val push by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 1500f), label = "push")
    val line = Tone.outline
    Box(
        modifier
            .clickable(source, indication = null, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { onClick(); true }
            }
            .hardShadow(line, depth, PillShape)
            .padding(end = depth, bottom = depth),
        propagateMinConstraints = true,
    ) {
        Row(
            Modifier.graphicsLayer {
                translationX = depth.toPx() * push
                translationY = depth.toPx() * push
            }.heightIn(min = size).widthIn(min = size)
                .background(fill, PillShape).border(2.dp, line, PillShape)
                .padding(horizontal = side, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** The microphone and the add button over every tab. They bounce in, one after the other. */
@Composable
fun AddButtons(onVoice: () -> Unit, onAdd: () -> Unit) {
    val mic by rememberEntrance(350)
    val add by rememberEntrance(470)
    fun Modifier.bounce(part: () -> Float) = graphicsLayer {
        scaleX = part()
        scaleY = part()
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MainFrame(onVoice, "Add by voice", Tone.panel, Modifier.bounce { mic }) {
            Icon(Icons.Mic, null, Modifier.graphicsLayer { rotationZ = (1f - mic) * 60f }, tint = Tone.text)
        }
        MainFrame(onAdd, "Add", Tone.accent, Modifier.bounce { add }) {
            Icon(Icons.Plus, null, Modifier.graphicsLayer { rotationZ = (1f - add) * -180f }, tint = Tone.onAccent)
            Text(
                "Add",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Tone.onAccent,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
    }
}

/** A small round button with only an icon. */
@Composable
fun IconButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    MainFrame(onClick, description, Tone.panel, modifier, size = 46.dp, depth = 2.dp, side = 8.dp) {
        Icon(icon, contentDescription = null, Modifier.size(22.dp), tint = Tone.text)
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
    @Composable
    fun Label(ink: Color, bold: Boolean) {
        if (icon != null) Icon(icon, contentDescription = null, Modifier.size(20.dp), tint = ink)
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            color = ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.clearAndSetSemantics { contentDescription = description },
        )
    }
    if (enabled && (kind == ButtonKind.PRIMARY || kind == ButtonKind.ACCENT)) {
        MainFrame(
            onClick, description, Tone.accent, modifier,
            size = if (kind == ButtonKind.PRIMARY) 52.dp else 46.dp, side = 20.dp,
        ) { Label(Tone.onAccent, bold = true) }
        return
    }
    val (fill, ink) = when {
        !enabled -> Tone.field to Tone.muted
        kind == ButtonKind.DANGER -> Tone.dangerFill to Tone.danger
        else -> Tone.panel to Tone.text
    }
    Row(
        modifier.heightIn(min = 48.dp).clip(PillShape).background(fill)
            .border(1.5.dp, if (enabled) ink else Tone.line, PillShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) { Label(ink, bold = false) }
}

/** What is chosen turns orange and, with [tick], also gets a tick. */
@Composable
private fun ChoiceBox(
    text: String,
    selected: Boolean,
    modifier: Modifier,
    shape: RoundedCornerShape = FieldShape,
    ink: Color = Tone.text,
    tick: Boolean = true,
) {
    val fill by animateColorAsState(if (selected) Tone.accent else Tone.panel, label = "choice")
    Row(
        modifier.heightIn(min = 48.dp).background(fill).border(if (selected) 2.dp else 1.5.dp, Tone.outline, shape)
            .padding(horizontal = if (tick) 16.dp else 13.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected && tick) Icon(Icons.Check, null, Modifier.size(18.dp), tint = Tone.onAccent)
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Tone.onAccent else ink,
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
        shape = PillShape,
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
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(FieldShape).background(Tone.panel)
                .border(1.5.dp, Tone.outline, FieldShape)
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
