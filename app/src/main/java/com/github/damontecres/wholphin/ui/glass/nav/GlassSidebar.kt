package com.github.damontecres.wholphin.ui.glass.nav

import androidx.compose.ui.draw.drawWithContent
import kotlin.math.roundToInt
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import com.github.damontecres.wholphin.ui.findActivity
import com.github.damontecres.wholphin.ui.glass.Frost
import com.github.damontecres.wholphin.ui.glass.GlassFrost
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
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
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.findViewTreeViewModelStoreOwner
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.SetupDestination
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.glass.GlassColors
import com.github.damontecres.wholphin.ui.glass.GlassDebug
import com.github.damontecres.wholphin.ui.glass.GlassFocusState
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
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.CollectionType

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

    /** Selects the pill (Up from the top of a page); false while the page is scrolled and it's hidden. */
    var selectPill: () -> Boolean = { false }

    /** Set by a page with a tab bar: focuses its selected tab (Right from the pill, level with it). */
    var focusTabs: (() -> Boolean)? = null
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

/** One entry in the sidebar. */
private data class SidebarEntry(
    val key: String,
    val label: String,
    val icon: ImageVector? = null,
    val glyph: Int? = null,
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
 * tvOS 26 TV app navigation: a sidebar instead of a top tab bar. Collapsed, it's a small glass
 * pill at the top left: the sidebar symbol and the page's name (hidden while the page is
 * scrolled). Up from the top of a page selects the pill, and OK or Left there opens the sidebar;
 * so do Back on a top level page and moving left off the page's leftmost item. Down from the pill
 * goes back to the page, and Right to the page's tab bar if it has one. The pill grows into a
 * dark glass panel (on Apple's c 25 / k 185 spring) listing Search, Home, the libraries and
 * Settings, with the profile and time at the top.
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
    val libraryDestinations =
        remember(serviceState) {
            (serviceState.items + serviceState.moreItems).mapNotNull { (it as? ServerNavDrawerItem)?.destination }
        }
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

    val chrome = remember { GlassChrome(pill = true) }
    var open by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val contentFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val selectedFocus = remember { FocusRequester() }
    // The pill takes focus only when Up asks it to, so it never takes a page's first focus.
    val pillFocus = remember { FocusRequester() }
    var pillFocusable by remember { mutableStateOf(false) }
    chrome.selectPill = {
        if (open || chrome.scrolled) {
            false
        } else {
            pillFocusable = true
            scope.launch {
                androidx.compose.runtime.withFrameNanos { }
                pillFocus.tryRequestFocus()
            }
            true
        }
    }
    chrome.open = { open = true }
    // A new page starts unscrolled; the page itself reports otherwise.
    LaunchedEffect(destination) { chrome.scrolled = false }

    // The page as it was when the sidebar opened (see SidebarPanel), drawn in its place while
    // the sidebar is out.
    var pageCopy by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var pageAt by remember { mutableStateOf(androidx.compose.ui.unit.IntOffset.Zero) }
    LaunchedEffect(open) {
        progress.animateTo(if (open) 1f else 0f, GlassMotion.sidebar())
        if (!open) pageCopy = null
    }
    LaunchedEffect(open) {
        if (open) {
            // Wait a frame for the items to become focusable.
            androidx.compose.runtime.withFrameNanos { }
            selectedFocus.tryRequestFocus()
        }
    }

    // Back on Home opens the sidebar; a second Back leaves the app (as Wholphin did). On other
    // top-level pages Back opens it too; with it open, Back closes it.
    BackHandler(enabled = !open) { open = true }
    BackHandler(enabled = open && destination !is Destination.Home) {
        open = false
        contentFocus.tryRequestFocus()
    }

    fun close() {
        open = false
        contentFocus.tryRequestFocus()
    }

    // Entries: Search, Home, libraries, Favourites/More, then Settings at the bottom.
    val entries =
        buildList {
            add(SidebarEntry("search", stringResource(R.string.search), icon = Icons.Default.Search) { viewModel.navigationManager.navigateToFromDrawer(Destination.Search()) })
            add(
                SidebarEntry("home", stringResource(R.string.home), icon = Icons.Default.Home) {
                    if (destination is Destination.Home) {
                        viewModel.navigationManager.reloadHome()
                        onClearBackdrop()
                    } else {
                        viewModel.navigationManager.goToHome()
                    }
                },
            )
            if (serviceState.nowPlayingEnabled) {
                add(SidebarEntry("nowplaying", stringResource(R.string.now_playing), icon = Icons.Default.PlayArrow) { viewModel.navigationManager.navigateTo(Destination.NowPlaying) })
            }
            (serviceState.items + serviceState.moreItems).forEachIndexed { index, item ->
                add(
                    SidebarEntry(
                        key = item.id,
                        label = item.name(context),
                        glyph = glyphFor(item),
                    ) { viewModel.onClickDrawerItem(index, item) },
                )
            }
        }
    val settingsEntry =
        SidebarEntry("settings", stringResource(R.string.settings), icon = Icons.Default.Settings) {
            viewModel.navigationManager.navigateTo(Destination.Settings(PreferenceScreenOption.BASIC))
        }

    val currentKey =
        when (destination) {
            is Destination.Home -> "home"
            is Destination.Search -> "search"
            is Destination.NowPlaying -> "nowplaying"
            else -> (serviceState.items + serviceState.moreItems).firstOrNull { (it as? ServerNavDrawerItem)?.destination == destination || (it is NavDrawerItem.Favorites && destination is Destination.Favorites) || (it is NavDrawerItem.Discover && destination is Destination.Discover) }?.id ?: "home"
        }
    val current = entries.firstOrNull { it.key == currentKey } ?: entries[1]

    CompositionLocalProvider(LocalGlassChrome provides chrome) {
        Box(modifier = modifier.fillMaxSize()) {
            // The page. Focus comes back to where it was when the sidebar closes.
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        // While the sidebar is out the page holds still, so it's kept as one
                        // layer: the TV's GPU then draws one picture a frame for it instead of
                        // every shelf, art and shadow (26 → ~? ms a frame moving in the sidebar).
                        // The layer's alpha over the black window is the page's dim.
                        .onGloballyPositioned {
                            val at = it.positionInWindow()
                            pageAt = androidx.compose.ui.unit.IntOffset(at.x.roundToInt(), at.y.roundToInt())
                        }.graphicsLayer {
                            val p = progress.value.coerceIn(0f, 1f)
                            compositingStrategy = if (p > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                            alpha = 1f - PAGE_DIM * p
                        }.drawWithContent {
                            // Once the copy is ready the page itself isn't drawn: the focused
                            // tile settling and the shelves under the panel cost the TV's GPU
                            // more than the sidebar's whole animation.
                            val copy = pageCopy
                            val w = size.width.roundToInt()
                            val h = size.height.roundToInt()
                            val fits = copy != null && pageAt.x >= 0 && pageAt.y >= 0 && pageAt.x + w <= copy.width && pageAt.y + h <= copy.height
                            if (copy != null && fits && progress.value > 0f && !GlassDebug.skip("pagecopy")) {
                                drawImage(
                                    copy,
                                    srcOffset = pageAt,
                                    srcSize = androidx.compose.ui.unit.IntSize(w, h),
                                    dstSize = androidx.compose.ui.unit.IntSize(w, h),
                                )
                            } else {
                                drawContent()
                            }
                        }.focusRequester(contentFocus)
                        // Left with nothing further left on the page opens the sidebar, as the
                        // TV app does from a shelf's first tile, but only on a fresh press:
                        // holding Left to run back along a row stops at the first tile. Up with
                        // nothing above selects the pill (opening straight away on Up was too
                        // easy); OK there opens it, and so does Back, as on tvOS.
                        .onKeyEvent { ev ->
                            if (open || ev.type != KeyEventType.KeyDown) return@onKeyEvent false
                            when (ev.key) {
                                Key.DirectionLeft -> {
                                    if (!focusManager.moveFocus(FocusDirection.Left) && ev.nativeKeyEvent.repeatCount == 0) {
                                        open = true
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
            SidebarPanel(
                entries = entries,
                settings = settingsEntry,
                current = current,
                open = open,
                progress = { progress.value },
                scrolled = chrome.scrolled,
                user = user,
                serverName = server.name ?: server.url,
                userImage = remember(user) { viewModel.getUserImage(user) },
                selectedFocus = selectedFocus,
                isOpen = { open },
                onChoose = { entry ->
                    open = false
                    entry.onClick()
                    scope.launch {
                        androidx.compose.runtime.withFrameNanos { }
                        contentFocus.tryRequestFocus()
                    }
                },
                onSwitchUser = {
                    open = false
                    viewModel.navigateToSetup(SetupDestination.UserList(server))
                },
                onClose = ::close,
                onPageCopy = { pageCopy = it },
                pillFocus = pillFocus,
                pillFocusable = pillFocusable,
                onPillFocusChange = { if (!it) pillFocusable = false },
                onPillOpen = { open = true },
                onPillDown = { contentFocus.tryRequestFocus() },
                onPillRight = { chrome.focusTabs?.invoke() },
            )
        }
    }
}

private fun glyphFor(item: NavDrawerItem): Int =
    when (item) {
        NavDrawerItem.Favorites -> R.string.fa_heart
        NavDrawerItem.More -> R.string.fa_ellipsis
        NavDrawerItem.Discover -> R.string.fa_compass
        is ServerNavDrawerItem ->
            when (item.type) {
                CollectionType.MOVIES -> R.string.fa_film
                CollectionType.TVSHOWS -> R.string.fa_tv
                CollectionType.HOMEVIDEOS -> R.string.fa_video
                CollectionType.MUSIC -> R.string.fa_music
                CollectionType.BOXSETS -> R.string.fa_open_folder
                CollectionType.PLAYLISTS -> R.string.fa_list_ul
                CollectionType.LIVETV -> R.string.fa_tv
                else -> R.string.fa_film
            }
    }

@Composable
private fun SidebarPanel(
    entries: List<SidebarEntry>,
    settings: SidebarEntry,
    current: SidebarEntry,
    open: Boolean,
    progress: () -> Float,
    scrolled: Boolean,
    user: JellyfinUser,
    serverName: String,
    userImage: String?,
    selectedFocus: FocusRequester,
    isOpen: () -> Boolean,
    onChoose: (SidebarEntry) -> Unit,
    onSwitchUser: () -> Unit,
    onClose: () -> Unit,
    onPageCopy: (androidx.compose.ui.graphics.ImageBitmap?) -> Unit,
    pillFocus: FocusRequester,
    pillFocusable: Boolean,
    onPillFocusChange: (Boolean) -> Unit,
    onPillOpen: () -> Unit,
    onPillDown: () -> Unit,
    onPillRight: () -> Unit,
) {
    val pillAlpha by animateFloatAsState(if (scrolled && !open) 0f else 1f, tween(200), label = "pill")
    // The pill's width in Apple px, as measured (an estimate for the first frame).
    var pillMeasured by remember { mutableFloatStateOf(0f) }
    val pillWidth = if (pillMeasured > 0f) pillMeasured else 88f + current.label.length * 15f
    // tvOS's sidebar is glass: the page shows through it, blurred. The page is copied as the
    // sidebar opens (its pill painted out of the copy) and frosted once; see GlassFrost.
    val activity = LocalContext.current.findActivity()
    val density = LocalDensity.current.density
    var frost by remember { mutableStateOf<Frost?>(null) }
    val frostIn = remember { Animatable(0f) }
    var boxAt by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(open) {
        if (!open) return@LaunchedEffect
        frostIn.snapTo(0f)
        val px = density / 2f
        val pill =
            android.graphics.RectF(
                boxAt.x + (PILL_X - 10f) * px,
                boxAt.y + (PILL_Y - 10f) * px,
                boxAt.x + (PILL_X + pillWidth + 10f) * px,
                boxAt.y + (PILL_Y + PILL_H + 10f) * px,
            )
        val copy = GlassFrost.capturePage(activity, pill)
        frost = copy?.frost
        onPageCopy(copy?.page)
        if (frost != null) frostIn.animateTo(1f, tween(220))
    }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { boxAt = it.positionInWindow() }
                .drawBehind {
                    val px = density / 2f
                    val p = progress().coerceIn(0f, 1.05f)
                    val q = p.coerceIn(0f, 1f)
                    if (q <= 0f && pillAlpha <= 0f) return@drawBehind
                    if (GlassDebug.skip("sidebar")) return@drawBehind
                    // Morph from the pill to the panel.
                    val x = lerp(PILL_X, PANEL_X, q) * px
                    val y = lerp(PILL_Y, PANEL_Y, q) * px
                    val w = lerp(pillWidth, PANEL_W, p) * px
                    val h = lerp(PILL_H, PANEL_H, q) * px
                    val r = lerp(PILL_H / 2f, PANEL_R, q) * px
                    val a = if (q > 0f) 1f else pillAlpha
                    val f = frost
                    val fa = if (f == null || GlassDebug.skip("frost")) 0f else frostIn.value * q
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
                        if (fa > 0f) f?.draw(this, Offset(boxAt.x + x, boxAt.y + y), Size(w, h), r, fa * a)
                        val solid = 0.72f + 0.08f * q
                        drawRoundRect(
                            GlassColors.Platter.copy(alpha = solid + (SIDEBAR_FROSTED_TINT - solid) * fa),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(r),
                            alpha = a,
                        )
                        GlassPaint(Size(w, h), r, GlassWeight.Dark, 2f * px).draw(this, bodyAlpha = a, size = Size(w, h))
                    }
                },
    ) {
        // The collapsed pill's contents: the sidebar symbol in a grey disc, then the page's name.
        // Selected (Up from the top of a page), it turns white like any tvOS button; OK or Left
        // opens the sidebar, Down goes back to the page.
        val pillState = remember { GlassFocusState() }
        val pillCanFocus = pillFocusable && !open
        val menuLabel = stringResource(R.string.glassfin_menu)
        Box(
            modifier =
                Modifier
                    .offset(x = PILL_X.ap, y = PILL_Y.ap)
                    .height(PILL_H.ap)
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        alpha = (1f - progress() * 3f).coerceIn(0f, 1f) * pillAlpha
                    }.onSizeChanged { pillMeasured = it.width / (density / 2f) }
                    .semantics {
                        role = Role.Button
                        contentDescription = "$menuLabel, ${current.label}"
                        onClick { onPillOpen(); true }
                    }.glassPress(pillState, onPillOpen, null, pillCanFocus)
                    .glassFocus(pillState, GlassMotion.BUTTON_IN_MS, GlassMotion.BUTTON_OUT_MS, onFocusChange = onPillFocusChange)
                    .focusRequester(pillFocus)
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
                        alpha = ((progress() - 0.35f) / 0.65f).coerceIn(0f, 1f)
                        translationX = (1f - progress().coerceIn(0f, 1f)) * -40f * density / 2f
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
                    .focusProperties { onExit = { if (isOpen()) cancelFocusChange() } }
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
                    Text(time, style = GlassType.Caption2, color = GlassColors.LabelSecondary, maxLines = 1)
                }
            }
            entries.forEach { entry ->
                SidebarRow(
                    entry = entry,
                    selected = entry.key == current.key,
                    enabled = open,
                    focusRequester = if (entry.key == current.key) selectedFocus else null,
                    onClick = { onChoose(entry) },
                )
            }
            Spacer(Modifier.weight(1f))
            SidebarRow(entry = settings, selected = false, enabled = open, focusRequester = null, onClick = { onChoose(settings) })
            SidebarRow(
                entry = SidebarEntry("switch", serverName, glyph = R.string.fa_user, onClick = onSwitchUser),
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
                    contentDescription = entry.label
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
            BasicText(
                text = entry.label,
                style = GlassType.Caption1.semibold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = { state.contentColor(rest = if (selected) Color.White else Color.White.copy(alpha = 0.85f)) },
            )
        }
    }
}

@Composable
private fun EntryIcon(
    entry: SidebarEntry,
    state: GlassFocusState,
    sizePx: Int,
    rest: Color = Color.White,
) {
    when {
        entry.icon != null -> {
            GlyphImage(rememberVectorPainter(entry.icon), sizePx, state, rest = rest)
        }

        entry.glyph != null -> {
            BasicText(
                text = stringResource(entry.glyph),
                style = GlassType.Body.copy(fontFamily = FontAwesome, fontSize = (sizePx * 0.4f).let { androidx.compose.ui.unit.TextUnit(it, androidx.compose.ui.unit.TextUnitType.Sp) }),
                color = { lerpColor(rest, Color.Black, state.focus) },
            )
        }
    }
}
