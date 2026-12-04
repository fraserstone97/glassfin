package com.github.damontecres.wholphin.ui.preferences.user

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.JellyfinUserPreferences
import com.github.damontecres.wholphin.preferences.AppChoicePreference
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.SubtitleModePreference
import com.github.damontecres.wholphin.preferences.UserProfileSettings
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.preferences.ChoicePreference
import com.github.damontecres.wholphin.ui.preferences.ClickPreference
import com.github.damontecres.wholphin.ui.preferences.ComposablePreference
import com.github.damontecres.wholphin.ui.preferences.PreferenceValidation
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.glass.ap
import org.jellyfin.sdk.model.api.SubtitlePlaybackMode
import timber.log.Timber

/**
 * Page for showing settings derived from the user's profile on the server
 *
 * @see UserProfileSettings
 */
@Composable
fun UserProfilePreferencesPage(modifier: Modifier = Modifier) {
    // Glassfin: a tvOS Settings page.
    com.github.damontecres.wholphin.ui.glass.settings.GlassSettingsScaffold(
        title = stringResource(R.string.profile_specific_settings),
        modifier = modifier,
    ) { listModifier ->
        UserProfilePreferencesContent(listModifier)
    }
}

@Composable
fun UserProfilePreferencesContent(
    modifier: Modifier = Modifier,
    viewModel: UserPreferencesViewModel = hiltViewModel(),
    onFocus: (Int, Int) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    var focusedIndex by rememberSaveable { mutableStateOf(Pair(0, 0)) }
    val state = rememberLazyListState()

    val userDto by viewModel.currentUserDto.collectAsState()
    val preferences by viewModel.userAppPreferences.collectAsState()
    val audioLanguagePref by viewModel.audioLanguage.collectAsState()
    val subtitleLanguagePref by viewModel.subtitleLanguage.collectAsState()
    var showPreferredLanguageDialog by remember { mutableStateOf<Boolean?>(null) }

    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Forces the animated to trigger
        visible = true
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInHorizontally { it / 2 },
        exit = fadeOut() + slideOutHorizontally { it / 2 },
        modifier = modifier,
    ) {
        LaunchedEffect(Unit) {
            focusRequester.tryRequestFocus()
        }
        Column {
            LazyColumn(
                state = state,
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(com.github.damontecres.wholphin.ui.glass.settings.SettingsLayout.ROW_GAP.ap),
                contentPadding = PaddingValues(top = com.github.damontecres.wholphin.ui.glass.settings.SettingsLayout.FIRST_ROW.ap, bottom = 240.ap),
                modifier = Modifier,
            ) {
                UserProfileSettings.Preferences.forEachIndexed { groupIndex, group ->
                    item {
                        com.github.damontecres.wholphin.ui.glass.settings.GlassSettingsHeader(stringResource(group.title))
                    }
                    val groupPreferences =
                        group.preferences +
                            group.conditionalPreferences
                                .filter { it.condition.invoke(preferences) }
                                .map { it.preferences }
                                .flatten()
                    groupPreferences.forEachIndexed { prefIndex, pref ->
                        pref as AppPreference<JellyfinUserPreferences, Any>
                        item {
                            val interactionSource = remember { MutableInteractionSource() }
                            val focused = interactionSource.collectIsFocusedAsState().value

                            val modifier =
                                Modifier
                                    .ifElse(
                                        groupIndex == focusedIndex.first && prefIndex == focusedIndex.second,
                                        Modifier.focusRequester(focusRequester),
                                    ).onFocusChanged {
                                        if (it.isFocused) focusedIndex = Pair(groupIndex, prefIndex)
                                    }

                            LaunchedEffect(focused) {
                                if (focused) {
                                    focusedIndex = Pair(groupIndex, prefIndex)
                                    onFocus.invoke(groupIndex, prefIndex)
                                }
                            }
                            when (pref) {
                                UserProfileSettings.PreferredAudioLang -> {
                                    ClickPreference(
                                        title = stringResource(pref.title),
                                        onClick = { showPreferredLanguageDialog = true },
                                        summary = audioLanguagePref.selected.displayString.getString(),
                                        interactionSource = interactionSource,
                                        modifier = modifier,
                                    )
                                }

                                UserProfileSettings.PreferredSubtitleLang -> {
                                    ClickPreference(
                                        title = stringResource(pref.title),
                                        onClick = { showPreferredLanguageDialog = false },
                                        summary = subtitleLanguagePref.selected.displayString.getString(),
                                        interactionSource = interactionSource,
                                        modifier = modifier,
                                    )
                                }

                                UserProfileSettings.SubtitleModePref -> {
                                    pref as AppChoicePreference<JellyfinUserPreferences, SubtitleModePreference>
                                    val value = preferences.subtitleMode
                                    val values = stringArrayResource(pref.displayValues).toList()
                                    val summary =
                                        when (value) {
                                            SubtitleModePreference.USE_USER_PROFILE -> {
                                                val userMode = userDto?.configuration?.subtitleMode
                                                if (userMode != null) {
                                                    "${values[0]} - ${stringResource(userMode.stringRes)}"
                                                } else {
                                                    values[0]
                                                }
                                            }

                                            else -> {
                                                values[value.ordinal]
                                            }
                                        }
                                    val selectedIndex =
                                        remember(value) { pref.valueToIndex.invoke(value) }
                                    ChoicePreference(
                                        title = stringResource(pref.title),
                                        summary = summary,
                                        possibleValues = values,
                                        selectedIndex = selectedIndex,
                                        onValueChange = { index ->
                                            viewModel.updatePreferences {
                                                it.copy(subtitleMode = SubtitleModePreference.entries[index])
                                            }
                                        },
                                        modifier = modifier,
                                        interactionSource = interactionSource,
                                        subtitleDisplay = { index, _ ->
                                            val userMode = userDto?.configuration?.subtitleMode
                                            if (index == 0 && userMode != null) {
                                                {
                                                    Text(stringResource(userMode.stringRes))
                                                }
                                            } else {
                                                null
                                            }
                                        },
                                    )
                                }

                                else -> {
                                    val value = pref.getter.invoke(preferences)
                                    ComposablePreference(
                                        preference = pref,
                                        value = value,
                                        onNavigate = viewModel.navigationManager::navigateTo,
                                        onValueChange = { newValue ->
                                            val validation = pref.validate(preferences, newValue)
                                            when (validation) {
                                                is PreferenceValidation.Invalid -> {
                                                    // TODO?
                                                    Toast
                                                        .makeText(
                                                            context,
                                                            validation.message,
                                                            Toast.LENGTH_SHORT,
                                                        ).show()
                                                }

                                                PreferenceValidation.Valid -> {
                                                    viewModel.updatePreferences {
                                                        pref.setter(preferences, newValue)
                                                    }
                                                }
                                            }
                                        },
                                        interactionSource = interactionSource,
                                        modifier = modifier,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    showPreferredLanguageDialog?.let { isAudio ->
        com.github.damontecres.wholphin.ui.glass.GlassMenuDialog(
            onDismissRequest = { showPreferredLanguageDialog = null },
            alignment = androidx.compose.ui.Alignment.Center,
            dim = 0.3f,
        ) {
            val lang = if (isAudio) audioLanguagePref else subtitleLanguagePref
            FilterableLanguagePreference(
                title = if (isAudio) R.string.preferred_audio_language else R.string.preferred_subtitle_language,
                selectedOption = lang.selected,
                options = lang.options,
                onClickOption = { option ->
                    val value =
                        when (option) {
                            PreferredLanguageType.AnyLanguage -> UserProfileSettings.PREFER_ANY_LANGUAGE
                            is PreferredLanguageType.Language -> option.iso
                            is PreferredLanguageType.ServerProfile -> UserProfileSettings.USE_USER_PROFILE
                            PreferredLanguageType.Divider -> throw IllegalStateException("Cannot click on a divider")
                        }
                    Timber.v("Updating language pref to %s", option)
                    viewModel.updatePreferences {
                        if (isAudio) {
                            it.copy(preferredAudioLanguage = value)
                        } else {
                            it.copy(preferredSubtitleLanguage = value)
                        }
                    }
                    showPreferredLanguageDialog = null
                },
            )
        }
    }
}

val SubtitlePlaybackMode.stringRes: Int
    @StringRes get() =
        when (this) {
            SubtitlePlaybackMode.DEFAULT -> R.string.subtitle_mode_default
            SubtitlePlaybackMode.ALWAYS -> R.string.subtitle_mode_always
            SubtitlePlaybackMode.ONLY_FORCED -> R.string.subtitle_mode_only_forced
            SubtitlePlaybackMode.NONE -> R.string.subtitle_mode_none
            SubtitlePlaybackMode.SMART -> R.string.subtitle_mode_smart
        }
