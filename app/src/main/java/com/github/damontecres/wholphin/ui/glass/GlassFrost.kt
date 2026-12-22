package com.github.damontecres.wholphin.ui.glass

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import com.github.damontecres.wholphin.ui.findActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

/**
 * The page behind a panel, frosted: tvOS's menus and sidebar are glass you can see the page
 * through, blurred. A live blur costs this TV's GPU a full-screen pass or more every frame, but
 * the page holds still while a panel is open, so it's copied once when the panel opens (small,
 * through PixelCopy), averaged and blurred on the CPU (a few ms, off the main thread), and drawn
 * inside the panel as one small picture stretched to fit.
 */
class Frost(
    val bitmap: Bitmap,
    /** The size of the window it was copied from, in px. */
    val windowW: Int,
    val windowH: Int,
) {
    private val paint =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
    private val matrix = Matrix()

    /**
     * Fills a rounded rect of [size] whose top left sits at [origin] in the window with the
     * frosted page that lies under it, at [alpha].
     */
    fun draw(
        scope: DrawScope,
        origin: Offset,
        size: Size,
        radius: Float,
        alpha: Float = 1f,
    ) {
        if (alpha <= 0f || size.width <= 0f || size.height <= 0f) return
        matrix.setScale(windowW / bitmap.width.toFloat(), windowH / bitmap.height.toFloat())
        matrix.postTranslate(-origin.x, -origin.y)
        paint.shader.setLocalMatrix(matrix)
        paint.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
        scope.drawContext.canvas.nativeCanvas
            .drawRoundRect(0f, 0f, size.width, size.height, radius, radius, paint)
    }
}

/** The frost for panels in this composition (a menu's dialog provides its own). */
val LocalGlassFrost = compositionLocalOf<Frost?> { null }

/**
 * The activity's page, frosted, for a panel in a dialog window over it; null until the copy is
 * ready (a few frames), when [enabled] is false, or over playing video.
 */
@Composable
fun rememberGlassFrost(enabled: Boolean = true): Frost? {
    val activity = LocalContext.current.findActivity()
    var frost by remember { mutableStateOf<Frost?>(null) }
    if (enabled) LaunchedEffect(Unit) { frost = GlassFrost.capture(activity) }
    return frost
}

/** Gives the panels in [content] (a dialog's) the page behind the dialog, frosted. */
@Composable
fun ProvideGlassFrost(
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalGlassFrost provides rememberGlassFrost(enabled), content = content)
}

object GlassFrost {
    /** Copied at a quarter of 1080p, averaged down to 160 × 90, then blurred. */
    private const val COPY_W = 480
    private const val COPY_H = 270
    private const val W = 160
    private const val H = 90

    /** Box blur radius at 160 × 90; three passes come to a Gaussian of about 40 px at 1080p. */
    private const val RADIUS = 3

    /**
     * Copies [activity]'s window and frosts it, or null when the copy isn't possible. [exclude]
     * (window px) is painted over from the rows above and below it first: something of the panel
     * itself that's in the copy, such as the sidebar's pill.
     *
     * Not over video: the player's picture is a separate surface the copy can't see.
     */
    suspend fun capture(
        activity: Activity?,
        exclude: RectF? = null,
    ): Frost? {
        val window = activity?.window ?: return null
        val view = window.decorView
        if (view.width <= 0 || view.height <= 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        if (hasVideo(view)) return null
        val copy = Bitmap.createBitmap(COPY_W, COPY_H, Bitmap.Config.ARGB_8888)
        val ok =
            suspendCancellableCoroutine { cont ->
                try {
                    PixelCopy.request(window, copy, { cont.resume(it == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
                } catch (e: IllegalArgumentException) {
                    Timber.w(e, "GlassFrost: no copy")
                    cont.resume(false)
                }
            }
        if (!ok) {
            copy.recycle()
            return null
        }
        return withContext(Dispatchers.Default) {
            val px = IntArray(COPY_W * COPY_H)
            copy.getPixels(px, 0, COPY_W, 0, 0, COPY_W, COPY_H)
            copy.recycle()
            if (exclude != null) patch(px, exclude, COPY_W / view.width.toFloat(), COPY_H / view.height.toFloat())
            val small = average3(px)
            repeat(3) { blur(small) }
            // 160 × 90 × 4 bytes: uploaded once, then a texture the GPU stretches.
            Frost(Bitmap.createBitmap(small, W, H, Bitmap.Config.ARGB_8888), view.width, view.height)
        }
    }

    /** The page as it was when a panel opened, at full size, and its frost. */
    class PageCopy(
        val frost: Frost,
        /** On the GPU, the window's size; null if it couldn't be put there (the panel then draws the live page). */
        val page: androidx.compose.ui.graphics.ImageBitmap?,
    )

    /**
     * One window-size bitmap for [copyWindow] to copy into, kept for the next copy so a panel that
     * opens again on the same page doesn't need a fresh 8 MB each time. Whoever holds it keeps it
     * only while its page is on screen, so it's let go with the page (it isn't held during
     * playback). Safe to share between copies in flight: one that finds it in use makes its own.
     */
    class WindowBuffer {
        private val spare = AtomicReference<Bitmap?>(null)

        internal fun take(
            w: Int,
            h: Int,
        ): Bitmap {
            val b = spare.getAndSet(null)
            if (b != null && !b.isRecycled && b.width == w && b.height == h) return b
            b?.recycle()
            return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        }

        /** Takes [bitmap] back for the next copy, once nothing reads it any more. */
        fun give(bitmap: Bitmap) {
            if (bitmap.isRecycled) return
            spare.getAndSet(bitmap)?.takeIf { it !== bitmap }?.recycle()
        }
    }

    /**
     * Copies [activity]'s whole window as it is now, or null when the copy isn't possible (over
     * video, or the copy failed). Only the copy: it takes about a frame, so a panel can copy the
     * page first and start moving after, and the readback never lands on one of its animation
     * frames. Hand the result to [process], then back to [buffer] once that's done.
     */
    suspend fun copyWindow(
        activity: Activity?,
        buffer: WindowBuffer? = null,
    ): Bitmap? {
        val window = activity?.window ?: return null
        val view = window.decorView
        val vw = view.width
        val vh = view.height
        if (vw <= 0 || vh <= 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        if (hasVideo(view)) return null
        val full = buffer?.take(vw, vh) ?: Bitmap.createBitmap(vw, vh, Bitmap.Config.ARGB_8888)
        val ok =
            suspendCancellableCoroutine { cont ->
                try {
                    PixelCopy.request(window, full, { cont.resume(it == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
                } catch (e: IllegalArgumentException) {
                    Timber.w(e, "GlassFrost: no copy")
                    cont.resume(false)
                }
            }
        if (!ok) {
            if (buffer != null) buffer.give(full) else full.recycle()
            return null
        }
        return full
    }

    /**
     * Turns a [copyWindow] copy into the page on the GPU and its frost, off the main thread, for a
     * panel that stands in front of a page that holds still while it's open: drawing that one
     * picture in place of the page saves the TV's GPU redrawing every shelf under the panel each
     * frame. [exclude] (window px) is painted out of the frost as in [capture]. [full] isn't kept:
     * it's free again once this returns.
     */
    suspend fun process(
        full: Bitmap,
        exclude: RectF? = null,
    ): PageCopy =
        withContext(Dispatchers.Default) {
            val vw = full.width
            val vh = full.height
            // The window is opaque (black under everything), so the copy is marked opaque too.
            full.setHasAlpha(false)
            val copy = Bitmap.createScaledBitmap(full, COPY_W, COPY_H, true)
            // Side by side with the frost: the panel waits for both before it moves.
            val page = async { full.copy(Bitmap.Config.HARDWARE, false) }
            val px = IntArray(COPY_W * COPY_H)
            copy.getPixels(px, 0, COPY_W, 0, 0, COPY_W, COPY_H)
            copy.recycle()
            if (exclude != null) patch(px, exclude, COPY_W / vw.toFloat(), COPY_H / vh.toFloat())
            val small = average3(px)
            repeat(3) { blur(small) }
            PageCopy(
                Frost(Bitmap.createBitmap(small, W, H, Bitmap.Config.ARGB_8888), vw, vh),
                page.await()?.asImageBitmap(),
            )
        }

    private fun hasVideo(v: View): Boolean {
        if (!v.isShown) return false
        if (v is SurfaceView) return true
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) if (hasVideo(v.getChildAt(i))) return true
        }
        return false
    }

    /** Fills [r] (window px, scaled by [sx], [sy] to the copy) column by column, top to bottom. */
    private fun patch(
        px: IntArray,
        r: RectF,
        sx: Float,
        sy: Float,
    ) {
        val l = (r.left * sx).toInt().coerceIn(0, COPY_W - 1)
        val rt = (r.right * sx + 1).toInt().coerceIn(0, COPY_W - 1)
        val t = (r.top * sy).toInt().coerceIn(0, COPY_H - 1)
        val b = (r.bottom * sy + 1).toInt().coerceIn(0, COPY_H - 1)
        val above = t - 1
        val below = b + 1
        if (above < 0 && below >= COPY_H) return
        for (x in l..rt) {
            val ca = if (above >= 0) px[above * COPY_W + x] else px[below * COPY_W + x]
            val cb = if (below < COPY_H) px[below * COPY_W + x] else ca
            for (y in t..b) {
                val f = (y - above).toFloat() / (below - above)
                px[y * COPY_W + x] = mix(ca, cb, f)
            }
        }
    }

    private fun mix(
        a: Int,
        b: Int,
        f: Float,
    ): Int {
        fun ch(s: Int) = (((a shr s) and 0xFF) * (1f - f) + ((b shr s) and 0xFF) * f).toInt() shl s
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }

    /** 480 × 270 to 160 × 90, each pixel the mean of its 3 × 3 (opaque: the window is). */
    private fun average3(src: IntArray): IntArray {
        val dst = IntArray(W * H)
        for (y in 0 until H) {
            for (x in 0 until W) {
                var r = 0
                var g = 0
                var b = 0
                for (dy in 0 until 3) {
                    val row = (y * 3 + dy) * COPY_W + x * 3
                    for (dx in 0 until 3) {
                        val c = src[row + dx]
                        r += (c shr 16) and 0xFF
                        g += (c shr 8) and 0xFF
                        b += c and 0xFF
                    }
                }
                dst[y * W + x] = (0xFF shl 24) or ((r / 9) shl 16) or ((g / 9) shl 8) or (b / 9)
            }
        }
        return dst
    }

    /** One horizontal and one vertical box-blur pass, in place, edges clamped. */
    private fun blur(p: IntArray) {
        val tmp = IntArray(p.size)
        pass(p, tmp, W, H, 1, W)
        pass(tmp, p, H, W, W, 1)
    }

    /** Blurs [n] lines of [len] pixels: [step] apart along a line, [lineStep] between lines. */
    private fun pass(
        src: IntArray,
        dst: IntArray,
        len: Int,
        n: Int,
        step: Int,
        lineStep: Int,
    ) {
        val span = 2 * RADIUS + 1
        for (line in 0 until n) {
            val base = line * lineStep
            var r = 0
            var g = 0
            var b = 0
            for (k in -RADIUS..RADIUS) {
                val c = src[base + k.coerceIn(0, len - 1) * step]
                r += (c shr 16) and 0xFF
                g += (c shr 8) and 0xFF
                b += c and 0xFF
            }
            for (i in 0 until len) {
                dst[base + i * step] = (0xFF shl 24) or ((r / span) shl 16) or ((g / span) shl 8) or (b / span)
                val out = src[base + (i - RADIUS).coerceIn(0, len - 1) * step]
                val inn = src[base + (i + RADIUS + 1).coerceIn(0, len - 1) * step]
                r += ((inn shr 16) and 0xFF) - ((out shr 16) and 0xFF)
                g += ((inn shr 8) and 0xFF) - ((out shr 8) and 0xFF)
                b += (inn and 0xFF) - (out and 0xFF)
            }
        }
    }
}
