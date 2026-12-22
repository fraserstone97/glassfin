package com.github.damontecres.wholphin.ui.glass.search

import androidx.compose.ui.graphics.CompositingStrategy
import com.github.damontecres.wholphin.ui.glass.bakedShade
import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import coil3.compose.asPainter
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.VoiceInputState
import com.github.damontecres.wholphin.ui.components.rememberContextMenu
import com.github.damontecres.wholphin.ui.glass.CategoryTile
import com.github.damontecres.wholphin.ui.glass.GlassAlert
import com.github.damontecres.wholphin.ui.glass.GlassAlertButton
import com.github.damontecres.wholphin.ui.glass.GlassButton
import com.github.damontecres.wholphin.ui.glass.GlassColors
import com.github.damontecres.wholphin.ui.glass.GlassDebug
import com.github.damontecres.wholphin.ui.glass.GlassImage
import com.github.damontecres.wholphin.ui.glass.GlassLayout
import com.github.damontecres.wholphin.ui.glass.GlassMotion
import com.github.damontecres.wholphin.ui.glass.GlassScrollColumn
import com.github.damontecres.wholphin.ui.glass.GlassShelf
import com.github.damontecres.wholphin.ui.glass.GlassTab
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.ItemTile
import com.github.damontecres.wholphin.ui.glass.LocalShelfRestore
import com.github.damontecres.wholphin.ui.glass.Lockup
import com.github.damontecres.wholphin.ui.glass.LockupShape
import com.github.damontecres.wholphin.ui.glass.PosterTile
import com.github.damontecres.wholphin.ui.glass.TileArt
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.appleSeasonEpisode
import com.github.damontecres.wholphin.ui.glass.asp
import com.github.damontecres.wholphin.ui.glass.bold
import com.github.damontecres.wholphin.ui.glass.glassUrl
import com.github.damontecres.wholphin.ui.glass.headerLine
import com.github.damontecres.wholphin.ui.glass.nav.LocalGlassChrome
import com.github.damontecres.wholphin.ui.glass.rememberGlassScrollState
import com.github.damontecres.wholphin.ui.glass.semibold
import com.github.damontecres.wholphin.ui.glass.tileTitle
import com.github.damontecres.wholphin.ui.search.SearchResult
import com.github.damontecres.wholphin.ui.search.SearchViewModel
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.SearchRelevance
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.model.api.BaseItemKind
import kotlin.math.roundToInt

/*
 * Search as the Apple TV app lays it out for a remote with arrow keys (R4), and as Glass Home's
 * Search does on this TV: the field across the top (a magnifier and large words straight on the
 * page, "Press [mic] to dictate" at its right), the six-column keyboard on the left and the results
 * beside it. Moving into the results slides the keyboard away and the results over to fill the
 * screen (560 ms); Left from the start of a row or Back brings the keyboard back. Before anything is
 * typed: Recently Searched and the Browse grid. Sizes in Apple px.
 */

private const val FIELD_TOP = 148
private const val FIELD_H = 85

/** The keyboard's keys and the first shelf's title start here. */
private const val HEADER = 260

/** How far the keyboard, and the results with it, slide. */
private const val KEYS_W = 512
private val SLIDE = CubicBezierEasing(0.3f, 0.7f, 0.3f, 1f)
private const val HINT = "Films, Shows, Cast and More"
private val HintColour = Color.White.copy(alpha = 0.3f)

private enum class ShelfKind { Top, Posters, Episodes, Other }

private class ResultShelf(
    val key: String,
    val title: String,
    val items: List<BaseItem>,
    val kind: ShelfKind,
)

/** A section of the results column: wired into the page's scroll and focus restore. */
private class SearchSection(
    val key: String,
    val centrePx: Int,
    val tileFocus: FocusRequester = FocusRequester(),
    val content: @Composable (Modifier) -> Unit,
)

@Composable
fun GlassSearchPage(
    initialQuery: String,
    userPreferences: UserPreferences,
    /** Start listening on arrival, once (not again when coming back from a result). */
    listen: Boolean = false,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
    browseModel: SearchBrowseViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val u = density / 2f
    val chrome = LocalGlassChrome.current
    val imageUrlService = LocalImageUrlService.current

    var query by rememberSaveable { mutableStateOf(initialQuery) }
    val trimmed = query.trim()
    val state by viewModel.state.collectAsState()
    val browse by browseModel.browse.collectAsState()
    val recent by browseModel.recent.collectAsState()
    val contextMenu = rememberContextMenu(userPreferences, viewModel)

    // Search as you type: a short wait between letters, none for an empty field.
    LaunchedEffect(trimmed, state.includedSearchableTypes) {
        if (state.includedSearchableTypes.isEmpty()) return@LaunchedEffect
        if (trimmed.isNotEmpty()) delay(250)
        viewModel.search(trimmed)
    }

    // ---- Results, as Apple's shelves.
    val outcome by remember(trimmed) {
        derivedStateOf { shelvesFor(state.results.toMap(), trimmed) }
    }
    // While a new search runs, the last results stay (no flash of nothing between letters).
    var shown by remember { mutableStateOf<List<ResultShelf>>(emptyList()) }
    var nothing by remember { mutableStateOf(false) }
    LaunchedEffect(outcome, trimmed) {
        when {
            trimmed.isEmpty() -> {
                shown = emptyList()
                nothing = false
            }

            outcome.shelves.isNotEmpty() -> {
                shown = outcome.shelves
                nothing = false
            }

            !outcome.searching -> {
                shown = emptyList()
                nothing = true
            }
        }
    }
    val suggestions =
        remember(shown, trimmed) {
            if (trimmed.isEmpty()) {
                emptyList()
            } else {
                shown
                    .flatMap { it.items }
                    .map { it.tileTitle() }
                    .filter { it.isNotBlank() && !it.equals(trimmed, true) }
                    .distinctBy { it.lowercase() }
                    .take(5)
            }
        }

    // ---- Dictation (the remote's mic sends Search).
    val voice = viewModel.voiceInputManager
    val voiceState by voice.state.collectAsState()
    val partial by voice.partialResult.collectAsState()
    val level by voice.soundLevel.collectAsState()
    val listening = voiceState is VoiceInputState.Starting || voiceState is VoiceInputState.Listening || voiceState is VoiceInputState.Processing
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) voice.onPermissionGranted() else voice.onPermissionDenied()
        }

    fun dictate() {
        if (!voice.isAvailable) return
        if (listening) {
            voice.stopListening()
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            voice.startListening()
        } else {
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    LaunchedEffect(partial) { if (listening && partial.isNotBlank()) query = partial }
    LaunchedEffect(voiceState) {
        when (val st = voiceState) {
            is VoiceInputState.Result -> {
                query = st.text
                voice.acknowledge()
            }

            is VoiceInputState.Error -> {
                delay(1500)
                voice.acknowledge()
            }

            else -> {}
        }
    }
    LifecycleResumeEffect(Unit) { onPauseOrDispose { voice.stopListening() } }
    var listenPending by rememberSaveable { mutableStateOf(listen) }
    LaunchedEffect(Unit) {
        if (listenPending) {
            listenPending = false
            dictate()
        }
    }
    // The mic again while this page is open (Glass Home hands it over): put the sidebar away
    // and listen, once Glassfin is back in front.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) {
        voice.listenRequests.drop(1).collect {
            lifecycle.withResumed { }
            chrome.close()
            if (!voice.isAvailable) return@collect
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                voice.startListening()
            } else {
                permission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    // ---- Focus, slide and scroll.
    val keyboardFocus = remember { FocusRequester() }
    val resultsFocus = remember { FocusRequester() }
    val suggestionsFocus = remember { FocusRequester() }
    val keyboard = remember { GlassKeyboardState() }
    var inResults by remember { mutableStateOf(false) }
    val slide = remember { Animatable(0f) }
    LaunchedEffect(inResults) { slide.animateTo(if (inResults) 1f else 0f, tween(560, easing = SLIDE)) }
    val scroll = rememberGlassScrollState()
    LaunchedEffect(Unit) { snapshotFlow { scroll.value > 4f }.collect { chrome.scrolled = it } }
    var lastKey by rememberSaveable { mutableStateOf<String?>(null) }

    fun scrollTo(target: Int) = scroll.scrollTo(scope, target.toFloat(), GlassMotion.scroll(), delayFrames = 2)

    fun open(item: BaseItem) {
        browseModel.opened(item)
        viewModel.navigationManager.navigateTo(item.destination())
    }

    // Behind the results, as on tvOS: the focused title's art, soft and dim. Only Ambient reads
    // this, so a move along the results changes the art alone and leaves the page as it is.
    // Ambient waits for focus to rest, so the first result's art isn't shown for every letter typed.
    var ambient by remember { mutableStateOf<BaseItem?>(null) }
    LaunchedEffect(shown, trimmed) {
        if (trimmed.isEmpty()) {
            ambient = null
        } else if (!inResults) {
            ambient = shown.firstOrNull()?.items?.firstOrNull()
        }
    }
    val hold = remember { DirectionHold() }

    var confirmClear by remember { mutableStateOf(false) }

    val sections =
        remember(shown, nothing, trimmed, browse, recent) {
            buildList {
                if (trimmed.isEmpty()) {
                    if (recent.isNotEmpty()) {
                        add(
                            SearchSection("recent", SHELF_HEAD + LockupShape.Poster.h / 2) { mod ->
                                Column(mod) {
                                    // A shelf header's spacing, so a focused poster growing upwards stays
                                    // clear of it.
                                    Row(
                                        modifier =
                                            Modifier.fillMaxWidth().padding(
                                                start = GlassLayout.SAFE_X.ap,
                                                end = GlassLayout.SAFE_X.ap,
                                                top = GlassLayout.SHELF_HEADER_TOP.ap,
                                                bottom = GlassLayout.SHELF_HEADER_BOTTOM.ap,
                                            ),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("Recently Searched", style = GlassType.Callout.bold, color = GlassColors.LabelSecondary, modifier = Modifier.weight(1f))
                                        // Kept at the screen's right edge while the results are pushed
                                        // right by the keyboard.
                                        Box(Modifier.graphicsLayer { translationX = -(1f - slide.value) * KEYS_W * u }) {
                                            GlassTab(title = "Clear", selected = false, onFocus = {}, onClick = { confirmClear = true }, focusRequester = remember { FocusRequester() })
                                        }
                                    }
                                    GlassShelf(title = null, items = recent, shape = LockupShape.Poster, key = { _, it -> it.id }) { i, item, onFocus ->
                                        TopResultTile(item, onClick = { open(item) }, onLongClick = { contextMenu.showContextMenu(i, item) }, onFocus = onFocus)
                                    }
                                }
                            },
                        )
                    }
                    if (browse.isNotEmpty()) {
                        browse.chunked(6).forEachIndexed { r, row ->
                            add(
                                SearchSection("browse$r", (if (r == 0) SHELF_HEAD else 0) + LockupShape.Poster.h / 2) { mod ->
                                    // As a shelf's title: it rises clear of the first tile when that
                                    // tile grows under it, and brightens while its row has focus.
                                    var focusedAt by remember { mutableIntStateOf(-1) }
                                    val rise by animateFloatAsState(
                                        if (focusedAt == 0) 1f else 0f,
                                        if (focusedAt == 0) tween(GlassMotion.FOCUS_IN_MS, easing = GlassMotion.EaseIn) else tween(GlassMotion.FOCUS_OUT_MS, easing = GlassMotion.EaseOut),
                                        label = "browseRise",
                                    )
                                    Column(mod) {
                                        if (r == 0) {
                                            Text(
                                                "Browse",
                                                style = GlassType.Callout.bold,
                                                color = if (focusedAt >= 0) GlassColors.Label else GlassColors.LabelSecondary,
                                                modifier =
                                                    Modifier
                                                        .padding(start = GlassLayout.SAFE_X.ap, top = GlassLayout.SHELF_HEADER_TOP.ap, bottom = GlassLayout.SHELF_HEADER_BOTTOM.ap)
                                                        .graphicsLayer { translationY = -LockupShape.Poster.halfHeightGrowth * rise * u },
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.padding(start = GlassLayout.SAFE_X.ap, top = if (r == 0) 0.ap else 60.ap),
                                            horizontalArrangement = Arrangement.spacedBy(GlassLayout.TILE_GAP.ap),
                                        ) {
                                            row.forEachIndexed { i, tile ->
                                                CategoryTile(
                                                    title = tile.title,
                                                    imageUrl = tile.imageUrl,
                                                    shape = LockupShape.Poster,
                                                    onClick = { viewModel.navigationManager.navigateTo(tile.destination) },
                                                    onFocus = { focusedAt = i },
                                                    modifier = Modifier.onFocusChanged { if (!it.hasFocus && focusedAt == i) focusedAt = -1 },
                                                )
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }
                } else {
                    shown.forEach { shelf ->
                        val shape = if (shelf.kind == ShelfKind.Episodes) LockupShape.Landscape else if (shelf.kind == ShelfKind.Other) otherShape(shelf.items) else LockupShape.Poster
                        add(
                            SearchSection(shelf.key, SHELF_HEAD + shape.h / 2) { mod ->
                                GlassShelf(title = shelf.title, items = shelf.items, shape = shape, modifier = mod, key = { _, it -> it.id }) { i, item, onFocus ->
                                    val focus = {
                                        onFocus()
                                        ambient = item
                                    }
                                    when (shelf.kind) {
                                        ShelfKind.Top -> TopResultTile(item, onClick = { open(item) }, onLongClick = { contextMenu.showContextMenu(i, item) }, onFocus = focus)
                                        ShelfKind.Posters -> PosterTile(item = item, onClick = { open(item) }, onLongClick = { contextMenu.showContextMenu(i, item) }, onFocus = focus)
                                        ShelfKind.Episodes -> SearchEpisodeTile(item, onClick = { open(item) }, onLongClick = { contextMenu.showContextMenu(i, item) }, onFocus = focus)
                                        ShelfKind.Other -> ItemTile(item = item, shape = shape, onClick = { open(it) }, onLongClick = { contextMenu.showContextMenu(i, it) }, onFocus = focus)
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    val currentSections by rememberUpdatedState(sections)
    val tops = remember(sections.size) { IntArray(sections.size) }

    fun targetFor(i: Int): Int {
        if (i == 0) return 0
        val centre = tops[i] + sections[i].centrePx * u
        return (centre - GlassLayout.FOCUS_CENTRE_Y * u).roundToInt().coerceAtLeast(0)
    }

    // First focus: the keyboard, or back to the result last opened.
    LaunchedEffect(Unit) {
        val k = lastKey
        val back =
            k?.let { key ->
                withTimeoutOrNull(1500) { snapshotFlow { currentSections.firstOrNull { it.key == key } }.filterNotNull().first() }
            }
        if (back != null) withFrameNanos { }
        val restored = back != null && runCatching { back.tileFocus.requestFocus() }.getOrDefault(false)
        if (!restored) keyboardFocus.tryRequestFocus()
    }

    BackHandler(enabled = inResults || listening) {
        if (listening) {
            voice.stopListening()
        } else {
            keyboardFocus.tryRequestFocus()
        }
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(GlassColors.Background)
                .onPreviewKeyEvent { ev ->
                    val code = ev.key.nativeKeyCode
                    if (code in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT) hold.onKey(ev.type == KeyEventType.KeyDown)
                    if (code == KeyEvent.KEYCODE_SEARCH || code == KeyEvent.KEYCODE_VOICE_ASSIST) {
                        if (ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.repeatCount == 0) dictate()
                        true
                    } else {
                        false
                    }
                },
    ) {
        Ambient(
            target = { ambient?.let { imageUrlService.glassUrl(it, TileArt.Backdrop, 480, 270) } },
            held = hold::held,
        )

        // The results column: beside the keyboard, sliding over it when focus moves in.
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .offset { IntOffset(((1f - slide.value) * KEYS_W * u).roundToInt(), 0) }
                    .drawWithContent {
                        // Nothing in the results shows beside the keyboard.
                        clipRect(left = (1f - slide.value) * (GlassLayout.SAFE_X - 24) * u) { this@drawWithContent.drawContent() }
                    }.onFocusChanged {
                        if (it.hasFocus != inResults) {
                            inResults = it.hasFocus
                            if (!it.hasFocus) scrollTo(0)
                        }
                    }.focusRequester(resultsFocus)
                    .focusRestorer()
                    .focusGroup(),
        ) {
            GlassScrollColumn(state = scroll) {
                Spacer(Modifier.height((FIELD_TOP + FIELD_H).ap))
                if (suggestions.isNotEmpty()) {
                    LazyRow(
                        modifier =
                            Modifier
                                .padding(top = 14.ap)
                                .focusRequester(suggestionsFocus)
                                .focusRestorer()
                                .onFocusChanged { if (it.hasFocus) scrollTo(0) },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = (GlassLayout.SAFE_X - 26).ap),
                        horizontalArrangement = Arrangement.spacedBy(8.ap),
                    ) {
                        itemsIndexed(suggestions, key = { _, s -> s }) { _, s ->
                            GlassTab(title = s, selected = false, onFocus = {}, onClick = { query = s }, focusRequester = remember { FocusRequester() })
                        }
                    }
                    Spacer(Modifier.height(6.ap))
                } else {
                    Spacer(Modifier.height((HEADER - FIELD_TOP - FIELD_H - GlassLayout.SHELF_HEADER_TOP).ap))
                }
                sections.forEachIndexed { i, section ->
                    key(section.key) {
                        CompositionLocalProvider(LocalShelfRestore provides section.tileFocus) {
                            section.content(
                                Modifier
                                    .padding(bottom = (if (section.key.startsWith("browse")) 0 else GlassLayout.SHELF_BOTTOM).ap)
                                    .onPlaced { tops[i] = it.positionInParent().y.roundToInt() }
                                    .onFocusChanged {
                                        if (it.hasFocus) {
                                            lastKey = section.key
                                            scrollTo(targetFor(i))
                                        }
                                    }.focusRestorer()
                                    .focusGroup(),
                            )
                        }
                    }
                }
                if (nothing) NoResults(trimmed, slide = { slide.value })
                Spacer(Modifier.height(GlassLayout.SAFE_Y.ap))
            }
        }

        // The field: a magnifier and large words straight on the page; it rides up with the results.
        Row(
            modifier =
                Modifier
                    .offset { IntOffset(0, -scroll.value.roundToInt()) }
                    .padding(top = FIELD_TOP.ap, start = 92.ap, end = GlassLayout.SAFE_X.ap)
                    .fillMaxWidth()
                    .height(FIELD_H.ap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = HintColour, modifier = Modifier.size(54.ap))
            Text(
                text = query.ifEmpty { HINT },
                style = GlassType.Title2.semibold.copy(fontSize = 52.asp),
                color = if (query.isEmpty()) HintColour else Color.White.copy(alpha = 0.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 20.ap).weight(1f),
            )
            when {
                listening -> Wave(level)
                query.isEmpty() && voice.isAvailable -> DictateHint()
            }
        }

        // The keyboard, sliding off to the left while focus is in the results.
        GlassKeyboard(
            onType = { query += it },
            onSpace = { if (query.isNotEmpty() && !query.endsWith(' ')) query += ' ' },
            onDelete = { if (query.isNotEmpty()) query = query.dropLast(1) },
            onClear = { query = "" },
            onRightEdge = { row ->
                if (suggestions.isNotEmpty() && row <= 1) {
                    runCatching { suggestionsFocus.requestFocus() }.getOrDefault(false)
                } else {
                    runCatching { resultsFocus.requestFocus() }.getOrDefault(false)
                }
            },
            // Up from the keyboard's top row selects the sidebar pill, as from any page's top.
            onUpEdge = { chrome.selectPill() },
            focusRequester = keyboardFocus,
            state = keyboard,
            modifier =
                Modifier
                    .offset {
                        IntOffset(
                            ((GlassLayout.SAFE_X - KEYBOARD_PAD - slide.value * KEYS_W) * u).roundToInt(),
                            ((HEADER - KEYBOARD_PAD) * u - scroll.value).roundToInt(),
                        )
                    }.graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        alpha = 1f - slide.value * 0.6f
                    }
                    .onFocusChanged {
                        if (it.isFocused) {
                            lastKey = null
                            scrollTo(0)
                        }
                    },
        )
    }

    contextMenu.Compose()
    if (confirmClear) {
        GlassAlert(
            onDismissRequest = { confirmClear = false },
            title = "Clear Search History?",
            message = "This will remove search history from this device.",
            buttons =
                listOf(
                    GlassAlertButton(
                        "Clear",
                        onClick = {
                            confirmClear = false
                            browseModel.clearRecent()
                            keyboardFocus.tryRequestFocus()
                        },
                        destructive = true,
                    ),
                    GlassAlertButton("Cancel", onClick = { confirmClear = false }),
                ),
        )
    }
}

/** Shelf header (20 + 38 + 14) is where a shelf's tiles begin. */
private const val SHELF_HEAD = 72

private class Outcome(
    val shelves: List<ResultShelf>,
    val searching: Boolean,
)

/**
 * Apple's result shelves from Jellyfin's per-type results: Top Results (the best matches of any
 * kind, "TV Show · Crime" under each), then TV Shows and Films in order of their best match, then
 * Episodes, Collections, Cast & Crew and anything else the libraries have. A type shelf that only
 * repeats Top Results is left out.
 */
private fun shelvesFor(
    results: Map<BaseItemKind, SearchResult>,
    q: String,
): Outcome {
    if (q.isEmpty()) return Outcome(emptyList(), false)
    val searching = results.values.any { it is SearchResult.Searching }

    fun of(kind: BaseItemKind) = (results[kind] as? SearchResult.Success)?.items?.filterNotNull().orEmpty()

    fun best(items: List<BaseItem>) = items.minOfOrNull { SearchRelevance.score(it, q) } ?: Int.MAX_VALUE

    val films = of(BaseItemKind.MOVIE)
    val shows = of(BaseItemKind.SERIES)
    val collections = of(BaseItemKind.BOX_SET)
    val videos = of(BaseItemKind.VIDEO)
    val top =
        (films + shows + collections + videos)
            .sortedBy { SearchRelevance.score(it, q) }
            .take(TOP_RESULTS)
    val inTop = top.map { it.id }.toSet()
    val shelves = mutableListOf<ResultShelf>()
    if (top.isNotEmpty()) shelves += ResultShelf("top", "Top Results", top, ShelfKind.Top)
    val typed =
        listOf(
            ResultShelf("shows", "TV Shows", shows, ShelfKind.Posters),
            ResultShelf("films", "Films", films, ShelfKind.Posters),
        ).sortedBy { best(it.items) }
    typed.filter { s -> s.items.any { it.id !in inTop } }.forEach { shelves += it }
    of(BaseItemKind.EPISODE).takeIf { it.isNotEmpty() }?.let { shelves += ResultShelf("episodes", "Episodes", it, ShelfKind.Episodes) }
    collections.takeIf { c -> c.any { it.id !in inTop } }?.let { shelves += ResultShelf("collections", "Collections", it, ShelfKind.Posters) }
    of(BaseItemKind.PERSON).takeIf { it.isNotEmpty() }?.let { shelves += ResultShelf("people", "Cast & Crew", it, ShelfKind.Other) }
    listOf(
        BaseItemKind.MUSIC_ARTIST to "Artists",
        BaseItemKind.MUSIC_ALBUM to "Albums",
        BaseItemKind.AUDIO to "Songs",
        BaseItemKind.MUSIC_VIDEO to "Music Videos",
        BaseItemKind.PLAYLIST to "Playlists",
        BaseItemKind.TV_CHANNEL to "Channels",
        BaseItemKind.LIVE_TV_PROGRAM to "On TV",
    ).forEach { (kind, title) ->
        of(kind).takeIf { it.isNotEmpty() }?.let { shelves += ResultShelf(kind.name, title, it, ShelfKind.Other) }
    }
    return Outcome(shelves, searching)
}

private const val TOP_RESULTS = 20

private fun otherShape(items: List<BaseItem>): LockupShape =
    when (items.firstOrNull()?.type) {
        BaseItemKind.PERSON, BaseItemKind.MUSIC_ARTIST -> LockupShape.Person
        BaseItemKind.MUSIC_ALBUM, BaseItemKind.AUDIO, BaseItemKind.PLAYLIST -> LockupShape.Square
        BaseItemKind.TV_CHANNEL, BaseItemKind.LIVE_TV_PROGRAM, BaseItemKind.MUSIC_VIDEO -> LockupShape.Landscape
        else -> LockupShape.Poster
    }

/** A Top Results card: the poster, and what it is ("TV Show · Crime") under it, always. */
@Composable
private fun TopResultTile(
    item: BaseItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFocus: () -> Unit,
) {
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current.density
    val shape = LockupShape.Poster
    val url = remember(item.id) { imageUrlService.glassUrl(item, TileArt.Poster, (shape.w * 1.1f * density / 2f).toInt(), (shape.h * 1.1f * density / 2f).toInt()) }
    val title = item.tileTitle()
    Lockup(
        shape = shape,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocus = onFocus,
        // Its name is on the poster; this says what it is.
        caption = item.data.headerLine(maxGenres = 1),
        captionAlways = true,
        description = title,
    ) {
        Box(Modifier.fillMaxSize().background(Color(0xFF2A2A2C))) {
            if (url != null) {
                GlassImage(url)
            } else {
                Text(
                    title,
                    style = GlassType.Headline.bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(20.ap),
                )
            }
        }
    }
}

/** An episode: its still, the show's name and "S1, E2 · Title" under it. */
@Composable
private fun SearchEpisodeTile(
    item: BaseItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFocus: () -> Unit,
) {
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current.density
    val shape = LockupShape.Landscape
    val url = remember(item.id) { imageUrlService.glassUrl(item, TileArt.Landscape, (shape.w * 1.1f * density / 2f).toInt(), (shape.h * 1.1f * density / 2f).toInt()) }
    Lockup(
        shape = shape,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocus = onFocus,
        caption = item.data.seriesName ?: item.name,
        subcaption = listOfNotNull(item.data.appleSeasonEpisode(), item.name).joinToString(" · "),
        captionAlways = true,
    ) {
        Box(Modifier.fillMaxSize().background(Color(0xFF2A2A2C))) { GlassImage(url) }
    }
}

/**
 * "No Results" and Apple's line, under the field. When Glass Home is on the TV, one button hands
 * the words to its Search, which looks across every app, so a title that isn't in the library
 * still leads somewhere.
 */
@Composable
private fun NoResults(
    q: String,
    slide: () -> Float,
) {
    val context = LocalContext.current
    val u = LocalDensity.current.density / 2f
    val searchAll = remember(context) { isEnabled(context, GLASS_HOME) }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 120.ap, end = KEYS_W.ap)
                // Centred beside the keyboard, and on the screen once the keyboard has slid away.
                .graphicsLayer { translationX = slide() * KEYS_W / 2f * u },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("No Results", style = GlassType.Title3.bold, color = GlassColors.Label)
        Text(
            "There were no results for “$q”. Please try a new search.",
            style = GlassType.Callout,
            color = GlassColors.LabelSecondary,
            modifier = Modifier.padding(top = 16.ap),
        )
        if (searchAll) {
            GlassButton(
                text = "Search All Apps for “$q”",
                onClick = { searchAllApps(context, q) },
                modifier = Modifier.padding(top = 48.ap),
            )
        }
    }
}

private const val GLASS_HOME = "app.glasshome.launcher"

/**
 * Opens Glass Home's Search with [q] already searched and focus on its results; Back comes back
 * here. It must be ACTION_SEARCH: Glass Home takes any other action as the mic and would hand
 * straight back to this page.
 */
private fun searchAllApps(
    context: Context,
    q: String,
) {
    val intent =
        Intent(Intent.ACTION_SEARCH)
            .setComponent(ComponentName(GLASS_HOME, "$GLASS_HOME.SearchActivity"))
            .putExtra("q", q)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

/** Whether [pkg] is installed and enabled (it must be listed in the manifest's <queries>). */
private fun isEnabled(
    context: Context,
    pkg: String,
): Boolean =
    try {
        val info =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getApplicationInfo(pkg, 0)
            }
        info.enabled
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

/** "Press [mic] to dictate": the mic in a small grey disc, in the hint's grey. */
@Composable
private fun DictateHint() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Press", style = GlassType.Callout.semibold, color = HintColour)
        Box(
            modifier =
                Modifier
                    .padding(horizontal = 10.ap)
                    .size(38.ap)
                    .background(HintColour, androidx.compose.foundation.shape.CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(com.github.damontecres.wholphin.ui.glass.GlassIcons.Mic, contentDescription = null, tint = Color.Black.copy(alpha = 0.8f), modifier = Modifier.size(26.ap))
        }
        Text("to dictate", style = GlassType.Callout.semibold, color = HintColour)
    }
}

/** While dictating: a small waveform in the hint's place (tvOS shows the words as they're heard). */
@Composable
private fun Wave(level: Float) {
    val bars = remember { floatArrayOf(0.45f, 0.8f, 1f, 0.65f, 0.9f, 0.55f, 0.35f) }
    Canvas(Modifier.width(150.ap).height(52.ap)) {
        val w = size.width / (bars.size * 2f)
        bars.forEachIndexed { i, b ->
            val h = size.height * (0.18f + 0.82f * b * level.coerceIn(0.08f, 1f))
            drawRoundRect(
                Color.White.copy(alpha = 0.55f),
                topLeft = Offset(i * 2f * w + w / 2f, (size.height - h) / 2f),
                size = Size(w, h),
                cornerRadius = CornerRadius(w / 2f),
            )
        }
    }
}

/**
 * Whether a direction is held down on the remote, from the page's own key events: from a press
 * (and each repeat) until its release. If the release is never seen (focus left the page with the
 * key down), it stops counting a second after the last press or repeat.
 */
private class DirectionHold {
    private var lastDownAt = 0L

    fun onKey(down: Boolean) {
        lastDownAt = if (down) SystemClock.uptimeMillis() else 0L
    }

    fun held(): Boolean = lastDownAt != 0L && SystemClock.uptimeMillis() - lastDownAt < 1000
}

/** How long focus rests on a result before its art comes up behind the page. */
private const val AMBIENT_REST_MS = 350L
private const val AMBIENT_FADE_MS = 300

/** How strongly the art shows through, before the shade. */
private const val AMBIENT_ALPHA = 0.3f

/**
 * The focused result's art behind the page: small, so soft, and dimmed.
 *
 * It changes only once focus has rested and no direction is held, so a run along a shelf brings
 * up one picture at the end rather than one per tile. The new picture is fetched first and
 * crossfades in once it is ready, so the art never fades to nothing while a picture loads.
 *
 * Two slots, each a single picture, faded by drawing them less opaque (no offscreen pass), under
 * one baked shade drawn once. A fade always runs to the end before the next one starts.
 */
@Composable
private fun Ambient(
    target: () -> String?,
    held: () -> Boolean,
) {
    if (GlassDebug.skip("searchart")) return
    val context = LocalContext.current
    val currentTarget by rememberUpdatedState(target)
    val currentHeld by rememberUpdatedState(held)
    var current by remember { mutableStateOf<Painter?>(null) }
    var previous by remember { mutableStateOf<Painter?>(null) }
    val fade = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        var shown: String? = null
        var fading: Job? = null
        snapshotFlow { currentTarget() }.distinctUntilChanged().collectLatest { url ->
            if (url == shown) return@collectLatest
            delay(AMBIENT_REST_MS)
            while (currentHeld()) delay(50)
            // Fetched off the main thread; a newer move cancels it.
            val picture = url?.let { loadAmbient(context, it) }
            fading?.join()
            shown = url
            if (picture == null && current == null) return@collectLatest
            // The swap and its fade run apart from the next move, which can't cancel them: a fade
            // left halfway would dim the art.
            fading =
                scope.launch {
                    previous = current
                    current = picture
                    fade.snapTo(0f)
                    fade.animateTo(1f, tween(AMBIENT_FADE_MS))
                    previous = null
                }
        }
    }
    val incoming = current
    val outgoing = previous
    if (incoming == null && outgoing == null) return
    Box(Modifier.fillMaxSize()) {
        // The incoming picture is drawn over the outgoing one, which would dim the art halfway
        // through. The outgoing one is drawn just enough stronger that the mix stays as bright as
        // a single picture at 0.3 throughout.
        if (outgoing != null) AmbientSlot(outgoing) { fade.value.let { t -> AMBIENT_ALPHA * (1f - t) / (1f - AMBIENT_ALPHA * t) } }
        if (incoming != null) AmbientSlot(incoming) { AMBIENT_ALPHA * fade.value }
        Box(
            Modifier.fillMaxSize().bakedShade("search-ambient") {
                drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.65f), 0.45f to Color.Black.copy(alpha = 0.35f), 1f to Color.Black.copy(alpha = 0.8f)))
            },
        )
    }
}

@Composable
private fun AmbientSlot(
    picture: Painter,
    alpha: () -> Float,
) {
    Image(
        painter = picture,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier =
            Modifier.fillMaxSize().graphicsLayer {
                // Per-draw alpha: exact for a single picture, and no full-screen offscreen pass.
                compositingStrategy = CompositingStrategy.ModulateAlpha
                this.alpha = alpha()
            },
    )
}

/** The picture at [url] through the app's image loader (and its caches), or null if it fails. */
private suspend fun loadAmbient(
    context: Context,
    url: String,
): Painter? {
    val result = context.imageLoader.execute(ImageRequest.Builder(context).data(url).build())
    return (result as? SuccessResult)?.image?.asPainter(context)
}
