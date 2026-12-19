package com.github.damontecres.wholphin.ui.glass.nav

import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.findViewTreeViewModelStoreOwner
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.NavDrawerItemState
import com.github.damontecres.wholphin.services.SetupDestination
import com.github.damontecres.wholphin.ui.findActivity
import com.github.damontecres.wholphin.ui.glass.Frost
import com.github.damontecres.wholphin.ui.glass.GlassColors
import com.github.damontecres.wholphin.ui.glass.GlassDebug
import com.github.damontecres.wholphin.ui.glass.GlassFocusState
import com.github.damontecres.wholphin.ui.glass.GlassFrost
import com.github.damontecres.wholphin.ui.glass.GlassMotion
import com.github.damontecres.wholphin.ui.glass.GlassPaint
import com.github.damontecres.wholphin.ui.glass.GlassStyle
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.GlassWeight
import com.github.damontecres.wholphin.ui.glass.GlyphImage
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.bold
import com.github.damontecres.wholphin.ui.glass.contentColor
import com.github.damontecres.wholphin.ui.glass.drawSoftShadow
import com.github.damontecres.wholphin.ui.glass.glassBody
import com.github.damontecres.wholphin.ui.glass.glassFocus
import com.github.damontecres.wholphin.ui.glass.glassPress
import com.github.damontecres.wholphin.ui.glass.lerpColor
import com.github.damontecres.wholphin.ui.glass.semibold
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.DestinationContent
import com.github.damontecres.wholphin.ui.nav.NavDrawerItem
import com.github.damontecres.wholphin.ui.nav.NavDrawerViewModel
import com.github.damontecres.wholphin.ui.nav.ServerNavDrawerItem
import com.github.damontecres.wholphin.ui.preferences.PreferenceScreenOption
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LocalClock
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/**
 * Page chrome shared with the sidebar: pages report whether they're scrolled (the collapsed pill
 * hides while they are) and can open the sidebar. [pill] is true on top-level pages, where the
 * pill already names the page (so a page drops its own large title there).
 */
@Stable
class GlassChrome(
    val pill: Boolean = false,
) {
    var scrolled by mutableStateOf(false)
    var open: () -> Unit = {}

    /** Puts the sidebar away if it's out (the mic on an open Search page). */
    var close: () -> Unit = {}

    /** Selects the pill (Up from the top of a page); false while the page is scrolled and it's hidden. */
    var selectPill: () -> Boolean = { false }

    /** Set by a page with a tab bar: focuses its selected tab (Right from the pill, level with it). */
    var focusTabs: (() -> Boolean)? = null

    /** Whether the page's focus was last in its tab bar, so closing the sidebar goes back there. */
    var pageFocusInTabs = false
}

val LocalGlassChrome = staticCompositionLocalOf { GlassChrome() }

// Geometry in Apple px (R11 / the tvOS 26 TV app).
private const val PANEL_X = 35f

/** How much the page darkens while the sidebar is out. */
private const val PAGE_DIM = 0.35f

/** The platter's alpha over the frosted page once open. */
private const val SIDEBAR_FROSTED_TINT = 0.55f
private const val PANEL_Y = 35f
private const val PANEL_W = 360f
private const val PANEL_H = 1010f
private const val PANEL_R = 52f
private const val PILL_X = 50f
private const val PILL_Y = 50f
private const val PILL_H = 59f
private const val ROW_H = 66
private const val ROW_PITCH = 78

/** The longest the sidebar waits for its copy of the page before it opens without one. */
private const val PAGE_COPY_WAIT_MS = 150L

/** How far (screen px) the morphing panel grows before its glass paint is made again. */
private const val PAINT_STEP_PX = 4f

private const val SEARCH_KEY = "search"
private const val HOME_KEY = "home"
private const val NOW_PLAYING_KEY = "nowplaying"
private const val SETTINGS_KEY = "settings"
private const val SWITCH_KEY = "switch"

/**
 * The sidebar's spring. It stops within 0.002 of where it's going (about 2 px of the pill-to-panel
 * morph) rather than the default 0.01, so its last frame doesn't visibly jump.
 */
private val SidebarSpring = GlassMotion.sidebar(visibilityThreshold = 0.002f)

/** The clock under the profile name, in tabular figures so it doesn't shift as the minutes change. */
private val ClockStyle = GlassType.Caption2.copy(fontFeatureSettings = "tnum")

/** Keys the page ignores while the sidebar is out. */
private val PageKeys =
    setOf(
        Key.DirectionUp,
        Key.DirectionDown,
        Key.DirectionLeft,
        Key.DirectionRight,
        Key.DirectionCenter,
        Key.Enter,
        Key.NumPadEnter,
    )

/** One entry in the sidebar. */
internal data class SidebarEntry(
    val key: String,
    val label: String,
    val icon: ImageVector,
    /** A second, smaller line under the label. */
    val subtitle: String? = null,
    val onClick: () -> Unit,
)

/** Whether a destination is a top-level page that shows the sidebar. */
fun isTopLevel(
    destination: Destination,
    libraryDestinations: List<Destination>,
): Boolean =
    destination is Destination.Home ||
        destination is Destination.Search ||
        destination is Destination.Favorites ||
        destination is Destination.Discover ||
        destination in libraryDestinations

/**
 * Every library the sidebar can lead to, hidden ones included: a library set to Hidden in
 * Customize Sidebar and opened some other way is still a top-level page.
 */
internal fun libraryDestinations(state: NavDrawerItemState): List<Destination> =
    (state.items + state.moreItems).mapNotNull { (it as? ServerNavDrawerItem)?.destination }

/**
 * The sidebar's entries above Settings: Search, Home, Now Playing while something plays, then the
 * pages set to Shown in Customize Sidebar, in their order. Pages set to Hidden stay out. [onItem]
 * gets a page's index among all pages, which the shown ones lead.
 */
internal fun sidebarEntries(
    state: NavDrawerItemState,
    search: String,
    home: String,
    nowPlaying: String,
    name: (NavDrawerItem) -> String,
    onSearch: () -> Unit,
    onHome: () -> Unit,
    onNowPlaying: () -> Unit,
    onItem: (Int, NavDrawerItem) -> Unit,
): List<SidebarEntry> =
    buildList {
        add(SidebarEntry(SEARCH_KEY, search, Icons.Default.Search, onClick = onSearch))
        add(SidebarEntry(HOME_KEY, home, Icons.Default.Home, onClick = onHome))
        if (state.nowPlayingEnabled) {
            add(SidebarEntry(NOW_PLAYING_KEY, nowPlaying, Icons.Default.PlayArrow, onClick = onNowPlaying))
        }
        state.items.forEachIndexed { index, item ->
            add(SidebarEntry(item.id, name(item), iconFor(item)) { onItem(index, item) })
        }
    }

/** The key of the entry for [destination], looked up among all pages (hidden ones too); Home's if none. */
internal fun currentEntryKey(
    destination: Destination,
    state: NavDrawerItemState,
): String =
    when (destination) {
        is Destination.Home -> HOME_KEY
        is Destination.Search -> SEARCH_KEY
        is Destination.NowPlaying -> NOW_PLAYING_KEY
        else ->
            (state.items + state.moreItems)
                .firstOrNull {
                    (it as? ServerNavDrawerItem)?.destination == destination ||
                        (it is NavDrawerItem.Favorites && destination is Destination.Favorites) ||
                        (it is NavDrawerItem.Discover && destination is Destination.Discover)
                }?.id ?: HOME_KEY
    }

/** The entry with [key], or Home when that page isn't listed (one set to Hidden). */
internal fun currentEntry(
    entries: List<SidebarEntry>,
    key: String,
): SidebarEntry = entries.firstOrNull { it.key == key } ?: entries.first { it.key == HOME_KEY }

/** What the sidebar keeps between frames: whether it's out, its spring, and the copy of the page. */
@Stable
private class SidebarState {
    var open by mutableStateOf(false)

    /** 0 is the collapsed pill, 1 the open panel (the spring overshoots a little). */
    val progress = Animatable(0f)

    /** The page as it was when the sidebar opened, drawn in its place while the sidebar is out. */
    var pageCopy by mutableStateOf<ImageBitmap?>(null)

    /** Where the page sits in the window; the panel shares its origin. */
    var pageAt by mutableStateOf(IntOffset.Zero)

    /** The page frosted, seen through the panel, and how far it has faded in. */
    var frost by mutableStateOf<Frost?>(null)
    val frostIn = Animatable(0f)

    /** The pill's width in Apple px as measured; 0 until it has been. */
    var pillMeasured by mutableFloatStateOf(0f)

    /** The pill takes focus only when Up asks it to, so it never takes a page's first focus. */
    var pillFocusable by mutableStateOf(false)
    val pillFocus = FocusRequester()

    /** The entry for the page you're on, which takes focus as the sidebar opens. */
    val selectedFocus = FocusRequester()

    /** The bitmap the page is copied into, kept while this page is on screen. */
    val windowBuffer = GlassFrost.WindowBuffer()

    /** The pill's width in Apple px: as measured, or an estimate for the first frame. */
    fun pillWidth(label: String): Float = if (pillMeasured > 0f) pillMeasured else 88f + label.length * 15f
}

/**
 * tvOS 26 TV app navigation: a sidebar instead of a top tab bar. Collapsed, it's a small glass
 * pill at the top left: the sidebar symbol and the page's name (hidden while the page is
 * scrolled). Up from the top of a page selects the pill, and OK or Left there opens the sidebar;
 * so do Back on a top level page and moving left off the page's leftmost item. Down from the pill
 * goes back to the page, and Right to the page's tab bar if it has one. The pill grows into a
 * dark glass panel (on Apple's c 25 / k 185 spring) listing Search, Home, the shown pages and
 * Settings, with the profile and time at the top and Switch Profile at the bottom.
 */
@Composable
fun GlassNavShell(
    destination: Destination,
    preferences: UserPreferences,
    user: JellyfinUser,
    server: JellyfinServer,
    onClearBackdrop: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NavDrawerViewModel =
        hiltViewModel(
            LocalView.current.findViewTreeViewModelStoreOwner()!!,
            key = "${server.id}_${user.id}",
        ),
) {
    LaunchedEffect(Unit) { viewModel.updateSelectedIndex() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val serviceState by viewModel.serviceState.collectAsState()
    val libraryDestinations = remember(serviceState) { libraryDestinations(serviceState) }
    val topLevel = isTopLevel(destination, libraryDestinations)
    if (!topLevel) {
        DestinationContent(
            destination = destination,
            preferences = preferences,
            onClearBackdrop = onClearBackdrop,
            modifier = modifier.fillMaxSize(),
        )
        return
    }

    // Whether the sidebar is out is read only by the sidebar itself (and in callbacks here), so
    // opening and closing it doesn't recompose the page around it.
    val chrome = remember { GlassChrome(pill = true) }
    val sidebar = remember { SidebarState() }
    val contentFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    chrome.selectPill = {
        if (sidebar.open || chrome.scrolled) {
            false
        } else {
            sidebar.pillFocusable = true
            scope.launch {
                withFrameNanos { }
                sidebar.pillFocus.tryRequestFocus()
            }
            true
        }
    }
    chrome.open = { sidebar.open = true }
    // A new page starts unscrolled; the page itself reports otherwise. A page that arrives from
    // outside (the mic, a link) while the sidebar is out puts the sidebar away.
    LaunchedEffect(destination) {
        chrome.scrolled = false
        if (sidebar.open) {
            sidebar.open = false
            withFrameNanos { }
            contentFocus.tryRequestFocus()
        }
    }

    // Back to where you were on the page: its tab bar if you left from there, otherwise the
    // page's own focus memory.
    fun returnToPage() {
        if (!(chrome.pageFocusInTabs && chrome.focusTabs?.invoke() == true)) contentFocus.tryRequestFocus()
    }

    fun close() {
        sidebar.open = false
        returnToPage()
    }
    chrome.close = { if (sidebar.open) close() }

    // Ahead of the page, so the page's own Back (Search's results and mic) still comes first.
    SidebarBackHandlers(sidebar = sidebar, isHome = destination is Destination.Home, onClose = ::close)

    // Entries: Search, Home, the shown pages, then Settings at the bottom. Made again only when
    // the list of pages changes.
    val currentDestination by rememberUpdatedState(destination)
    val currentOnClearBackdrop by rememberUpdatedState(onClearBackdrop)
    val searchLabel = stringResource(R.string.search)
    val homeLabel = stringResource(R.string.home)
    val nowPlayingLabel = stringResource(R.string.now_playing)
    val settingsLabel = stringResource(R.string.settings)
    val entries =
        remember(serviceState, context, searchLabel, homeLabel, nowPlayingLabel) {
            val nav = viewModel.navigationManager
            sidebarEntries(
                state = serviceState,
                search = searchLabel,
                home = homeLabel,
                nowPlaying = nowPlayingLabel,
                name = { it.name(context) },
                onSearch = { nav.navigateToFromDrawer(Destination.Search()) },
                onHome = {
                    if (currentDestination is Destination.Home) {
                        nav.reloadHome()
                        currentOnClearBackdrop()
                    } else {
                        nav.goToHome()
                    }
                },
                onNowPlaying = { nav.navigateTo(Destination.NowPlaying) },
                onItem = { index, item -> viewModel.onClickDrawerItem(index, item) },
            )
        }
    val settingsEntry =
        remember(settingsLabel) {
            SidebarEntry(SETTINGS_KEY, settingsLabel, Icons.Default.Settings) {
                viewModel.navigationManager.navigateTo(Destination.Settings(PreferenceScreenOption.BASIC))
            }
        }
    val currentKey = remember(destination, serviceState) { currentEntryKey(destination, serviceState) }
    val current = currentEntry(entries, currentKey)

    CompositionLocalProvider(LocalGlassChrome provides chrome) {
        Box(modifier = modifier.fillMaxSize()) {
            // The page. Focus comes back to where it was when the sidebar closes.
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .onGloballyPositioned {
                            val at = it.positionInWindow()
                            sidebar.pageAt = IntOffset(at.x.roundToInt(), at.y.roundToInt())
                        }
                        // A layer of its own with no alpha (so no offscreen pass): the page's own
                        // changes don't redraw the sidebar beside it.
                        .graphicsLayer()
                        .drawWithContent {
                            // While the sidebar is out the page holds still, so once the copy
                            // made as it opened is ready, that one picture is drawn instead of
                            // the page: the focused tile settling and the shelves under the
                            // panel cost the TV's GPU more than the sidebar's whole animation.
                            // The page sits on the window's black, so drawing it at partial
                            // alpha, or under a black veil, darkens it the same way.
                            val p = sidebar.progress.value.coerceIn(0f, 1f)
                            val copy = sidebar.pageCopy
                            val at = sidebar.pageAt
                            val w = size.width.roundToInt()
                            val h = size.height.roundToInt()
                            val fits = copy != null && at.x >= 0 && at.y >= 0 && at.x + w <= copy.width && at.y + h <= copy.height
                            if (copy != null && fits && p > 0f && !GlassDebug.skip("pagecopy")) {
                                drawImage(
                                    copy,
                                    srcOffset = at,
                                    srcSize = IntSize(w, h),
                                    dstSize = IntSize(w, h),
                                    alpha = 1f - PAGE_DIM * p,
                                )
                            } else {
                                drawContent()
                                if (p > 0f) drawRect(Color.Black, alpha = PAGE_DIM * p)
                            }
                        }
                        // While the sidebar is out the page takes no keys. Focus moves into the
                        // sidebar only once the page has been copied, and a key pressed before
                        // then takes it there instead.
                        .onPreviewKeyEvent { ev ->
                            if (!sidebar.open || ev.key !in PageKeys) return@onPreviewKeyEvent false
                            if (ev.type == KeyEventType.KeyDown) sidebar.selectedFocus.tryRequestFocus()
                            true
                        }.focusRequester(contentFocus)
                        // Left with nothing further left on the page opens the sidebar, as the
                        // TV app does from a shelf's first tile, but only on a fresh press:
                        // holding Left to run back along a row stops at the first tile. Up with
                        // nothing above selects the pill (opening straight away on Up was too
                        // easy); OK there opens it, and so does Back, as on tvOS.
                        .onKeyEvent { ev ->
                            if (sidebar.open || ev.type != KeyEventType.KeyDown) return@onKeyEvent false
                            when (ev.key) {
                                Key.DirectionLeft -> {
                                    if (!focusManager.moveFocus(FocusDirection.Left) && ev.nativeKeyEvent.repeatCount == 0) {
                                        sidebar.open = true
                                    }
                                    true
                                }

                                Key.DirectionUp -> {
                                    if (!focusManager.moveFocus(FocusDirection.Up) && ev.nativeKeyEvent.repeatCount == 0) {
                                        chrome.selectPill()
                                    }
                                    true
                                }

                                else -> {
                                    false
                                }
                            }
                        }.focusRestorer()
                        // A group of its own: focus properties set here would otherwise reach
                        // the page's first focus targets (rows' scroll nodes) and make them
                        // focusable.
                        .focusGroup(),
            ) {
                DestinationContent(
                    destination = destination,
                    preferences = preferences,
                    onClearBackdrop = onClearBackdrop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Sidebar(
                sidebar = sidebar,
                entries = entries,
                settings = settingsEntry,
                current = current,
                scrolled = { chrome.scrolled },
                user = user,
                serverName = server.name ?: server.url,
                userImage = remember(user) { viewModel.getUserImage(user) },
                onChoose = { entry ->
                    sidebar.open = false
                    entry.onClick()
                    scope.launch {
                        withFrameNanos { }
                        contentFocus.tryRequestFocus()
                    }
                },
                onSwitchUser = {
                    sidebar.open = false
                    viewModel.navigateToSetup(SetupDestination.UserList(server))
                },
                onClose = ::close,
                onPillDown = { contentFocus.tryRequestFocus() },
                onPillRight = { chrome.focusTabs?.invoke() },
            )
        }
    }
}

/**
 * Back on Home opens the sidebar; a second Back leaves the app (as Wholphin did). On other
 * top-level pages Back opens it too; with it open, Back closes it. The last Back handler composed
 * is asked first, so this is composed before the page: a page's own Back, while it's enabled,
 * still wins. Reads whether the sidebar is out in its own scope, so the shell doesn't recompose.
 */
@Composable
private fun SidebarBackHandlers(
    sidebar: SidebarState,
    isHome: Boolean,
    onClose: () -> Unit,
) {
    val open = sidebar.open
    BackHandler(enabled = !open) { sidebar.open = true }
    BackHandler(enabled = open && !isHome) { onClose() }
}

/**
 * The sidebar's half of the shell: opening and closing, and the panel. Together with
 * [SidebarBackHandlers], the only part that recomposes when the sidebar opens or closes.
 */
@Composable
private fun Sidebar(
    sidebar: SidebarState,
    entries: List<SidebarEntry>,
    settings: SidebarEntry,
    current: SidebarEntry,
    scrolled: () -> Boolean,
    user: JellyfinUser,
    serverName: String,
    userImage: String?,
    onChoose: (SidebarEntry) -> Unit,
    onSwitchUser: () -> Unit,
    onClose: () -> Unit,
    onPillDown: () -> Unit,
    onPillRight: () -> Unit,
) {
    val open = sidebar.open

    // tvOS's sidebar is glass: the page shows through it, blurred. The page is copied as the
    // sidebar opens (its pill painted out of the frost) and frosted once; see GlassFrost.
    val activity = LocalContext.current.findActivity()
    val density = LocalDensity.current.density
    LaunchedEffect(open) {
        if (!open) {
            sidebar.progress.animateTo(0f, SidebarSpring)
            sidebar.pageCopy = null
            return@LaunchedEffect
        }
        if (sidebar.progress.value <= 0f) {
            // Nothing from an earlier opening is shown: its copy (if a close was cut short) or
            // its frost (if one was made before an opening that never finished).
            sidebar.pageCopy = null
            sidebar.frost = null
            sidebar.frostIn.snapTo(0f)
            // The page is copied first, as it is now, and only then does the pill start to grow:
            // the copy (about a frame) never lands on one of the animation's frames.
            val raw = withTimeoutOrNull(PAGE_COPY_WAIT_MS) { GlassFrost.copyWindow(activity, sidebar.windowBuffer) }
            launch { sidebar.progress.animateTo(1f, SidebarSpring) }
            if (raw != null) {
                try {
                    val px = density / 2f
                    val at = sidebar.pageAt
                    val pillWidth = sidebar.pillWidth(current.label)
                    val pill =
                        RectF(
                            at.x + (PILL_X - 10f) * px,
                            at.y + (PILL_Y - 10f) * px,
                            at.x + (PILL_X + pillWidth + 10f) * px,
                            at.y + (PILL_Y + PILL_H + 10f) * px,
                        )
                    val copy = GlassFrost.process(raw, pill)
                    sidebar.frost = copy.frost
                    sidebar.pageCopy = copy.page
                } finally {
                    sidebar.windowBuffer.give(raw)
                }
            } else {
                sidebar.frost = null
            }
        } else {
            // Opened again before it had closed: what's under it is still the page it was closing
            // over (a copy now would take in the half-closed panel), so that's kept and the panel
            // simply turns round.
            launch { sidebar.progress.animateTo(1f, SidebarSpring) }
        }
        // Focus moves into the sidebar only now, so the page's focused tile never starts to let go
        // in a live frame that the copy then replaces (it would jump back). A frame's wait too,
        // for the entries to become focusable.
        withFrameNanos { }
        sidebar.selectedFocus.tryRequestFocus()
        if (sidebar.frost != null) sidebar.frostIn.animateTo(1f, tween(220))
    }

    SidebarPanel(
        sidebar = sidebar,
        open = open,
        entries = entries,
        settings = settings,
        current = current,
        scrolled = scrolled,
        user = user,
        serverName = serverName,
        userImage = userImage,
        onChoose = onChoose,
        onSwitchUser = onSwitchUser,
        onClose = onClose,
        onPillDown = onPillDown,
        onPillRight = onPillRight,
    )
}

/**
 * The sidebar's glass paint, kept between frames: one for the resting pill, and one for the morph
 * that's made again only once the shape has grown by a few px (its gradients and rim are worked
 * out for a size, and a few px either way can't be seen). Saves building three shaders on every
 * frame of the open and close.
 */
private class SidebarPaints(
    private val rimWidth: Float,
) {
    private var pill: GlassPaint? = null
    private var pillKey = -1L
    private var morph: GlassPaint? = null
    private var morphKey = -1L

    fun get(
        w: Float,
        h: Float,
        r: Float,
        resting: Boolean,
    ): GlassPaint {
        val step = if (resting) 1f else PAINT_STEP_PX
        val key = ((w / step).roundToInt().toLong() shl 32) or ((h / step).roundToInt().toLong() and 0xFFFFFFFFL)
        return if (resting) {
            pill?.takeIf { pillKey == key }
                ?: GlassPaint(Size(w, h), r, GlassWeight.Dark, rimWidth).also {
                    pill = it
                    pillKey = key
                }
        } else {
            morph?.takeIf { morphKey == key }
                ?: GlassPaint(Size(w, h), r, GlassWeight.Dark, rimWidth).also {
                    morph = it
                    morphKey = key
                }
        }
    }
}

@Composable
private fun SidebarPanel(
    sidebar: SidebarState,
    open: Boolean,
    entries: List<SidebarEntry>,
    settings: SidebarEntry,
    current: SidebarEntry,
    scrolled: () -> Boolean,
    user: JellyfinUser,
    serverName: String,
    userImage: String?,
    onChoose: (SidebarEntry) -> Unit,
    onSwitchUser: () -> Unit,
    onClose: () -> Unit,
    onPillDown: () -> Unit,
    onPillRight: () -> Unit,
) {
    val progress = sidebar.progress
    // The pill hides while the page is scrolled (and shows again as the sidebar opens). Fed from
    // the flag in an effect rather than read here, so a page's scroll doesn't recompose this.
    val pillAlpha = remember { Animatable(1f) }
    val currentScrolled by rememberUpdatedState(scrolled)
    LaunchedEffect(Unit) {
        snapshotFlow { currentScrolled() && !sidebar.open }
            .collectLatest { hide -> pillAlpha.animateTo(if (hide) 0f else 1f, tween(200)) }
    }
    val density = LocalDensity.current.density
    val paints = remember(density) { SidebarPaints(2f * density / 2f) }
    val pillLabel = current.label
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val px = density / 2f
                    val p = progress.value.coerceIn(0f, 1.05f)
                    val q = p.coerceIn(0f, 1f)
                    val shown = pillAlpha.value
                    if (q <= 0f && shown <= 0f) return@drawBehind
                    if (GlassDebug.skip("sidebar")) return@drawBehind
                    // Morph from the pill to the panel.
                    val x = lerp(PILL_X, PANEL_X, q) * px
                    val y = lerp(PILL_Y, PANEL_Y, q) * px
                    val w = lerp(sidebar.pillWidth(pillLabel), PANEL_W, p) * px
                    val h = lerp(PILL_H, PANEL_H, q) * px
                    val r = lerp(PILL_H / 2f, PANEL_R, q) * px
                    val a = if (q > 0f) 1f else shown
                    val f = sidebar.frost
                    val fa = if (f == null || GlassDebug.skip("frost")) 0f else sidebar.frostIn.value * q
                    val at = sidebar.pageAt
                    translate(x, y) {
                        drawSoftShadow(
                            r,
                            48f * px,
                            0f,
                            0.4f * q * a,
                            Size(w, h),
                            cacheSize = Size(PANEL_W * px, PANEL_H * px),
                            cacheRadius = PANEL_R * px,
                        )
                        // Glass (translucent, like all menus in tvOS): the
                        // frosted page under a 55 % platter, so its colour comes through and white
                        // labels still read. Until the copy is ready, the plain 80 % platter.
                        if (fa > 0f) f?.draw(this, Offset(at.x + x, at.y + y), Size(w, h), r, fa * a)
                        val solid = 0.72f + 0.08f * q
                        drawRoundRect(
                            GlassColors.Platter.copy(alpha = solid + (SIDEBAR_FROSTED_TINT - solid) * fa),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(r),
                            alpha = a,
                        )
                        paints.get(w, h, r, resting = p <= 0f).draw(this, bodyAlpha = a, size = Size(w, h))
                    }
                },
    ) {
        // The collapsed pill's contents: the sidebar symbol in a grey disc, then the page's name.
        // Selected (Up from the top of a page), it turns white like any tvOS button; OK or Left
        // opens the sidebar, Down goes back to the page.
        val pillState = remember { GlassFocusState() }
        val pillCanFocus = sidebar.pillFocusable && !open
        val menuLabel = stringResource(R.string.glassfin_menu)
        val onPillOpen = { sidebar.open = true }
        Box(
            modifier =
                Modifier
                    .offset(x = PILL_X.ap, y = PILL_Y.ap)
                    .height(PILL_H.ap)
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        alpha = (1f - progress.value * 3f).coerceIn(0f, 1f) * pillAlpha.value
                    }.onSizeChanged { sidebar.pillMeasured = it.width / (density / 2f) }
                    .semantics {
                        role = Role.Button
                        contentDescription = "$menuLabel, ${current.label}"
                        onClick {
                            onPillOpen()
                            true
                        }
                    }.glassPress(pillState, onPillOpen, null, pillCanFocus)
                    .glassFocus(pillState, GlassMotion.BUTTON_IN_MS, GlassMotion.BUTTON_OUT_MS, onFocusChange = { if (!it) sidebar.pillFocusable = false })
                    .focusRequester(sidebar.pillFocus)
                    .focusProperties { canFocus = pillCanFocus }
                    .focusable(pillCanFocus)
                    .onPreviewKeyEvent { ev ->
                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (ev.key) {
                            Key.DirectionDown -> {
                                onPillDown()
                                true
                            }

                            Key.DirectionLeft -> {
                                onPillOpen()
                                true
                            }

                            Key.DirectionRight -> {
                                onPillRight()
                                true
                            }

                            Key.DirectionUp -> {
                                true
                            }

                            else -> {
                                false
                            }
                        }
                    }.glassBody(pillState, GlassStyle.Clear, PILL_H / 2f),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                modifier = Modifier.padding(start = 11.ap, end = 26.ap),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.ap),
            ) {
                Box(
                    Modifier.size(38.ap).drawBehind {
                        drawCircle(lerpColor(Color.White.copy(alpha = 0.2f), Color.Black.copy(alpha = 0.08f), pillState.focus))
                        drawSidebarSymbol(pillState.contentColor(rest = Color.White))
                    },
                )
                BasicText(
                    text = current.label,
                    style = GlassType.Caption1.bold,
                    maxLines = 1,
                    color = { pillState.contentColor(rest = GlassColors.Label) },
                )
            }
        }

        // The open panel's contents.
        Column(
            modifier =
                Modifier
                    .offset(x = PANEL_X.ap, y = PANEL_Y.ap)
                    .width(PANEL_W.ap)
                    .height(PANEL_H.ap)
                    .padding(horizontal = 18.ap, vertical = 26.ap)
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        alpha = ((progress.value - 0.35f) / 0.65f).coerceIn(0f, 1f)
                        translationX = (1f - progress.value.coerceIn(0f, 1f)) * -40f * density / 2f
                    }.onPreviewKeyEvent { ev ->
                        if (ev.type != KeyEventType.KeyDown || !open) return@onPreviewKeyEvent false
                        when (ev.key) {
                            Key.DirectionRight -> {
                                onClose()
                                true
                            }

                            Key.DirectionLeft -> {
                                true
                            }

                            else -> {
                                false
                            }
                        }
                    }
                    // While it's open, focus stays in the panel; closing sets open first.
                    .focusProperties { onExit = { if (sidebar.open) cancelFocusChange() } }
                    .focusGroup(),
        ) {
            // Profile and time.
            Row(
                modifier = Modifier.padding(start = 10.ap, bottom = 22.ap),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.ap),
            ) {
                com.github.damontecres.wholphin.ui.glass.setup.GlassMonogram(
                    name = user.name,
                    imageUrl = userImage,
                    modifier = Modifier.size(56.ap),
                )
                Column {
                    Text(user.name ?: "", style = GlassType.Caption1.semibold, color = GlassColors.Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val time by LocalClock.current.timeString
                    Text(time, style = ClockStyle, color = GlassColors.LabelSecondary, maxLines = 1)
                }
            }
            entries.forEach { entry ->
                SidebarRow(
                    entry = entry,
                    selected = entry.key == current.key,
                    enabled = open,
                    focusRequester = if (entry.key == current.key) sidebar.selectedFocus else null,
                    onClick = { onChoose(entry) },
                )
            }
            Spacer(Modifier.weight(1f))
            SidebarRow(entry = settings, selected = false, enabled = open, focusRequester = null, onClick = { onChoose(settings) })
            // Switches to another profile on this server (named under the label).
            val switchEntry =
                remember(serverName, onSwitchUser) {
                    SidebarEntry(SWITCH_KEY, "Switch Profile", SidebarIcons.Person, subtitle = serverName, onClick = onSwitchUser)
                }
            SidebarRow(
                entry = switchEntry,
                selected = false,
                enabled = open,
                focusRequester = null,
                onClick = onSwitchUser,
            )
        }
    }
}

/** SF Symbols' sidebar.left, drawn: a rounded window with a shaded column on its left. */
private fun DrawScope.drawSidebarSymbol(color: Color) {
    val px = density / 2f
    val w = 22f * px
    val h = 17f * px
    val line = 2.2f * px
    val col = 8f * px
    val tl = Offset((size.width - w) / 2f, (size.height - h) / 2f)
    val r = CornerRadius(4.5f * px)
    clipRect(tl.x, tl.y, tl.x + col, tl.y + h) {
        drawRoundRect(color, tl, Size(w, h), r, alpha = 0.45f)
    }
    drawRoundRect(color, tl, Size(w, h), r, style = Stroke(line))
    drawLine(color, Offset(tl.x + col, tl.y), Offset(tl.x + col, tl.y + h), line)
}

private fun lerp(
    a: Float,
    b: Float,
    t: Float,
) = a + (b - a) * t

@Composable
private fun SidebarRow(
    entry: SidebarEntry,
    selected: Boolean,
    enabled: Boolean,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
) {
    val state = remember { GlassFocusState() }
    Box(
        modifier =
            Modifier
                .padding(vertical = ((ROW_PITCH - ROW_H) / 2).ap)
                .fillMaxWidth()
                .height(ROW_H.ap)
                .semantics {
                    role = Role.Button
                    contentDescription = entry.subtitle?.let { "${entry.label}, $it" } ?: entry.label
                    onClick { onClick(); true }
                }.glassPress(state, onClick, null, enabled)
                .glassFocus(state, GlassMotion.MENU_IN_MS, GlassMotion.MENU_OUT_MS)
                .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                .focusProperties { canFocus = enabled }
                .focusable(enabled)
                .glassBody(state, GlassStyle.Clear, ROW_H / 2f, growPx = 8f, plateColor = GlassColors.MenuRowFocused, shadow = false, selected = selected, selectedColor = Color.White.copy(alpha = 0.14f)),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 22.ap),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.ap),
        ) {
            Box(Modifier.size(34.ap), contentAlignment = Alignment.Center) { EntryIcon(entry, state, 30) }
            Column {
                BasicText(
                    text = entry.label,
                    style = GlassType.Caption1.semibold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = { state.contentColor(rest = if (selected) Color.White else Color.White.copy(alpha = 0.85f)) },
                )
                entry.subtitle?.let { subtitle ->
                    BasicText(
                        text = subtitle,
                        style = GlassType.Caption2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = { state.contentColor(rest = GlassColors.LabelSecondary, focused = Color.Black.copy(alpha = 0.6f)) },
                    )
                }
            }
        }
    }
}

/** An entry's symbol: a vector on the 24-unit grid, tinted white at rest and black when focused. */
@Composable
private fun EntryIcon(
    entry: SidebarEntry,
    state: GlassFocusState,
    sizePx: Int,
    rest: Color = Color.White,
) {
    GlyphImage(rememberVectorPainter(entry.icon), sizePx, state, rest = rest)
}
