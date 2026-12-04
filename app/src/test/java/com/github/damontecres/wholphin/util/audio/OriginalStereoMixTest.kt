package com.github.damontecres.wholphin.util.audio

import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Made-up films laid out the way real releases carry a stereo track beside a surround default:
 * the four whose stereo track is the film's own mix switch to it; the rest, whose stereo tracks
 * are unnamed, duplicated, low bitrate or named after the release, stay on surround.
 */
class OriginalStereoMixTest {
    private data class Case(
        val name: String,
        val chosen: Int,
        val expected: Int?,
        val tracks: List<MediaStream>,
    )

    private fun t(
        index: Int,
        codec: String?,
        profile: String?,
        channels: Int,
        bitRate: Int?,
        language: String?,
        title: String?,
    ) = MediaStream(
        type = MediaStreamType.AUDIO,
        index = index,
        codec = codec,
        profile = profile,
        channels = channels,
        bitRate = bitRate,
        language = language,
        title = title,
        isDefault = false,
        isForced = false,
        isHearingImpaired = false,
        isInterlaced = false,
        isExternal = false,
        isTextSubtitleStream = false,
        supportsExternalStream = false,
    )

    private val cases =
        listOf(
        Case(
            "Unnamed tracks",
            chosen = 3,
            expected = null,
            tracks =
                listOf(
                    t(3, "dts", "DTS-HD MA", 6, 2950000, "eng", null),
                    t(4, "dts", "DTS-HD MA", 6, 3450000, "eng", null),
                    t(5, "pcm_s24le", null, 1, 1152000, "eng", null),
                    t(6, "ac3", null, 2, 192000, "eng", null),
                    t(7, "ac3", null, 2, 192000, "eng", null),
                ),
        ),
        Case(
            "Two languages, each with its own stereo",
            chosen = 2,
            expected = 3,
            tracks =
                listOf(
                    t(2, "flac", null, 6, 9300000, "jpn", "日本語 [UHDBD]"),
                    t(3, "flac", null, 2, 670000, "jpn", "日本語 2.0 [UHDBD]"),
                    t(4, "flac", null, 6, 1560000, "eng", "English [UHDBD]"),
                    t(5, "flac", null, 6, 1880000, "eng", "English [Anniversary BD]"),
                    t(6, "flac", null, 2, 1270000, "eng", "English 2.0 [Anniversary BD]"),
                ),
        ),
        Case(
            "Tracks named after the release",
            chosen = 2,
            expected = null,
            tracks =
                listOf(
                    t(2, "dts", "DTS-HD MA", 6, 3360000, "eng", "Example.Film.2006.1080p.BluRay.REMUX.AVC.DTS-HD.MA.5.1-GRP"),
                    t(3, "dts", "DTS", 6, 1536000, "eng", "Example.Film.2006.1080p.BluRay.REMUX.AVC.DTS-HD.MA.5.1-GRP"),
                    t(4, "pcm_s16le", null, 2, 1536000, "eng", "Example.Film.2006.1080p.BluRay.REMUX.AVC.DTS-HD.MA.5.1-GRP"),
                    t(5, "ac3", null, 2, 320000, "eng", "Example.Film.2006.1080p.BluRay.REMUX.AVC.DTS-HD.MA.5.1-GRP"),
                ),
        ),
        Case(
            "Lossless stereo beside commentaries",
            chosen = 3,
            expected = 4,
            tracks =
                listOf(
                    t(3, "dts", "DTS-HD MA", 6, 2780000, "eng", "DTS-HD MA 5.1"),
                    t(4, "flac", null, 2, 1350000, "eng", "FLAC 2.0"),
                    t(5, "ac3", null, 2, 192000, "eng", "Commentary by the director and the editor"),
                    t(6, "ac3", null, 2, 192000, "eng", "Commentary by the cast and crew"),
                    t(7, "ac3", null, 2, 192000, "eng", "Commentary by the writers"),
                ),
        ),
        Case(
            "Two stereo tracks with the same title",
            chosen = 3,
            expected = null,
            tracks =
                listOf(
                    t(3, "truehd", null, 6, 3520000, "eng", "TrueHD 5.1"),
                    t(4, "dts", "DTS-HD MA", 6, 3980000, "eng", "DTS-HD MA 5.1"),
                    t(5, "ac3", null, 6, 640000, "eng", "DD 5.1"),
                    t(6, "ac3", null, 2, 224000, "eng", "DD 2.0"),
                    t(7, "ac3", null, 2, 224000, "eng", "DD 2.0"),
                ),
        ),
        Case(
            "Two stereo tracks with the same title, another bitrate",
            chosen = 3,
            expected = null,
            tracks =
                listOf(
                    t(3, "truehd", null, 6, 3070000, "eng", "TrueHD 5.1"),
                    t(4, "dts", "DTS-HD MA", 6, 3610000, "eng", "DTS-HD MA 5.1"),
                    t(5, "ac3", null, 6, 640000, "eng", "DD 5.1"),
                    t(6, "ac3", null, 2, 224000, "eng", "DD 2.0"),
                    t(7, "ac3", null, 2, 224000, "eng", "DD 2.0"),
                ),
        ),
        Case(
            "Lossless stereo named after the release",
            chosen = 3,
            expected = null,
            tracks =
                listOf(
                    t(3, "dts", "DTS-HD MA", 6, 3950000, "eng", "Another.Example.1991.REMASTERED.1080p.BluRay.REMUX.AVC.DTS-HD.MA.5.1-GRP"),
                    t(4, "dts", "DTS", 6, 1536000, "eng", "Another.Example.1991.REMASTERED.1080p.BluRay.REMUX.AVC.DTS-HD.MA.5.1-GRP"),
                    t(5, "dts", "DTS-HD MA", 2, 1720000, "eng", "Another.Example.1991.REMASTERED.1080p.BluRay.REMUX.AVC.DTS-HD.MA.5.1-GRP"),
                    t(6, "dts", "DTS", 2, 1536000, "eng", "Another.Example.1991.REMASTERED.1080p.BluRay.REMUX.AVC.DTS-HD.MA.5.1-GRP"),
                    t(7, "ac3", null, 1, 192000, "eng", "Another.Example.1991.REMASTERED.1080p.BluRay.REMUX.AVC.DTS-HD.MA.5.1-GRP"),
                ),
        ),
        Case(
            "Low-bitrate stereo",
            chosen = 2,
            expected = null,
            tracks =
                listOf(
                    t(2, "truehd", "Dolby TrueHD + Dolby Atmos", 8, 3610000, "eng", "Surround 7.1"),
                    t(3, "dts", "DTS-HD MA", 8, 4150000, "eng", "Surround 7.1"),
                    t(4, "ac3", null, 6, 640000, "eng", "Surround 5.1"),
                    t(5, "ac3", null, 2, 192000, "eng", "Stereo"),
                ),
        ),
        Case(
            "Original Dolby Stereo Mix",
            chosen = 3,
            expected = 4,
            tracks =
                listOf(
                    t(3, "eac3", null, 6, 768000, "eng", "5.1 Surround Mix"),
                    t(4, "eac3", null, 2, 256000, "eng", "Original Dolby Stereo Mix"),
                    t(5, "ac3", null, 2, 224000, "eng", "Commentary by the director"),
                    t(6, "ac3", null, 2, 224000, "eng", "Commentary by the cast and the screenwriter"),
                ),
        ),
        Case(
            "FLAC 2.0 (Original)",
            chosen = 3,
            expected = 4,
            tracks =
                listOf(
                    t(3, "dts", "DTS-HD MA", 6, 2550000, "eng", "DTS-HD MA 5.1"),
                    t(4, "flac", null, 2, 830000, "eng", "FLAC 2.0 (Original)"),
                    t(5, "ac3", null, 2, 112000, "eng", "Commentary by the director"),
                    t(6, "ac3", null, 2, 112000, "eng", "Commentary by the writer"),
                    t(7, "ac3", null, 2, 112000, "eng", "Commentary by the cast"),
                    t(8, "ac3", null, 2, 112000, "eng", "Commentary by a film critic"),
                ),
        ),
        )

    @Test
    fun picksTheFilmsOwnStereoMixOnlyWhereItIsClear() {
        for (case in cases) {
            val chosen = case.tracks.first { it.index == case.chosen }
            assertEquals(case.name, case.expected, OriginalStereoMix.find(chosen, case.tracks)?.index)
        }
    }

    @Test
    fun stereoChosenStaysAsItIs() {
        val film = cases.first { it.name == "Original Dolby Stereo Mix" }.tracks
        assertEquals(null, OriginalStereoMix.find(film.first { it.index == 4 }, film))
    }
}
