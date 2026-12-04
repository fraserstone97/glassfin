package com.github.damontecres.wholphin.util

import android.net.Uri
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStreamType

/**
 * Glassfin: the Dolby Vision codec string of a video the player is about to receive with its
 * picture untouched, carried on the `MediaItem` as its tag for [DolbyVisionHintVideoRenderer].
 *
 * Why it is needed: when the server only converts the audio (a stereo mix for stereo speakers),
 * the picture arrives copied inside an HLS stream. The copy still carries the Dolby Vision RPUs,
 * but neither MPEG-TS nor the server's fMP4 says so in a way media3 reads: the HLS extractor
 * reports plain HEVC, media3 keeps the stream's own format over the playlist's
 * `SUPPLEMENTAL-CODECS`, and the HEVC decoder plays only the base layer (HDR10, or wrong colours
 * for profile 5). Direct play of the file is unaffected: the Matroska and MP4 extractors read the
 * Dolby Vision configuration themselves.
 *
 * @property codecs an RFC 6381 Dolby Vision codec string such as `dvh1.08.06`
 */
data class DolbyVisionHint(
    val codecs: String,
) {
    companion object {
        /** Transcode reasons that leave the picture as it is in the file. */
        private val PICTURE_KEEPING_REASONS =
            setOf(
                "ContainerNotSupported",
                "AudioCodecNotSupported",
                "AudioChannelsNotSupported",
                "AudioProfileNotSupported",
                "AudioSampleRateNotSupported",
                "AudioBitDepthNotSupported",
                "AudioBitrateNotSupported",
                "AudioIsExternal",
                "UnknownAudioStreamInfo",
                "SecondaryAudioNotSupported",
            )

        /** Dolby Vision profiles whose base layer is HEVC and which the TV's decoders take. */
        private val HEVC_PROFILES = setOf(5, 7, 8)

        /**
         * The hint for [source] as the server will send it from [mediaUrl], or null when the
         * picture is not Dolby Vision or the server changes it: re-encoded, or its Dolby Vision
         * stripped (the server says `VideoRangeTypeNotSupported` when it strips).
         */
        fun forSource(
            source: MediaSourceInfo,
            mediaUrl: String,
        ): DolbyVisionHint? {
            val video = source.mediaStreams?.firstOrNull { it.type == MediaStreamType.VIDEO } ?: return null
            if (!video.codec.equals("hevc", ignoreCase = true)) return null
            val profile = video.dvProfile ?: return null
            val level = video.dvLevel ?: return null
            if (profile !in HEVC_PROFILES || level !in 1..13) return null
            if (video.rpuPresentFlag == 0) return null
            if (!keepsPicture(mediaUrl)) return null
            return DolbyVisionHint("dvh1.%02d.%02d".format(profile, level))
        }

        /**
         * True when the server copies the picture: a static file, or a stream whose
         * `TranscodeReasons` are all about the container or the audio.
         */
        internal fun keepsPicture(mediaUrl: String): Boolean {
            val uri = Uri.parse(mediaUrl)
            if (uri.getQueryParameter("static").equals("true", ignoreCase = true)) return true
            if (uri.getQueryParameter("AllowVideoStreamCopy").equals("false", ignoreCase = true)) return false
            val reasons =
                uri.queryParameterNames
                    .firstOrNull { it.equals("TranscodeReasons", ignoreCase = true) }
                    ?.let { uri.getQueryParameter(it) }
                    ?.split(',')
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    .orEmpty()
            return reasons.all { it in PICTURE_KEEPING_REASONS }
        }
    }
}
