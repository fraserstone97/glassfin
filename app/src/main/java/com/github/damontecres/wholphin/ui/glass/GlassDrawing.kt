package com.github.damontecres.wholphin.ui.glass

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Soft shadows drawn from cached bitmaps instead of RenderNode elevation, which TV Mali GPUs
 * handle badly. Each (size, radius, blur) is rendered once in
 * software at half resolution, turned into a hardware bitmap and reused by every tile of that size.
 * Sizes are rounded up to [SHADOW_BUCKET_PX] steps and the shadow is stretched to the size drawn,
 * so a new button label width reuses a shadow instead of blurring a new one.
 */
object ShadowCache {
    private data class Key(
        val w: Int,
        val h: Int,
        val r: Int,
        val blur: Int,
    )

    class Shadow(
        val image: ImageBitmap,
        /** Space around the shape on each side, in px at full size. */
        val margin: Int,
    )

    private val cache = LruCache<Key, Shadow>(48)

    /** All values in real px. */
    fun get(
        w: Int,
        h: Int,
        radius: Float,
        blur: Float,
    ): Shadow {
        val bw = shadowBucket(w)
        val bh = shadowBucket(h)
        // A circle or capsule stays one at the rounded-up size, so its ends stay round once the
        // shadow is stretched back to the real size.
        val r = if (2f * radius >= min(w, h) - 1f) min(bw, bh) / 2f else radius
        return render(bw, bh, r, blur)
    }

    private fun render(
        w: Int,
        h: Int,
        radius: Float,
        blur: Float,
    ): Shadow {
        val key = Key(w, h, radius.roundToInt(), blur.roundToInt())
        cache.get(key)?.let { return it }
        // A CSS-style blur b has sigma b/2; the shadow fades out by about 3 sigma.
        val margin = ceil(blur * 1.6f).toInt().coerceAtLeast(2)
        val scale = 0.5f
        val bw = max(4, ((w + 2 * margin) * scale).roundToInt())
        val bh = max(4, ((h + 2 * margin) * scale).roundToInt())
        val bitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ALPHA_8)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = android.graphics.Color.BLACK
        val sigma = blur * scale / 2f
        // Android maps radius r to sigma 0.57735 r + 0.5.
        val androidRadius = ((sigma - 0.5f) / 0.57735f).coerceAtLeast(0.5f)
        paint.maskFilter = BlurMaskFilter(androidRadius, BlurMaskFilter.Blur.NORMAL)
        val m = margin * scale
        canvas.drawRoundRect(RectF(m, m, m + w * scale, m + h * scale), radius * scale, radius * scale, paint)
        val finalBitmap =
            if (Build.VERSION.SDK_INT >= 26) {
                bitmap.copy(Bitmap.Config.HARDWARE, false)?.also { bitmap.recycle() } ?: bitmap
            } else {
                bitmap
            }
        return Shadow(finalBitmap.asImageBitmap(), margin).also { cache.put(key, it) }
    }
}

/** Shadow sizes are cached in steps of this many px. */
const val SHADOW_BUCKET_PX = 16

/** [px] rounded up to the next [SHADOW_BUCKET_PX] step (1 and 16 give 16, 17 gives 32). */
fun shadowBucket(px: Int): Int = if (px <= 0) 0 else (px + SHADOW_BUCKET_PX - 1) / SHADOW_BUCKET_PX * SHADOW_BUCKET_PX

/** Shadows are ALPHA_8 bitmaps drawn black: one filter shared by every draw. */
private val ShadowTint = androidx.compose.ui.graphics.ColorFilter.tint(Color.Black)

/**
 * Draws a cached soft shadow for a shape of [size] (this DrawScope's size by default), offset by
 * [dy] px, at [alpha]. Black only: the ALPHA_8 bitmap is drawn with a black tint.
 */
fun DrawScope.drawSoftShadow(
    radius: Float,
    blur: Float,
    dy: Float,
    alpha: Float,
    size: Size = this.size,
    topLeft: Offset = Offset.Zero,
    /**
     * For a shape whose size animates: the shadow is made once at this size (and [cacheRadius])
     * and stretched, instead of a new blurred bitmap every frame.
     */
    cacheSize: Size? = null,
    cacheRadius: Float = radius,
) {
    if (alpha <= 0.003f || size.width < 1f || size.height < 1f) return
    val shadow =
        if (cacheSize != null) {
            ShadowCache.get(cacheSize.width.roundToInt(), cacheSize.height.roundToInt(), cacheRadius, blur)
        } else {
            ShadowCache.get(size.width.roundToInt(), size.height.roundToInt(), radius, blur)
        }
    val m = shadow.margin
    drawImage(
        image = shadow.image,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(shadow.image.width, shadow.image.height),
        dstOffset = IntOffset((topLeft.x - m).roundToInt(), (topLeft.y - m + dy).roundToInt()),
        dstSize = IntSize((size.width + 2 * m).roundToInt(), (size.height + 2 * m).roundToInt()),
        alpha = alpha.coerceIn(0f, 1f),
        colorFilter = ShadowTint,
    )
}

/**
 * Apple's lockup shadow, cross-faded with the focus progress: idle (0, 4) blur 20 at 40 %,
 * focused (0, 40) blur 50 at 30 %. Two cached bitmaps, faded against each other.
 *
 * Resting tiles draw no shadow unless [idle]: Glassfin's pages are near black, where a black
 * shadow can't be seen, and a shelf's worth of them cost the TV's GPU ~3 ms a frame.
 */
fun DrawScope.drawLockupShadow(
    radius: Float,
    focus: Float,
    px: Float,
    idleBlur: Float = 20f,
    idleAlpha: Float = 0.40f,
    focusedBlur: Float = 50f,
    focusedAlpha: Float = 0.30f,
    idle: Boolean = false,
) {
    val f = focus.coerceIn(0f, 1f)
    if (idle && f < 1f) drawSoftShadow(radius, idleBlur * px, 4f * px, idleAlpha * (1f - f))
    if (f > 0f) drawSoftShadow(radius, focusedBlur * px, (4f + 36f * f) * px, focusedAlpha * f)
}

/**
 * The fraction of a turn that (x, y) sits at from the centre, clockwise from the right.
 */
private fun turn(
    x: Float,
    y: Float,
): Float {
    val t = (atan2(y, x) / (2 * Math.PI)).toFloat()
    return if (t < 0) t + 1 else t
}

/**
 * tvOS 26's rim light, as Glass Home measured it on Control Centre: brightest on the top-left
 * corner, then along the top; the sides about half that; the bottom faint, with a small second
 * peak bottom-right. Each corner's stop sits at that corner's real angle, so wide capsules light
 * like square buttons.
 */
fun rimBrush(
    size: Size,
    radius: Float,
    strength: Float,
): Brush {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val r = min(radius, min(size.width, size.height) / 2f)
    val k = r * (1f - sqrt(0.5f))
    val at =
        floatArrayOf(
            0f,
            turn(size.width - k - cx, size.height - k - cy),
            0.25f,
            turn(k - cx, size.height - k - cy),
            0.5f,
            turn(k - cx, k - cy),
            0.75f,
            turn(size.width - k - cx, k - cy),
            1f,
        )
    val light = intArrayOf(0x4A, 0x5C, 0x20, 0x14, 0x4A, 0x80, 0x70, 0x52, 0x4A)
    val colors = IntArray(light.size) { (min(0xFF, (light[it] * strength).roundToInt()) shl 24) or 0xFFFFFF }
    return ShaderBrush(SweepGradient(cx, cy, colors, at))
}

/**
 * Which body the glass gets: [Regular] on art, [Dark] on an already-dark glass panel. Buttons use
 * the quieter [Control] and [ControlDark] (a bit more see-through and less shiny than panels): a
 * flatter, fainter body, almost no sheen and a softer rim.
 */
enum class GlassWeight { Regular, Dark, Control, ControlDark }

/**
 * The Liquid Glass material, as in Glass Home: a translucent tinted body, a soft
 * sheen over the top half and a thin rim lit from the top left. No blur, no bitmaps.
 */
class GlassPaint(
    size: Size,
    val radius: Float,
    weight: GlassWeight = GlassWeight.Regular,
    val rimWidth: Float = 2f,
) {
    // White alpha (of 255) at the top and bottom of the body, at the top of the sheen, and the
    // rim's strength.
    private val bodyTop: Int
    private val bodyBottom: Int
    private val sheenTop: Int
    private val rimStrength: Float

    init {
        when (weight) {
            GlassWeight.Regular -> {
                bodyTop = 0x2C
                bodyBottom = 0x18
                sheenTop = 0x1A
                rimStrength = 1f
            }

            GlassWeight.Dark -> {
                bodyTop = 0x1F
                bodyBottom = 0x12
                sheenTop = 0x14
                rimStrength = 0.5f
            }

            GlassWeight.Control -> {
                bodyTop = 0x21
                bodyBottom = 0x19
                sheenTop = 0x07
                rimStrength = 0.45f
            }

            GlassWeight.ControlDark -> {
                bodyTop = 0x19
                bodyBottom = 0x12
                sheenTop = 0x05
                rimStrength = 0.3f
            }
        }
    }

    val body: Brush =
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = bodyTop / 255f),
            1f to Color.White.copy(alpha = bodyBottom / 255f),
            startY = 0f,
            endY = size.height,
        )
    val sheen: Brush =
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = sheenTop / 255f),
            1f to Color.Transparent,
            startY = 0f,
            endY = size.height * 0.5f,
        )
    val rim: Brush = rimBrush(size, radius, rimStrength)

    /**
     * Draws the glass; [plate] (0..1) fades an opaque [plateColor] focus plate over it, as tvOS's
     * focused controls turn white. [inset] shrinks the shape (menu rows that grow on focus).
     */
    fun draw(
        scope: DrawScope,
        plate: Float = 0f,
        plateColor: Color = Color.White,
        inset: Float = 0f,
        bodyAlpha: Float = 1f,
        size: Size = scope.size,
    ) = with(scope) {
        val w = size.width - 2 * inset
        val h = size.height - 2 * inset
        if (w <= 0f || h <= 0f) return@with
        val r = min(radius, min(w, h) / 2f)
        val tl = Offset(inset, inset)
        val sz = Size(w, h)
        if (plate < 1f) {
            drawRoundRect(body, tl, sz, CornerRadius(r), alpha = bodyAlpha)
            clipRect(top = inset, bottom = inset + h * 0.5f) {
                drawRoundRect(sheen, tl, sz, CornerRadius(r), alpha = bodyAlpha)
            }
            val half = rimWidth / 2f
            drawRoundRect(
                rim,
                Offset(inset + half, inset + half),
                Size(w - rimWidth, h - rimWidth),
                CornerRadius(max(0f, r - half)),
                style = Stroke(rimWidth),
                alpha = bodyAlpha * (1f - plate),
            )
        }
        if (plate > 0f) {
            drawRoundRect(plateColor, tl, sz, CornerRadius(r), alpha = plate.coerceIn(0f, 1f))
        }
    }
}

/** Linear interpolation of colours (text that turns from white to black as focus comes in). */
fun lerpColor(
    a: Color,
    b: Color,
    t: Float,
): Color = androidx.compose.ui.graphics.lerp(a, b, t.coerceIn(0f, 1f))

/**
 * Full-screen shades baked into a small picture. Radial and multi-stop gradients are worked out
 * per pixel, and on a TV's Mali GPU the Home hero's three radial shades and its fold cost
 * over 12 ms a frame (shelf moves went from 0 % late frames to 69 %). A quarter-size picture of
 * the same shades, stretched with filtering, costs almost nothing and looks the same: they're
 * soft by nature. Made once per (key, size) and kept.
 */
object ShadeCache {
    private val cache = LruCache<String, ImageBitmap>(16)

    fun get(
        key: String,
        w: Int,
        h: Int,
        scope: CacheDrawScope,
        draw: DrawScope.() -> Unit,
    ): ImageBitmap {
        val k = "$key/$w/$h"
        cache.get(k)?.let { return it }
        val bw = max(8, w / 4)
        val bh = max(8, h / 4)
        val img = ImageBitmap(bw, bh, ImageBitmapConfig.Argb8888)
        CanvasDrawScope().draw(scope, LayoutDirection.Ltr, ComposeCanvas(img), Size(bw.toFloat(), bh.toFloat()), draw)
        val out =
            if (Build.VERSION.SDK_INT >= 26) {
                img.asAndroidBitmap().copy(Bitmap.Config.HARDWARE, false)?.asImageBitmap() ?: img
            } else {
                img
            }
        cache.put(k, out)
        return out
    }
}

/**
 * Draws [draw]'s shades behind the content, baked by [ShadeCache]. [draw] must work from its
 * DrawScope's size (it runs at a quarter of the real size).
 */
fun Modifier.bakedShade(
    key: String,
    draw: DrawScope.() -> Unit,
): Modifier =
    drawWithCache {
        val w = size.width.roundToInt()
        val h = size.height.roundToInt()
        if (w <= 0 || h <= 0) return@drawWithCache onDrawBehind { }
        val img = ShadeCache.get(key, w, h, this, draw)
        onDrawBehind {
            drawImage(
                image = img,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(img.width, img.height),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(w, h),
                filterQuality = FilterQuality.Low,
            )
        }
    }
