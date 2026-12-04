package com.github.damontecres.wholphin.ui.preferences

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.glass.setup.GlassSetupSheet
import com.github.damontecres.wholphin.ui.setup.PIN_HINT
import com.github.damontecres.wholphin.ui.setup.PinEntryCreate

enum class PinFlowState {
    ENTER_PIN_TO_REMOVE,
    ENTER_PIN,
    CONFIRM_PIN,
}

enum class ProfileProtection {
    NONE,
    PIN,
    LOGIN,
}

/**
 * Adding or removing a profile's PIN on one glass setup sheet: enter it, then confirm it (or, to
 * remove one, enter the current PIN). Mistakes shake the dots and say what went wrong underneath.
 */
@Composable
fun SetPinFlow(
    currentPin: String?,
    onAddPin: (String) -> Unit,
    onRemovePin: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    var flowState by
        remember {
            mutableStateOf(if (currentPin.isNullOrBlank()) PinFlowState.ENTER_PIN else PinFlowState.ENTER_PIN_TO_REMOVE)
        }
    var pendingPin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var shakes by remember { mutableIntStateOf(0) }
    val fail: (String) -> Unit = {
        message = it
        shakes++
    }

    GlassSetupSheet(
        title =
            when (flowState) {
                PinFlowState.ENTER_PIN_TO_REMOVE -> "Remove PIN"
                PinFlowState.ENTER_PIN -> stringResource(R.string.enter_pin)
                PinFlowState.CONFIRM_PIN -> stringResource(R.string.confirm_pin)
            },
        subtitle =
            if (flowState == PinFlowState.ENTER_PIN_TO_REMOVE) {
                "Enter the current PIN. Use the arrows or the number buttons on your remote."
            } else {
                PIN_HINT
            },
        onDismissRequest = onDismissRequest,
    ) {
        key(flowState) {
            when (flowState) {
                PinFlowState.ENTER_PIN_TO_REMOVE -> {
                    PinEntryCreate(
                        onTextChange = {
                            message = null
                            if (it == currentPin) {
                                onRemovePin()
                            } else if (currentPin != null && it.length >= currentPin.length) {
                                fail(context.getString(R.string.incorrect))
                            }
                        },
                        onConfirm = null,
                        message = message,
                        shakeKey = shakes,
                    )
                }

                PinFlowState.ENTER_PIN -> {
                    PinEntryCreate(
                        onTextChange = { message = null },
                        onConfirm = {
                            if (it.length >= 4) {
                                pendingPin = it
                                message = null
                                shakes = 0
                                flowState = PinFlowState.CONFIRM_PIN
                            } else {
                                fail(context.getString(R.string.pin_too_short))
                            }
                        },
                        message = message,
                        shakeKey = shakes,
                    )
                }

                PinFlowState.CONFIRM_PIN -> {
                    PinEntryCreate(
                        onTextChange = { message = null },
                        onConfirm = {
                            if (it == pendingPin) {
                                onAddPin(pendingPin)
                            } else {
                                fail("Those PINs didn't match. Try again.")
                                flowState = PinFlowState.ENTER_PIN
                            }
                        },
                        message = message,
                        shakeKey = shakes,
                    )
                }
            }
        }
    }
}
