package com.github.damontecres.wholphin.ui.preferences

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import com.github.damontecres.wholphin.ui.glass.settings.GlassChoicePage
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.tv.material3.Text

@Composable
fun <T> MultiChoicePreference(
    title: String,
    summary: String?,
    possibleValues: List<T>,
    selectedValues: Set<T>,
    onValueChange: (List<T>) -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    valueDisplay: @Composable (index: Int, item: T) -> Unit = { _, item -> Text(item.toString()) },
    subtitleDisplay: @Composable (index: Int, item: T) -> Unit = { _, item -> },
    optionLabel: (Int, T) -> String = { _, item -> item.toString() },
    optionSubtitle: @Composable (Int) -> String? = { null },
    minSelected: Int = 0,
) {
//    val values = stringArrayResource(preference.displayValues).toList()
//    val summary =
//        preference.summary?.let { stringResource(it) }
//            ?: preference.summary(context, value)
    val selectedValues =
        remember {
            val list = mutableStateSetOf<T>()
            list.addAll(selectedValues)
            list
        }

    val onClick = { item: T ->
        if (toggleChoice(selectedValues, item, minSelected)) {
            onValueChange.invoke(selectedValues.toList())
        }
    }

    // Glassfin: the options open as their own Settings page; each ticks and unticks in place.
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
            label = { optionLabel(it, possibleValues[it]) },
            subtitle = { optionSubtitle(it) },
            isSelected = { selectedValues.contains(possibleValues[it]) },
            onSelect = { onClick.invoke(possibleValues[it]) },
            onDismiss = { open = false },
            multi = true,
        )
    }
}

/**
 * Ticks [item] if it isn't in [selected], or unticks it if it is. An untick that would leave
 * fewer than [minSelected] ticked is ignored. Returns true when [selected] changed.
 */
internal fun <T> toggleChoice(
    selected: MutableSet<T>,
    item: T,
    minSelected: Int,
): Boolean =
    if (item in selected) {
        selected.size > minSelected && selected.remove(item)
    } else {
        selected.add(item)
    }
