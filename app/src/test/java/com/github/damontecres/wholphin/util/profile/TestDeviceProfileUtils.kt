package com.github.damontecres.wholphin.util.profile

import io.mockk.every
import io.mockk.mockk
import org.jellyfin.sdk.model.api.CodecType
import org.jellyfin.sdk.model.api.DeviceProfile
import org.jellyfin.sdk.model.api.ProfileConditionValue
import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies that forceEnabledHdr/forceDisabledHdr correctly override the device's own
 * codec-capability detection when building the unsupported video range type list.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class TestDeviceProfileUtils {
    private fun unsupportedRangeTypes(
        profile: DeviceProfile,
        codec: String,
    ): Set<String> =
        profile.codecProfiles
            .filter { it.type == CodecType.VIDEO && it.codec == codec }
            .firstNotNullOf { codecProfile ->
                codecProfile.applyConditions.firstOrNull { it.property == ProfileConditionValue.VIDEO_RANGE_TYPE }?.value
            }.split("|")
            .toSet()

    private fun buildProfile(
        mediaTest: MediaCodecCapabilitiesTest,
        jellyfinTenEleven: Boolean = false,
        decodeAv1: Boolean = false,
        forceEnabledHdr: Set<String> = emptySet(),
        forceDisabledHdr: Set<String> = emptySet(),
        isAC3Enabled: Boolean = true,
        downMixAudio: Boolean = false,
        inAppStereoMix: Boolean = false,
        displayCantShow: Set<String> = emptySet(),
    ): DeviceProfile =
        createDeviceProfile(
            displayCantShow = displayCantShow,
            mediaTest = mediaTest,
            maxBitrate = 100_000_000,
            isAC3Enabled = isAC3Enabled,
            downMixAudio = downMixAudio,
            inAppStereoMix = inAppStereoMix,
            assDirectPlay = true,
            pgsDirectPlay = true,
            decodeAv1 = decodeAv1,
            jellyfinTenEleven = jellyfinTenEleven,
            preferAc3ForSurround = false,
            forceEnabledHdr = forceEnabledHdr,
            forceDisabledHdr = forceDisabledHdr,
            maxResolution = 0,
        )

    @Test
    fun `Test HEVC Profile 7 unsupported when device does not support it`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsHevcDolbyVisionEL() } returns false
        every { mediaTest.supportsHevcDolbyVision() } returns true
        every { mediaTest.supportsHevcHDR10Plus() } returns true

        val profile = buildProfile(mediaTest, jellyfinTenEleven = true)
        Assert.assertTrue(unsupportedRangeTypes(profile, Codec.Video.HEVC).contains(WholphinVideoRangeType.DOVI_WITH_EL.serialName))
    }

    @Test
    fun `Test force enable overrides HEVC Profile 7 device support check`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsHevcDolbyVisionEL() } returns false
        every { mediaTest.supportsHevcDolbyVision() } returns true
        every { mediaTest.supportsHevcHDR10Plus() } returns true

        val profile =
            buildProfile(
                mediaTest,
                jellyfinTenEleven = true,
                forceEnabledHdr =
                    setOf(
                        WholphinVideoRangeType.DOVI_WITH_EL.serialName,
                        WholphinVideoRangeType.DOVI_WITH_EL_HDR10_PLUS.serialName,
                    ),
            )
        Assert.assertFalse(unsupportedRangeTypes(profile, Codec.Video.HEVC).contains(WholphinVideoRangeType.DOVI_WITH_EL.serialName))
    }

    @Test
    fun `Test force disable overrides HEVC Profile 7 device support check`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsHevcDolbyVisionEL() } returns true
        every { mediaTest.supportsHevcDolbyVision() } returns true
        every { mediaTest.supportsHevcHDR10Plus() } returns true

        val profile =
            buildProfile(
                mediaTest,
                jellyfinTenEleven = true,
                forceDisabledHdr =
                    setOf(
                        WholphinVideoRangeType.DOVI_WITH_EL.serialName,
                        WholphinVideoRangeType.DOVI_WITH_EL_HDR10_PLUS.serialName,
                    ),
            )
        Assert.assertTrue(unsupportedRangeTypes(profile, Codec.Video.HEVC).contains(WholphinVideoRangeType.DOVI_WITH_EL.serialName))
    }

    @Test
    fun `Test AV1 Profile 5 unsupported when device does not support it`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsAV1DolbyVision() } returns false

        val profile = buildProfile(mediaTest, decodeAv1 = false)
        Assert.assertTrue(unsupportedRangeTypes(profile, Codec.Video.AV1).contains(WholphinVideoRangeType.DOVI.serialName))
    }

    @Test
    fun `Test force enable overrides AV1 Profile 5 device support check`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsAV1DolbyVision() } returns false

        val profile =
            buildProfile(
                mediaTest,
                decodeAv1 = false,
                forceEnabledHdr = setOf(WholphinVideoRangeType.DOVI.serialName),
            )
        Assert.assertFalse(unsupportedRangeTypes(profile, Codec.Video.AV1).contains(WholphinVideoRangeType.DOVI.serialName))
    }

    @Test
    fun `Test force disable overrides AV1 Profile 5 device support check`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsAV1DolbyVision() } returns true

        val profile =
            buildProfile(
                mediaTest,
                decodeAv1 = false,
                forceDisabledHdr = setOf(WholphinVideoRangeType.DOVI.serialName),
            )
        Assert.assertTrue(unsupportedRangeTypes(profile, Codec.Video.AV1).contains(WholphinVideoRangeType.DOVI.serialName))
    }

    private fun videoAudioChannels(profile: DeviceProfile): String? =
        profile.codecProfiles
            .filter { it.type == CodecType.VIDEO_AUDIO && it.codec == null }
            .flatMap { it.conditions }
            .firstOrNull { it.property == ProfileConditionValue.AUDIO_CHANNELS }
            ?.value

    private fun directPlayAudio(profile: DeviceProfile): Set<String> =
        profile.directPlayProfiles
            .first { it.type == org.jellyfin.sdk.model.api.DlnaProfileType.VIDEO }
            .audioCodec
            .orEmpty()
            .split(',')
            .toSet()

    @Test
    fun `Server stereo downmix limits surround`() {
        val profile = buildProfile(mockk(relaxed = true), downMixAudio = true)
        Assert.assertEquals("2", videoAudioChannels(profile))
        Assert.assertFalse(directPlayAudio(profile).contains(Codec.Audio.TRUEHD))
    }

    @Test
    fun `In-app stereo mix asks for the file's own sound`() {
        // Even with the TV's AC3 switch off: FFmpeg decodes it here
        val profile = buildProfile(mockk(relaxed = true), downMixAudio = true, inAppStereoMix = true, isAC3Enabled = false)
        Assert.assertEquals("8", videoAudioChannels(profile))
        val audio = directPlayAudio(profile)
        for (codec in listOf(Codec.Audio.AC3, Codec.Audio.EAC3, Codec.Audio.TRUEHD, Codec.Audio.DTS, Codec.Audio.FLAC)) {
            Assert.assertTrue(codec, audio.contains(codec))
        }
        val transcodeAudio =
            profile.transcodingProfiles
                .first { it.type == org.jellyfin.sdk.model.api.DlnaProfileType.VIDEO }
                .audioCodec
        Assert.assertTrue(transcodeAudio, transcodeAudio.startsWith(Codec.Audio.AC3))
    }

    @Test
    fun `An SDR screen gets HDR converted even when the decoder could play it`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsHevcDolbyVision() } returns true
        every { mediaTest.supportsHevcDolbyVisionEL() } returns true
        every { mediaTest.supportsHevcHDR10() } returns true
        every { mediaTest.supportsHevcHDR10Plus() } returns true

        val hdrScreen = buildProfile(mediaTest, jellyfinTenEleven = true, displayCantShow = rangesTheDisplayCantShow(setOf(1, 2, 3, 4), true))
        val hdrRanges = unsupportedRangeTypes(hdrScreen, Codec.Video.HEVC)
        Assert.assertFalse(hdrRanges.contains(WholphinVideoRangeType.HDR10.serialName))
        Assert.assertFalse(hdrRanges.contains(WholphinVideoRangeType.DOVI.serialName))

        val sdrScreen = buildProfile(mediaTest, jellyfinTenEleven = true, displayCantShow = rangesTheDisplayCantShow(emptySet(), true))
        val sdrRanges = unsupportedRangeTypes(sdrScreen, Codec.Video.HEVC)
        for (range in listOf(
            WholphinVideoRangeType.HDR10,
            WholphinVideoRangeType.HDR10_PLUS,
            WholphinVideoRangeType.HLG,
            WholphinVideoRangeType.DOVI,
            WholphinVideoRangeType.DOVI_WITH_HDR10,
            WholphinVideoRangeType.DOVI_WITH_EL,
        )) {
            Assert.assertTrue(range.serialName, sdrRanges.contains(range.serialName))
        }
        Assert.assertFalse(sdrRanges.contains(WholphinVideoRangeType.SDR.serialName))
        Assert.assertFalse(sdrRanges.contains(WholphinVideoRangeType.DOVI_WITH_SDR.serialName))
    }

    @Test
    fun `A screen without Dolby Vision gets only profile 5 converted`() {
        Assert.assertEquals(setOf(WholphinVideoRangeType.DOVI.serialName), rangesTheDisplayCantShow(setOf(2, 3, 4), true))
        Assert.assertEquals(emptySet<String>(), rangesTheDisplayCantShow(setOf(1, 2), true))
        Assert.assertEquals(emptySet<String>(), rangesTheDisplayCantShow(null, true))
        Assert.assertFalse(rangesTheDisplayCantShow(emptySet(), false).contains(WholphinVideoRangeType.DOVI_WITH_EL.serialName))
    }
}
