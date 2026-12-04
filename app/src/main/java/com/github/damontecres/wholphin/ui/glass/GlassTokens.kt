package com.github.damontecres.wholphin.ui.glass

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.github.damontecres.wholphin.R

/*
 * Glassfin's design tokens, taken from Apple's TV app (tvOS 26 and the Apple TV app for Android
 * TV, measured).
 *
 * Apple designs everything in px on a 1920x1080 screen. A 1080p Google TV runs at 320 dpi
 * (960 dp wide), so one Apple px is half a dp and lands on exactly one real pixel. `ap` turns
 * Apple px into dp and `asp` into sp, so every number below can be copied straight from Apple.
 */

/** Apple 1080p px → dp (1 px = 0.5 dp on a 960 dp wide TV). */
val Int.ap: Dp get() = (this * 0.5f).dp

/** Apple 1080p px → dp. */
val Float.ap: Dp get() = (this * 0.5f).dp

/** Apple 1080p px → sp (text). */
val Int.asp: TextUnit get() = (this * 0.5f).sp

/** Apple 1080p px → sp (text). */
val Float.asp: TextUnit get() = (this * 0.5f).sp

/** Screen-space constants in Apple px. */
object GlassLayout {
    const val SCREEN_W = 1920
    const val SCREEN_H = 1080

    /** Safe area: 80 px at the sides, 60 px top and bottom. */
    const val SAFE_X = 80
    const val SAFE_Y = 60

    /** Gap between tiles in a row or grid. */
    const val TILE_GAP = 40

    /** Shelf header: 20 px above the title, 14 px below it (72 px in all with a 38 px line). */
    const val SHELF_HEADER_TOP = 20
    const val SHELF_HEADER_BOTTOM = 14

    /** Space under each shelf. */
    const val SHELF_BOTTOM = 55

    /** Home: the first shelf starts at y = 888 under the hero; 840 px scroll brings it up. */
    const val HERO_SHELF_TOP = 888
    const val HERO_FIRST_SHELF_SCROLL = 840

    /** Focused tiles are centred here vertically on Home. */
    const val FOCUS_CENTRE_Y = 540
}

/**
 * Lockup (tile) sizes, Apple's grids C and D, posters, people. `growth` is Apple's fixed focus
 * growth in px along `growAlong`, which sets the uniform scale.
 */
enum class LockupShape(
    val w: Int,
    val h: Int,
    val radius: Int,
    val growth: Int,
    val growAlongHeight: Boolean,
) {
    /** Landscape tile, 4 across (grid C). */
    Landscape(410, 231, 20, 40, false),

    /** Landscape tile, 5 across (grid D: Up Next, episodes). */
    LandscapeSmall(320, 180, 20, 40, false),

    /** 2:3 poster. */
    Poster(260, 390, 20, 40, true),

    /** Person circle. */
    Person(260, 260, 130, 40, false),

    /** Profile picker avatar (Apple's "large": 250, +70 when focused). */
    Avatar(250, 250, 125, 70, false),

    /** Square art (albums, photos), 6 across. */
    Square(260, 260, 20, 40, false),

    /** 3 across (grid B), used for wide extras. */
    LandscapeLarge(560, 315, 24, 50, false),
    ;

    val scale: Float get() = 1f + growth.toFloat() / (if (growAlongHeight) h else w)

    /** How far the bottom edge moves down when focused, in Apple px. */
    val halfHeightGrowth: Float get() = h * (scale - 1f) / 2f
}

/** Apple's dark-theme label colours. */
object GlassColors {
    val Label = Color.White
    val LabelSecondary = Color.White.copy(alpha = 0.5f)
    val LabelTertiary = Color.White.copy(alpha = 0.3f)
    val LabelQuaternary = Color.White.copy(alpha = 0.2f)
    val Hairline = Color.White.copy(alpha = 0.08f)

    /** Description text on heroes and product pages. */
    val Description = Color.White.copy(alpha = 0.6f)

    /** Sidebar panel and other opaque platters. */
    val Platter = Color(0xFF2C2C2E)

    /** Context menu panel: rgb(30,30,30) at 90 %. */
    val MenuPanel = Color(0xE61E1E1E)

    /** Focused menu row (#EBEBEB). */
    val MenuRowFocused = Color(0xFFEBEBEB)

    /** Button idle fill (default style) and focused fill. */
    val ButtonIdle = Color.White.copy(alpha = 0.10f)
    val ButtonFocused = Color.White.copy(alpha = 0.90f)

    /** Search / offer card platter: white 10 % → 20 % on focus. */
    val CardIdle = Color.White.copy(alpha = 0.10f)
    val CardFocused = Color.White.copy(alpha = 0.20f)

    /** Loading tiles ("glimmer" ground). */
    val Placeholder = Color(0xFF1D1D1D)

    /** Page background behind everything. */
    val Background = Color.Black

    /** Progress bar track and fill on tiles. */
    val ProgressTrack = Color.White.copy(alpha = 0.3f)
}

/**
 * Inter is the stand-in for SF Pro (OFL, as Glass Home uses). Apple's "Standard" weight is
 * Medium, "Regular" is Semibold and "Emphasized" is Bold.
 */
val InterFamily =
    FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
        Font(R.font.inter_display_bold, FontWeight.Bold),
    )

private fun style(
    sizePx: Int,
    lineHeightPx: Int,
    trackingEm: Float,
    weight: FontWeight = FontWeight.Medium,
) = TextStyle(
    fontFamily = InterFamily,
    fontWeight = weight,
    fontSize = sizePx.asp,
    lineHeight = lineHeightPx.asp,
    letterSpacing = trackingEm.em,
    color = GlassColors.Label,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

/** Apple's type scale (px size / line height), Medium by default. Use `.bold` / `.semibold`. */
object GlassType {
    val Title1 = style(76, 96, 0.001f)
    val Title2 = style(57, 66, 0.006f)
    val Title3 = style(48, 56, 0.008f)
    val Headline = style(38, 46, 0.010f)
    val Subtitle1 = style(38, 46, 0.010f, FontWeight.Normal)
    val Callout = style(31, 38, 0.013f)
    val Body = style(29, 36, 0.014f)
    val Caption1 = style(25, 32, 0.006f)
    val Caption2 = style(23, 30, -0.004f)
    val Caption3 = style(21, 28, -0.004f)
}

val TextStyle.bold: TextStyle get() = copy(fontWeight = FontWeight.Bold)
val TextStyle.semibold: TextStyle get() = copy(fontWeight = FontWeight.SemiBold)
val TextStyle.regular: TextStyle get() = copy(fontWeight = FontWeight.Normal)

/**
 * Apple's motion. Their engine's easeIn is t² and easeOut t(2−t); springs are mass 1 with
 * damping c and stiffness k (ζ = c / 2√k).
 */
object GlassMotion {
    val EaseIn: Easing = Easing { it * it }
    val EaseOut: Easing = Easing { it * (2f - it) }
    val EaseInOut: Easing = CubicBezierEasing(0.45f, 0f, 0.55f, 1f)
    val Linear: Easing = LinearEasing

    /** Lockup focus: in 85 ms easeIn, out 230 ms easeOut. */
    const val FOCUS_IN_MS = 85
    const val FOCUS_OUT_MS = 230

    /** Buttons and keyboard keys: 75 / 150 ms. Menu rows and alert buttons: 100 / 200 ms. */
    const val BUTTON_IN_MS = 75
    const val BUTTON_OUT_MS = 150
    const val MENU_IN_MS = 100
    const val MENU_OUT_MS = 200

    /** Press: half the growth in 80 ms easeOut, back in 80 ms easeIn, action 50 ms later. */
    const val PRESS_MS = 80
    const val ACTION_DELAY_MS = 50L
    const val DOUBLE_PRESS_GUARD_MS = 250L
    const val LONG_PRESS_MS = 1000L

    /** Images fade in over 240 ms linear. */
    const val IMAGE_FADE_MS = 240

    /** Opening and closing a page: 300 ms linear crossfade. Tab switch: 150 out + 150 in. */
    const val PAGE_FADE_MS = 300
    const val TAB_FADE_MS = 150

    fun focusIn(): AnimationSpec<Float> = tween(FOCUS_IN_MS, easing = EaseIn)

    fun focusOut(): AnimationSpec<Float> = tween(FOCUS_OUT_MS, easing = EaseOut)

    /** Rows and pages: c 30 / k 150 (ζ 1.22), 90 % at 432 ms. */
    fun <T> scroll(visibilityThreshold: T? = null) = spring(dampingRatio = 1.2247f, stiffness = 150f, visibilityThreshold = visibilityThreshold)

    /** Product page scroll and the hero slide: c 20 / k 100 (ζ 1.0). */
    fun <T> productScroll(visibilityThreshold: T? = null) = spring(dampingRatio = 1.0f, stiffness = 100f, visibilityThreshold = visibilityThreshold)

    /** Sidebar expand/collapse: c 25 / k 185 (ζ 0.92). */
    fun <T> sidebar(visibilityThreshold: T? = null) = spring(dampingRatio = 0.919f, stiffness = 185f, visibilityThreshold = visibilityThreshold)

    /** Search keyboard slide-away: c 22 / k 150 (ζ 0.90). */
    fun <T> keyboard(visibilityThreshold: T? = null) = spring(dampingRatio = 0.898f, stiffness = 150f, visibilityThreshold = visibilityThreshold)

    /** Suggestions drawer: c 33 / k 280 (ζ 0.99). */
    fun <T> drawer(visibilityThreshold: T? = null) = spring(dampingRatio = 0.986f, stiffness = 280f, visibilityThreshold = visibilityThreshold)
}
