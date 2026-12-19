package com.github.damontecres.wholphin.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import com.github.damontecres.wholphin.ui.glass.GlassMenuDialog
import com.github.damontecres.wholphin.ui.glass.PressAnchor
import com.github.damontecres.wholphin.ui.glass.ap
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * A Glass menu for a button in a page's header (Sort, Filter): its own window with the page
 * frosted behind it and no dimming, hanging 24 px under the button that opened it with their left
 * edges level, and growing out of the button. Kept 60 px inside the screen; centred when the
 * button's place isn't known.
 */
@Composable
internal fun HeaderMenu(
    onDismissRequest: () -> Unit,
    content: @Composable (originOf: () -> TransformOrigin) -> Unit,
) {
    val anchor = remember { PressAnchor.take() }
    GlassMenuDialog(onDismissRequest = onDismissRequest, alignment = Alignment.TopStart) {
        if (anchor == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content { TransformOrigin.Center } }
            return@GlassMenuDialog
        }
        val origin = remember { arrayOf(TransformOrigin(0f, 0f)) }
        Layout(content = { content { origin[0] } }, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
            val menu = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val margin = 60.ap.roundToPx()
            val x = anchor.left.roundToInt().coerceIn(margin, max(margin, w - margin - menu.width))
            val y = (anchor.bottom + 24.ap.toPx()).roundToInt().coerceIn(margin, max(margin, h - margin - menu.height))
            origin[0] = TransformOrigin(((anchor.center.x - x) / menu.width).coerceIn(0f, 1f), 0f)
            layout(w, h) { menu.place(x, y) }
        }
    }
}
