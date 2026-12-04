package com.github.damontecres.wholphin.ui.setup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.glass.GlassButton
import com.github.damontecres.wholphin.ui.glass.GlassColors
import com.github.damontecres.wholphin.ui.glass.GlassStyle
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.glassPanel
import com.github.damontecres.wholphin.ui.glass.setup.GlassSetupSheet
import com.github.damontecres.wholphin.ui.glass.setup.SetupText
import com.github.damontecres.wholphin.ui.playback.isEnterKey
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What a PIN is made of: the remote's arrows (U/R/D/L) and number keys. */
private fun pinKey(e: KeyEvent): String? =
    when (e.key) {
        Key.DirectionUp -> "U"
        Key.DirectionRight -> "R"
        Key.DirectionDown -> "D"
        Key.DirectionLeft -> "L"
        Key.Zero, Key.NumPad0 -> "0"
        Key.One, Key.NumPad1 -> "1"
        Key.Two, Key.NumPad2 -> "2"
        Key.Three, Key.NumPad3 -> "3"
        Key.Four, Key.NumPad4 -> "4"
        Key.Five, Key.NumPad5 -> "5"
        Key.Six, Key.NumPad6 -> "6"
        Key.Seven, Key.NumPad7 -> "7"
        Key.Eight, Key.NumPad8 -> "8"
        Key.Nine, Key.NumPad9 -> "9"
        else -> null
    }

/**
 * Takes PIN keys before focus sees them: each arrow or number is added on release (the press is
 * swallowed too, so the arrows never move focus). Select passes through.
 */
private fun Modifier.pinKeys(onKey: (String) -> Unit): Modifier =
    onPreviewKeyEvent { e ->
        val k = pinKey(e) ?: return@onPreviewKeyEvent false
        if (e.type == KeyEventType.KeyUp) onKey(k)
        true
    }

internal const val PIN_HINT = "Use the arrows or the number buttons on your remote."

/** Shakes side to side, as tvOS's passcode field does when the code is wrong. */
private suspend fun Animatable<Float, *>.shake() {
    snapTo(0f)
    animateTo(
        0f,
        keyframes {
            durationMillis = 420
            -28f at 60
            24f at 130
            -18f at 200
            12f at 270
            -6f at 340
        },
    )
}

/**
 * The PIN so far: a dark glass capsule with a white dot for each key pressed (the keys
 * themselves are never shown), shaking when [shakeX] moves.
 */
@Composable
fun PinEntryDots(
    count: Int,
    modifier: Modifier = Modifier,
    shakeX: Float = 0f,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .offset(x = shakeX.ap)
                .semantics { contentDescription = if (count == 1) "1 key entered" else "$count keys entered" }
                .defaultMinSize(minWidth = 420.ap)
                .height(96.ap)
                .glassPanel(48)
                .padding(horizontal = 40.ap),
    ) {
        if (count == 0) {
            BasicText(
                text = "PIN",
                style = GlassType.Body,
                color = { GlassColors.LabelTertiary },
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(22.ap)) {
                repeat(count) {
                    Box(
                        modifier =
                            Modifier
                                .size(18.ap)
                                .clip(CircleShape)
                                .background(Color.White),
                    )
                }
            }
        }
    }
}

/**
 * Unlocking a profile that has a PIN: the setup backdrop, "Enter PIN", the dots, and one button,
 * Sign In with Password Instead, which holds focus while the arrows and numbers type the PIN.
 * When [pin] is known, a wrong PIN of the right length shakes the dots and clears them.
 */
@Composable
fun PinEntry(
    onTextChange: (String) -> Unit,
    onClickServerAuth: () -> Unit,
    modifier: Modifier = Modifier,
    pin: String? = null,
) {
    var input by remember { mutableStateOf("") }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        focus.tryRequestFocus()
    }
    PinEntryDots(input.length, modifier.padding(bottom = 36.ap), shakeX = shake.value)
    GlassButton(
        text = "Sign In with Password Instead",
        onClick = onClickServerAuth,
        style = GlassStyle.Glass,
        focusRequester = focus,
        modifier =
            Modifier.pinKeys { k ->
                val str = input + k
                input = str
                onTextChange(str)
                if (pin != null && str.length >= pin.length && str != pin) {
                    scope.launch {
                        delay(150)
                        shake.shake()
                        input = ""
                    }
                }
            },
    )
    SetupText(
        text = stringResource(R.string.will_remove_pin).replaceFirstChar { it.uppercase() } + ".",
        color = GlassColors.LabelTertiary,
        modifier = Modifier.padding(top = 4.ap),
    )
}

/**
 * Setting or confirming a PIN: the dots take focus themselves, the arrows and numbers type, and
 * Select confirms ([onConfirm]; null when the PIN is checked as it's typed). [message] is shown
 * under the dots in red, for a PIN that's too short or doesn't match.
 */
@Composable
fun PinEntryCreate(
    onTextChange: (String) -> Unit,
    onConfirm: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
    message: String? = null,
    shakeKey: Int = 0,
) {
    var input by remember { mutableStateOf("") }
    val shake = remember { Animatable(0f) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        focus.tryRequestFocus()
    }
    LaunchedEffect(shakeKey) {
        if (shakeKey > 0) {
            shake.shake()
            input = ""
        }
    }
    PinEntryDots(
        count = input.length,
        shakeX = shake.value,
        modifier =
            modifier
                .focusRequester(focus)
                .pinKeys { k ->
                    val str = input + k
                    input = str
                    onTextChange(str)
                }.onPreviewKeyEvent {
                    if (onConfirm != null && isEnterKey(it)) {
                        if (it.type == KeyEventType.KeyUp) onConfirm(input)
                        true
                    } else {
                        false
                    }
                }.focusable(),
    )
    BasicText(
        text = message ?: if (onConfirm != null) "Press Select when you're done." else "",
        style = GlassType.Callout.copy(textAlign = TextAlign.Center),
        color = { if (message != null) Color(0xFFFF453A) else GlassColors.LabelSecondary },
        modifier = Modifier.padding(top = 12.ap),
    )
}

/** Asks for a profile's PIN before switching to it. */
@Composable
fun PinEntryDialog(
    onDismissRequest: () -> Unit,
    onTextChange: (String) -> Unit,
    onClickServerAuth: () -> Unit,
    pin: String? = null,
) {
    GlassSetupSheet(
        title = stringResource(R.string.enter_pin),
        subtitle = PIN_HINT,
        onDismissRequest = onDismissRequest,
    ) {
        PinEntry(
            onTextChange = onTextChange,
            onClickServerAuth = onClickServerAuth,
            pin = pin,
        )
    }
}
