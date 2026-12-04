package com.github.damontecres.wholphin.ui.glass

import android.content.Context
import android.graphics.Canvas
import android.graphics.drawable.AnimatedVectorDrawable
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.View
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.github.damontecres.wholphin.R
import kotlin.math.min

/**
 * tvOS's large activity indicator: eight capsule spokes that stay still while a bright head glides
 * round once a second, the spokes behind it fading (res/drawable/glass_spinner.xml).
 *
 * It's an AnimatedVectorDrawable, which Android animates on its render thread, so it keeps turning
 * smoothly while the app is busy (starting a film is when it's seen most, and when the main thread
 * stalls). Every spinner takes its place in the turn from the clock, so when one loading screen hands
 * over to the next the head carries on instead of jumping back to the top. [sizePx] null takes the
 * size from [modifier].
 */
@Composable
fun GlassSpinner(
    modifier: Modifier = Modifier,
    sizePx: Int? = 64,
    color: Color = Color.White,
) {
    AndroidView(
        factory = { SpinnerView(it) },
        update = { it.setColor(color) },
        modifier = if (sizePx != null) modifier.size(sizePx.ap) else modifier,
    )
}

private class SpinnerView(
    context: Context,
) : View(context) {
    private val spinner =
        (context.getDrawable(R.drawable.glass_spinner) as AnimatedVectorDrawable).mutate().also {
            it.callback = this
        } as AnimatedVectorDrawable
    private var argb = Color.White.toArgb()

    fun setColor(color: Color) {
        val c = color.copy(alpha = 1f).toArgb()
        alpha = color.alpha
        if (c != argb) {
            argb = c
            if (color.copy(alpha = 1f) == Color.White) spinner.setTintList(null) else spinner.setTint(c)
        }
    }

    override fun verifyDrawable(who: Drawable): Boolean = who === spinner || super.verifyDrawable(who)

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) {
        val s = min(w, h)
        val l = (w - s) / 2
        val t = (h - s) / 2
        spinner.setBounds(l, t, l + s, t + s)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // Start where the clock says the head is, to the nearest spoke (an eighth of a second)
        rotation = ((SystemClock.uptimeMillis() % TURN_MS) * SPOKES / TURN_MS) * (360f / SPOKES)
        spinner.start()
    }

    override fun onDetachedFromWindow() {
        spinner.stop()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        spinner.draw(canvas)
    }

    companion object {
        private const val SPOKES = 8
        private const val TURN_MS = 1000L
    }
}
