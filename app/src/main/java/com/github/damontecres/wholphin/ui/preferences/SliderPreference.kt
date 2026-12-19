package com.github.damontecres.wholphin.ui.preferences

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.ProvideTextStyle
import com.github.damontecres.wholphin.preferences.AppSliderPreference
import com.github.damontecres.wholphin.ui.components.SliderBar
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.style.TextOverflow
import com.github.damontecres.wholphin.ui.components.SliderColors
import com.github.damontecres.wholphin.ui.glass.GlassStyle
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.contentColor
import com.github.damontecres.wholphin.ui.glass.glassBody
import com.github.damontecres.wholphin.ui.glass.lerpColor
import com.github.damontecres.wholphin.ui.glass.regular
import com.github.damontecres.wholphin.ui.glass.settings.LocalSettingsPane
import com.github.damontecres.wholphin.ui.glass.settings.SettingsLayout
import com.github.damontecres.wholphin.ui.glass.settings.rememberFocusStateFrom

@Composable
fun SliderPreference(
    preference: AppSliderPreference<*>,
    title: String,
    summary: String?,
    value: Long,
    onChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    summaryBelow: Boolean = false,
    additionalSummary: @Composable (ColumnScope.() -> Unit)? = null,
) {
    // Glassfin: a Settings row with the slider under its title. The slider takes focus itself;
    // the row's plate follows it.
    val state = rememberFocusStateFrom(interactionSource)
    val focused = state.isFocused
    val pane = LocalSettingsPane.current
    // The row's own note (such as "Takes effect next time Glassfin starts") shows in the left pane
    val note = preference.summary?.let { stringResource(it) }
    LaunchedEffect(focused, note) { if (focused) pane?.description = note }
    val contentColor = if (focused) Color.Black else Color.White
    // The value text follows the knob as it moves; the save waits for a pause in the presses
    val context = LocalContext.current
    var liveValue by remember { mutableLongStateOf(value) }
    val liveSummary = if (liveValue == value) summary else preference.summary(context, liveValue) ?: summary
    val sliderColors =
        SliderColors(
            activeFocused = Color(0xFF1C1C1E),
            activeUnfocused = Color.White.copy(alpha = 0.9f),
            inactiveFocused = Color.Black.copy(alpha = 0.18f),
            inactiveUnfocused = Color.White.copy(alpha = 0.25f),
        )

    Column(
        verticalArrangement = Arrangement.spacedBy(10.ap),
        modifier =
            modifier
                .padding(horizontal = SettingsLayout.GROW.ap)
                .fillMaxWidth()
                .glassBody(state, GlassStyle.Glass, SettingsLayout.ROW_H / 2f, growPx = SettingsLayout.GROW.toFloat(), plateColor = Color(0xFFFCFCFC))
                .padding(horizontal = 32.ap, vertical = 18.ap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.ap)) {
            BasicText(
                text = title,
                style = GlassType.Headline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = { state.contentColor() },
                modifier = Modifier.weight(1f),
            )
            if (!summaryBelow && liveSummary != null) {
                BasicText(
                    text = liveSummary,
                    style = GlassType.Headline.regular,
                    maxLines = 1,
                    color = { lerpColor(Color.White.copy(alpha = 0.5f), Color(0xFF8E8E93), state.focus) },
                )
            }
        }

        ProvideTextStyle(PreferenceSummaryStyle.copy(color = contentColor)) {
            additionalSummary?.invoke(this)
        }

        SliderBar(
            value = value,
            min = preference.min,
            max = preference.max,
            interval = preference.interval,
            onChange = onChange,
            enableWrapAround = false,
            interactionSource = interactionSource,
            colors = sliderColors,
            commitDelayMs = SLIDER_COMMIT_DELAY_MS,
            onLiveChange = { liveValue = it },
            modifier = Modifier.fillMaxWidth(),
        )
        if (summaryBelow && liveSummary != null) {
            BasicText(
                text = liveSummary,
                style = GlassType.Body.regular,
                color = { lerpColor(Color.White.copy(alpha = 0.6f), Color(0xFF8E8E93), state.focus) },
            )
        }
    }
}

/** How long a Settings slider waits after the last press before saving. */
private const val SLIDER_COMMIT_DELAY_MS = 300L
