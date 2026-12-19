package com.github.damontecres.wholphin.ui.preferences.subtitle

import com.github.damontecres.wholphin.ui.glass.settings.SettingsLayout
import com.github.damontecres.wholphin.ui.glass.settings.GlassSettingsHeader
import com.github.damontecres.wholphin.ui.glass.bold
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.GlassType
import androidx.compose.ui.graphics.Color
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.SubtitlePreferences
import com.github.damontecres.wholphin.preferences.lazyListWrapScrolling
import com.github.damontecres.wholphin.preferences.resetSubtitles
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.preferences.ClickPreference
import com.github.damontecres.wholphin.ui.preferences.ComposablePreference
import com.github.damontecres.wholphin.ui.preferences.PreferenceGroup
import com.github.damontecres.wholphin.ui.preferences.PreferenceValidation
import com.github.damontecres.wholphin.ui.preferences.PreferencesViewModel
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.ExceptionHandler
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SubtitlePreferencesContent(
    title: String,
    preferences: SubtitlePreferences,
    prefList: List<PreferenceGroup<SubtitlePreferences>>,
    onPreferenceChange: suspend (SubtitlePreferences) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PreferencesViewModel = hiltViewModel(),
    onFocus: (Int, Int) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val firstFocusRequester = remember { FocusRequester() }
    val lastFocusRequester = remember { FocusRequester() }
    var focusedIndex by rememberSaveable { mutableStateOf(Pair(0, 0)) }
    val state = rememberLazyListState()

    // The panel fades in as it slides in from half its width. A layer with modulated alpha fades
    // each part as it draws, so the fade needs no offscreen pass.
    val entrance = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        // Settles to within about a pixel of the end, so the slide doesn't snap its last few pixels
        entrance.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.002f))
    }
    LaunchedEffect(Unit) {
        // One frame on, once the list has its first rows
        withFrameNanos { }
        focusRequester.tryRequestFocus()
    }

    // Glassfin: a dark glass panel of tvOS Settings rows beside the subtitle preview.
    Column(
        modifier =
            modifier
                .graphicsLayer {
                    alpha = entrance.value
                    translationX = (1f - entrance.value) * size.width / 2f
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }.background(Color.Black.copy(alpha = 0.82f)),
    ) {
        Text(
            text = title,
            style = GlassType.Title3.bold,
            color = Color.White.copy(alpha = 0.5f),
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 50.ap, bottom = 10.ap),
        )
        LazyColumn(
            state = state,
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(SettingsLayout.ROW_GAP.ap),
            contentPadding = PaddingValues(start = 52.ap, end = 52.ap, top = 10.ap, bottom = 200.ap),
        ) {
            prefList.forEachIndexed { groupIndex, group ->
                item {
                    GlassSettingsHeader(stringResource(group.title))
                }
                val groupPreferences =
                    group.preferences +
                        group.conditionalPreferences
                            .filter { it.condition.invoke(preferences) }
                            .map { it.preferences }
                            .flatten()
                groupPreferences.forEachIndexed { prefIndex, pref ->
                    pref as AppPreference<SubtitlePreferences, Any>
                    item {
                        val isFirst = groupIndex == 0 && prefIndex == 0
                        val isLast =
                            groupIndex == prefList.lastIndex && prefIndex == groupPreferences.lastIndex
                        val interactionSource = remember { MutableInteractionSource() }
                        val bringIntoViewRequester = remember { BringIntoViewRequester() }
                        val focused = interactionSource.collectIsFocusedAsState().value
                        LaunchedEffect(focused) {
                            if (focused) {
                                focusedIndex = Pair(groupIndex, prefIndex)
                                onFocus.invoke(groupIndex, prefIndex)
                            }
                        }
                        if (preferences.useSeparateHdr && pref == SubtitleSettings.SeparateHdr) {
                            LaunchedEffect(Unit) {
                                bringIntoViewRequester.bringIntoView()
                            }
                        }
                        val focusModifier =
                            Modifier
                                .ifElse(
                                    groupIndex == focusedIndex.first && prefIndex == focusedIndex.second,
                                    Modifier.focusRequester(focusRequester),
                                ).bringIntoViewRequester(bringIntoViewRequester)
                                .lazyListWrapScrolling(
                                    state,
                                    focused,
                                    isFirst,
                                    isLast,
                                    firstFocusRequester,
                                    lastFocusRequester,
                                )

                        when (pref) {
                            SubtitleSettings.Reset -> {
                                ClickPreference(
                                    title = stringResource(pref.title),
                                    onClick = {
                                        scope.launch(ExceptionHandler()) {
                                            val newValue =
                                                SubtitlePreferences
                                                    .newBuilder()
                                                    .apply { resetSubtitles() }
                                                    .build()
                                            onPreferenceChange.invoke(newValue)
                                        }
                                    },
                                    interactionSource = interactionSource,
                                    modifier = focusModifier,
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
                                                // Starts at once and finishes even if the page closes
                                                // meanwhile, so a slider's last value, handed on as the
                                                // page goes, is still saved
                                                scope.launch(ExceptionHandler(), start = CoroutineStart.UNDISPATCHED) {
                                                    withContext(NonCancellable) {
                                                        onPreferenceChange.invoke(
                                                            pref.setter(
                                                                preferences,
                                                                newValue,
                                                            ),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    interactionSource = interactionSource,
                                    modifier = focusModifier,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
