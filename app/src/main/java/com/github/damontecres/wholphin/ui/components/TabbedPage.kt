package com.github.damontecres.wholphin.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import com.github.damontecres.wholphin.ui.glass.GlassDebug
import com.github.damontecres.wholphin.ui.glass.GlassMotion
import com.github.damontecres.wholphin.ui.glass.GlassTabBar
import com.github.damontecres.wholphin.ui.glass.LocalGlassTopInset
import com.github.damontecres.wholphin.ui.glass.TAB_BAR_CONTENT_TOP
import com.github.damontecres.wholphin.ui.glass.TAB_BAR_Y
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.chromeVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.focusGroup
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.RememberedTabService
import com.github.damontecres.wholphin.services.UserPreferencesService
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.util.ResStringProvider
import com.github.damontecres.wholphin.ui.util.StringProvider
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import timber.log.Timber
import java.util.SortedMap

@HiltViewModel(assistedFactory = TabViewModel.Factory::class)
class TabViewModel
    @AssistedInject
    constructor(
        val userPreferencesService: UserPreferencesService,
        private val rememberedTabService: RememberedTabService,
        private val backdropService: BackdropService,
        @param:Assisted private val itemId: String,
        @param:Assisted private val tabCount: Int,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(
                itemId: String,
                tabCount: Int,
            ): TabViewModel
        }

        private val _state = MutableStateFlow<Int>(UNSET)
        val state: StateFlow<Int> = _state

        val isShowClock =
            userPreferencesService.flow.map { it.appPreferences.interfacePreferences.showClock }

        init {
            viewModelScope.launchIO {
                val startingTab =
                    if (shouldRememberTabs()) {
                        Timber.v("Getting remembered tab for %s", itemId)
                        try {
                            rememberedTabService
                                .getRememberedTab(itemId)
                                ?.coerceIn(0..<tabCount)
                        } catch (ex: Exception) {
                            Timber.e(ex, "Error getting tab for %s", itemId)
                            null
                        } ?: 0
                    } else {
                        0
                    }
                _state.value = startingTab
            }
        }

        private suspend fun shouldRememberTabs(): Boolean =
            userPreferencesService
                .getCurrent()
                .appPreferences.interfacePreferences.rememberSelectedTab

        fun updateSelectedTabIndex(tabIndex: Int) {
            _state.value = tabIndex
            viewModelScope.launchIO {
                backdropService.clearBackdrop()
                if (shouldRememberTabs()) {
                    Timber.v("Saving remembered tab for %s: %s", itemId, tabIndex)
                    rememberedTabService.saveRememberedTab(itemId, tabIndex)
                }
            }
        }
    }

data class TabDetails(
    val title: StringProvider,
    val tabFocusRequester: FocusRequester = FocusRequester(),
    val contentFocusRequester: FocusRequester = FocusRequester(),
    val bringIntoViewRequester: BringIntoViewRequester = BringIntoViewRequester(),
) {
    constructor(
        @StringRes stringResId: Int,
    ) : this(ResStringProvider(stringResId))
}

const val UNSET = -1234

/**
 * A page showing multiple tabs
 *
 * This handles remembering the selected tabs via [TabViewModel] if needed
 */
@Composable
fun TabbedPage(
    itemId: String,
    tabs: List<TabDetails>,
    modifier: Modifier = Modifier,
    showTabs: Boolean = true,
    viewModel: TabViewModel =
        hiltViewModel<TabViewModel, TabViewModel.Factory>(
            key = "$itemId-${tabs.size}",
            creationCallback = { it.create(itemId, tabs.size) },
        ),
    tabContent: @Composable (Int, TabDetails) -> Unit,
) {
    val selectedTabIndex by viewModel.state.collectAsState()
    val isShowClock by viewModel.isShowClock.collectAsState(true)
    TabbedPage(
        selectedTabIndex = selectedTabIndex,
        tabs = tabs,
        updateSelectedTabIndex = viewModel::updateSelectedTabIndex,
        isShowClock = isShowClock,
        modifier = modifier,
        showTabs = showTabs,
        tabContent = tabContent,
    )
}

@Composable
fun TabbedPage(
    selectedTabIndex: Int,
    tabs: List<TabDetails>,
    updateSelectedTabIndex: (Int) -> Unit,
    isShowClock: Boolean,
    modifier: Modifier = Modifier,
    showTabs: Boolean = true,
    tabContent: @Composable (Int, TabDetails) -> Unit,
) {
    val titles = tabs.map { it.title.getString() }
    GlassTabbedLayout(
        titles = titles,
        selected = selectedTabIndex,
        onSelect = updateSelectedTabIndex,
        focusRequesters = remember(tabs) { tabs.map { it.tabFocusRequester } },
        showTabs = showTabs,
        selectedKey = selectedTabIndex,
        isTab = { it in tabs.indices },
        modifier = modifier,
    ) { tabIndex ->
        if (tabIndex in tabs.indices) {
            tabContent.invoke(tabIndex, tabs[tabIndex])
        } else {
            DelayedLoadingPage(focusEnabled = false)
        }
    }
}

@Composable
fun <T> KeyedTabbedPage(
    selectedTabKey: T,
    tabs: SortedMap<T, TabDetails>,
    updateSelectedTabKey: (T) -> Unit,
    isShowClock: Boolean,
    modifier: Modifier = Modifier,
    showTabs: Boolean = true,
    tabContent: @Composable (T, TabDetails) -> Unit,
) {
    val keys = remember(tabs) { tabs.keys.filterNotNull().toList() }
    val titles = keys.map { tabs[it]!!.title.getString() }
    GlassTabbedLayout(
        titles = titles,
        selected = keys.indexOf(selectedTabKey),
        onSelect = { updateSelectedTabKey(keys[it]) },
        focusRequesters = remember(tabs) { keys.map { tabs[it]!!.tabFocusRequester } },
        showTabs = showTabs,
        selectedKey = selectedTabKey,
        isTab = { tabs[it] != null },
        modifier = modifier,
    ) { tabKey ->
        val tab = tabs[tabKey]
        if (tab != null) {
            tabContent.invoke(tabKey, tab)
        } else {
            DelayedLoadingPage(focusEnabled = false)
        }
    }
}

/**
 * Glassfin: the page fills the screen and the tvOS tab bar floats over it, centred at the top and
 * level with the sidebar pill. Content leaves [LocalGlassTopInset] free at its top; Glassfin's own
 * layouts scroll under the bar, which fades while the page is scrolled ([showTabs] false) and comes
 * back when focus returns to it.
 *
 * Switching tabs is tvOS's sequential fade: the old tab fades out over 150 ms, then the new one
 * fades in over the next 150 ms, so only one tab is ever drawn. Each fade multiplies into the
 * tab's own drawing rather than going through an offscreen layer, and the old tab is let go only
 * once nothing is moving. The first tab after loading ([isTab] false before it) appears at once.
 * Switching off "tabfade" (see [GlassDebug]) cuts between tabs instead, for comparing frame times.
 */
@Composable
private fun <S> GlassTabbedLayout(
    titles: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    focusRequesters: List<FocusRequester>,
    showTabs: Boolean,
    selectedKey: S,
    isTab: (S) -> Boolean,
    modifier: Modifier = Modifier,
    content: @Composable (S) -> Unit,
) {
    var barFocused by remember { mutableStateOf(false) }
    val contentFocus = remember { FocusRequester() }
    val switch = updateTransition(selectedKey, label = "tabSwitch")
    // Down from the bar mid-switch waits (at most 300 ms) until the old tab has gone: while it's
    // still there, invisible, the page's focus memory would put focus back into it.
    var tabsComposed by remember { mutableIntStateOf(0) }
    var downPending by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(switch) {
        androidx.compose.runtime
            .snapshotFlow { downPending && tabsComposed <= 1 && switch.currentState == switch.targetState }
            .collect { ready ->
                if (ready) {
                    downPending = false
                    runCatching { contentFocus.requestFocus() }
                }
            }
    }
    val chrome = com.github.damontecres.wholphin.ui.glass.nav.LocalGlassChrome.current
    // A new tab starts at its top.
    androidx.compose.runtime.LaunchedEffect(selected) { chrome.scrolled = false }
    // The sidebar pill sits level with the bar: Right from it comes to the selected tab.
    val currentSelected by androidx.compose.runtime.rememberUpdatedState(selected)
    val currentRequesters by androidx.compose.runtime.rememberUpdatedState(focusRequesters)
    androidx.compose.runtime.DisposableEffect(chrome) {
        val focusTabs = { runCatching { currentRequesters[currentSelected].requestFocus() }.getOrDefault(false) }
        chrome.focusTabs = focusTabs
        onDispose {
            if (chrome.focusTabs === focusTabs) {
                chrome.focusTabs = null
                chrome.pageFocusInTabs = false
            }
        }
    }
    Box(modifier = modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalGlassTopInset provides TAB_BAR_CONTENT_TOP.ap,
            com.github.damontecres.wholphin.ui.glass.LocalGlassTabBarFocused provides { barFocused },
        ) {
            // One group for the page, so Down from the bar comes back to where you were in it
            // (tvOS's focus memory) and Left from the first tab opens the sidebar rather than
            // dropping onto a control under the bar.
            Box(
                Modifier
                    .fillMaxSize()
                    .focusRequester(contentFocus)
                    .onFocusChanged { if (it.hasFocus) chrome.pageFocusInTabs = false }
                    .focusRestorer()
                    .focusGroup(),
            ) {
                switch.AnimatedContent(
                    transitionSpec = {
                        (EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished) using null
                    },
                ) { key ->
                    val fade =
                        !GlassDebug.skip("tabfade") &&
                            isTab(switch.segment.initialState) &&
                            isTab(switch.segment.targetState)
                    val alpha by transition.animateFloat(
                        transitionSpec = {
                            when {
                                !fade -> snap()
                                targetState == EnterExitState.Visible ->
                                    tween(GlassMotion.TAB_FADE_MS, delayMillis = GlassMotion.TAB_FADE_MS, easing = GlassMotion.Linear)
                                else -> tween(GlassMotion.TAB_FADE_MS, easing = GlassMotion.Linear)
                            }
                        },
                        label = "tabAlpha",
                    ) { if (it == EnterExitState.Visible) 1f else 0f }
                    androidx.compose.runtime.DisposableEffect(Unit) {
                        tabsComposed++
                        onDispose { tabsComposed-- }
                    }
                    Box(
                        Modifier.graphicsLayer {
                            this.alpha = alpha
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        },
                    ) { content(key) }
                }
            }
        }
        GlassTabBar(
            titles = titles,
            selected = selected,
            onSelect = onSelect,
            focusRequesters = focusRequesters,
            onFocusChange = {
                barFocused = it
                if (it) chrome.pageFocusInTabs = true else downPending = false
            },
            onDown = {
                if (tabsComposed > 1 || switch.currentState != switch.targetState) {
                    downPending = true
                    true
                } else {
                    runCatching { contentFocus.requestFocus() }.getOrDefault(false)
                }
            },
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = TAB_BAR_Y.ap)
                    .chromeVisibility((showTabs && !chrome.scrolled) || barFocused),
        )
    }
}
