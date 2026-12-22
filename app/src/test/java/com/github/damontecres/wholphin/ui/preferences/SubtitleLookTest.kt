package com.github.damontecres.wholphin.ui.preferences

import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.BackgroundStyle
import com.github.damontecres.wholphin.preferences.EdgeStyle
import com.github.damontecres.wholphin.preferences.SubtitlePreferences
import com.github.damontecres.wholphin.preferences.resetSubtitles
import com.github.damontecres.wholphin.preferences.updateInterfacePreferences
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleLook
import com.github.damontecres.wholphin.ui.preferences.subtitle.look
import com.github.damontecres.wholphin.ui.preferences.subtitle.update
import com.github.damontecres.wholphin.ui.preferences.subtitle.withLook
import com.github.damontecres.wholphin.ui.preferences.subtitle.withYellowDefault
import com.github.damontecres.wholphin.ui.preferences.subtitle.withPresentLooks
import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleLookTest {
    private val default = SubtitlePreferences.newBuilder().apply { resetSubtitles() }.build()

    private fun app(
        sdr: SubtitlePreferences,
        hdr: SubtitlePreferences,
    ): AppPreferences =
        AppPreferences.getDefaultInstance().updateInterfacePreferences {
            subtitlesPreferences = sdr
            hdrSubtitlesPreferences = hdr
        }

    /** How white was at first, when it was the default. */
    private val oldWhite =
        default.update {
            fontColor = 0xFFFFFF
            fontBold = false
            edgeStyle = EdgeStyle.EDGE_SOLID
        }

    @Test
    fun `white is a medium weight over a shadow, with no outline or box`() {
        val white = default.withLook(SubtitleLook.WHITE)
        assertEquals(SubtitleLook.WHITE, white.look)
        assertEquals(false, white.fontBold)
        assertEquals(EdgeStyle.EDGE_SHADOW, white.edgeStyle)
        assertEquals(BackgroundStyle.BG_NONE, white.backgroundStyle)
    }

    @Test
    fun `the default is film yellow, stored as bold, over a shadow, with no box`() {
        assertEquals(SubtitleLook.YELLOW, default.look)
        assertEquals(0xF5C200, default.fontColor and 0xFFFFFF)
        assertEquals(true, default.fontBold)
        assertEquals(EdgeStyle.EDGE_SHADOW, default.edgeStyle)
        assertEquals(BackgroundStyle.BG_NONE, default.backgroundStyle)
    }

    @Test
    fun `switching look keeps the size and position`() {
        val mine = default.update { fontSize = 32 }.update { margin = 12 }
        val white = mine.withLook(SubtitleLook.WHITE)
        assertEquals(SubtitleLook.WHITE, white.look)
        assertEquals(32, white.fontSize)
        assertEquals(12, white.margin)
        assertEquals(SubtitleLook.YELLOW, white.withLook(SubtitleLook.YELLOW).look)
        assertEquals(mine, mine.withLook(SubtitleLook.CUSTOM))
    }

    @Test
    fun `the old white default turns yellow, keeping its size`() {
        val white = oldWhite.update { fontSize = 30 }
        val after = app(white, white).withYellowDefault().interfacePreferences
        assertEquals(SubtitleLook.YELLOW, after.subtitlesPreferences.look)
        assertEquals(SubtitleLook.YELLOW, after.hdrSubtitlesPreferences.look)
        assertEquals(30, after.subtitlesPreferences.fontSize)
    }

    @Test
    fun `earlier yellows and white become the present look in their colour, and hand-made styles stay`() {
        val bold = oldWhite.update { fontColor = 0xFFFF00; fontBold = true; fontSize = 30 }
        val plain = oldWhite.update { fontColor = 0xFFEB3B }
        val after = app(bold, plain).withPresentLooks().interfacePreferences
        assertEquals(SubtitleLook.YELLOW, after.subtitlesPreferences.look)
        assertEquals(SubtitleLook.YELLOW, after.hdrSubtitlesPreferences.look)
        assertEquals(30, after.subtitlesPreferences.fontSize)
        val boxed = bold.update { backgroundStyle = BackgroundStyle.BG_BOXED }
        val white = app(oldWhite, boxed).withPresentLooks().interfacePreferences
        assertEquals(SubtitleLook.WHITE, white.subtitlesPreferences.look)
        assertEquals(boxed, white.hdrSubtitlesPreferences)
    }

    @Test
    fun `a style made up by hand is left alone`() {
        val cyan = default.update { fontColor = 0x00FFFF }
        val boxed = oldWhite.update { backgroundStyle = BackgroundStyle.BG_BOXED }
        val before = app(cyan, boxed)
        assertEquals(before, before.withYellowDefault())
        assertEquals(SubtitleLook.CUSTOM, cyan.look)
    }

    @Test
    fun `the player's colour choice swaps yellow and white, and leaves a custom style for yellow`() {
        assertEquals(SubtitleLook.WHITE, SubtitleLook.YELLOW.next)
        assertEquals(SubtitleLook.YELLOW, SubtitleLook.WHITE.next)
        assertEquals(SubtitleLook.YELLOW, SubtitleLook.CUSTOM.next)
    }
}
