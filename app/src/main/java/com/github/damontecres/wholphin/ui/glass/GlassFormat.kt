package com.github.damontecres.wholphin.ui.glass

import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.WholphinApplication
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.timeRemaining
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.extensions.ticks
import kotlin.time.Duration

/** Apple's separator in metadata lines. */
const val DOT = " · "

/** "2 hr 49 min", "54 min", "1 hr" as the tvOS 26 product page writes them. */
fun formatRuntime(d: Duration?): String? {
    if (d == null || d.inWholeMinutes <= 0) return null
    val h = d.inWholeHours
    val m = d.inWholeMinutes % 60
    return when {
        h > 0 && m > 0 -> "$h hr $m min"
        h > 0 -> "$h hr"
        else -> "$m min"
    }
}

/** "23 min left", "1 hr 12 min left". */
fun formatRemaining(d: Duration?): String? = formatRuntime(d)?.let { "$it left" }

/** "S1, E2" (Apple's "Resume S1, E2"). */
fun BaseItemDto.appleSeasonEpisode(): String? {
    val s = parentIndexNumber
    val e = indexNumber ?: return null
    return if (s != null) "S$s, E$e" else "E$e"
}

/**
 * "Movie", "TV Show", "Episode", "Collection" as Apple labels kinds ("Film" where Apple's own
 * apps say so, such as the UK, from the app's strings).
 */
fun BaseItemKind.appleKind(): String? =
    when (this) {
        BaseItemKind.MOVIE -> WholphinApplication.instance.resources.getQuantityString(R.plurals.movies, 1)
        BaseItemKind.SERIES -> "TV Show"
        BaseItemKind.EPISODE -> "Episode"
        BaseItemKind.SEASON -> "Season"
        BaseItemKind.BOX_SET -> "Collection"
        BaseItemKind.PERSON -> "Person"
        BaseItemKind.MUSIC_ALBUM -> "Album"
        BaseItemKind.MUSIC_VIDEO -> "Music Video"
        BaseItemKind.VIDEO -> "Video"
        BaseItemKind.TV_CHANNEL -> "Channel"
        else -> null
    }

/** "Movie · Action · Thriller" (kind and up to two genres). */
fun BaseItemDto.headerLine(maxGenres: Int = 2): String =
    buildList {
        type.appleKind()?.let { add(it) }
        genres.orEmpty().take(maxGenres).forEach { add(it) }
    }.joinToString(DOT)

/** "2023 · 2 hr 49 min" or "2019–2024 · 3 Seasons". */
fun BaseItemDto.metadataLine(seasonCount: Int? = null): String =
    buildList {
        when (type) {
            BaseItemKind.SERIES -> {
                val start = productionYear
                val end = endDate?.year
                when {
                    start != null && status == "Continuing" -> add("$start–")
                    start != null && end != null && end != start -> add("$start–$end")
                    start != null -> add(start.toString())
                }
                seasonCount?.takeIf { it > 0 }?.let { add(if (it == 1) "1 Season" else "$it Seasons") }
            }

            BaseItemKind.EPISODE -> {
                premiereDate?.let { add("${it.dayOfMonth} ${it.month.name.lowercase().replaceFirstChar { c -> c.uppercase() }.take(3)} ${it.year}") }
                formatRuntime(runTimeTicks?.ticks)?.let { add(it) }
            }

            else -> {
                productionYear?.let { add(it.toString()) }
                formatRuntime(runTimeTicks?.ticks)?.let { add(it) }
            }
        }
    }.joinToString(DOT)

/**
 * Subtitle for Continue Watching / Up Next tiles: "S2, E3 · 24 min left", "S2, E4",
 * "1 hr 12 min left".
 */
fun BaseItem.upNextSubtitle(): String? {
    val remaining = data.timeRemaining?.takeIf { data.userData?.playbackPositionTicks ?: 0 > 0 }
    return buildList {
        if (type == BaseItemKind.EPISODE) data.appleSeasonEpisode()?.let { add(it) }
        formatRemaining(remaining)?.let { add(it) }
    }.joinToString(DOT).ifBlank { null }
}

/** Title for a tile: the series name for episodes. */
fun BaseItem.tileTitle(): String = (if (type == BaseItemKind.EPISODE) data.seriesName else null) ?: name ?: ""

/** 0..1 playback progress, or null when not started. */
fun BaseItem.progressFraction(): Float? {
    val pos = data.userData?.playbackPositionTicks ?: return null
    val total = data.runTimeTicks ?: return null
    if (pos <= 0 || total <= 0) return null
    return (pos.toFloat() / total).coerceIn(0f, 1f)
}
