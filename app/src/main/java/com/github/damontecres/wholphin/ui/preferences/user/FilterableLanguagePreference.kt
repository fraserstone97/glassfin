package com.github.damontecres.wholphin.ui.preferences.user

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.components.SelectedLeadingContent
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

/**
 * A filterable list of language choices ([PreferredLanguageType])
 */
@Composable
fun FilterableLanguagePreference(
    @StringRes title: Int,
    selectedOption: PreferredLanguageType,
    options: List<PreferredLanguageType>,
    onClickOption: (PreferredLanguageType) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }

    var filteredOptions by remember { mutableStateOf(options) }
    LaunchedEffect(query) {
        delay(500.milliseconds)
        if (query.isNotNullOrBlank()) {
            withContext(WholphinDispatchers.Default) {
                val q = query.lowercase()
                filteredOptions =
                    options
                        .filter {
                            // Only show languages, not "built-in" types
                            it is PreferredLanguageType.Language &&
                                (it.name.lowercase().contains(q) || it.iso.contains(q))
                        }.sortedByDescending {
                            // User is likely typing the first letters of a language, so show those first
                            // IE, for q="en", show English before Armenian and Bengali
                            (it as PreferredLanguageType.Language).name.lowercase().startsWith(q)
                        }
            }
        } else {
            filteredOptions = options
        }
    }

    // Glassfin: a glass menu with a search field at the top; focus starts on the chosen language.
    val focusRequesters = remember { List(options.size) { FocusRequester() } }
    val selectedIndex = remember { options.indexOf(selectedOption) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (selectedIndex + 1).coerceAtLeast(0))
    LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }
        (focusRequesters.getOrNull(selectedIndex) ?: focusRequesters.firstOrNull())?.tryRequestFocus()
    }
    com.github.damontecres.wholphin.ui.glass.GlassMenuPanel(
        title = stringResource(title),
        widthPx = 640,
        maxHeightPx = 860,
        origin = androidx.compose.ui.graphics.TransformOrigin.Center,
        listState = listState,
        modifier = modifier,
    ) {
        item {
            com.github.damontecres.wholphin.ui.glass.GlassTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search Languages",
                widthPx = 580,
                keyboardOptions =
                    androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = androidx.compose.ui.text.input.ImeAction.Search,
                    ),
                keyboardActions =
                    androidx.compose.foundation.text.KeyboardActions(
                        onSearch = { focusRequesters.firstOrNull()?.tryRequestFocus() },
                    ),
                modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 8.dp),
            )
        }
        itemsIndexed(filteredOptions) { index, option ->
            if (option is PreferredLanguageType.Divider) {
                com.github.damontecres.wholphin.ui.glass.GlassMenuSeparator()
            } else {
                com.github.damontecres.wholphin.ui.glass.GlassMenuSlotRow(
                    onClick = { onClickOption.invoke(option) },
                    leading = { SelectedLeadingContent(option == selectedOption) },
                    headline = {
                        val text =
                            when (option) {
                                PreferredLanguageType.AnyLanguage -> option.displayString.getString()
                                is PreferredLanguageType.Language -> option.displayString.getString()
                                is PreferredLanguageType.ServerProfile -> stringResource(R.string.use_user_profile)
                            }
                        Text(text)
                    },
                    supporting =
                        (option as? PreferredLanguageType.ServerProfile)?.name?.let { name ->
                            { Text(name) }
                        },
                    focusRequester = focusRequesters.getOrNull(index),
                )
            }
        }
    }
}
