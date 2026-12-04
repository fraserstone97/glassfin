package com.github.damontecres.wholphin.ui.preferences

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import com.github.damontecres.wholphin.ui.glass.settings.GlassChoicePage
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.tv.material3.Text

@Composable
fun <T> ChoicePreference(
    title: String,
    summary: String?,
    possibleValues: List<T>,
    selectedIndex: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    valueDisplay: @Composable (index: Int, item: T) -> Unit = { _, item -> Text(item.toString()) },
    subtitleDisplay: (index: Int, item: T) -> @Composable (() -> Unit)? = { _, _ -> null },
    optionLabel: (T) -> String = { it.toString() },
    optionSubtitle: @Composable (Int) -> String? = { null },
) {
    // Glassfin: the options open as their own Settings page, the current one ticked.
    var open by remember { mutableStateOf(false) }
    ClickPreference(
        title = title,
        summary = summary,
        onClick = { open = true },
        interactionSource = interactionSource,
        modifier = modifier,
        chevron = true,
    )
    if (open) {
        GlassChoicePage(
            title = title,
            count = possibleValues.size,
            label = { optionLabel(possibleValues[it]) },
            subtitle = optionSubtitle,
            isSelected = { it == selectedIndex },
            onSelect = {
                open = false
                onValueChange.invoke(it)
            },
            onDismiss = { open = false },
        )
    }
}
