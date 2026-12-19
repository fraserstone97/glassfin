package com.github.damontecres.wholphin.test

import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.ui.formatMaxBitrate
import com.github.damontecres.wholphin.ui.util.StreamFormatting.resolutionString
import org.junit.Assert
import org.junit.Test

class FormattingTests {
    @Test
    fun testResolutionStrings() {
        Assert.assertEquals("4K", resolutionString(3840, 2160, false))
        Assert.assertEquals("1080p", resolutionString(1920, 1080, false))
        Assert.assertEquals("720p", resolutionString(1280, 720, false))
        Assert.assertEquals("480i", resolutionString(640, 480, true))

        Assert.assertEquals("576p", resolutionString(1024, 576, false))
        Assert.assertEquals("576p", resolutionString(960, 576, false))

        // 21:9
        Assert.assertEquals("1080p", resolutionString(1920, 822, false))

        Assert.assertEquals("1440p", resolutionString(2560, 1440, false))
    }

    @Test
    fun testMaxBitrateStrings() {
        Assert.assertEquals("No Limit", formatMaxBitrate(AppPreference.NO_LIMIT_BITRATE))
        Assert.assertEquals("500 kbps", formatMaxBitrate(500 * 1024L))
        Assert.assertEquals("1 Mbps", formatMaxBitrate(AppPreference.MEGA_BIT))
        Assert.assertEquals("100 Mbps", formatMaxBitrate(100 * AppPreference.MEGA_BIT))
        Assert.assertEquals("200 Mbps", formatMaxBitrate(200 * AppPreference.MEGA_BIT))
        // Every step below No Limit still reads as a number
        AppPreference.bitrateValues.dropLast(1).forEach {
            Assert.assertNotEquals("No Limit", formatMaxBitrate(it))
        }
    }
}
