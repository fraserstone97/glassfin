package com.github.damontecres.wholphin.ui.playback

import org.jellyfin.sdk.model.api.TrickplayInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrickplayWidthTest {
    private fun info(
        width: Int,
        thumbnailCount: Int = 0,
    ) = TrickplayInfo(
        width = width,
        height = width * 9 / 16,
        tileWidth = 10,
        tileHeight = 10,
        thumbnailCount = thumbnailCount,
        interval = 10_000,
        bandwidth = 0,
    )

    @Test
    fun `the size nearest the preview wins`() {
        assertEquals(440, pickTrickplayWidth(listOf(info(320), info(440), info(1280)))?.width)
        assertEquals(320, pickTrickplayWidth(listOf(info(1280), info(320)))?.width)
    }

    @Test
    fun `a tie picks the first`() {
        // 320 and 480 are both 80 px from the preview's width
        assertEquals(320, pickTrickplayWidth(listOf(info(320), info(480), info(1280)))?.width)
        assertEquals(480, pickTrickplayWidth(listOf(info(480), info(320)))?.width)
    }

    @Test
    fun `no sizes give nothing`() {
        assertNull(pickTrickplayWidth(emptyList()))
    }

    @Test
    fun `sheets are counted from the thumbnails, else from the length`() {
        // 100 tiles a sheet, one tile every 10 s
        assertEquals(3, trickplaySheetCount(info(320, thumbnailCount = 270), durationMs = 0))
        assertEquals(1, trickplaySheetCount(info(320, thumbnailCount = 100), durationMs = 0))
        // 45 minutes: 271 thumbnails
        assertEquals(3, trickplaySheetCount(info(320), durationMs = 45 * 60_000L))
        assertEquals(0, trickplaySheetCount(info(320).copy(interval = 0), durationMs = 45 * 60_000L))
    }

    @Test
    fun `the sheet for a position`() {
        assertEquals(0, trickplaySheetIndex(info(320), 0))
        assertEquals(0, trickplaySheetIndex(info(320), 999_999))
        assertEquals(1, trickplaySheetIndex(info(320), 1_000_000))
        assertEquals(0, trickplaySheetIndex(info(320), -5))
    }

    @Test
    fun `sheets go outward from the current one`() {
        assertEquals(listOf(2, 3, 1, 4, 0, 5, 6, 7), sheetsOutwardFrom(2, 8))
        assertEquals(listOf(0, 1, 2), sheetsOutwardFrom(0, 3))
        assertEquals(listOf(2, 1, 0), sheetsOutwardFrom(2, 3))
        // A position past the end (a longer file than the server said) starts at the last sheet
        assertEquals(listOf(2, 1, 0), sheetsOutwardFrom(7, 3))
        assertEquals(emptyList<Int>(), sheetsOutwardFrom(0, 0))
    }
}
