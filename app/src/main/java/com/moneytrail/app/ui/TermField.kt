package com.moneytrail.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.moneytrail.app.ui.theme.Square
import com.moneytrail.app.ui.theme.Term
import com.moneytrail.app.ui.theme.asAmount
import kotlinx.coroutines.delay

/** JetBrains Mono: every character is 0.6 of the font size wide. */
private const val CHARACTER_WIDTH = 0.6f

/** One line of input with a blinking block cursor while it is active. */
@Composable
fun TermField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    prefix: String? = null,
    prefixColor: Color = Term.muted,
    showLabel: Boolean = true,
    alignEnd: Boolean = false,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val shown = field.copy(text = value)
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var cursorOn by remember { mutableStateOf(true) }
    LaunchedEffect(focused, shown.text, shown.selection) {
        cursorOn = true
        while (focused) {
            delay(530)
            cursorOn = !cursorOn
        }
    }
    val cell = with(LocalDensity.current) { (style.fontSize * CHARACTER_WIDTH).toDp() }

    Column(modifier.fillMaxWidth()) {
        // The field itself carries the label for screen readers.
        if (showLabel) FieldLabel(label, Modifier.clearAndSetSemantics {})
        BasicTextField(
            value = shown,
            onValueChange = {
                field = it
                if (it.text != value) onValueChange(it.text)
            },
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            textStyle = style.copy(color = Term.text, textAlign = if (alignEnd) TextAlign.End else TextAlign.Start),
            singleLine = true,
            keyboardOptions = keyboardOptions,
            interactionSource = source,
            cursorBrush = SolidColor(Color.Transparent),
            onTextLayout = { layout = it },
            decorationBox = { input ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .background(Term.panel, Square)
                        .border(1.dp, if (focused) Term.green else Term.border, Square)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (prefix != null) {
                        Text(prefix, style = style, color = prefixColor, modifier = Modifier.padding(end = 8.dp))
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .drawWithContent {
                                drawContent()
                                val result = layout
                                if (focused && cursorOn && result != null) {
                                    val at = shown.selection.end.coerceAtMost(result.layoutInput.text.length)
                                    val caret = result.getCursorRect(at)
                                    val width = cell.toPx()
                                    // Long text scrolls inside the field, so keep the block in view.
                                    val x = caret.left.coerceIn(0f, (size.width - width).coerceAtLeast(0f))
                                    val atEnd = at == result.layoutInput.text.length
                                    drawRect(
                                        color = Term.green,
                                        topLeft = Offset(x, caret.top),
                                        size = Size(width, caret.height),
                                        alpha = if (atEnd) 1f else 0.4f,
                                    )
                                }
                            },
                    ) {
                        if (value.isEmpty() && placeholder.isNotEmpty()) {
                            Text(
                                placeholder,
                                style = style,
                                color = Term.muted,
                                maxLines = 1,
                                modifier = Modifier.padding(start = cell).clearAndSetSemantics {},
                            )
                        }
                        Box(Modifier.fillMaxWidth().padding(end = cell), propagateMinConstraints = true) { input() }
                    }
                }
            },
        )
    }
}

/** A rupee amount, right-aligned. [large] is for the main number of a screen. */
@Composable
fun AmountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    large: Boolean = false,
) {
    val type = MaterialTheme.typography
    TermField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        modifier = modifier,
        prefix = "₹",
        alignEnd = true,
        style = (if (large) type.displayMedium else type.headlineMedium).asAmount(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}
