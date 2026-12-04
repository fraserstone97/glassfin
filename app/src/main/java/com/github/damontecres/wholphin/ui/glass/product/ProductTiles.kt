package com.github.damontecres.wholphin.ui.glass.product

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.ExtrasItem
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.Chapter
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.glass.GlassColors
import com.github.damontecres.wholphin.ui.glass.GlassImage
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.Lockup
import com.github.damontecres.wholphin.ui.glass.LockupShape
import com.github.damontecres.wholphin.ui.glass.TileArt
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.formatRuntime
import com.github.damontecres.wholphin.ui.glass.glassUrl
import com.github.damontecres.wholphin.ui.glass.progressBar
import com.github.damontecres.wholphin.ui.glass.progressFraction
import com.github.damontecres.wholphin.ui.glass.semibold
import org.jellyfin.sdk.model.extensions.ticks

/** Height under an episode still for Apple's episode text (tag, title, two lines, duration). */
const val EPISODE_TEXT_H = 18 + 28 + 36 + 2 * 30 + 6 + 28

/** Apple's episode lockup: the still, then "EPISODE 3", title, two lines of description, "54 min". */
@Composable
fun EpisodeTile(
    item: BaseItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    shape: LockupShape = LockupShape.Landscape,
) {
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current.density
    val url =
        remember(item.id) {
            imageUrlService.glassUrl(item, TileArt.Landscape, (shape.w * 1.1f * density / 2f).toInt(), (shape.h * 1.1f * density / 2f).toInt())
        }
    val dto = item.data
    Column(modifier = modifier.width(shape.w.ap)) {
        Lockup(
            shape = shape,
            onClick = onClick,
            onLongClick = onLongClick,
            onFocus = onFocus,
            reserveCaption = false,
            description = listOfNotNull(dto.indexNumber?.let { "Episode $it" }, item.name).joinToString(", "),
            focusRequester = focusRequester,
        ) {
            Box(Modifier.fillMaxSize().progressBar(item.progressFraction())) {
                GlassImage(url)
                if (item.played) WatchedMark(Modifier.align(Alignment.TopEnd).padding(14.ap))
            }
        }
        Column(modifier = Modifier.padding(top = 18.ap)) {
            val tag =
                when {
                    dto.indexNumber == null -> "SPECIAL"
                    dto.indexNumberEnd != null -> "EPISODES ${dto.indexNumber}–${dto.indexNumberEnd}"
                    else -> "EPISODE ${dto.indexNumber}"
                }
            Text(tag, style = GlassType.Caption3.semibold, color = GlassColors.LabelSecondary, maxLines = 1)
            Text(
                text = item.name ?: "",
                style = GlassType.Body.semibold,
                color = GlassColors.Label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = dto.overview ?: "",
                style = GlassType.Caption2,
                color = GlassColors.LabelSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                minLines = 2,
                modifier = Modifier.padding(top = 2.ap),
            )
            val runtime = formatRuntime(dto.runTimeTicks?.ticks)
            Text(
                text = runtime ?: "",
                style = GlassType.Caption3,
                color = GlassColors.LabelSecondary,
                maxLines = 1,
                modifier = Modifier.padding(top = 6.ap),
            )
        }
    }
}

/** A small white disc with a tick, Apple's "watched" mark on stills. */
@Composable
fun WatchedMark(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .size(34.ap)
                .background(Color.White.copy(alpha = 0.9f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = rememberVectorPainter(Icons.Filled.Check),
            contentDescription = "Watched",
            tint = Color.Black,
            modifier = Modifier.size(24.ap),
        )
    }
}

/** Cast & Crew: a circle with the name under it and the character or job under that. */
@Composable
fun PersonTile(
    person: Person,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val shape = LockupShape.Person
    val density = LocalDensity.current.density
    val url = remember(person.imageUrl) { person.imageUrl?.sized((shape.w * 1.1f * density / 2f).toInt()) }
    Lockup(
        shape = shape,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocus = onFocus,
        caption = person.name ?: "",
        subcaption = person.role?.takeIf { it.isNotBlank() } ?: " ",
        captionAlways = true,
        captionAlign = TextAlign.Center,
        description = listOfNotNull(person.name, person.role).joinToString(", "),
        focusRequester = focusRequester,
        modifier = modifier,
    ) {
        Box(Modifier.fillMaxSize().background(Color(0xFF3A3A3C)), contentAlignment = Alignment.Center) {
            Icon(
                painter = rememberVectorPainter(Icons.Filled.Person),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.35f),
                modifier = Modifier.size(120.ap),
            )
            GlassImage(url)
        }
    }
}

/** Adds Jellyfin's resize parameters to a bare image URL. */
private fun String.sized(px: Int): String {
    val sep = if (contains('?')) '&' else '?'
    return "$this${sep}fillWidth=$px&fillHeight=$px&quality=90"
}

/** Bonus Content: an extra (or a group of them) with its title on focus. */
@Composable
fun ExtraTile(
    extra: ExtrasItem,
    onClick: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    Lockup(
        shape = LockupShape.Landscape,
        onClick = onClick,
        onFocus = onFocus,
        caption = extra.title,
        focusRequester = focusRequester,
        modifier = modifier,
    ) {
        val fraction = (extra.playedPercentage / 100.0).toFloat().takeIf { it > 0f && it < 1f }
        Box(Modifier.fillMaxSize().background(Color(0xFF2A2A2C)).progressBar(fraction)) {
            GlassImage(extra.imageUrl)
            if (extra.isPlayed) WatchedMark(Modifier.align(Alignment.TopEnd).padding(14.ap))
        }
    }
}

/** A chapter: the frame at that point, its name and start time on focus. */
@Composable
fun ChapterTile(
    chapter: Chapter,
    imageUrl: String?,
    onClick: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val time =
        chapter.position.toComponents { h, m, s, _ ->
            if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
        }
    Lockup(
        shape = LockupShape.LandscapeSmall,
        onClick = onClick,
        onFocus = onFocus,
        caption = chapter.name?.takeIf { it.isNotBlank() } ?: time,
        subcaption = time,
        captionAlways = true,
        focusRequester = focusRequester,
        modifier = modifier,
    ) {
        Box(Modifier.fillMaxSize().background(Color(0xFF2A2A2C))) {
            GlassImage(imageUrl)
        }
    }
}

/**
 * Apple's About card: a glass platter with the title and the start of the description; selecting
 * it shows all of it.
 */
@Composable
fun AboutCard(
    title: String,
    text: String,
    onClick: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    Lockup(
        shape = LockupShape.Landscape,
        widthPx = 860,
        heightPx = 280,
        onClick = onClick,
        onFocus = onFocus,
        reserveCaption = false,
        description = title,
        focusRequester = focusRequester,
        modifier = modifier,
    ) { state ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFF242426))
                    .padding(horizontal = 34.ap, vertical = 28.ap),
        ) {
            Text(title, style = GlassType.Callout.semibold, color = GlassColors.Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = text,
                style = GlassType.Caption1,
                color = GlassColors.Description,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 12.ap),
            )
        }
    }
}

/** A ratings card: big score and its source, beside About. */
@Composable
fun RatingCard(
    score: String,
    label: String,
    onClick: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Lockup(
        shape = LockupShape.Landscape,
        widthPx = 410,
        heightPx = 280,
        onClick = onClick,
        onFocus = onFocus,
        reserveCaption = false,
        description = "$label $score",
        modifier = modifier,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFF242426))
                    .padding(horizontal = 34.ap, vertical = 28.ap),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(score, style = GlassType.Title2.semibold, color = GlassColors.Label, maxLines = 1)
            Text(label, style = GlassType.Caption1, color = GlassColors.LabelSecondary, maxLines = 2, textAlign = TextAlign.Center)
        }
    }
}

/**
 * Wholphin's Trailer button as a glass circle: one trailer plays at once (a local one in the
 * player, a YouTube one in the YouTube app, as Wholphin does); several open a menu to pick from.
 */
@Composable
fun TrailerCircleButton(
    trailers: List<Trailer>,
    trailerOnClick: (Trailer) -> Unit,
) {
    if (trailers.isEmpty()) return
    var choosing by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    com.github.damontecres.wholphin.ui.glass.GlassCircleButton(
        icon = com.github.damontecres.wholphin.ui.glass.GlassIcons.Film,
        description = if (trailers.size == 1) "Trailer" else "Trailers",
        onClick = {
            if (trailers.size == 1) trailerOnClick(trailers.first()) else choosing = true
        },
        sizePx = 66,
    )
    if (choosing) {
        com.github.damontecres.wholphin.ui.components.TrailerDialog(
            onDismissRequest = { choosing = false },
            trailers = trailers,
            onClick = {
                choosing = false
                trailerOnClick(it)
            },
        )
    }
}

