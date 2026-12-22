package com.github.damontecres.wholphin.ui.glass.product

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.ExtrasItem
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.Chapter
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.timeRemaining
import com.github.damontecres.wholphin.ui.glass.FootBlurred
import com.github.damontecres.wholphin.ui.glass.GlassColors
import com.github.damontecres.wholphin.ui.glass.GlassFocusState
import com.github.damontecres.wholphin.ui.glass.GlassImage
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.Lockup
import com.github.damontecres.wholphin.ui.glass.LockupShape
import com.github.damontecres.wholphin.ui.glass.PersonPicture
import com.github.damontecres.wholphin.ui.glass.TileArt
import com.github.damontecres.wholphin.ui.glass.TileFooter
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.artSize
import com.github.damontecres.wholphin.ui.glass.formatRuntime
import com.github.damontecres.wholphin.ui.glass.glassUrl
import com.github.damontecres.wholphin.ui.glass.progressBar
import com.github.damontecres.wholphin.ui.glass.progressFraction
import com.github.damontecres.wholphin.ui.glass.semibold
import coil3.transform.Transformation
import org.jellyfin.sdk.model.extensions.ticks

/** The gap under a still, and the inset of the text in its card. */
private const val EPISODE_CARD_GAP = 12
private const val EPISODE_CARD_PAD = 14

/** Height under an episode still for Apple's episode card (tag, title, two lines, date). */
const val EPISODE_TEXT_H = EPISODE_CARD_GAP + 2 * EPISODE_CARD_PAD + 28 + 36 + 2 + 2 * 30 + 6 + 28

/**
 * Apple's episode lockup: the still with its length (and progress) on it, then "EPISODE 3", title,
 * two lines of description and the date, on a pale card while the episode has focus.
 */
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
    val artSize = shape.artSize(LocalDensity.current.density)
    val url = remember(item.id, artSize) { imageUrlService.glassUrl(item, TileArt.Landscape, artSize.width, artSize.height) }
    val dto = item.data
    val state = remember { GlassFocusState() }
    Column(modifier = modifier.width(shape.w.ap)) {
        Lockup(
            shape = shape,
            state = state,
            onClick = onClick,
            onLongClick = onLongClick,
            onFocus = onFocus,
            reserveCaption = false,
            description = listOfNotNull(dto.indexNumber?.let { "Episode $it" }, item.name).joinToString(", "),
            focusRequester = focusRequester,
            fill = false,
        ) {
            Box(Modifier.fillMaxSize()) {
                TileArtOrGrey(url, GlassColors.Placeholder, decodeSize = artSize, transformations = FootBlurred)
                val started = (dto.userData?.playbackPositionTicks ?: 0) > 0
                TileFooter(
                    text = formatRuntime(dto.timeRemaining?.takeIf { started } ?: dto.runTimeTicks?.ticks),
                    progress = item.progressFraction(),
                )
                if (item.played) WatchedMark(Modifier.align(Alignment.TopEnd).padding(14.ap))
            }
        }
        Column(
            modifier =
                Modifier
                    .padding(top = EPISODE_CARD_GAP.ap)
                    .graphicsLayer { translationY = shape.halfHeightGrowth * state.lift * density / 2f }
                    .fillMaxWidth()
                    .drawBehind {
                        val f = state.focus
                        if (f > 0f) drawRoundRect(Color.White, cornerRadius = CornerRadius(20f * density / 2f), alpha = 0.14f * f)
                    }.padding(horizontal = 18.ap, vertical = EPISODE_CARD_PAD.ap),
        ) {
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
            Text(
                text = dto.premiereDate?.appleDate() ?: "",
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
    val artSize = shape.artSize(LocalDensity.current.density)
    val url = remember(person.imageUrl, artSize) { person.imageUrl?.sized(artSize.width, artSize.height) }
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
        fill = false,
    ) {
        PersonPicture(name = person.name, url = url, decodeSize = artSize)
    }
}

/** Adds Jellyfin's resize parameters to a bare image URL. */
private fun String.sized(
    w: Int,
    h: Int,
): String {
    val sep = if (contains('?')) '&' else '?'
    return "$this${sep}fillWidth=$w&fillHeight=$h&quality=90"
}

/**
 * A tile's picture over [grey] while it loads (so the tile needs no fill of its own), or just the
 * grey when there's no picture.
 */
@Composable
private fun TileArtOrGrey(
    url: String?,
    grey: Color,
    decodeSize: IntSize? = null,
    transformations: List<Transformation> = emptyList(),
) {
    if (url != null) {
        GlassImage(url, placeholder = grey, decodeSize = decodeSize, transformations = transformations)
    } else {
        Box(Modifier.fillMaxSize().background(grey))
    }
}

/** The grey under extras and chapter frames until they arrive. */
private val FrameGrey = Color(0xFF2A2A2C)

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
        fill = false,
    ) {
        val fraction = (extra.playedPercentage / 100.0).toFloat().takeIf { it > 0f && it < 1f }
        Box(Modifier.fillMaxSize().progressBar(fraction)) {
            TileArtOrGrey(extra.imageUrl, FrameGrey)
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
        // An unnamed chapter is "Chapter 3", so its time isn't shown twice.
        caption = chapter.name?.takeIf { it.isNotBlank() } ?: "Chapter ${chapter.index + 1}",
        subcaption = time,
        captionAlways = true,
        focusRequester = focusRequester,
        modifier = modifier,
        fill = false,
    ) {
        TileArtOrGrey(imageUrl, FrameGrey)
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
        // Its own platter is opaque.
        fill = false,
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
        // Its own platter is opaque.
        fill = false,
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
