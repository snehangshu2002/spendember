package com.spendember.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spendember.app.ui.theme.Ember
import com.spendember.app.ui.theme.FieldShape
import com.spendember.app.ui.theme.PillShape
import com.spendember.app.ui.theme.Tone
import com.spendember.app.ui.theme.asAmount

/** One line of input in a soft filled box, which turns orange while it is active. */
@Composable
fun InputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    prefix: String? = null,
    showLabel: Boolean = true,
    alignEnd: Boolean = false,
    singleLine: Boolean = true,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    // Text set from outside, such as a tapped name, puts the cursor at its end.
    val shown = if (field.text == value) field else TextFieldValue(value, TextRange(value.length))
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()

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
            textStyle = style.copy(color = Tone.text, textAlign = if (alignEnd) TextAlign.End else TextAlign.Start),
            singleLine = singleLine,
            keyboardOptions = keyboardOptions,
            visualTransformation = visualTransformation,
            interactionSource = source,
            cursorBrush = SolidColor(Tone.accentText),
            decorationBox = { input ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .background(if (focused) Tone.accentFill else Tone.field, FieldShape)
                        .border(if (focused) 2.dp else 1.dp, if (focused) Tone.accent else Tone.outline, FieldShape)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (prefix != null) {
                        val ink = if (focused) Tone.accentText else Tone.muted
                        Text(prefix, style = style, color = ink, modifier = Modifier.padding(end = 8.dp))
                    }
                    Box(Modifier.weight(1f), propagateMinConstraints = true) {
                        if (value.isEmpty() && placeholder.isNotEmpty()) {
                            val ink = if (focused) Tone.accentText else Tone.muted
                            Text(placeholder, style = style, color = ink, modifier = Modifier.clearAndSetSemantics {})
                        }
                        input()
                    }
                }
            },
        )
    }
}

/** A rupee amount, right-aligned. [large] is for the main number of a screen, which stands alone in the middle. */
@Composable
fun AmountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    large: Boolean = false,
) {
    if (large) {
        HeroAmountField(value, onValueChange, label, modifier)
        return
    }
    InputField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        modifier = modifier,
        prefix = "₹",
        alignEnd = true,
        style = MaterialTheme.typography.headlineMedium.asAmount(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

/** The number a form is about: large, without a box, over a line that lights up while it is typed. */
@Composable
private fun HeroAmountField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier) {
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val shown = if (field.text == value) field else TextFieldValue(value, TextRange(value.length))
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val lit by animateFloatAsState(if (focused) 1f else 0.35f, label = "line")
    // Long amounts are set smaller, so that they stay in sight.
    val size = if (value.length <= 7) 56.sp else if (value.length <= 10) 42.sp else 30.sp
    val style = MaterialTheme.typography.displayLarge.asAmount().copy(fontSize = size, lineHeight = TextUnit.Unspecified)
    BasicTextField(
        value = shown,
        onValueChange = {
            field = it
            if (it.text != value) onValueChange(it.text)
        },
        modifier = modifier.fillMaxWidth().semantics { contentDescription = label },
        textStyle = style.copy(color = Tone.text),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        interactionSource = source,
        cursorBrush = SolidColor(Tone.accentText),
        decorationBox = { input ->
            Column(
                Modifier.fillMaxWidth().emberGlow(Offset(0.5f, 1f), reach = 0.42f) { lit * 0.7f }.padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(label, style = MaterialTheme.typography.bodyLarge, color = Tone.muted, modifier = Modifier.clearAndSetSemantics {})
                Row(Modifier.heightIn(min = 76.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("₹", style = style, color = if (value.isEmpty()) Tone.muted else Tone.text, modifier = Modifier.clearAndSetSemantics {})
                    Box(Modifier.width(IntrinsicSize.Min)) {
                        if (value.isEmpty()) Text("0", style = style, color = Tone.muted, modifier = Modifier.clearAndSetSemantics {})
                        input()
                    }
                }
                Box(Modifier.width(132.dp).height(3.dp).graphicsLayer { alpha = lit }.background(Ember, PillShape))
            }
        },
    )
}
