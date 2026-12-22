package com.github.damontecres.wholphin.ui.glass

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import coil3.size.Size
import coil3.transform.Transformation
import kotlin.math.max
import kotlin.math.roundToInt

/** For [GlassImage]: the picture's foot blurred, for tiles with a [TileFooter]. */
val FootBlurred: List<Transformation> = listOf(FootBlur)

/**
 * Apple's soft foot on Continue Watching tiles: the picture blurs away over its bottom third, so
 * the line written there reads on any art. Baked into the picture once as it's decoded, off the
 * main thread, so a tile still costs the TV's GPU a single plain draw.
 */
private object FootBlur : Transformation() {
    override val cacheKey = "glass-foot-blur-1"

    override suspend fun transform(
        input: Bitmap,
        size: Size,
    ): Bitmap {
        val w = input.width
        val h = input.height
        if (w < SHRINK * 4 || h < SHRINK * 8) return input
        val out = createBitmap(w, h)
        val canvas = Canvas(out)
        canvas.drawBitmap(input, 0f, 0f, null)
        // The foot, with some of the picture above it so the blur doesn't start from a hard edge.
        val top = (h * FROM).roundToInt()
        val above = SHRINK * RADIUS * 2
        val from = max(0, top - above)
        val foot = Bitmap.createBitmap(input, 0, from, w, h - from)
        val small = foot.scale(max(1, w / SHRINK), max(1, foot.height / SHRINK))
        val soft = blurred(small)
        val area = RectF(0f, top.toFloat(), w.toFloat(), h.toFloat())
        val layer = canvas.saveLayer(area, null)
        val under = RectF(0f, from.toFloat(), w.toFloat(), h.toFloat())
        canvas.drawBitmap(soft, Rect(0, 0, soft.width, soft.height), under, Paint(Paint.FILTER_BITMAP_FLAG))
        // Comes in gradually: sharp at the top of the foot, all blur by the line of text.
        val fade =
            Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                val end = area.top + area.height() * 0.5f
                shader = LinearGradient(0f, area.top, 0f, end, Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP)
            }
        canvas.drawRect(area, fade)
        canvas.restoreToCount(layer)
        soft.recycle()
        small.recycle()
        // [foot] is [input] itself when it covers the whole picture.
        if (foot !== input) foot.recycle()
        return onGpu(out)
    }

    /**
     * The picture as a hardware bitmap, as Coil decodes the untouched ones: it goes to the GPU here
     * and not in the frame that first draws it, which would drop that frame mid-scroll.
     */
    private fun onGpu(b: Bitmap): Bitmap {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return b
        val hw = b.copy(Bitmap.Config.HARDWARE, false) ?: return b
        b.recycle()
        return hw
    }

    /** A box blur, three times over (close to a Gaussian), of an already shrunken picture. */
    private fun blurred(b: Bitmap): Bitmap {
        val w = b.width
        val h = b.height
        val p = IntArray(w * h)
        b.getPixels(p, 0, w, 0, 0, w, h)
        val t = IntArray(p.size)
        repeat(3) {
            boxBlur(p, t, w, h, 1, w)
            boxBlur(t, p, h, w, w, 1)
        }
        return Bitmap.createBitmap(p, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Averages each of [n] lines of [len] pixels, [step] apart along a line, [lineStep] between. */
    private fun boxBlur(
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
            for (i in 0 until len) {
                var r = 0
                var g = 0
                var b = 0
                for (k in i - RADIUS..i + RADIUS) {
                    val c = src[base + k.coerceIn(0, len - 1) * step]
                    r += (c shr 16) and 0xFF
                    g += (c shr 8) and 0xFF
                    b += c and 0xFF
                }
                dst[base + i * step] = (0xFF shl 24) or ((r / span) shl 16) or ((g / span) shl 8) or (b / span)
            }
        }
    }

    /** Where the foot starts, down the picture. */
    private const val FROM = 0.66f
    private const val SHRINK = 4
    private const val RADIUS = 2
}
