package com.github.damontecres.wholphin.ui.preferences

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.github.damontecres.wholphin.ui.glass.settings.GlassSettingsRow

@Composable
fun ClickPreference(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    onLongClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    chevron: Boolean = false,
) {
    // Glassfin: a tvOS Settings row. A short summary is the row's value at the right; a longer
    // one describes the row in the page's left pane while it has focus.
    val short = summary != null && summary.length <= SETTINGS_VALUE_MAX
    GlassSettingsRow(
        title = title,
        onClick = onClick,
        modifier = modifier,
        value = summary.takeIf { short },
        chevron = chevron,
        description = summary.takeIf { !short },
        onLongClick = onLongClick,
        interactionSource = interactionSource,
    )
}

/** Longest summary shown as a row's value; longer ones go to the left pane. */
const val SETTINGS_VALUE_MAX = 26
