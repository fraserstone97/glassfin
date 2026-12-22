package com.github.damontecres.wholphin.ui.glass.product

import com.github.damontecres.wholphin.ui.glass.bakedShade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.glass.GlassCircleButton
import com.github.damontecres.wholphin.ui.glass.GlassColors
import com.github.damontecres.wholphin.ui.glass.GlassFocusState
import com.github.damontecres.wholphin.ui.glass.GlassImage
import com.github.damontecres.wholphin.ui.glass.GlassMotion
import com.github.damontecres.wholphin.ui.glass.GlassShelf
import com.github.damontecres.wholphin.ui.glass.GlassStyle
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.ItemTile
import com.github.damontecres.wholphin.ui.glass.Lockup
import com.github.damontecres.wholphin.ui.glass.LockupShape
import com.github.damontecres.wholphin.ui.glass.PlaceholderTile
import com.github.damontecres.wholphin.ui.glass.TileArt
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.asp
import com.github.damontecres.wholphin.ui.glass.bold
import com.github.damontecres.wholphin.ui.glass.contentColor
import com.github.damontecres.wholphin.ui.glass.glassBody
import com.github.damontecres.wholphin.ui.glass.glassFocus
import com.github.damontecres.wholphin.ui.glass.glassPress
import com.github.damontecres.wholphin.ui.glass.glassUrl
import com.github.damontecres.wholphin.ui.glass.progressBar
import com.github.damontecres.wholphin.ui.glass.progressFraction
import com.github.damontecres.wholphin.ui.glass.semibold
import com.github.damontecres.wholphin.ui.glass.setup.GlassMonogram
import com.github.damontecres.wholphin.util.RowLoadingState
import org.jellyfin.sdk.model.api.ImageType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The person header's height: the first shelf sits fully below it. */
private const val PERSON_HERO_H = 450
private const val PORTRAIT = 280
private const val TEXT_W = 1000

private val BornFormat = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK)

/**
 * The Apple TV app's person page: a band tinted by the person's photo with the round portrait,
 * name and the start of the biography (select for all of it), then their films, shows and
 * guest episodes as shelves.
 */
@Composable
fun GlassPersonContent(
    person: BaseItem,
    birthdate: LocalDate?,
    deathdate: LocalDate?,
    birthPlace: String?,
    movies: RowLoadingState,
    series: RowLoadingState,
    episodes: RowLoadingState,
    onClickItem: (BaseItem) -> Unit,
    overviewOnClick: () -> Unit,
    favoriteOnClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bioFocus = remember { FocusRequester() }
    val firstShelfFocus = remember { FocusRequester() }
    val currentOnClickItem by rememberUpdatedState(onClickItem)
    // Each section keeps its focus requesters for as long as the page is open, so focus can go
    // back to the shelf and tile it was on after the shelves are rebuilt.
    val sectionFocus = remember { HashMap<String, FocusRequester>() }
    val tileFocus = remember { HashMap<String, FocusRequester>() }
    // Rebuilt only when a shelf's data changes, not when the person does (a favourite, say).
    val sections =
        remember(movies, series, episodes) {
            listOf(
                Triple("films", "Films", movies),
                Triple("shows", "TV Shows", series),
                Triple("episodes", "Episodes", episodes),
            ).filter { (_, _, st) -> st !is RowLoadingState.Success || st.items.isNotEmpty() }
                .filter { (_, _, st) -> st !is RowLoadingState.Error }
                .mapIndexed { i, (key, title, st) ->
                    val shape = if (key == "episodes") LockupShape.Landscape else LockupShape.Poster
                    val items: List<BaseItem?> = (st as? RowLoadingState.Success)?.items ?: List(6) { null }
                    ProductSection(
                        key,
                        focusRequester = sectionFocus.getOrPut(key) { FocusRequester() },
                        focusCentrePx = shelfCentre(shape),
                        tileFocus = tileFocus.getOrPut(key) { FocusRequester() },
                    ) { mod ->
                        GlassShelf(
                            title = title,
                            items = items,
                            shape = shape,
                            modifier = mod,
                            focusRequester = if (i == 0) firstShelfFocus else null,
                        ) { _, item, onFocus ->
                            if (key == "episodes" && item != null) {
                                GuestEpisodeTile(item = item, onClick = { currentOnClickItem(item) }, onFocus = onFocus)
                            } else if (item == null) {
                                PlaceholderTile(shape, Modifier.width(shape.w.ap))
                            } else {
                                ItemTile(item = item, shape = shape, onClick = { currentOnClickItem(it) }, onLongClick = null, onFocus = onFocus)
                            }
                        }
                    }
                }
        }

    GlassProductPage(
        backdropUrl = null,
        playFocus = if (sections.isNotEmpty()) firstShelfFocus else bioFocus,
        sections = sections,
        heroHeightPx = PERSON_HERO_H,
        firstSectionTopPx = null,
        modifier = modifier,
        hero = { mod ->
            PersonHero(
                person = person,
                birthdate = birthdate,
                deathdate = deathdate,
                birthPlace = birthPlace,
                bioFocus = bioFocus,
                overviewOnClick = overviewOnClick,
                favoriteOnClick = favoriteOnClick,
                modifier = mod,
            )
        },
    )
}

@Composable
private fun PersonHero(
    person: BaseItem,
    birthdate: LocalDate?,
    deathdate: LocalDate?,
    birthPlace: String?,
    bioFocus: FocusRequester,
    overviewOnClick: () -> Unit,
    favoriteOnClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current.density
    val tag = person.data.imageTags?.get(ImageType.PRIMARY)
    val portrait =
        remember(person.id, tag) {
            tag?.let {
                imageUrlService.glassUrl(person, TileArt.Poster, (PORTRAIT * 1.1f * density / 2f).toInt(), (PORTRAIT * 1.1f * density / 2f).toInt())
            }
        }
    // The band's tint: the photo, small and blurred by the server, stretched across (no live blur).
    val tint =
        remember(person.id, tag) {
            tag?.let {
                imageUrlService.getItemImageUrl(itemId = person.id, imageType = ImageType.PRIMARY, maxWidth = 160, blur = 24, tag = it)
            }
        }
    val name = person.name ?: ""
    val bio = person.data.overview?.trim()?.takeIf { it.isNotEmpty() }
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(PERSON_HERO_H.ap),
    ) {
        if (tint != null) {
            GlassImage(url = tint, contentScale = ContentScale.Crop, alignment = Alignment.Center, fadeMs = 300)
        } else {
            Box(Modifier.fillMaxSize().background(Color(0xFF2A2A2E)))
        }
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .bakedShade("person-fade") {
                        drawRect(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.35f),
                                0.6f to Color.Black.copy(alpha = 0.5f),
                                1f to GlassColors.Background,
                            ),
                        )
                    },
        )
        Row(
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .padding(top = 20.ap),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(56.ap),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(PORTRAIT.ap)
                        .clip(CircleShape)
                        .border(2.ap, Color.White.copy(alpha = 0.18f), CircleShape),
            ) {
                GlassMonogram(name = name, imageUrl = portrait, modifier = Modifier.fillMaxSize())
            }
            // Coming up from the shelves lands on the biography first, wherever the tile was.
            Column(modifier = Modifier.width(TEXT_W.ap).focusRestorer(bioFocus).focusGroup()) {
                BasicText(
                    text = name,
                    style = GlassType.Title1.bold,
                    color = { GlassColors.Label },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                lifeLine(birthdate, deathdate, birthPlace)?.let {
                    BasicText(
                        text = it,
                        style = GlassType.Caption1.semibold,
                        color = { GlassColors.LabelSecondary },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.ap),
                    )
                }
                Row(
                    modifier = Modifier.padding(top = 22.ap),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.ap),
                ) {
                    if (bio != null) {
                        BioBlock(text = bio, onClick = overviewOnClick, focusRequester = bioFocus, modifier = Modifier.weight(1f))
                    }
                    GlassCircleButton(
                        style = GlassStyle.Inset,
                        icon = if (person.favorite) Icons.Filled.Check else Icons.Filled.Add,
                        description = if (person.favorite) "In Favourites" else "Add to Favourites",
                        onClick = favoriteOnClick,
                        sizePx = 66,
                        focusRequester = if (bio == null) bioFocus else null,
                    )
                }
            }
        }
    }
}

/**
 * The start of the biography: plain text at rest; focused, it lifts onto a white plate (tvOS's
 * focusable text) and selecting it opens the full text.
 */
@Composable
private fun BioBlock(
    text: String,
    onClick: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val state = remember { GlassFocusState() }
    Box(
        modifier =
            modifier
                // The plate's padding hangs outside the text column, so the text lines up with the name.
                .offset(x = (-24).ap)
                .semantics {
                    role = Role.Button
                    contentDescription = "Biography"
                    onClick { onClick(); true }
                }.glassPress(state, onClick, null)
                .glassFocus(state, GlassMotion.BUTTON_IN_MS, GlassMotion.BUTTON_OUT_MS)
                .focusRequester(focusRequester)
                .focusable()
                .glassBody(state, GlassStyle.Clear, 20f)
                .padding(horizontal = 24.ap, vertical = 14.ap),
    ) {
        BasicText(
            text = text,
            style = GlassType.Caption1.copy(lineHeight = 30.asp),
            color = { if (state.isFocused) state.contentColor() else GlassColors.Description },
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** "Born 3 March 1970 (age 56) · Leeds, England" or the span of a life. */
private fun lifeLine(
    birth: LocalDate?,
    death: LocalDate?,
    place: String?,
): String? {
    val dates =
        when {
            birth != null && death != null -> "${birth.format(BornFormat)} – ${death.format(BornFormat)} (aged ${birth.until(death).years})"
            birth != null -> "Born ${birth.format(BornFormat)} (age ${birth.until(LocalDate.now()).years})"
            death != null -> "Died ${death.format(BornFormat)}"
            else -> null
        }
    return listOfNotNull(dates, place?.takeIf { it.isNotBlank() }).joinToString(" · ").ifEmpty { null }
}

/** A guest appearance: the episode's still, with the show and episode under it on focus. */
@Composable
private fun GuestEpisodeTile(
    item: BaseItem,
    onClick: () -> Unit,
    onFocus: () -> Unit,
) {
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current.density
    val shape = LockupShape.Landscape
    val url =
        remember(item.id) {
            imageUrlService.glassUrl(item, TileArt.Landscape, (shape.w * 1.1f * density / 2f).toInt(), (shape.h * 1.1f * density / 2f).toInt())
        }
    val dto = item.data
    val episode =
        listOfNotNull(
            if (dto.parentIndexNumber != null && dto.indexNumber != null) "S${dto.parentIndexNumber}, E${dto.indexNumber}" else null,
            item.name,
        ).joinToString(" · ")
    Lockup(
        shape = shape,
        onClick = onClick,
        onFocus = onFocus,
        caption = dto.seriesName ?: item.name,
        subcaption = episode,
        captionAlways = true,
        description = listOfNotNull(dto.seriesName, episode).joinToString(", "),
    ) {
        Box(Modifier.fillMaxSize().progressBar(item.progressFraction())) {
            if (url != null) GlassImage(url) else Box(Modifier.fillMaxSize().background(GlassColors.Placeholder, RoundedCornerShape(shape.radius.ap)))
        }
    }
}
