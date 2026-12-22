package com.github.damontecres.wholphin.ui.preferences.subtitle

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.WholphinApplication
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.BackgroundStyle
import com.github.damontecres.wholphin.preferences.EdgeStyle
import com.github.damontecres.wholphin.preferences.SubtitlePreferences
import com.github.damontecres.wholphin.preferences.updateInterfacePreferences
import timber.log.Timber

/**
 * Glassfin: the two ready-made subtitle looks, each over a shadow with no outline or box. Size and
 * position are the viewer's own and are left alone.
 */
enum class SubtitleLook(
    val color: Color,
    val bold: Boolean,
) {
    /**
     * Film subtitles as in Kill Bill and Inglourious Basterds: Arial (its free twin) in golden
     * yellow, over a small crisp shadow. The default. Drawn at a medium weight, since bold was too
     * heavy on a TV; still stored as bold, which is how settings already saved are recognised.
     */
    YELLOW(Color(0xFFF5C200), true),

    /** As Netflix does: white at a medium weight, over a soft shadow. */
    WHITE(Color.White, false),

    /** Anything else, made up in Subtitle Style. */
    CUSTOM(Color.Unspecified, false),
    ;

    /** What the player's Subtitle Colour changes to: yellow and white in turn, from a custom style to yellow. */
    val next: SubtitleLook get() = if (this == YELLOW) WHITE else YELLOW
}

private val yellowTypeface by lazy {
    typeface(Typeface.DEFAULT_BOLD) {
        Typeface.createFromAsset(it.assets, "font-arimo/Arimo-Medium.ttf")
    }
}

private val whiteTypeface by lazy {
    typeface(Typeface.DEFAULT) { ResourcesCompat.getFont(it, R.font.inter_medium) }
}

/** A look's own font; the system's should it not load. */
private fun typeface(
    fallback: Typeface,
    load: (Context) -> Typeface?,
): Typeface =
    try {
        load(WholphinApplication.instance) ?: fallback
    } catch (ex: Exception) {
        Timber.w(ex, "Subtitle font not loaded")
        fallback
    }

/** The font of a ready-made look; null for a custom style, which uses the system's. */
val SubtitleLook.typeface: Typeface?
    get() =
        when (this) {
            SubtitleLook.YELLOW -> yellowTypeface
            SubtitleLook.WHITE -> whiteTypeface
            SubtitleLook.CUSTOM -> null
        }

private fun Int.rgb() = and(0x00FFFFFF)

private fun SubtitlePreferences.isStyled(
    color: Color,
    bold: Boolean,
    edge: EdgeStyle,
) = fontColor.rgb() == color.toArgb().rgb() &&
    fontBold == bold &&
    !fontItalic &&
    edgeStyle == edge &&
    edgeColor.rgb() == 0 &&
    backgroundStyle == BackgroundStyle.BG_NONE

/** Which ready-made look this is, or [SubtitleLook.CUSTOM]. */
val SubtitlePreferences.look: SubtitleLook
    get() =
        listOf(SubtitleLook.YELLOW, SubtitleLook.WHITE).firstOrNull { isStyled(it.color, it.bold, EdgeStyle.EDGE_SHADOW) }
            ?: SubtitleLook.CUSTOM

/** The same size and position in the ready-made [look]; [SubtitleLook.CUSTOM] changes nothing. */
fun SubtitlePreferences.withLook(look: SubtitleLook): SubtitlePreferences =
    if (look == SubtitleLook.CUSTOM) {
        this
    } else {
        update {
            fontColor = look.color.toArgb().rgb()
            fontBold = look.bold
            fontItalic = false
            edgeStyle = EdgeStyle.EDGE_SHADOW
            edgeColor = 0
            backgroundStyle = BackgroundStyle.BG_NONE
        }
    }

/** [look] for every film and show, HDR ones included. */
fun AppPreferences.withSubtitleLook(look: SubtitleLook): AppPreferences = eachSubtitles { withLook(look) }

/** The first white look, once the default: plain, with an outline. */
private val SubtitlePreferences.isEarlierWhite: Boolean
    get() = isStyled(Color.White, false, EdgeStyle.EDGE_SOLID)

/** The outlined yellows tried before the present one: pure and bold, then paler and plain. */
private val SubtitlePreferences.isEarlierYellow: Boolean
    get() =
        isStyled(Color.Yellow, true, EdgeStyle.EDGE_SOLID) ||
            isStyled(Color(0xFFFFEB3B), false, EdgeStyle.EDGE_SOLID)

/** [change] to the everyday and the HDR subtitles alike. */
private fun AppPreferences.eachSubtitles(change: SubtitlePreferences.() -> SubtitlePreferences): AppPreferences =
    updateInterfacePreferences {
        subtitlesPreferences = subtitlesPreferences.change()
        hdrSubtitlesPreferences = hdrSubtitlesPreferences.change()
    }

/** An earlier yellow or white becomes the present look in that colour; anything else stays. */
internal fun AppPreferences.withPresentLooks(): AppPreferences =
    eachSubtitles {
        when {
            isEarlierYellow -> withLook(SubtitleLook.YELLOW)
            isEarlierWhite -> withLook(SubtitleLook.WHITE)
            else -> this
        }
    }

/** Subtitles still in the old white default turn yellow; a style made up by hand stays. */
internal fun AppPreferences.withYellowDefault(): AppPreferences =
    eachSubtitles { if (isEarlierWhite) withLook(SubtitleLook.YELLOW) else this }
