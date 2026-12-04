package com.github.damontecres.wholphin.ui.glass

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation

private const val FIELD_H = 66
private const val FIELD_RADIUS = 16f
private val FieldInk = Color(0xFF1C1C1E)

/**
 * A tvOS text field: a 66 px glass bar with grey placeholder text that turns into a white plate
 * with dark text when focused (growing 8 px, as buttons do). Typing goes through the TV's own
 * keyboard. [isError] rings it in red.
 */
@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    widthPx: Int = 860,
    password: Boolean = false,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    focusRequester: FocusRequester? = null,
) {
    val state = remember { GlassFocusState() }
    val focused = state.isFocused
    val shape = RoundedCornerShape(FIELD_RADIUS.ap)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = GlassType.Body.copy(color = if (focused) FieldInk else GlassColors.Label),
        cursorBrush = SolidColor(if (focused) FieldInk else Color.White),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        modifier =
            modifier
                .width(widthPx.ap)
                .height(FIELD_H.ap)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .glassFocus(state, GlassMotion.BUTTON_IN_MS, GlassMotion.BUTTON_OUT_MS)
                .glassBody(state, GlassStyle.Glass, FIELD_RADIUS)
                .then(if (isError) Modifier.border(2.ap, Color(0xFFFF453A), shape) else Modifier),
        decorationBox = { inner ->
            Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 28.ap),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    BasicText(
                        text = placeholder,
                        style = GlassType.Body,
                        color = { if (state.isFocused) FieldInk.copy(alpha = 0.45f) else GlassColors.LabelSecondary },
                        maxLines = 1,
                    )
                }
                inner()
            }
        },
    )
}
