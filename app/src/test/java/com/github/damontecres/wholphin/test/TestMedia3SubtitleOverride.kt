package com.github.damontecres.wholphin.test

import com.github.damontecres.wholphin.util.Media3SubtitleOverride
import org.junit.Assert
import org.junit.Test

class TestMedia3SubtitleOverride {
    @Test
    fun test() {
        // This tests whether the class and field names exist
        Media3SubtitleOverride(2f, shadowOffsetPx = 3f, shadowRadiusPx = 1f, letterSpacingEm = 0.04f)
        Assert.assertTrue(Media3SubtitleOverride.Companion.initialized)
    }
}
