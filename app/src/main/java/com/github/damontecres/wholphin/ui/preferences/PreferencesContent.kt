package com.github.damontecres.wholphin.ui.preferences

import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.tween
import com.github.damontecres.wholphin.ui.glass.GlassColors
import com.github.damontecres.wholphin.ui.glass.GlassMotion
import com.github.damontecres.wholphin.ui.glass.GlassSounds
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.bold
import com.github.damontecres.wholphin.ui.glass.regular
import com.github.damontecres.wholphin.ui.glass.settings.GlassSettingsHeader
import com.github.damontecres.wholphin.ui.glass.settings.GlassSettingsRow
import com.github.damontecres.wholphin.ui.glass.settings.GlassSettingsScaffold
import com.github.damontecres.wholphin.ui.glass.settings.SettingsLayout
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.SingletonImageLoader
import coil3.imageLoader
import com.github.damontecres.wholphin.BuildConfig
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.AppSwitchPreference
import com.github.damontecres.wholphin.preferences.ExoPlayerPreferences
import com.github.damontecres.wholphin.preferences.ExperimentalPreference
import com.github.damontecres.wholphin.preferences.HdrFormatPreferences
import com.github.damontecres.wholphin.preferences.MpvPreferences
import com.github.damontecres.wholphin.preferences.PlayerBackend
import com.github.damontecres.wholphin.preferences.ScreensaverPreference
import com.github.damontecres.wholphin.preferences.SkipSegmentPreferences
import com.github.damontecres.wholphin.preferences.advancedPreferences
import com.github.damontecres.wholphin.preferences.basicPreferences
import com.github.damontecres.wholphin.preferences.experimentalPreferences
import com.github.damontecres.wholphin.preferences.lazyListWrapScrolling
import com.github.damontecres.wholphin.preferences.screensaverPreferences
import com.github.damontecres.wholphin.preferences.updatePlaybackPreferences
import com.github.damontecres.wholphin.services.Release
import com.github.damontecres.wholphin.services.SeerrConnectionStatus
import com.github.damontecres.wholphin.services.UpdateChecker
import com.github.damontecres.wholphin.services.WHOLPHIN_BASE
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.ConfirmDialog
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.ScrollableDialog
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.indexOfFirstOrNull
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.playOnClickSound
import com.github.damontecres.wholphin.ui.playSoundOnFocus
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleSettings
import com.github.damontecres.wholphin.ui.serverSupportedMessage
import com.github.damontecres.wholphin.ui.setup.ReleaseNotes
import com.github.damontecres.wholphin.ui.setup.UpdateViewModel
import com.github.damontecres.wholphin.ui.setup.seerr.SeerrDialog
import com.github.damontecres.wholphin.ui.setup.seerr.SeerrDialogMode
import com.github.damontecres.wholphin.ui.setup.seerr.SwitchSeerrViewModel
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.LoadingState
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun PreferencesContent(
    initialPreferences: AppPreferences,
    preferenceScreenOption: PreferenceScreenOption,
    modifier: Modifier = Modifier,
    viewModel: PreferencesViewModel = hiltViewModel(),
    updateVM: UpdateViewModel = hiltViewModel(),
    seerrVm: SwitchSeerrViewModel = hiltViewModel(),
    onFocus: (Int, Int) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val firstFocusRequester = remember { FocusRequester() }
    val lastFocusRequester = remember { FocusRequester() }

    var focusedIndex by rememberSaveable { mutableStateOf(Pair(0, 0)) }
    val state = rememberLazyListState()
    var preferences by remember { mutableStateOf(initialPreferences) }
    val currentUser by viewModel.currentUser.collectAsState()
    var showPinFlow by remember { mutableStateOf(false) }
    var showVersionDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    val players by viewModel.externalPlayers.collectAsState()
    val serverSupported by viewModel.serverSupported.collectAsState()
    val serverVersionMessage =
        remember(resources, serverSupported) {
            resources.serverSupportedMessage(serverSupported.second, serverSupported.first)
        }

    var cacheUsage by remember { mutableStateOf(CacheUsage(0, 0, 0)) }
    var clearingCache by remember { mutableStateOf(false) }
    val seerrConnection by viewModel.seerrConnection.collectAsState()
    var seerrDialogMode by remember { mutableStateOf<SeerrDialogMode>(SeerrDialogMode.None) }
    var showQuickConnectDialog by remember { mutableStateOf(false) }
    var showLocaleChoiceDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.preferenceDataStore.data.collect {
            preferences = it
        }
    }
    var updateCache by remember { mutableStateOf(false) }
    LaunchedEffect(updateCache) {
        val imageUsedMemory = context.imageLoader.memoryCache?.size ?: 0L
        val imageMaxMemory = context.imageLoader.memoryCache?.maxSize ?: 0L
        val imageDisk = context.imageLoader.diskCache?.size ?: 0L
        cacheUsage = CacheUsage(imageUsedMemory, imageMaxMemory, imageDisk)
        updateCache = false
    }

    val updateState by updateVM.state.collectAsState()
    val release = updateState.release
    LaunchedEffect(preferences.updateUrl, preferences.autoCheckForUpdates) {
        if (UpdateChecker.ACTIVE && preferences.autoCheckForUpdates) {
            updateVM.init()
        }
    }

    val movementSounds = false
    val installedVersion = updateVM.currentVersion
    val updateAvailable =
        remember(updateState.release) {
            updateState.release?.version?.isGreaterThan(installedVersion) ?: false
        }

    val prefList =
        when (preferenceScreenOption) {
            PreferenceScreenOption.BASIC -> basicPreferences
            PreferenceScreenOption.ADVANCED -> advancedPreferences
            PreferenceScreenOption.EXO_PLAYER -> ExoPlayerPreferences
            PreferenceScreenOption.MPV -> MpvPreferences
            PreferenceScreenOption.SCREENSAVER -> screensaverPreferences
            PreferenceScreenOption.SKIP_SEGMENTS -> SkipSegmentPreferences
            PreferenceScreenOption.EXPERIMENTAL -> experimentalPreferences
            PreferenceScreenOption.HDR_FORMATS -> HdrFormatPreferences
        }
    val screenTitle =
        when (preferenceScreenOption) {
            PreferenceScreenOption.BASIC -> R.string.settings
            PreferenceScreenOption.ADVANCED -> R.string.advanced_settings
            PreferenceScreenOption.EXO_PLAYER -> R.string.exoplayer_options
            PreferenceScreenOption.MPV -> R.string.mpv_options
            PreferenceScreenOption.SCREENSAVER -> R.string.screensaver_settings
            PreferenceScreenOption.SKIP_SEGMENTS -> R.string.skip_behavior
            PreferenceScreenOption.EXPERIMENTAL -> R.string.experimental_settings
            PreferenceScreenOption.HDR_FORMATS -> R.string.hdr_formats
        }

    // On a TV with a single display mode, Match Frame Rate and Match Resolution can't do anything
    val view = LocalView.current
    val oneDisplayMode =
        remember(view) {
            view.display
                ?.supportedModes
                ?.distinctBy { Triple(it.physicalWidth, it.physicalHeight, it.refreshRate.roundToInt()) }
                ?.let { it.size <= 1 } ?: false
        }

    // The list fades in and slides in a little as the page opens. A layer with modulated alpha
    // fades each row as it draws, so the fade needs no offscreen pass.
    val listFade = remember { Animatable(0f) }
    val listSlide = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { listFade.animateTo(1f, tween(300)) }
        listSlide.animateTo(1f, tween(400, easing = GlassMotion.EaseInOut))
    }

    LaunchedEffect(preferences.playbackPreferences.playerBackend) {
        if (preferences.playbackPreferences.playerBackend == PlayerBackend.MPV) {
            Timber.d("Checking for libmpv")
            try {
                System.loadLibrary("mpv")
                System.loadLibrary("player")
            } catch (ex: UnsatisfiedLinkError) {
                Timber.w(ex, "Could not load libmpv")
                showToast(context, "MPV is not supported on this device")
                viewModel.preferenceDataStore.updateData {
                    it.updatePlaybackPreferences { playerBackend = PlayerBackend.EXO_PLAYER }
                }
            }
        }
    }

    val showUpdate =
        UpdateChecker.ACTIVE &&
            preferenceScreenOption == PreferenceScreenOption.BASIC &&
            preferences.autoCheckForUpdates &&
            updateAvailable

    // Glassfin: tvOS's Settings page; the list fades and slides in a little, as a pushed page.
    GlassSettingsScaffold(title = stringResource(screenTitle), modifier = modifier) { listModifier ->
        LaunchedEffect(Unit) {
            // One frame on, once the list has its first rows
            withFrameNanos { }
            focusRequester.tryRequestFocus()
        }
        Column(
            modifier =
                listModifier.graphicsLayer {
                    alpha = listFade.value
                    translationX = (1f - listSlide.value) * size.width / 10f
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                },
        ) {
            LazyColumn(
                state = state,
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(SettingsLayout.ROW_GAP.ap),
                contentPadding = PaddingValues(top = SettingsLayout.FIRST_ROW.ap, bottom = 240.ap),
                modifier = Modifier.fillMaxSize(),
            ) {
                serverVersionMessage?.let { message ->
                    item {
                        GlassSettingsRow(
                            title = message,
                            onClick = {},
                            description = message,
                            titleColor = Color(0xFFFF6961),
                        )
                    }
                }
                if (showUpdate) {
                    item {
                        val interactionSource = remember { MutableInteractionSource() }
                        val focused = interactionSource.collectIsFocusedAsState().value
                        val updateFocusRequester = remember { FocusRequester() }
                        LaunchedEffect(Unit) {
                            // A frame on, as the page's first focus is, so this one lands last
                            withFrameNanos { }
                            if (focusedIndex.first == 0 && focusedIndex.second == 0) {
                                // Only re-focus if the user hasn't moved
                                updateFocusRequester.tryRequestFocus()
                            }
                        }
                        ClickPreference(
                            title = stringResource(R.string.install_update),
                            onClick = {
                                if (movementSounds) playOnClickSound(context)
                                viewModel.navigationManager.navigateTo(Destination.UpdateApp)
                            },
                            summary = release?.version?.toString(),
                            interactionSource = interactionSource,
                            modifier =
                                Modifier
                                    .focusRequester(updateFocusRequester)
                                    .focusRequester(firstFocusRequester)
                                    .playSoundOnFocus(movementSounds)
                                    .lazyListWrapScrolling(
                                        state = state,
                                        focused = focused,
                                        isFirst = true,
                                        isLast = false,
                                        firstFocusRequester = firstFocusRequester,
                                        lastFocusRequester = lastFocusRequester,
                                    ),
                        )
                    }
                }

                prefList.forEachIndexed { groupIndex, group ->
                    if (preferenceScreenOption == PreferenceScreenOption.BASIC && groupIndex == 1) {
                        // Glassfin: tvOS's Navigation Clicks, at the end of the first group.
                        item { NavigationClicksRow() }
                    }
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
                        pref as AppPreference<AppPreferences, Any>
                        val isFirst = groupIndex == 0 && prefIndex == 0 && !showUpdate
                        val isLast =
                            groupIndex == prefList.lastIndex && prefIndex == groupPreferences.lastIndex
                        item {
                            val interactionSource = remember { MutableInteractionSource() }
                            val focused = interactionSource.collectIsFocusedAsState().value
                            val focusModifier =
                                Modifier
                                    .ifElse(
                                        groupIndex == focusedIndex.first && prefIndex == focusedIndex.second,
                                        Modifier.focusRequester(focusRequester),
                                    ).lazyListWrapScrolling(
                                        state,
                                        focused,
                                        isFirst,
                                        isLast,
                                        firstFocusRequester,
                                        lastFocusRequester,
                                    )
                            LaunchedEffect(focused) {
                                if (focused) {
                                    focusedIndex = Pair(groupIndex, prefIndex)
                                    if (movementSounds) playOnClickSound(context)
                                    onFocus.invoke(groupIndex, prefIndex)
                                }
                            }
                            when (pref) {
                                AppPreference.InstalledVersion -> {
                                    ClickPreference(
                                        title = stringResource(R.string.installed_version),
                                        onClick = {
                                            if (UpdateChecker.ACTIVE) {
                                                showVersionDialog = true
                                            } else {
                                                showAboutDialog = true
                                            }
                                        },
                                        onLongClick = {
                                            viewModel.navigationManager.navigateTo(Destination.Debug)
                                        },
                                        summary = installedVersion.toString(),
                                        interactionSource = interactionSource,
                                        modifier = focusModifier,
                                    )
                                }

                                AppPreference.Update -> {
                                    ClickPreference(
                                        title =
                                            if (release != null && updateAvailable) {
                                                stringResource(R.string.install_update)
                                            } else if (!preferences.autoCheckForUpdates && release == null) {
                                                stringResource(R.string.check_for_updates)
                                            } else {
                                                stringResource(R.string.no_update_available)
                                            },
                                        onClick = {
                                            if (movementSounds) playOnClickSound(context)
                                            if (release != null && updateAvailable) {
                                                release?.let {
                                                    viewModel.navigationManager.navigateTo(
                                                        Destination.UpdateApp,
                                                    )
                                                }
                                            } else {
                                                updateVM.init()
                                            }
                                        },
                                        onLongClick = {
                                            if (movementSounds) playOnClickSound(context)
                                            viewModel.navigationManager.navigateTo(Destination.UpdateApp)
                                        },
                                        summary =
                                            if (updateAvailable) {
                                                release?.version?.toString()
                                            } else {
                                                null
                                            },
                                        interactionSource = interactionSource,
                                        modifier = focusModifier,
                                    )
                                }

                                AppPreference.ClearImageCache -> {
                                    val summary =
                                        remember(cacheUsage) {
                                            cacheUsage.let {
                                                val diskMB =
                                                    it.imageDiskUsed / AppPreference.MEGA_BIT
                                                val memoryUsedMB =
                                                    it.imageMemoryUsed / AppPreference.MEGA_BIT
                                                val memoryMaxMB =
                                                    it.imageMemoryMax / AppPreference.MEGA_BIT
                                                "Disk: ${diskMB}mb, Memory: ${memoryUsedMB}mb/${memoryMaxMB}mb"
                                            }
                                        }
                                    ClickPreference(
                                        title = stringResource(pref.title),
                                        onClick = {
                                            if (!clearingCache) {
                                                clearingCache = true
                                                scope.launch(ExceptionHandler()) {
                                                    try {
                                                        val loader = SingletonImageLoader.get(context)
                                                        loader.memoryCache?.clear()
                                                        // Deleting every cached file takes a while
                                                        withContext(WholphinDispatchers.IO) {
                                                            loader.diskCache?.clear()
                                                        }
                                                    } finally {
                                                        clearingCache = false
                                                        updateCache = true
                                                    }
                                                }
                                            }
                                        },
                                        modifier = focusModifier,
                                        summary = if (clearingCache) "Clearing…" else summary,
                                        onLongClick = {},
                                        interactionSource = interactionSource,
                                    )
                                }

                                AppPreference.UserPinnedNavDrawerItems -> {
                                    NavDrawerPreference(
                                        title = stringResource(pref.title),
                                        summary = pref.summary(context, null),
                                        modifier = focusModifier,
                                        interactionSource = interactionSource,
                                    )
                                }

                                AppPreference.SendAppLogs -> {
                                    ClickPreference(
                                        title = stringResource(pref.title),
                                        onClick = {
                                            viewModel.sendAppLogs()
                                        },
                                        modifier = focusModifier,
                                        summary = pref.summary(context, null),
                                        onLongClick = {},
                                        interactionSource = interactionSource,
                                    )
                                }

                                SubtitleSettings.Reset -> {
                                    ClickPreference(
                                        title = stringResource(pref.title),
                                        onClick = {
                                            viewModel.resetSubtitleSettings()
                                        },
                                        modifier = focusModifier,
                                        summary = pref.summary(context, null),
                                        onLongClick = {},
                                        interactionSource = interactionSource,
                                    )
                                }

                                AppPreference.ProtectProfilePreference -> {
                                    val summary =
                                        when {
                                            currentUser?.requireLogin == true -> R.string.require_login
                                            currentUser?.hasPin == true -> R.string.require_pin_code
                                            else -> R.string.none
                                        }
                                    ChoicePreference(
                                        title = stringResource(pref.title),
                                        summary = stringResource(summary),
                                        interactionSource = interactionSource,
                                        possibleValues =
                                            listOf(
                                                stringResource(R.string.none),
                                                stringResource(R.string.require_pin_code),
                                                stringResource(R.string.require_login),
                                            ),
                                        selectedIndex =
                                            when {
                                                currentUser?.requireLogin == true -> ProfileProtection.LOGIN
                                                currentUser?.hasPin == true -> ProfileProtection.PIN
                                                else -> ProfileProtection.NONE
                                            }.ordinal,
                                        onValueChange = {
                                            currentUser?.let { user ->
                                                when (ProfileProtection.entries[it]) {
                                                    ProfileProtection.NONE -> {
                                                        viewModel.removeLoginAndPin(user)
                                                    }

                                                    ProfileProtection.PIN -> {
                                                        showPinFlow = true
                                                    }

                                                    ProfileProtection.LOGIN -> {
                                                        viewModel.setRequireLogin(user)
                                                    }
                                                }
                                            }
                                        },
                                        modifier = focusModifier,
                                    )
                                }

                                AppPreference.SeerrIntegration -> {
                                    ClickPreference(
                                        title = stringResource(pref.title),
                                        onClick = {
                                            seerrDialogMode =
                                                when (val conn = seerrConnection.connection) {
                                                    is SeerrConnectionStatus.Error -> {
                                                        SeerrDialogMode.Error(
                                                            conn.server,
                                                            conn.user,
                                                            conn.ex,
                                                        )
                                                    }

                                                    SeerrConnectionStatus.NotConfigured -> {
                                                        SeerrDialogMode.Add
                                                    }

                                                    is SeerrConnectionStatus.Success -> {
                                                        SeerrDialogMode.Remove(
                                                            conn.current,
                                                        )
                                                    }
                                                }
                                        },
                                        modifier = focusModifier,
                                        summary =
                                            when (seerrConnection.connection) {
                                                is SeerrConnectionStatus.Error -> {
                                                    stringResource(R.string.voice_error_server)
                                                }

                                                SeerrConnectionStatus.NotConfigured -> {
                                                    stringResource(R.string.add_server)
                                                }

                                                is SeerrConnectionStatus.Success -> {
                                                    stringResource(R.string.enabled)
                                                }
                                            },
                                        onLongClick = {},
                                        interactionSource = interactionSource,
                                    )
                                }

                                AppPreference.QuickConnect -> {
                                    ClickPreference(
                                        title = stringResource(pref.title),
                                        onClick = {
                                            if (currentUser != null) {
                                                viewModel.resetQuickConnectStatus()
                                                showQuickConnectDialog = true
                                            }
                                        },
                                        modifier = focusModifier,
                                        summary = pref.summary(context, null),
                                        onLongClick = {},
                                        interactionSource = interactionSource,
                                    )
                                }

                                ScreensaverPreference.Start -> {
                                    ClickPreference(
                                        title = stringResource(pref.title),
                                        onClick = {
                                            viewModel.screensaverService.start()
                                        },
                                        modifier = focusModifier,
                                        summary = pref.summary(context, null),
                                        onLongClick = {},
                                        interactionSource = interactionSource,
                                    )
                                }

                                AppPreference.ExternalPlayerApp -> {
                                    LaunchedEffect(Unit) { viewModel.loadExternalPlayers() }
                                    val value = pref.getter.invoke(preferences).toString()
                                    val selectedIndex =
                                        remember(value, players) {
                                            players.indexOfFirstOrNull { it.identifier == value }
                                        } ?: 0
                                    ChoicePreference(
                                        title = stringResource(pref.title),
                                        // The list is empty until the players have been found
                                        summary =
                                            players.getOrNull(selectedIndex)?.name
                                                ?: stringResource(R.string.system_default),
                                        interactionSource = interactionSource,
                                        possibleValues = players,
                                        selectedIndex = selectedIndex,
                                        optionLabel = { it.name },
                                        onValueChange = { index ->
                                            scope.launch(ExceptionHandler()) {
                                                val newValue =
                                                    players.getOrNull(index)?.identifier ?: ""
                                                preferences =
                                                    viewModel.preferenceDataStore.updateData { prefs ->
                                                        pref.setter.invoke(prefs, newValue)
                                                    }
                                            }
                                        },
                                        valueDisplay = { index, item ->
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                if (item.icon != null) {
                                                    Image(
                                                        bitmap = item.icon,
                                                        contentDescription = null,
                                                        modifier = Modifier.width(40.dp),
                                                    )
                                                }
                                                Text(item.name)
                                            }
                                        },
                                        modifier = focusModifier,
                                    )
                                }

                                AppPreference.UserInterfaceLanguage -> {
                                    val locale =
                                        remember(currentUser?.uiLanguage) {
                                            currentUser?.uiLanguage?.let { Locale.forLanguageTag(it) }
                                                ?: Locale.getDefault()
                                        }
                                    ClickPreference(
                                        title = stringResource(pref.title),
                                        onClick = {
                                            showLocaleChoiceDialog = true
                                        },
                                        modifier = focusModifier,
                                        summary = locale.getDisplayName(locale),
                                        onLongClick = null,
                                        interactionSource = interactionSource,
                                        chevron = true,
                                    )
                                }

                                ExperimentalPreference.Enable -> {
                                    var showConfirm by remember { mutableStateOf(false) }
                                    pref as AppSwitchPreference<AppPreferences>
                                    val value = pref.getter.invoke(preferences)
                                    SwitchPreference(
                                        title = stringResource(pref.title),
                                        value = value,
                                        onClick = {
                                            if (value) {
                                                scope.launch(ExceptionHandler()) {
                                                    preferences =
                                                        viewModel.preferenceDataStore.updateData { prefs ->
                                                            pref.setter.invoke(prefs, false)
                                                        }
                                                }
                                            } else {
                                                showConfirm = true
                                            }
                                        },
                                        summaryOn = pref.summaryOn?.let { stringResource(pref.summaryOn) },
                                        summaryOff = pref.summaryOff?.let { stringResource(pref.summaryOff) },
                                        modifier = focusModifier,
                                        interactionSource = interactionSource,
                                    )
                                    if (showConfirm) {
                                        ConfirmDialog(
                                            title = stringResource(R.string.confirm_enable_experimental_title),
                                            body = stringResource(R.string.confirm_enable_experimental_body),
                                            onCancel = { showConfirm = false },
                                            onConfirm = {
                                                showConfirm = false
                                                scope.launch(ExceptionHandler()) {
                                                    preferences =
                                                        viewModel.preferenceDataStore.updateData { prefs ->
                                                            pref.setter.invoke(prefs, true)
                                                        }
                                                }
                                            },
                                        )
                                    }
                                }

                                AppPreference.RefreshRateSwitching if oneDisplayMode -> {
                                    DisplayModeUnavailableRow(
                                        title = stringResource(pref.title),
                                        interactionSource = interactionSource,
                                        modifier = focusModifier,
                                    )
                                }

                                AppPreference.ResolutionSwitching if oneDisplayMode -> {
                                    DisplayModeUnavailableRow(
                                        title = stringResource(pref.title),
                                        interactionSource = interactionSource,
                                        modifier = focusModifier,
                                    )
                                }

                                else -> {
                                    val value = pref.getter.invoke(preferences)
                                    ComposablePreference(
                                        preference = pref,
                                        value = value,
                                        prefs = preferences,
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
                                                    // Starts at once and finishes even if the page
                                                    // closes meanwhile, so a slider's last value,
                                                    // handed on as the page goes, is still saved
                                                    scope.launch(ExceptionHandler(), start = CoroutineStart.UNDISPATCHED) {
                                                        preferences =
                                                            withContext(NonCancellable) {
                                                                viewModel.preferenceDataStore.updateData { prefs ->
                                                                    pref.setter(prefs, newValue)
                                                                }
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
        if (showPinFlow && currentUser != null) {
            currentUser?.let { user ->
                SetPinFlow(
                    currentPin = user.pin,
                    onAddPin = {
                        viewModel.setPin(user, it)
                        showPinFlow = false
                    },
                    onRemovePin = {
                        viewModel.setPin(user, null)
                        showPinFlow = false
                    },
                    onDismissRequest = { showPinFlow = false },
                )
            }
        }
    }

    SeerrDialog(
        seerrDialogMode = seerrDialogMode,
        seerrConnection = seerrConnection,
        onDismissRequest = { seerrDialogMode = SeerrDialogMode.None },
        seerrVm = seerrVm,
    )

    if (showQuickConnectDialog) {
        val quickConnectStatus by viewModel.quickConnectStatus.collectAsState(LoadingState.Pending)
        val successMessage = stringResource(R.string.quick_connect_success)

        LaunchedEffect(quickConnectStatus) {
            when (val status = quickConnectStatus) {
                LoadingState.Success -> {
                    Toast.makeText(context, successMessage, Toast.LENGTH_SHORT).show()
                    showQuickConnectDialog = false
                }

                is LoadingState.Error -> {
                    val errorMessage = status.message ?: "Authorization failed"
                    Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
                }

                else -> {}
            }
        }

        QuickConnectDialog(
            onSubmit = { code ->
                viewModel.authorizeQuickConnect(code)
            },
            onDismissRequest = {
                viewModel.resetQuickConnectStatus()
                showQuickConnectDialog = false
            },
        )
    }
    if (showVersionDialog) {
        LaunchedEffect(Unit) {
            viewModel.fetchReleaseNotes()
        }
        val release by viewModel.releaseNotes.collectAsState()
        ScrollableDialog(
            onDismissRequest = { showVersionDialog = false },
        ) {
            item {
                when (val r = release) {
                    is DataLoadingState.Error -> {
                        ErrorMessage(message = "Error", exception = r.exception)
                    }

                    DataLoadingState.Pending,
                    DataLoadingState.Loading,
                    -> {
                        LoadingPage()
                    }

                    is DataLoadingState.Success<Release> -> {
                        ReleaseNotes(r.data)
                    }
                }
            }
        }
    }
    if (showAboutDialog) {
        AboutDialog(onDismissRequest = { showAboutDialog = false })
    }
    if (showLocaleChoiceDialog) {
        LocaleChoiceDialog(
            onDismissRequest = { showLocaleChoiceDialog = false },
        )
    }
}

/**
 * The app's own version, build and the Wholphin release it's built on, read from the build
 * itself. Shown for the Version row when the app doesn't update itself.
 */
@Composable
private fun AboutDialog(onDismissRequest: () -> Unit) {
    val built =
        remember { DateFormat.getDateInstance(DateFormat.LONG).format(Date(BuildConfig.BUILD_TIME)) }
    val base = remember { with(WHOLPHIN_BASE) { "$major.$minor.$patch" } }
    val focusRequester = remember { FocusRequester() }
    BasicDialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        LaunchedEffect(Unit) { focusRequester.tryRequestFocus() }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.ap),
            modifier =
                Modifier
                    .width(640.ap)
                    .focusRequester(focusRequester)
                    // Select closes it, as Back does
                    .clickable(interactionSource = null, indication = null, onClick = onDismissRequest)
                    .padding(horizontal = 48.ap, vertical = 40.ap),
        ) {
            BasicText(
                text = "Glassfin",
                style = GlassType.Headline.bold,
                color = { Color.White },
                modifier = Modifier.padding(bottom = 6.ap),
            )
            listOf(
                "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                "Based on Wholphin $base",
                "Built $built",
            ).forEach { line ->
                BasicText(
                    text = line,
                    style = GlassType.Callout.regular,
                    color = { GlassColors.Description },
                )
            }
        }
    }
}

/**
 * Match Frame Rate or Match Resolution on a TV with a single display mode: dimmed, Not Available,
 * and saying why while focused. Selecting it does nothing.
 */
@Composable
private fun DisplayModeUnavailableRow(
    title: String,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
) {
    GlassSettingsRow(
        title = title,
        onClick = {},
        modifier = modifier,
        value = "Not Available",
        description = "This TV has one display mode.",
        interactionSource = interactionSource,
        titleColor = GlassColors.LabelTertiary,
    )
}

@Composable
fun PreferencesPage(
    initialPreferences: AppPreferences,
    preferenceScreenOption: PreferenceScreenOption,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.background),
    ) {
        when (preferenceScreenOption) {
            PreferenceScreenOption.BASIC,
            PreferenceScreenOption.ADVANCED,
            PreferenceScreenOption.EXO_PLAYER,
            PreferenceScreenOption.MPV,
            PreferenceScreenOption.SCREENSAVER,
            PreferenceScreenOption.SKIP_SEGMENTS,
            PreferenceScreenOption.EXPERIMENTAL,
            PreferenceScreenOption.HDR_FORMATS,
            -> {
                PreferencesContent(
                    initialPreferences,
                    preferenceScreenOption,
                    Modifier.fillMaxSize(),
                )
            }
        }
    }
}

data class CacheUsage(
    val imageMemoryUsed: Long,
    val imageMemoryMax: Long,
    val imageDiskUsed: Long,
)

/** Glassfin: the focus and select sounds, On or Off (tvOS's Settings > Video and Audio). */
@Composable
private fun NavigationClicksRow() {
    val context = LocalContext.current
    var on by remember { mutableStateOf(GlassSounds.enabled) }
    GlassSettingsRow(
        title = "Navigation Clicks",
        value = if (on) "On" else "Off",
        description = "A soft click as you move around and select.",
        onClick = {
            on = !on
            GlassSounds.setEnabled(context, on)
        },
    )
}
