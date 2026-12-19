package com.github.damontecres.wholphin.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.launch

/** One block of a sheet's details: a label over its lines (Apple's Information style). */
data class SheetGroup(
    val heading: String,
    val lines: List<String>,
)

/** A titled run of [SheetGroup]s ("Information", "Languages", "File"). */
data class SheetSection(
    val title: String,
    val groups: List<SheetGroup>,
)

private const val SHEET_W = 1280
private const val SHEET_COLUMNS = 3
private const val SHEET_COLUMN_GAP = 60
private const val SHEET_OPEN_MS = 300

/** Deep enough that the page behind can't be read through it (there's no blur to hide it). */
private const val SCRIM = 0.95f

/** Over the frosted page the black can be lighter: the blur already hides the page's detail. */
private const val SCRIM_FROSTED = 0.78f

/** The text fades out over this much at the top (once scrolled) and the bottom. */
private const val SHEET_FADE = 140
private const val SHEET_CLOSE_MS = 200

/** How far one press of Up or Down moves the text. */
private const val SHEET_STEP = 300

/**
 * The Apple TV app's full description: the page dims to near black, the title sits centred at
 * the top and the whole text runs below it in one column; Up and Down scroll it, Back or Select
 * closes it. Glassfin adds the file's details underneath in Apple's label-over-value blocks.
 * No live blur (costly on TV GPUs), just a deep scrim.
 */
@Composable
fun GlassInfoSheet(
    title: String,
    onDismissRequest: () -> Unit,
    subtitle: String? = null,
    body: String? = null,
    sections: List<SheetSection> = emptyList(),
) {
    val open = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                open.animateTo(0f, tween(SHEET_CLOSE_MS, easing = GlassMotion.EaseIn))
                onDismissRequest()
            }
        }
    }
    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // The sheet animates itself both ways: no animation or dim of Android's, set before the
        // window is first shown.
        rememberGlassDialogWindow(dim = 0f, fill = true)
        LaunchedEffect(Unit) { open.animateTo(1f, tween(SHEET_OPEN_MS, easing = GlassMotion.EaseOut)) }
        val frost = rememberGlassFrost()
        val frostIn by androidx.compose.animation.core.animateFloatAsState(
            if (frost != null) 1f else 0f,
            tween(220),
            label = "frost",
        )
        val scroll = rememberScrollState()
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.tryRequestFocus() }
        val step = with(LocalDensity.current) { SHEET_STEP.ap.toPx() }
        // Only a press that began here closes it: the release of the Select that opened the
        // sheet arrives here too.
        var selectDown by remember { mutableStateOf(false) }
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val f = if (frost == null || GlassDebug.skip("frost")) 0f else frostIn
                        drawSheetBackground(frost, f, open.value, Offset.Zero)
                    }
                    .focusRequester(focus)
                    .focusable()
                    .onPreviewKeyEvent { e ->
                        val select = e.key == Key.DirectionCenter || e.key == Key.Enter
                        if (e.type != KeyEventType.KeyDown) {
                            // Select closes on release, as tvOS's text sheet does.
                            if (e.type == KeyEventType.KeyUp && select && selectDown) {
                                close()
                                return@onPreviewKeyEvent true
                            }
                            return@onPreviewKeyEvent false
                        }
                        if (select) selectDown = true
                        when (e.key) {
                            Key.DirectionDown -> {
                                scope.launch { scroll.animateScrollBy(step, tween(250, easing = GlassMotion.EaseOut)) }
                                true
                            }

                            Key.DirectionUp -> {
                                scope.launch { scroll.animateScrollBy(-step, tween(250, easing = GlassMotion.EaseOut)) }
                                true
                            }

                            Key.DirectionCenter, Key.Enter, Key.DirectionLeft, Key.DirectionRight -> true

                            else -> false
                        }
                    },
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = open.value
                            translationY = (1f - open.value) * 40f * density / 2f
                            // Lines of text don't overlap, so each can fade on its own
                            // rather than through a full-screen offscreen copy.
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }.verticalScroll(scroll, enabled = false)
                        .padding(top = 120.ap, bottom = 160.ap),
            ) {
                Column(modifier = Modifier.width(SHEET_W.ap)) {
                    BasicText(
                        text = title,
                        style = GlassType.Title2.bold.copy(textAlign = TextAlign.Center),
                        color = { GlassColors.Label },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!subtitle.isNullOrBlank()) {
                        BasicText(
                            text = subtitle,
                            style = GlassType.Caption1.semibold.copy(textAlign = TextAlign.Center),
                            color = { GlassColors.LabelSecondary },
                            modifier = Modifier.fillMaxWidth().padding(top = 12.ap),
                        )
                    }
                    if (!body.isNullOrBlank()) {
                        BasicText(
                            text = body,
                            style = GlassType.Callout.regular.copy(lineHeight = 44.asp),
                            color = { Color.White.copy(alpha = 0.85f) },
                            modifier = Modifier.fillMaxWidth().padding(top = 48.ap),
                        )
                    }
                    sections.filter { it.groups.isNotEmpty() }.forEach { section ->
                        Spacer(Modifier.height(72.ap))
                        BasicText(
                            text = section.title,
                            style = GlassType.Headline.bold,
                            color = { GlassColors.Label },
                        )
                        Spacer(Modifier.height(24.ap))
                        Column(verticalArrangement = Arrangement.spacedBy(32.ap)) {
                            section.groups.chunked(SHEET_COLUMNS).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(SHEET_COLUMN_GAP.ap)) {
                                    row.forEach { group ->
                                        SheetBlock(group, Modifier.weight(1f))
                                    }
                                    repeat(SHEET_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
            }
            // Text slides under a fade at the edges rather than being cut off, as tvOS's does.
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(SHEET_FADE.ap)
                        .sheetEdgeFade(frost, { frostIn }, { open.value }, top = true) {
                            (scroll.value / size.height).coerceIn(0f, 1f)
                        },
            )
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(SHEET_FADE.ap)
                        .sheetEdgeFade(frost, { frostIn }, { open.value }, top = false) { 1f },
            )
        }
    }
}

/** The sheet's background: the frosted page ([f] of it, 0 for none) under its black scrim. */
private fun DrawScope.drawSheetBackground(
    frost: Frost?,
    f: Float,
    open: Float,
    origin: Offset,
) {
    if (f > 0f) frost?.draw(this, origin, size, 0f, f * open)
    drawRect(Color.Black.copy(alpha = (SCRIM + (SCRIM_FROSTED - SCRIM) * f) * open))
}

/**
 * One of the sheet's edge fades, at the [top] or bottom, [strength] (0 to 1) of the way in. Over
 * the frosted page it paints the sheet's own background again (frost and scrim) and fades that
 * out toward the text, on a small layer of its own, so the text fades into the sheet rather than
 * into black bands. With no frost the background is near black, and a black fade matches it.
 */
private fun Modifier.sheetEdgeFade(
    frost: Frost?,
    frostIn: () -> Float,
    open: () -> Float,
    top: Boolean,
    strength: DrawScope.() -> Float,
): Modifier =
    composed {
        var at by remember { mutableStateOf(Offset.Zero) }
        this
            .then(
                if (frost != null) {
                    Modifier
                        .onGloballyPositioned { at = it.positionInWindow() }
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                } else {
                    Modifier
                },
            ).drawBehind {
                val f = if (frost == null || GlassDebug.skip("frost")) 0f else frostIn()
                val edge = strength()
                fun fade(color: Color) =
                    Brush.verticalGradient(if (top) listOf(color, Color.Transparent) else listOf(Color.Transparent, color))
                if (f > 0f) {
                    drawSheetBackground(frost, f, open(), at)
                    drawRect(fade(Color.White.copy(alpha = edge)), blendMode = BlendMode.DstIn)
                } else {
                    drawRect(fade(Color.Black.copy(alpha = edge * open())))
                }
            }
    }

@Composable
private fun SheetBlock(
    group: SheetGroup,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        BasicText(
            text = group.heading,
            style = GlassType.Caption1.semibold,
            color = { GlassColors.Label },
            maxLines = 1,
        )
        group.lines.forEach { line ->
            BasicText(
                text = line,
                style = GlassType.Caption1,
                color = { GlassColors.LabelSecondary },
                modifier = Modifier.padding(top = 4.ap),
            )
        }
    }
}
