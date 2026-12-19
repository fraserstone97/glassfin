package com.github.damontecres.wholphin.ui.preferences

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.glass.settings.GlassSettingsRow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.SwitchColors
import androidx.tv.material3.SwitchDefaults
import com.github.damontecres.wholphin.preferences.AppThemeColors
import com.github.damontecres.wholphin.ui.theme.LocalTheme

@Composable
fun SwitchPreference(
    title: String,
    value: Boolean,
    onClick: () -> Unit,
    summaryOn: String?,
    summaryOff: String?,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) = SwitchPreference(
    title = title,
    value = value,
    onClick = onClick,
    modifier = modifier,
    summary = if (value) summaryOn else summaryOff,
    onLongClick = onLongClick,
    interactionSource = interactionSource,
)

@Composable
fun SwitchPreference(
    title: String,
    value: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    onLongClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    note: String? = null,
) {
    // Glassfin: [note] says why the setting does nothing right now ("Needs FFmpeg"). It always
    // goes to the left pane, so the row still shows On or Off like its neighbours.
    // tvOS toggles are text ("On"/"Off") that flips in place, with no switch. A short
    // summary other than Enabled/Disabled ("Show", "Automatic") is the value itself; a long one
    // describes the row in the left pane.
    val enabledText = stringResource(R.string.enabled)
    val disabledText = stringResource(R.string.disabled)
    val plain = summary == null || summary == enabledText || summary == disabledText
    val short = !plain && summary!!.length <= 14
    GlassSettingsRow(
        title = title,
        onClick = onClick,
        modifier = modifier,
        value = if (short) summary else if (value) "On" else "Off",
        description = note ?: summary.takeIf { !plain && !short },
        onLongClick = onLongClick,
        interactionSource = interactionSource,
    )
}

@Composable
fun SwitchColors(): SwitchColors {
    val theme = LocalTheme.current
    return when (theme) {
        AppThemeColors.UNRECOGNIZED,
        AppThemeColors.PURPLE,
        AppThemeColors.BLUE,
        -> {
            SwitchDefaults.colors()
        }

        AppThemeColors.GREEN,
        AppThemeColors.ORANGE,
        AppThemeColors.BOLD_BLUE,
        AppThemeColors.OLED_BLACK,
        AppThemeColors.RED,
        AppThemeColors.BROWN,
        -> {
            SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}
