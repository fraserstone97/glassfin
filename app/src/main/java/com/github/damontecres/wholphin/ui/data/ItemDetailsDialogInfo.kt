package com.github.damontecres.wholphin.ui.data

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.studioNames
import com.github.damontecres.wholphin.ui.formatBytes
import com.github.damontecres.wholphin.ui.glass.DOT
import com.github.damontecres.wholphin.ui.glass.GlassInfoSheet
import com.github.damontecres.wholphin.ui.glass.SheetGroup
import com.github.damontecres.wholphin.ui.glass.SheetSection
import com.github.damontecres.wholphin.ui.glass.formatRuntime
import com.github.damontecres.wholphin.ui.glass.product.appleDate
import com.github.damontecres.wholphin.ui.util.StreamFormatting
import com.github.damontecres.wholphin.util.languageName
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.VideoRangeType
import org.jellyfin.sdk.model.extensions.ticks
import java.time.LocalDateTime
import java.util.Locale

data class ItemDetailsDialogInfo(
    val title: String,
    val overview: String?,
    val genres: List<String>,
    val files: List<MediaSourceInfo>,
    val studios: List<String> = emptyList(),
    val lastPlayed: LocalDateTime? = null,
) {
    constructor(item: BaseItem) : this(
        title = item.name ?: "",
        overview = item.data.overview,
        genres = item.data.genres.orEmpty(),
        files = item.data.mediaSources.orEmpty(),
        studios = item.studioNames,
        lastPlayed = item.data.userData?.lastPlayedDate,
    )
}

/**
 * The full description an About card opens (Apple's text sheet), with the file's details under it:
 * format, video, each audio and subtitle track.
 */
@Composable
fun ItemDetailsDialog(
    info: ItemDetailsDialogInfo,
    showFilePath: Boolean,
    onDismissRequest: () -> Unit,
) {
    val resources = LocalResources.current
    val sections = remember(info, showFilePath) { fileSections(resources, info, showFilePath) }
    GlassInfoSheet(
        title = info.title,
        subtitle =
            listOf(info.genres.take(3).joinToString(", "), info.studios.take(2).joinToString(", "))
                .filter { it.isNotBlank() }
                .joinToString(DOT),
        body = info.overview,
        sections = sections,
        onDismissRequest = onDismissRequest,
    )
}

private fun fileSections(
    resources: Resources,
    info: ItemDetailsDialogInfo,
    showFilePath: Boolean,
): List<SheetSection> {
    val withStreams = info.files.filter { !it.mediaStreams.isNullOrEmpty() }
    val sections =
        withStreams.mapIndexed { index, source ->
            val streams = source.mediaStreams.orEmpty()
            val videos = streams.filter { it.type == MediaStreamType.VIDEO }
            val audios = streams.filter { it.type == MediaStreamType.AUDIO }
            val subs = streams.filter { it.type == MediaStreamType.SUBTITLE }
            val groups =
                buildList {
                    add(SheetGroup("Format", formatLines(source)))
                    if (index == 0) info.lastPlayed?.let { add(SheetGroup("Last Played", listOf(it.appleDate()))) }
                    if (showFilePath) {
                        add(SheetGroup("Location", listOfNotNull(source.path, source.id?.let { "ID $it" })))
                    }
                    videos.forEachIndexed { i, v -> add(SheetGroup(titleIndex("Video", i, videos.size), videoLines(resources, v))) }
                    audios.forEachIndexed { i, a -> add(SheetGroup(titleIndex("Audio", i, audios.size), audioLines(resources, a))) }
                    subs.forEachIndexed { i, s ->
                        add(SheetGroup(titleIndex("Subtitles", i, subs.size), subtitleLines(s, showFilePath)))
                    }
                }.filter { it.lines.isNotEmpty() }
            SheetSection(titleIndex("File", index, withStreams.size), groups)
        }
    if (sections.isNotEmpty()) return sections
    // No file details (series, people): just when it was last played.
    return info.lastPlayed
        ?.let { listOf(SheetSection("Information", listOf(SheetGroup("Last Played", listOf(it.appleDate()))))) }
        .orEmpty()
}

fun titleIndex(
    title: String,
    index: Int,
    total: Int,
) = if (total > 1) {
    "$title ${index + 1}"
} else {
    title
}

private fun formatLines(source: MediaSourceInfo): List<String> =
    listOfNotNull(
        source.container?.uppercase(),
        source.size?.let { formatBytes(it) },
        source.bitrate?.let { bitrate(it) },
        formatRuntime(source.runTimeTicks?.ticks),
    )

private fun videoLines(
    resources: Resources,
    v: MediaStream,
): List<String> =
    buildList {
        v.title?.takeIf { it.isNotBlank() }?.let { add(it) }
        if (v.width != null && v.height != null) {
            val w = v.width!!
            val h = v.height!!
            add(
                listOfNotNull(
                    "$w × $h",
                    aspectRatio(w, h),
                    "Interlaced".takeIf { v.isInterlaced },
                    "Anamorphic".takeIf { v.isAnamorphic == true },
                ).joinToString(DOT),
            )
        }
        listOfNotNull(v.codec?.uppercase(), v.profile, v.level?.let { "Level ${it.toInt()}" })
            .takeIf { it.isNotEmpty() }
            ?.let { add(it.joinToString(DOT)) }
        val range =
            StreamFormatting.formatVideoRange(resources, v.videoRange, v.videoRangeType, v.videoDoViTitle)
                ?: if (v.videoRangeType == VideoRangeType.SDR) "SDR" else null
        listOfNotNull(range, v.bitDepth?.let { "$it-bit" }, v.pixelFormat)
            .takeIf { it.isNotEmpty() }
            ?.let { add(it.joinToString(DOT)) }
        listOfNotNull(
            v.averageFrameRate?.let { String.format(Locale.UK, "%.3f fps", it) },
            v.bitRate?.let { bitrate(it) },
        ).takeIf { it.isNotEmpty() }
            ?.let { add(it.joinToString(DOT)) }
        listOfNotNull(v.colorSpace, v.colorTransfer, v.colorPrimaries)
            .takeIf { it.isNotEmpty() }
            ?.let { add("Colour " + it.joinToString(" / ")) }
        v.videoDoViTitle?.takeIf { it.isNotBlank() }?.let { add(it) }
        listOfNotNull(v.refFrames?.let { if (it == 1) "1 ref frame" else "$it ref frames" }, v.nalLengthSize?.let { "NAL $it" })
            .takeIf { it.isNotEmpty() }
            ?.let { add(it.joinToString(DOT)) }
    }

private fun audioLines(
    resources: Resources,
    a: MediaStream,
): List<String> =
    buildList {
        a.title?.takeIf { it.isNotBlank() }?.let { add(it) }
        a.language?.let { add(languageName(it)) }
        a.codec?.let { codec ->
            add(codecLine(StreamFormatting.formatAudioCodec(resources, codec, a.profile), codec))
        }
        listOfNotNull(a.channelLayout, a.channels?.let { "$it ch" })
            .takeIf { it.isNotEmpty() }
            ?.let { add(it.joinToString(DOT)) }
        listOfNotNull(a.bitRate?.let { bitrate(it) }, a.sampleRate?.let { "$it Hz" })
            .takeIf { it.isNotEmpty() }
            ?.let { add(it.joinToString(DOT)) }
        if (a.isDefault) add("Default")
    }

private fun subtitleLines(
    s: MediaStream,
    showPath: Boolean,
): List<String> =
    buildList {
        s.title?.takeIf { it.isNotBlank() }?.let { add(it) }
        s.language?.let { add(languageName(it)) }
        s.codec?.let { codec ->
            add(codecLine(StreamFormatting.formatSubtitleCodec(codec), codec))
        }
        listOfNotNull(
            "Default".takeIf { s.isDefault },
            "Forced".takeIf { s.isForced },
            "External".takeIf { s.isExternal },
            (s.localizedHearingImpaired ?: "SDH").takeIf { s.isHearingImpaired },
        ).takeIf { it.isNotEmpty() }
            ?.let { add(it.joinToString(DOT)) }
        if (showPath) s.path?.let { add(it) }
    }

/** "TrueHD", "SRT (subrip)": the friendly name, with the codec when it says something else. */
private fun codecLine(
    name: String?,
    codec: String,
): String =
    when {
        name == null -> codec.uppercase()
        name.equals(codec, true) -> name
        else -> "$name ($codec)"
    }

/** "28.1 Mbps", "640 kbps". */
private fun bitrate(bps: Int): String =
    if (bps >= 1_000_000) {
        String.format(Locale.UK, "%.1f Mbps", bps / 1_000_000.0)
    } else {
        "${(bps + 500) / 1000} kbps"
    }

private fun aspectRatio(
    width: Int,
    height: Int,
): String {
    val g = gcd(width, height)
    return "${width / g}:${height / g}"
}

private tailrec fun gcd(
    a: Int,
    b: Int,
): Int = if (b == 0) a else gcd(b, a % b)
