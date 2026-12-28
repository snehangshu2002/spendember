package com.spendember.app.ui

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.spendember.app.ui.theme.FieldShape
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
                        .heightIn(min = 52.dp)
                        .background(if (focused) Tone.accentFill else Tone.panel, FieldShape)
                        .border(if (focused) 2.dp else 1.5.dp, Tone.outline, FieldShape)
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
    InputField(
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
