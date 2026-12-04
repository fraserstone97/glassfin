package com.github.damontecres.wholphin.ui.main.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.preferences.ComposablePreference
import com.github.damontecres.wholphin.ui.tryRequestFocus

@Composable
fun HomeSettingsGlobal(
    preferences: AppPreferences,
    onPreferenceChange: (AppPreferences) -> Unit,
    onClickResize: (Int) -> Unit,
    onClickViewNextUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstFocus: FocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { firstFocus.tryRequestFocus() }
    Column(modifier = modifier) {
        TitleText(stringResource(R.string.settings))
        HomeSettingsLazyColumn(
            modifier =
                modifier
                    .fillMaxHeight()
                    .focusRestorer(firstFocus),
        ) {
            item {
                ComposablePreference(
                    preference = AppPreference.HomePageItems,
                    value = AppPreference.HomePageItems.getter.invoke(preferences),
                    onValueChange = {
                        val newPrefs = AppPreference.HomePageItems.setter.invoke(preferences, it)
                        onPreferenceChange.invoke(newPrefs)
                    },
                    onNavigate = {},
                    modifier = Modifier.focusRequester(firstFocus),
                )
            }
            item {
                ComposablePreference(
                    preference = AppPreference.RewatchNextUp,
                    value = AppPreference.RewatchNextUp.getter.invoke(preferences),
                    onValueChange = {
                        val newPrefs = AppPreference.RewatchNextUp.setter.invoke(preferences, it)
                        onPreferenceChange.invoke(newPrefs)
                    },
                    onNavigate = {},
                    modifier = Modifier,
                )
            }
            item {
                ComposablePreference(
                    preference = AppPreference.MaxDaysNextUp,
                    value = AppPreference.MaxDaysNextUp.getter.invoke(preferences),
                    onValueChange = {
                        val newPrefs = AppPreference.MaxDaysNextUp.setter.invoke(preferences, it)
                        onPreferenceChange.invoke(newPrefs)
                    },
                    onNavigate = {},
                    modifier = Modifier,
                )
            }
            item {
                ComposablePreference(
                    preference = AppPreference.HomeClickToPlay,
                    value = AppPreference.HomeClickToPlay.getter.invoke(preferences),
                    onValueChange = {
                        val newPrefs = AppPreference.HomeClickToPlay.setter.invoke(preferences, it)
                        onPreferenceChange.invoke(newPrefs)
                    },
                    onNavigate = {},
                    modifier = Modifier,
                )
            }
            // Glassfin: no card resizing (Home uses Apple's fixed tile sizes).
            item { HorizontalDivider(color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.12f)) }
            item {
                HomeSettingsListItem(
                    selected = false,
                    headlineText = stringResource(R.string.view_removed_next_up),
                    leadingContent = {
                        Text(
                            text = stringResource(R.string.fa_eye),
                            fontFamily = FontAwesome,
                        )
                    },
                    onClick = onClickViewNextUp,
                    modifier = Modifier,
                )
            }
        }
    }
}
