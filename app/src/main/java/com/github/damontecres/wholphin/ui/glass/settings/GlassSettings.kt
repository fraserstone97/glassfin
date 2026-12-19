package com.github.damontecres.wholphin.ui.glass.settings

import com.github.damontecres.wholphin.ui.glass.bakedShade
import kotlin.math.roundToInt
import com.github.damontecres.wholphin.ui.glass.ShadeCache
import com.github.damontecres.wholphin.ui.glass.GlassDebug
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.layout.Spacer
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.max
import kotlin.math.min
import androidx.tv.material3.Icon
import com.github.damontecres.wholphin.ui.glass.GlassColors
import com.github.damontecres.wholphin.ui.glass.GlassFocusState
import com.github.damontecres.wholphin.ui.glass.GlassMotion
import com.github.damontecres.wholphin.ui.glass.GlassStyle
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.asp
import com.github.damontecres.wholphin.ui.glass.bold
import com.github.damontecres.wholphin.ui.glass.contentColor
import com.github.damontecres.wholphin.ui.glass.glassBody
import com.github.damontecres.wholphin.ui.glass.glassFocus
import com.github.damontecres.wholphin.ui.glass.glassPress
import com.github.damontecres.wholphin.ui.glass.lerpColor
import com.github.damontecres.wholphin.ui.glass.regular
import com.github.damontecres.wholphin.ui.glass.semibold
import kotlinx.coroutines.launch

/**
 * tvOS 26 Settings, as measured from Apple's TV app and as Glass Home
 * draws its own: the page title centred at the top in dim grey, artwork on the left with the
 * focused row's description under it, and a column of capsule rows on the right. Apple px.
 */
object SettingsLayout {
    /** The list column: x 1060 to 1840. */
    const val LIST_X = 1060
    const val LIST_W = 780

    /** Rows: 66 tall capsules on an 80 pitch; focus grows the plate 4 px on every side. */
    const val ROW_H = 66
    const val ROW_GAP = 14
    const val GROW = 8

    /** The title's top (cap centre y about 90). */
    const val TITLE_TOP = 57

    /** The list scrolls under the title area from here; its first row sits at y 190. */
    const val LIST_TOP = 130
    const val FIRST_ROW = 190 - LIST_TOP

    /** The artwork is centred at x 526 (the left pane's middle). */
    const val PANE_W = 1052
    const val ART_W = 520
    const val ART_H = 310
    const val ART_CY = 470
}

/** The left pane's text: the focused row's description (null shows nothing). */
@Stable
class SettingsPaneState {
    var description by mutableStateOf<String?>(null)
}

val LocalSettingsPane = staticCompositionLocalOf<SettingsPaneState?> { null }

private val TitleGrey = Color.White.copy(alpha = 0.28f)
private val ValueGrey = Color.White.copy(alpha = 0.5f)
private val ValueOnPlate = Color(0xFF8E8E93)
private val HeaderGrey = Color.White.copy(alpha = 0.42f)
private val PlateWhite = Color(0xFFFCFCFC)

/**
 * A Settings page: [title] centred at the top, [art] and the focused row's description on the
 * left, and [list] (given its place on the right) under the title.
 */
@Composable
fun GlassSettingsScaffold(
    title: String,
    modifier: Modifier = Modifier,
    art: @Composable () -> Unit = { SettingsArt() },
    list: @Composable (Modifier) -> Unit,
) {
    val pane = remember { SettingsPaneState() }
    var pageSize by remember { mutableStateOf(IntSize.Zero) }
    CompositionLocalProvider(LocalSettingsPane provides pane) {
        Box(
            modifier
                .fillMaxSize()
                .onSizeChanged { pageSize = it }
                // A soft wash, as Settings' blurred backdrop (baked: a live full-screen radial
                // gradient costs the TV's GPU ~10 ms a frame).
                .bakedShade(WASH, SettingsWash),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier =
                    Modifier
                        .width(SettingsLayout.PANE_W.ap)
                        .fillMaxHeight()
                        .padding(top = (SettingsLayout.ART_CY - SettingsLayout.ART_H / 2).ap),
            ) {
                art()
                pane.description?.let {
                    BasicText(
                        text = it,
                        style = GlassType.Body.regular.copy(textAlign = TextAlign.Center),
                        color = { GlassColors.Description },
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 40.ap).widthIn(max = 760.ap),
                    )
                }
            }
            list(
                Modifier
                    .padding(start = (SettingsLayout.LIST_X - SettingsLayout.GROW).ap, top = SettingsLayout.LIST_TOP.ap)
                    .width((SettingsLayout.LIST_W + 2 * SettingsLayout.GROW).ap)
                    .fillMaxHeight(),
            )
            ListTopFade { pageSize }
            BasicText(
                text = title,
                style = GlassType.Title2.bold.copy(textAlign = TextAlign.Center),
                color = { TitleGrey },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = SettingsLayout.TITLE_TOP.ap, start = 200.ap, end = 200.ap),
            )
        }
    }
}

private const val WASH = "settings-wash"

/** The page's wash; works from its DrawScope's size, as [bakedShade] needs. */
private val SettingsWash: DrawScope.() -> Unit = {
    drawRect(GlassColors.Background)
    drawRect(
        Brush.radialGradient(
            0f to Color(0xFF2A2624),
            1f to Color.Black,
            center = center,
            radius = size.width * (2200f / 1920f),
        ),
    )
}

/** How far down from the list's top edge rows fade out: the space above its first row. */
private const val TOP_FADE = SettingsLayout.FIRST_ROW

/**
 * Rows leaving the top of the list fade into the page instead of being cut off along a line, as
 * tvOS 26's scroll edges do. A strip of the page's own baked wash (the same picture, so it
 * matches) over the list's top edge, fading out downward on a small layer of its own: no layer
 * over the list itself, which would be redrawn on every scrolled frame. Nothing sits under it
 * until the list scrolls, and the focused row stays mid-list, clear of it.
 */
@Composable
private fun ListTopFade(page: () -> IntSize) {
    Spacer(
        Modifier
            .padding(start = (SettingsLayout.LIST_X - SettingsLayout.GROW).ap, top = SettingsLayout.LIST_TOP.ap)
            .size((SettingsLayout.LIST_W + 2 * SettingsLayout.GROW).ap, TOP_FADE.ap)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val p = page()
                if (p.width <= 0 || p.height <= 0 || GlassDebug.skip("settingsfade")) return@drawWithCache onDrawBehind { }
                val img = ShadeCache.get(WASH, p.width, p.height, this, SettingsWash)
                val sx = img.width.toFloat() / p.width
                val sy = img.height.toFloat() / p.height
                val x = (SettingsLayout.LIST_X - SettingsLayout.GROW).ap.toPx()
                val y = SettingsLayout.LIST_TOP.ap.toPx()
                val srcOffset = IntOffset((x * sx).roundToInt(), (y * sy).roundToInt())
                val srcSize = IntSize(max(1, (size.width * sx).roundToInt()), max(1, (size.height * sy).roundToInt()))
                val dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                // Eased, so the text doesn't seem to stop at a line where the fade begins
                val mask =
                    Brush.verticalGradient(
                        0f to Color.White,
                        0.25f to Color.White.copy(alpha = 0.84f),
                        0.5f to Color.White.copy(alpha = 0.5f),
                        0.75f to Color.White.copy(alpha = 0.16f),
                        1f to Color.Transparent,
                    )
                onDrawBehind {
                    drawImage(img, srcOffset, srcSize, IntOffset.Zero, dstSize, filterQuality = FilterQuality.Low)
                    drawRect(mask, blendMode = BlendMode.DstIn)
                }
            },
    )
}

/** Settings' artwork: a light plate with a dark symbol, as Glass Home's. */
@Composable
fun SettingsArt(icon: ImageVector = Icons.Filled.Settings) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(SettingsLayout.ART_W.ap, SettingsLayout.ART_H.ap)
                .clip(RoundedCornerShape(36.ap))
                .background(Brush.verticalGradient(0f to Color(0xFFE9E9EE), 1f to Color(0xFFB9B9C0))),
    ) {
        Icon(icon, contentDescription = null, tint = Color(0xFF3A3A3C), modifier = Modifier.size(170.ap))
    }
}

/** A section header: uppercase, 27 px semibold, grey, on the row label's inset. */
@Composable
fun GlassSettingsHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text.uppercase(),
        style = GlassType.Caption1.semibold.copy(fontSize = 27.asp),
        color = { HeaderGrey },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(start = (SettingsLayout.GROW + 32).ap, top = 36.ap, bottom = 6.ap),
    )
}

/**
 * A Settings row: a 780 x 66 capsule, white 10 % glass at rest; on focus the plate grows 4 px a
 * side and turns white with black text (the text keeps its size). [value] sits grey at the right,
 * before a chevron when the row opens a list or page. [description] shows in the left pane while
 * the row has focus. [below] adds content under the title (a slider), making the row taller.
 */
@Composable
fun GlassSettingsRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    chevron: Boolean = false,
    description: String? = null,
    onLongClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource? = null,
    enabled: Boolean = true,
    titleColor: Color? = null,
    checked: Boolean? = null,
    leading: (@Composable (GlassFocusState) -> Unit)? = null,
    trailing: (@Composable (GlassFocusState) -> Unit)? = null,
) {
    val state = remember { GlassFocusState() }
    val pane = LocalSettingsPane.current
    LaunchedEffect(state.isFocused, description) {
        if (state.isFocused) pane?.description = description
    }
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier =
            modifier
                .padding(horizontal = SettingsLayout.GROW.ap)
                .fillMaxWidth()
                .defaultMinSize(minHeight = SettingsLayout.ROW_H.ap)
                .semantics {
                    role = Role.Button
                    contentDescription = listOfNotNull(title, value).joinToString(", ")
                    onClick {
                        onClick()
                        true
                    }
                }.glassPress(state, onClick, onLongClick, enabled)
                .glassFocus(state, GlassMotion.BUTTON_IN_MS + 45, GlassMotion.BUTTON_OUT_MS + 80)
                .focusable(enabled, interactionSource)
                .glassBody(state, GlassStyle.Glass, SettingsLayout.ROW_H / 2f, growPx = SettingsLayout.GROW.toFloat(), plateColor = PlateWhite),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.ap),
            modifier = Modifier.padding(start = 32.ap, end = (if (chevron) 30 else 32).ap),
        ) {
            leading?.invoke(state)
            // As a tvOS table cell: the title takes the room it needs and the value the rest,
            // so a long value ("English (United Kingdom)") shows in full beside a short title
            TitleAndValue(
                title = {
                    BasicText(
                        text = title,
                        style = GlassType.Headline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = {
                            when {
                                !enabled -> GlassColors.LabelTertiary
                                titleColor != null -> lerpColor(titleColor, Color.Black, state.focus)
                                else -> state.contentColor()
                            }
                        },
                    )
                },
                value = {
                    if (value != null) {
                        BasicText(
                            text = value,
                            style = GlassType.Headline.regular,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = { lerpColor(ValueGrey, ValueOnPlate, state.focus) },
                        )
                    }
                },
                modifier = Modifier.weight(1f),
            )
            trailing?.invoke(state)
            if (checked == true) Checkmark(state)
            if (chevron) Chevron(state)
        }
    }
}

/**
 * A row's title at the left and its value at the right. The title keeps its full width unless
 * that would leave the value less than [VALUE_MIN]; the value gets what is left and ends in "…"
 * only when the two can't both fit.
 */
@Composable
private fun TitleAndValue(
    title: @Composable () -> Unit,
    value: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(contents = listOf(title, value), modifier = modifier) { (titles, values), constraints ->
        val width = constraints.maxWidth
        val gap = 18.ap.roundToPx()
        val titleM = titles.first()
        val valueM = values.firstOrNull()
        val valueNeeds = valueM?.maxIntrinsicWidth(constraints.maxHeight) ?: 0
        val valueFloor = if (valueM == null) 0 else min(valueNeeds, VALUE_MIN.ap.roundToPx()) + gap
        val titleW = min(titleM.maxIntrinsicWidth(constraints.maxHeight), max(0, width - valueFloor))
        val t = titleM.measure(Constraints(maxWidth = titleW))
        val v = valueM?.measure(Constraints(maxWidth = max(0, width - t.width - gap)))
        val h = max(t.height, v?.height ?: 0).coerceAtLeast(constraints.minHeight)
        layout(width, h) {
            t.place(0, (h - t.height) / 2)
            v?.place(width - v.width, (h - v.height) / 2)
        }
    }
}

/** The least room a row's value keeps beside a long title. */
private const val VALUE_MIN = 200

/** tvOS's small grey chevron, its right edge about 36 px inside the row. */
@Composable
private fun Chevron(state: GlassFocusState) {
    Canvas(Modifier.size(14.ap, 26.ap)) {
        val w = size.width
        val h = size.height
        val p =
            Path().apply {
                moveTo(w * 0.2f, h * 0.12f)
                lineTo(w * 0.85f, h * 0.5f)
                lineTo(w * 0.2f, h * 0.88f)
            }
        drawPath(
            p,
            lerpColor(Color.White.copy(alpha = 0.45f), ValueOnPlate, state.focus),
            style = Stroke(width = 3.5f * density / 2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** The trailing ✓ of a chosen option. */
@Composable
fun Checkmark(state: GlassFocusState) {
    Canvas(Modifier.size(30.ap, 26.ap)) {
        val w = size.width
        val h = size.height
        val p =
            Path().apply {
                moveTo(w * 0.08f, h * 0.55f)
                lineTo(w * 0.38f, h * 0.86f)
                lineTo(w * 0.92f, h * 0.12f)
            }
        drawPath(
            p,
            state.contentColor(),
            style = Stroke(width = 4.5f * density / 2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * A [GlassFocusState] driven by another control's focus (a slider that takes focus itself), for
 * drawing a Settings plate around it.
 */
@Composable
fun rememberFocusStateFrom(interactionSource: MutableInteractionSource): GlassFocusState {
    val state = remember { GlassFocusState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(interactionSource) {
        var count = 0
        interactionSource.interactions.collect {
            when (it) {
                is FocusInteraction.Focus -> count++
                is FocusInteraction.Unfocus -> count--
            }
            val now = count > 0
            if (now != state.isFocused) {
                state.isFocused = now
                scope.launch {
                    state.focusAnim.animateTo(
                        if (now) 1f else 0f,
                        tween(if (now) GlassMotion.BUTTON_IN_MS + 45 else GlassMotion.BUTTON_OUT_MS + 80, easing = if (now) GlassMotion.EaseIn else GlassMotion.EaseOut),
                    )
                }
            }
        }
    }
    return state
}

/**
 * A list of options as tvOS shows one: its own Settings page (pushed over the current one), the
 * chosen option ticked. Single choice closes on select; [multi] ticks and unticks in place.
 */
@Composable
fun GlassChoicePage(
    title: String,
    count: Int,
    label: @Composable (Int) -> String,
    isSelected: (Int) -> Boolean,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    subtitle: @Composable (Int) -> String? = { null },
    multi: Boolean = false,
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties =
            androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        // The page draws its own way in: no scale or fade of Android's and no dim behind it (it's
        // opaque), set before the window is first shown; it leaves with a short fade.
        com.github.damontecres.wholphin.ui.glass.rememberGlassDialogWindow(
            dim = 0f,
            fill = true,
            exitAnim = com.github.damontecres.wholphin.R.style.GlassDialogWindowAnim,
        )
        GlassSettingsScaffold(title = title) { listModifier ->
            val initial = remember { (0 until count).firstOrNull { isSelected(it) } ?: 0 }
            // Starts a few rows above the chosen option, so the rows it shows are built first.
            val listState = androidx.compose.foundation.lazy.rememberLazyListState((initial - 3).coerceAtLeast(0))
            val first = remember { androidx.compose.ui.focus.FocusRequester() }
            var shown by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                shown = true
                androidx.compose.runtime.withFrameNanos { }
                runCatching { first.requestFocus() }
            }
            val alpha by androidx.compose.animation.core.animateFloatAsState(if (shown) 1f else 0f, tween(300), label = "choiceIn")
            val shift by androidx.compose.animation.core.animateFloatAsState(if (shown) 0f else 60f, tween(400, easing = GlassMotion.EaseInOut), label = "choiceShift")
            androidx.compose.foundation.lazy.LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(SettingsLayout.ROW_GAP.ap),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = SettingsLayout.FIRST_ROW.ap, bottom = 240.ap),
                modifier =
                    listModifier.graphicsLayer {
                        this.alpha = alpha
                        translationX = shift * density / 2f
                        // Rows don't overlap one another, so each fades on its own rather than
                        // through an offscreen copy of the list.
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    },
            ) {
                items(count) { i ->
                    GlassSettingsRow(
                        title = label(i),
                        onClick = { onSelect(i) },
                        checked = isSelected(i),
                        description = subtitle(i),
                        modifier = if (i == initial) Modifier.focusRequester(first) else Modifier,
                    )
                }
            }
        }
    }
}
