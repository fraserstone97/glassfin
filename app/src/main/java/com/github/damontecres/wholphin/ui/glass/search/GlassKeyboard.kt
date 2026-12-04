package com.github.damontecres.wholphin.ui.glass.search

import android.view.KeyEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.github.damontecres.wholphin.ui.glass.GlassMotion
import com.github.damontecres.wholphin.ui.glass.GlassSounds
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.asp
import com.github.damontecres.wholphin.ui.glass.isSelectKey
import kotlinx.coroutines.launch

/*
 * The Apple TV app's keyboard for a remote with arrow keys (and Glass Home's KeyGrid): six
 * columns, "abc" / "123" tabs over a to z in order, then Space, Delete and Clear. The focused key
 * is a white platter with a soft shadow that glides from key to key (75 ms); it fades out when the
 * keyboard loses focus (150 ms) and back when it returns (75 ms). Sizes in Apple px.
 */

private const val COLS = 6
private const val ROWS = 7
private const val PITCH = 72
private const val KEY = 64

/** How far the platter grows past its key, each side. */
private const val GROW = 6

/** The keys' corners; the platter's are Apple's 20 px. */
private const val RADIUS = 14

/** Room around the keys for the platter and its shadow. */
const val KEYBOARD_PAD = 28
private const val PAD_BOTTOM = 52

/** The keyboard's width, padding included (keys start [KEYBOARD_PAD] in). */
const val KEYBOARD_W = 2 * KEYBOARD_PAD + COLS * PITCH - (PITCH - KEY)
private const val KEYBOARD_H = KEYBOARD_PAD + ROWS * PITCH - (PITCH - KEY) + PAD_BOTTOM

private val ABC = listOf("abcdef", "ghijkl", "mnopqr", "stuvwx", "yz")
private val NUM = listOf("123456", "7890.,", "'&-:!?")
private val DARK = Color(0xFF111114)

@Stable
class GlassKeyboardState {
    var row by mutableIntStateOf(1)
    var place by mutableIntStateOf(0)
    var digits by mutableStateOf(false)

    /** The column Up and Down aim for, kept across short rows. */
    var want = 0f
    var oldRow = -1
    var oldPlace = 0
}

/**
 * The keyboard. [onType] gets letters and digits, [onSpace], [onDelete] and [onClear] the bottom
 * row; [onRightEdge] is Right from a row's last key (the results beside it) and [onUpEdge] Up from
 * the tabs. Both return whether they took focus.
 */
@Composable
fun GlassKeyboard(
    onType: (Char) -> Unit,
    onSpace: () -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit,
    onRightEdge: (row: Int) -> Boolean,
    modifier: Modifier = Modifier,
    onUpEdge: () -> Boolean = { false },
    focusRequester: FocusRequester = remember { FocusRequester() },
    state: GlassKeyboardState = remember { GlassKeyboardState() },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val u = density / 2f
    val measurer = rememberTextMeasurer(64)

    val left = remember { Animatable(0f) }
    val top = remember { Animatable(0f) }
    val width = remember { Animatable(KEY.toFloat()) }
    val move = remember { Animatable(1f) }
    val shown = remember { Animatable(0f) }
    val press = remember { Animatable(0f) }
    var focused by remember { mutableStateOf(false) }
    var initialised by remember { mutableStateOf(false) }

    fun letters(r: Int): String {
        val set = if (state.digits) NUM else ABC
        return if (r - 1 in set.indices) set[r - 1] else ""
    }

    fun keys(r: Int): Int =
        when (r) {
            0 -> 2
            ROWS - 1 -> 3
            else -> letters(r).length
        }

    fun span(r: Int): Int =
        when (r) {
            0 -> 3
            ROWS - 1 -> 2
            else -> 1
        }

    fun box(
        r: Int,
        i: Int,
    ): Rect {
        val l = KEYBOARD_PAD + i * span(r) * PITCH.toFloat()
        val t = KEYBOARD_PAD + r * PITCH.toFloat()
        return Rect(l, t, l + span(r) * PITCH - (PITCH - KEY), t + KEY)
    }

    fun centre(
        r: Int,
        i: Int,
    ): Float = i * span(r) + span(r) / 2f - 0.5f

    fun nearest(
        r: Int,
        col: Float,
    ): Int {
        var best = 0
        for (i in 1 until keys(r)) if (kotlin.math.abs(centre(r, i) - col) < kotlin.math.abs(centre(r, best) - col)) best = i
        return best
    }

    if (!initialised) {
        initialised = true
        val b = box(state.row, state.place)
        scope.launch {
            left.snapTo(b.left)
            top.snapTo(b.top)
            width.snapTo(b.width)
        }
        state.want = centre(state.row, state.place)
    }

    fun go(
        r: Int,
        i: Int,
        across: Boolean,
    ) {
        state.oldRow = state.row
        state.oldPlace = state.place
        state.row = r
        state.place = i
        if (across) state.want = centre(r, i)
        val b = box(r, i)
        val spec = tween<Float>(75, easing = GlassMotion.EaseOut)
        scope.launch { left.animateTo(b.left, spec) }
        scope.launch { top.animateTo(b.top, spec) }
        scope.launch { width.animateTo(b.width, spec) }
        scope.launch {
            move.snapTo(0f)
            move.animateTo(1f, spec)
        }
        GlassSounds.move(context, (b.center.x + 80f) / 1920f)
    }

    fun type() {
        when (state.row) {
            0 -> {
                state.digits = state.place == 1
            }

            ROWS - 1 -> {
                when (state.place) {
                    0 -> onSpace()
                    1 -> onDelete()
                    else -> onClear()
                }
            }

            else -> {
                onType(letters(state.row)[state.place])
            }
        }
    }

    // Glyphs, measured once.
    val letterStyle = remember(density) { GlassType.Body.copy(fontSize = 45.asp, fontWeight = FontWeight.Normal) }
    val tabStyle = remember(density) { GlassType.Body.copy(fontSize = 29.asp, fontWeight = FontWeight.SemiBold) }
    val wordStyle = remember(density) { GlassType.Body.copy(fontSize = 25.asp, fontWeight = FontWeight.Medium) }
    val glyphs =
        remember(state.digits, density) {
            val map = HashMap<String, TextLayoutResult>()
            for (r in 1 until ROWS - 1) for (c in letters(r)) map[c.toString()] = measurer.measure(c.toString(), letterStyle)
            map["abc"] = measurer.measure("abc", tabStyle)
            map["123"] = measurer.measure("123", tabStyle)
            map["Space"] = measurer.measure("Space", wordStyle)
            map["Clear"] = measurer.measure("Clear", wordStyle)
            map
        }

    Canvas(
        modifier =
            modifier
                .size(KEYBOARD_W.ap, KEYBOARD_H.ap)
                .semantics { contentDescription = "Keyboard" }
                .focusRequester(focusRequester)
                .onFocusChanged {
                    if (it.isFocused != focused) {
                        focused = it.isFocused
                        scope.launch {
                            shown.animateTo(
                                if (focused) 1f else 0f,
                                if (focused) tween(75, easing = GlassMotion.EaseIn) else tween(150, easing = GlassMotion.EaseOut),
                            )
                        }
                    }
                }.onKeyEvent { ev ->
                    val code = ev.key.nativeKeyCode
                    if (ev.type == KeyEventType.KeyUp) {
                        if (isSelectKey(code)) {
                            scope.launch { press.animateTo(0f, tween(80, easing = GlassMotion.EaseIn)) }
                            return@onKeyEvent true
                        }
                        return@onKeyEvent false
                    }
                    if (ev.type != KeyEventType.KeyDown) return@onKeyEvent false
                    val repeat = ev.nativeKeyEvent.repeatCount
                    when (code) {
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            if (state.place > 0) go(state.row, state.place - 1, true)
                            true
                        }

                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            if (state.place + 1 < keys(state.row)) {
                                go(state.row, state.place + 1, true)
                                true
                            } else {
                                onRightEdge(state.row)
                                true
                            }
                        }

                        KeyEvent.KEYCODE_DPAD_UP -> {
                            var r = state.row - 1
                            while (r >= 0 && keys(r) == 0) r--
                            if (r < 0) {
                                onUpEdge()
                            } else {
                                go(r, nearest(r, state.want), false)
                            }
                            true
                        }

                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            var r = state.row + 1
                            while (r < ROWS && keys(r) == 0) r++
                            if (r < ROWS) go(r, nearest(r, state.want), false)
                            true
                        }

                        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            if (repeat == 0) {
                                scope.launch { press.animateTo(1f, tween(80, easing = GlassMotion.EaseOut)) }
                                GlassSounds.select(context)
                                type()
                            } else if (state.row == ROWS - 1 && state.place == 1) {
                                onDelete() // Delete repeats while held
                            }
                            true
                        }

                        KeyEvent.KEYCODE_DEL -> {
                            onDelete()
                            true
                        }

                        KeyEvent.KEYCODE_SPACE -> {
                            onSpace()
                            true
                        }

                        else -> {
                            val ch = ev.nativeKeyEvent.unicodeChar
                            if (ch > 0 && Character.isLetterOrDigit(ch)) {
                                onType(Character.toLowerCase(ch.toChar()))
                                true
                            } else {
                                false
                            }
                        }
                    }
                }.focusable(),
    ) {
        fun r(b: Rect) = Rect(b.left * u, b.top * u, b.right * u, b.bottom * u)

        fun lit(
            r: Int,
            i: Int,
        ): Float =
            when {
                r == state.row && i == state.place -> shown.value * move.value
                r == state.oldRow && i == state.oldPlace -> shown.value * (1f - move.value)
                else -> 0f
            }

        fun glyph(
            text: String,
            row: Int,
            i: Int,
            colour: Color,
        ) {
            val t = glyphs[text] ?: return
            val b = r(box(row, i))
            drawText(
                t,
                color = lerp(colour, DARK, lit(row, i)),
                topLeft = Offset(b.center.x - t.size.width / 2f, b.center.y - t.size.height / 2f),
            )
        }

        // The chosen set's tab, and Space, Delete and Clear, are grey caps.
        val keyR = CornerRadius(RADIUS * u)
        r(box(0, if (state.digits) 1 else 0)).let { drawRoundRect(Color.White.copy(alpha = 0.15f), it.topLeft, it.size, keyR) }
        for (i in 0 until 3) r(box(ROWS - 1, i)).let { drawRoundRect(Color.White.copy(alpha = 0.10f), it.topLeft, it.size, keyR) }

        // The platter, under the glyphs.
        val s = shown.value
        if (s > 0f) {
            val g = GROW * (1f - 0.5f * press.value)
            val plate = Rect(left.value - g, top.value - g, left.value + width.value + g, top.value + KEY + g)
            platterShadow(r(plate), (RADIUS + g) * u, u, s)
            drawRoundRect(Color.White.copy(alpha = s), Offset(plate.left * u, plate.top * u), Size(plate.width * u, plate.height * u), CornerRadius((RADIUS + g) * u))
        }

        for (row in 1 until ROWS - 1) {
            val l = letters(row)
            for (i in l.indices) glyph(l[i].toString(), row, i, Color.White.copy(alpha = 0.65f))
        }
        glyph("abc", 0, 0, if (state.digits) Color.White.copy(alpha = 0.5f) else Color.White)
        glyph("123", 0, 1, if (state.digits) Color.White else Color.White.copy(alpha = 0.5f))
        glyph("Space", ROWS - 1, 0, Color.White.copy(alpha = 0.85f))
        glyph("Clear", ROWS - 1, 2, Color.White.copy(alpha = 0.85f))
        deleteKey(r(box(ROWS - 1, 1)), u, lerp(Color.White.copy(alpha = 0.85f), DARK, lit(ROWS - 1, 1)))
    }
}

/** Apple's soft platter shadow (about 20 px down, blurred 25, black at 30 %), as stacked fills. */
private fun DrawScope.platterShadow(
    plate: Rect,
    radius: Float,
    u: Float,
    alpha: Float,
) {
    val steps = 6
    for (k in steps downTo 1) {
        val spread = k * 4f * u
        val a = 0.05f * alpha * (1f - (k - 1f) / steps)
        drawRoundRect(
            Color.Black.copy(alpha = a),
            Offset(plate.left - spread / 2f, plate.top + 10f * u - spread / 4f),
            Size(plate.width + spread, plate.height + spread),
            CornerRadius(radius + spread / 2f),
        )
    }
}

/** ⌫ as Apple draws it: a tag pointing left, every corner rounded, a cross in its square part. */
private fun DrawScope.deleteKey(
    cell: Rect,
    u: Float,
    colour: Color,
) {
    val h = 26f * u
    val w = 38f * u
    val l = cell.center.x - w / 2
    val t = cell.center.y - h / 2
    val tip = h * 0.62f
    val path =
        Path().apply {
            moveTo(l, t + h / 2)
            lineTo(l + tip, t)
            lineTo(l + w, t)
            lineTo(l + w, t + h)
            lineTo(l + tip, t + h)
            close()
        }
    val stroke = Stroke(width = 3f * u, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = androidx.compose.ui.graphics.PathEffect.cornerPathEffect(4.8f * u))
    drawPath(path, colour, style = stroke)
    val x = l + tip + (w - tip) / 2f - 1.2f * u
    val y = t + h / 2f
    val d = h * 0.19f
    drawLine(colour, Offset(x - d, y - d), Offset(x + d, y + d), 3f * u, StrokeCap.Round)
    drawLine(colour, Offset(x - d, y + d), Offset(x + d, y - d), 3f * u, StrokeCap.Round)
}
