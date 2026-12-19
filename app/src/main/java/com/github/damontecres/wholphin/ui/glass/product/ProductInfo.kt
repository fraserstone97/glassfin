package com.github.damontecres.wholphin.ui.glass.product

import android.content.res.Resources
import com.github.damontecres.wholphin.data.ChosenStreams
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.glass.DOT
import com.github.damontecres.wholphin.ui.glass.formatRuntime
import com.github.damontecres.wholphin.ui.glass.home.ratingLabel
import com.github.damontecres.wholphin.ui.util.StreamFormatting
import com.github.damontecres.wholphin.util.languageName
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PersonKind
import org.jellyfin.sdk.model.api.VideoRangeType
import org.jellyfin.sdk.model.extensions.ticks
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ReleasedFormat = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK)

/** "11 November 2016". */
fun LocalDateTime.appleDate(): String = format(ReleasedFormat)

private fun BaseItem.source(chosen: ChosenStreams?): MediaSourceInfo? = chosen?.source ?: data.mediaSources?.firstOrNull()

private fun MediaSourceInfo.streams(type: MediaStreamType): List<MediaStream> = mediaStreams.orEmpty().filter { it.type == type }

/**
 * Apple's outlined badges from the file Glassfin will play: 4K/HD, Dolby Vision/HDR10/HLG,
 * Dolby Atmos or the channel layout, CC/SDH and AD.
 */
fun BaseItem.mediaBadges(chosen: ChosenStreams?): List<String> {
    val source = source(chosen) ?: return emptyList()
    val video = chosen?.videoStream ?: source.streams(MediaStreamType.VIDEO).firstOrNull()
    val audios = source.streams(MediaStreamType.AUDIO)
    val subs = source.streams(MediaStreamType.SUBTITLE)
    return buildList {
        video?.let { v ->
            val w = v.width ?: 0
            val h = v.height ?: 0
            when {
                w > 2560 || h > 1440 -> add("4K")
                w >= 1280 || h >= 720 -> add("HD")
            }
            when (v.videoRangeType) {
                VideoRangeType.DOVI,
                VideoRangeType.DOVI_WITH_HDR10,
                VideoRangeType.DOVI_WITH_HLG,
                VideoRangeType.DOVI_WITH_SDR,
                -> add("Dolby Vision")

                VideoRangeType.HDR10_PLUS -> add("HDR10+")

                VideoRangeType.HDR10 -> add("HDR10")

                VideoRangeType.HLG -> add("HLG")

                else -> if (!v.videoDoViTitle.isNullOrBlank()) add("Dolby Vision")
            }
        }
        val atmos = audios.any { it.profile?.contains("Atmos", true) == true || it.title?.contains("Atmos", true) == true }
        val channels = audios.maxOfOrNull { it.channels ?: 0 } ?: 0
        when {
            atmos -> add("Dolby Atmos")
            channels >= 8 -> add("7.1")
            channels >= 6 -> add("5.1")
        }
        if (subs.isNotEmpty()) add(if (subs.any { it.isHearingImpaired }) "SDH" else "CC")
        if (audios.any { a -> listOf("descri", "commentary for the blind").any { a.title?.contains(it, true) == true } }) add("AD")
    }
}

/** "Starring" (three leads) and "Director" for the hero's bottom-right block. */
fun BaseItem.credits(): List<Pair<String, String>> {
    val people = data.people.orEmpty()
    val actors = people.filter { it.type == PersonKind.ACTOR && !it.name.isNullOrBlank() }.take(3).map { it.name!! }
    val directors = people.filter { it.type == PersonKind.DIRECTOR && !it.name.isNullOrBlank() }.take(2).map { it.name!! }
    val creators = people.filter { it.type == PersonKind.CREATOR && !it.name.isNullOrBlank() }.take(2).map { it.name!! }
    return buildList {
        if (actors.isNotEmpty()) add("Starring" to actors.joinToString(", "))
        if (directors.isNotEmpty()) {
            add((if (directors.size > 1) "Directors" else "Director") to directors.joinToString(", "))
        } else if (creators.isNotEmpty()) {
            add("Created by" to creators.joinToString(", "))
        }
    }
}

/**
 * Apple's Information rows, filled from Jellyfin. [officialRating] is false when the age rating
 * is unticked in Settings (Advanced > Ratings), which leaves out the "Rated" row.
 */
fun BaseItem.informationRows(
    resources: Resources,
    chosen: ChosenStreams?,
    officialRating: Boolean = true,
): List<Pair<String, String>> {
    val dto = data
    val source = source(chosen)
    return buildList {
        dto.studios
            ?.mapNotNull { it.name }
            ?.take(3)
            ?.takeIf { it.isNotEmpty() }
            ?.let { add((if (it.size > 1) "Studios" else "Studio") to it.joinToString(", ")) }
        dto.premiereDate?.let { add("Released" to it.appleDate()) }
        formatRuntime(dto.runTimeTicks?.ticks)?.let { add("Run Time" to it) }
        if (officialRating) dto.officialRating?.takeIf { it.isNotBlank() }?.let { add("Rated" to it.appleRating()) }
        dto.productionLocations
            ?.takeIf { it.isNotEmpty() }
            ?.let { add("Region of Origin" to it.take(3).joinToString(", ")) }
        if (source != null) {
            val video = chosen?.videoStream ?: source.streams(MediaStreamType.VIDEO).firstOrNull()
            video?.let { v ->
                val res =
                    if (v.width != null && v.height != null) {
                        StreamFormatting.resolutionString(v.width!!, v.height!!, v.isInterlaced)
                    } else {
                        null
                    }
                val range = StreamFormatting.formatVideoRange(resources, v.videoRange, v.videoRangeType, v.videoDoViTitle)
                listOfNotNull(res, range, v.codec?.uppercase()).joinToString(" ").takeIf { it.isNotBlank() }?.let { add("Video" to it) }
            }
            source
                .streams(MediaStreamType.AUDIO)
                .map { a ->
                    listOfNotNull(
                        languageName(a.language),
                        StreamFormatting.formatAudioCodec(resources, a.codec, a.profile),
                        a.channelLayout,
                    ).joinToString(" ")
                }.distinct()
                .takeIf { it.isNotEmpty() }
                ?.let { add("Audio" to it.take(4).joinToString(", ")) }
            source
                .streams(MediaStreamType.SUBTITLE)
                .map { languageName(it.language) }
                .distinct()
                .takeIf { it.isNotEmpty() }
                ?.let { add("Subtitles" to it.take(6).joinToString(", ")) }
        }
        val writers = dto.people.orEmpty().filter { it.type == PersonKind.WRITER }.mapNotNull { it.name }.distinct().take(3)
        if (writers.isNotEmpty()) add((if (writers.size > 1) "Writers" else "Writer") to writers.joinToString(", "))
    }
}

/** "2016 · 1 hr 57 min" for films; series and episodes use their own. */
fun joinDots(vararg parts: String?): String = parts.filterNotNull().filter { it.isNotBlank() }.joinToString(DOT)

/**
 * "GB-12A" → "12A": Jellyfin keeps the country prefix, Apple shows the rating alone. US ratings
 * such as "PG-13", "TV-14" and "NC-17" stay whole (the same rule as the hero's rating box).
 */
fun String.appleRating(): String = ratingLabel(this)
