package com.github.damontecres.wholphin.services

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A screen with one size and refresh rate has nothing to switch to. */
class RefreshRateSingleModeTest {
    @Test
    fun oneModeHasNothingToSwitch() {
        assertTrue(RefreshRateService.hasOneMode(listOf(DisplayMode(1, 3840, 2160, 60f))))
        // The same mode listed twice (some TVs report duplicates) is still one
        assertTrue(
            RefreshRateService.hasOneMode(
                listOf(DisplayMode(1, 3840, 2160, 60f), DisplayMode(2, 3840, 2160, 59.999f)),
            ),
        )
        assertTrue(RefreshRateService.hasOneMode(emptyList()))
    }

    @Test
    fun anotherRateOrSizeCanBeSwitched() {
        assertFalse(
            RefreshRateService.hasOneMode(
                listOf(DisplayMode(1, 3840, 2160, 60f), DisplayMode(2, 3840, 2160, 23.976f)),
            ),
        )
        assertFalse(
            RefreshRateService.hasOneMode(
                listOf(DisplayMode(1, 3840, 2160, 60f), DisplayMode(2, 1920, 1080, 60f)),
            ),
        )
        assertFalse(
            RefreshRateService.hasOneMode(
                listOf(DisplayMode(1, 3840, 2160, 60f), DisplayMode(2, 3840, 2160, 59.94f)),
            ),
        )
    }
}
