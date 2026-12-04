package com.github.damontecres.wholphin.util.audio

import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType

/**
 * Glassfin: when sound goes out in stereo anyway, a film's own stereo mix beats a downmix of its
 * surround track. Some releases carry both, with the surround one marked default and the stereo
 * one titled, for example, "Original Dolby Stereo Mix" or "FLAC 2.0 (Original)".
 *
 * A stereo track only counts when its title says it is a mix of the film, it is not a commentary
 * or the like, it is good quality, and its title is the only one of its kind (two tracks both
 * called "DD 2.0" are probably the film and a commentary, and there's no telling which).
 */
object OriginalStereoMix {
    private val NOT_THE_FILM = Regex("comment|descri|isolated|score|narrat", RegexOption.IGNORE_CASE)
    private val SAYS_MIX =
        Regex("""stereo|\b2\.0\b|original|dolby surround|pro ?logic|\bmix\b""", RegexOption.IGNORE_CASE)
    private const val MIN_LOSSY_BITRATE = 224_000

    /**
     * The film's own stereo mix to play instead of [chosen], or null to keep [chosen]: [chosen]
     * must be surround, and the stereo track in the same language.
     */
    fun find(
        chosen: MediaStream,
        candidates: List<MediaStream>,
    ): MediaStream? {
        if ((chosen.channels ?: 0) <= 2) return null
        val stereo =
            candidates.filter {
                it.type == MediaStreamType.AUDIO &&
                    it.index != chosen.index &&
                    (it.channels ?: 0) in 1..2 &&
                    it.language == chosen.language &&
                    it.title?.contains(NOT_THE_FILM) != true
            }
        return stereo
            .filter { track ->
                val title = track.title?.trim().orEmpty()
                title.contains(SAYS_MIX) &&
                    (isLossless(track) || (track.bitRate ?: 0) >= MIN_LOSSY_BITRATE) &&
                    stereo.count { it.title?.trim().equals(title, ignoreCase = true) } == 1
            }.maxWithOrNull(compareBy<MediaStream> { isLossless(it) }.thenBy { it.bitRate ?: 0 })
    }

    private fun isLossless(track: MediaStream): Boolean {
        val codec = track.codec?.lowercase() ?: return false
        return codec in setOf("flac", "alac", "truehd", "mlp") ||
            codec.startsWith("pcm") ||
            (codec == "dts" && track.profile?.contains("MA") == true)
    }
}
