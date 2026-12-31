package com.spendember.app.ui

import android.text.format.DateFormat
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spendember.app.core.Money
import com.spendember.app.ledger.Direction
import com.spendember.app.ui.theme.CardShape
import com.spendember.app.ui.theme.EMBER_COLORS
import com.spendember.app.ui.theme.Ember
import com.spendember.app.ui.theme.FieldShape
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

// The parts every screen is built from: soft cards that are lit from above, and round buttons.
// Pressing a card or a button makes it sink a little.

/** Room at the end of a tab's list, which runs on behind the floating bar and the add button. */
val LIST_END = 200.dp

/** Space at the sides of every screen. */
val SIDE = 20.dp

/** Space between the parts of a screen. */
val PART_GAP = 24.dp

// ---------- Headers and page frames ----------

/**
 * The top of the sections. Home has the app's name, the others their own. The titles slide with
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
            // The app's name stays, out of sight, so that it does not come in again on every way back to Home.
            Tab.entries.filter { it.ordinal in near || it == Tab.HOME }.forEach { tab ->
                key(tab) {
                    val slide = Modifier.graphicsLayer {
                        val away = tab.ordinal - position()
                        translationX = away * size.width
                        alpha = (1f - abs(away) * 1.4f).coerceIn(0f, 1f)
                    }
                    // As wide as the header, so that two titles never touch.
                    val quiet = if (tab.ordinal in near) Modifier else Modifier.clearAndSetSemantics {}
                    Box(slide.fillMaxWidth().then(quiet)) {
                        if (tab == Tab.HOME) Wordmark()
                        else Text(
                            tab.label,
                            style = MaterialTheme.typography.displaySmall,
                            maxLines = 1,
                            modifier = Modifier.semantics { heading() },
                        )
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

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.headlineMedium, modifier = modifier.semantics { heading() })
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
    size: TextUnit = 40.sp,
) {
    BasicText(
        text = text,
        modifier = modifier.fillMaxWidth(),
        style = MaterialTheme.typography.displayMedium.asAmount()
            .copy(color = color, lineHeight = TextUnit.Unspecified, textAlign = textAlign),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = size),
    )
}

/** How much of something is used, from 0 to 100. The words beside it say the same. */
@Composable
fun Progress(percent: Int, modifier: Modifier = Modifier, color: Color = Tone.accent) {
    val grown by rememberEntrance(200, tween(800))
    val part by animateFloatAsState(percent.coerceIn(0, 100) / 100f, label = "progress")
    val fill = if (color == Tone.accent) Brush.horizontalGradient(EMBER_COLORS.reversed()) else SolidColor(color)
    Box(modifier.fillMaxWidth().height(10.dp).clip(PillShape).background(Tone.field)) {
        if (percent > 0) Box(Modifier.fillMaxWidth(part * grown).fillMaxHeight().background(fill, PillShape))
    }
}

// ---------- Panels and rows ----------

/** A soft card, lit from above. With [onClick] it sinks under a finger. [fill] replaces its usual colour. */
@Composable
fun Slab(
    modifier: Modifier = Modifier,
    fill: Color? = null,
    shape: RoundedCornerShape = CardShape,
    padding: Dp = 20.dp,
    gap: Dp = 8.dp,
    onClick: (() -> Unit)? = null,
    action: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val face = if (fill == null) Brush.verticalGradient(listOf(Tone.panelTop, Tone.panel)) else SolidColor(fill)
    Column(
        modifier.fillMaxWidth().sink(source).lit(shape).background(face)
            .then(
                if (onClick == null) Modifier
                else Modifier.clickable(source, indication = null, onClickLabel = action, role = Role.Button, onClick = onClick),
            )
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}

/** Gives way a little while [source] is pressed. */
@Composable
private fun Modifier.sink(source: MutableInteractionSource, to: Float = 0.97f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val push by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 1500f), label = "push")
    return graphicsLayer {
        scaleX = 1f - (1f - to) * push
        scaleY = scaleX
    }
}

/** A soft shadow below and a thin edge that is brightest on top, cut to [shape]. */
@Composable
fun Modifier.lit(shape: RoundedCornerShape, height: Dp = 10.dp): Modifier {
    val edge = Tone.outline
    return shadow(height, shape, clip = false, ambientColor = Tone.shadow, spotColor = Tone.shadow).clip(shape)
        .border(1.dp, Brush.verticalGradient(listOf(edge, edge.copy(alpha = edge.alpha * 0.35f))), shape)
}

/** A card with a title. */
@Composable
fun Panel(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Slab(modifier) {
        SectionTitle(title)
        content()
    }
}

/** A card with a picture on top, for a screen with nothing on it yet. */
@Composable
fun PictureCard(art: Art, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Slab(modifier, padding = 0.dp, gap = 0.dp) {
        PictureBand(art)
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/** Rows that share one card. */
@Composable
fun RowsCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Slab(modifier, padding = 0.dp, gap = 0.dp, content = content)

/** A thin line along the top edge, between one row and the next. */
@Composable
fun Modifier.lineAbove(show: Boolean = true): Modifier {
    val color = Tone.line
    return if (!show) this else drawBehind { drawLine(color, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
}

/** A round [mark], title and detail on the left, amount on the right. A thin line parts the rows. Goes in a [RowsCard]. */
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
    mark: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().lineAbove(!first)
            .clickable(onClickLabel = "Open details", onClick = onClick)
            .heightIn(min = 72.dp).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (mark != null) Box(Modifier.padding(end = 14.dp)) { mark() }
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

/** The round mark at the start of a row, with an [icon] or the first letter of a name. */
@Composable
fun RowMark(ink: Color = Tone.text, fill: Color = Tone.field, icon: ImageVector? = null, letter: String = "") {
    Box(
        Modifier.size(44.dp).background(fill, PillShape).border(1.dp, Tone.outline, PillShape).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = ink)
        else Text(letter, style = MaterialTheme.typography.titleMedium, color = ink)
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

/** Which way the money of an entry went. */
@Composable
fun EntryMark(item: EntryItem) = when {
    item.kind == EntryKind.UNCLEAR -> RowMark(Tone.warning, Tone.warningFill, Icons.Unclear)
    item.kind == EntryKind.TRANSFER -> RowMark(Tone.muted, icon = Icons.Swap)
    item.entry.direction == Direction.IN -> RowMark(Tone.income, icon = Icons.In)
    else -> RowMark(Tone.accentText, icon = Icons.Out)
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
        mark = { EntryMark(item) },
    )
}

// ---------- Buttons and choices ----------

enum class ButtonKind { PRIMARY, SECONDARY, ACCENT, DANGER }

/** A round button that sinks under a finger. With [ember] it is orange and glows. */
@Composable
private fun MainFrame(
    onClick: () -> Unit,
    description: String,
    ember: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    side: Dp = 14.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val frame = if (ember) {
        Modifier.shadow(14.dp, PillShape, clip = false, ambientColor = Tone.accent, spotColor = Tone.accent)
            .background(Ember, PillShape)
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent)), PillShape)
    } else {
        Modifier.lit(PillShape).background(Brush.verticalGradient(listOf(Tone.panelTop, Tone.field)))
    }
    Box(
        modifier.sink(source, to = 0.94f)
            .clickable(source, indication = null, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { onClick(); true }
            },
        propagateMinConstraints = true,
    ) {
        Row(
            frame.heightIn(min = size).widthIn(min = size).padding(horizontal = side, vertical = 8.dp),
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
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MainFrame(onVoice, "Add by voice", ember = false, modifier = Modifier.bounce { mic }) {
            Icon(Icons.Mic, null, Modifier.graphicsLayer { rotationZ = (1f - mic) * 60f }, tint = Tone.text)
        }
        MainFrame(onAdd, "Add", ember = true, modifier = Modifier.bounce { add }) {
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
    MainFrame(onClick, description, ember = false, modifier = modifier, size = 48.dp, side = 8.dp) {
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
            onClick, description, ember = true, modifier = modifier,
            size = if (kind == ButtonKind.PRIMARY) 58.dp else 50.dp, side = 24.dp,
        ) { Label(Tone.onAccent, bold = true) }
        return
    }
    val (fill, ink) = when {
        !enabled -> Tone.field to Tone.muted
        kind == ButtonKind.DANGER -> Tone.dangerFill to Tone.danger
        else -> Tone.field to Tone.text
    }
    Row(
        modifier.heightIn(min = 48.dp).clip(PillShape).background(fill)
            .border(1.dp, Tone.outline, PillShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) { Label(ink, bold = false) }
}

/**
 * What is chosen among filters turns to ember. In a form, with [tick], it only gets an orange edge and a tick, so that
 * the button that saves stays the brightest thing on the screen.
 */
@Composable
private fun ChoiceBox(
    text: String,
    selected: Boolean,
    modifier: Modifier,
    shape: RoundedCornerShape = FieldShape,
    ink: Color = Tone.text,
    tick: Boolean = true,
) {
    val lit by animateFloatAsState(if (selected) 1f else 0f, label = "choice")
    val rest = Tone.field
    val soft = Tone.accentFill
    val on = if (tick) Tone.text else Tone.onAccent
    Row(
        modifier.heightIn(min = 48.dp)
            .drawBehind {
                drawRect(rest)
                if (tick) drawRect(soft, alpha = lit) else drawRect(Ember, alpha = lit)
            }
            .border(if (selected && tick) 1.5.dp else 1.dp, if (selected && tick) Tone.accent else Tone.outline, shape)
            .padding(horizontal = if (tick) 16.dp else 13.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected && tick) Icon(Icons.Check, null, Modifier.size(18.dp), tint = Tone.accentText)
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) on else ink,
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
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(FieldShape).background(Tone.field)
                .border(1.dp, Tone.outline, FieldShape)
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
