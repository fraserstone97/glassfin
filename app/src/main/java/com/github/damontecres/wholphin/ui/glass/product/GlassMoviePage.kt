package com.github.damontecres.wholphin.ui.glass.product

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import com.github.damontecres.wholphin.data.ExtrasItem
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.preferences.DisplayToggle
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.detail.movie.MovieState
import com.github.damontecres.wholphin.ui.glass.DOT
import com.github.damontecres.wholphin.ui.glass.GlassStyle
import com.github.damontecres.wholphin.ui.glass.GlassButton
import com.github.damontecres.wholphin.ui.glass.GlassCircleButton
import com.github.damontecres.wholphin.ui.glass.GlassIcons
import com.github.damontecres.wholphin.ui.glass.GlassLayout
import com.github.damontecres.wholphin.ui.glass.GlassShelf
import com.github.damontecres.wholphin.ui.glass.LockupShape
import com.github.damontecres.wholphin.ui.glass.PosterTile
import com.github.damontecres.wholphin.ui.glass.TileArt
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.glassUrl
import com.github.damontecres.wholphin.ui.glass.headerLine
import com.github.damontecres.wholphin.ui.util.LocalInterfaceCustomization
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.extensions.ticks
import kotlin.time.Duration

/** Shelf header (20 + 38 + 14) plus the row's top bleed is where a shelf's tiles begin. */
const val SHELF_HEAD = 72

/** Where a shelf of [shape] tiles is centred, from the shelf's top. */
fun shelfCentre(shape: LockupShape): Int = SHELF_HEAD + shape.h / 2

/**
 * The Apple TV app's film page for a Jellyfin movie (or video): hero with Play/Resume, then
 * Trailers, Bonus Content, Chapters, Related, Cast & Crew, About and Information.
 */
@Composable
fun GlassMovieContent(
    movie: BaseItem,
    state: MovieState,
    playOnClick: (Duration) -> Unit,
    trailerOnClick: (Trailer) -> Unit,
    awaitTrailers: suspend () -> List<Trailer>,
    overviewOnClick: () -> Unit,
    favoriteOnClick: () -> Unit,
    moreOnClick: () -> Unit,
    onClickItem: (Int, BaseItem) -> Unit,
    onLongClickItem: (Int, BaseItem) -> Unit,
    onClickPerson: (Person) -> Unit,
    onLongClickPerson: (Int, Person) -> Unit,
    onClickExtra: (Int, ExtrasItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val imageUrlService = LocalImageUrlService.current
    val resources = LocalResources.current
    val density = LocalDensity.current.density
    val dto = movie.data
    val playFocus = remember { FocusRequester() }
    val resume = dto.userData?.playbackPositionTicks?.ticks ?: Duration.ZERO
    val backdrop =
        remember(movie.id) {
            imageUrlService.glassUrl(movie, TileArt.Backdrop, (GlassLayout.SCREEN_W * density / 2f).toInt(), (GlassLayout.SCREEN_H * density / 2f).toInt())
        }
    val toggles = LocalInterfaceCustomization.current.enabledDisplayToggles
    val badges = remember(movie, state.chosenStreams) { movie.mediaBadges(state.chosenStreams) }
    val credits = remember(movie) { movie.credits() }
    val info =
        remember(movie, state.chosenStreams, toggles) {
            movie.informationRows(resources, state.chosenStreams, officialRating = DisplayToggle.OFFICIAL_RATING in toggles)
        }
    // Read by the About card, so a refreshed film (new progress after playing) doesn't rebuild
    // every shelf.
    val currentMovie by rememberUpdatedState(movie)
    val currentOverviewOnClick by rememberUpdatedState(overviewOnClick)
    val focus = rememberSectionFocus()
    val extras = state.extras
    val chapters = state.chapters
    val similar = state.similar
    val people = state.people
    // Each section is kept until its own data changes, so a shelf that arrives later builds only
    // itself and the rest of the page is left alone.
    // Glassfin: no Trailers shelf (the trailer button by Play is enough)
    val extrasSection =
        remember(extras) {
            if (extras.isEmpty()) return@remember null
            focus.section("extras", focusCentrePx = shelfCentre(LockupShape.Landscape)) { mod ->
                GlassShelf(title = "Bonus Content", items = extras, shape = LockupShape.Landscape, modifier = mod) { i, e, onFocus ->
                    ExtraTile(extra = e, onClick = { onClickExtra(i, e) }, onFocus = onFocus)
                }
            }
        }
    val chaptersSection =
        remember(chapters) {
            if (chapters.isEmpty()) return@remember null
            focus.section("chapters", focusCentrePx = shelfCentre(LockupShape.LandscapeSmall)) { mod ->
                GlassShelf(title = "Chapters", items = chapters, shape = LockupShape.LandscapeSmall, modifier = mod) { _, c, onFocus ->
                    val url =
                        remember(c) {
                            imageUrlService.getItemImageUrl(
                                itemId = c.itemId,
                                imageType = ImageType.CHAPTER,
                                fillWidth = (LockupShape.LandscapeSmall.w * 1.1f * density / 2f).toInt(),
                                fillHeight = (LockupShape.LandscapeSmall.h * 1.1f * density / 2f).toInt(),
                                tag = c.tag,
                                imageIndex = c.index,
                            )
                        }
                    ChapterTile(chapter = c, imageUrl = url, onClick = { playOnClick(c.position) }, onFocus = onFocus)
                }
            }
        }
    val relatedSection =
        remember(similar) {
            if (similar.isEmpty()) return@remember null
            focus.section("related", focusCentrePx = shelfCentre(LockupShape.Poster)) { mod ->
                GlassShelf(title = "Related", items = similar, shape = LockupShape.Poster, modifier = mod) { i, item, onFocus ->
                    PosterTile(
                        item = item,
                        onClick = { onClickItem(i, item) },
                        onLongClick = { onLongClickItem(i, item) },
                        onFocus = onFocus,
                    )
                }
            }
        }
    val castSection =
        remember(people) {
            if (people.isEmpty()) return@remember null
            focus.section("cast", focusCentrePx = shelfCentre(LockupShape.Person)) { mod ->
                GlassShelf(title = "Cast & Crew", items = people, shape = LockupShape.Person, modifier = mod) { i, p, onFocus ->
                    PersonTile(
                        person = p,
                        onClick = { onClickPerson(p) },
                        onLongClick = { onLongClickPerson(i, p) },
                        onFocus = onFocus,
                    )
                }
            }
        }
    val aboutSection =
        remember(toggles) {
            focus.section("about", focusCentrePx = SHELF_HEAD + 140) { mod ->
                AboutSection(item = currentMovie, onClick = { currentOverviewOnClick() }, toggles = toggles, modifier = mod)
            }
        }
    val sections =
        remember(extrasSection, chaptersSection, relatedSection, castSection, aboutSection) {
            listOfNotNull(extrasSection, chaptersSection, relatedSection, castSection, aboutSection)
        }
    // Taken out of the state, so the hero is left alone when only the shelves change.
    val trailers = state.trailers
    val trailersPending = state.trailersPending

    GlassProductPage(
        backdropUrl = backdrop,
        playFocus = playFocus,
        sections = sections,
        modifier = modifier,
        footer = { InformationBlock("Information", info) },
        hero = { mod ->
            ProductHero(
                logoItem = movie,
                title = movie.name ?: "",
                header = dto.headerLine(),
                rating = dto.officialRating.takeIf { DisplayToggle.OFFICIAL_RATING in toggles },
                description = dto.overview,
                credits = credits,
                modifier = mod,
                metadata = {
                    MetadataText(joinDots(dto.productionYear?.toString(), com.github.damontecres.wholphin.ui.glass.formatRuntime(dto.runTimeTicks?.ticks)))
                    dto.criticRating?.takeIf { DisplayToggle.CRITIC_RATING in toggles }?.let { CriticScore(it.toInt()) }
                    badges.forEach { ProductBadge(it) }
                },
            ) {
                GlassButton(
                    style = GlassStyle.Inset,
                    text = if (resume > Duration.ZERO) "Resume" else "Play",
                    icon = Icons.Filled.PlayArrow,
                    onClick = { playOnClick(resume) },
                    focusRequester = playFocus,
                )
                if (resume > Duration.ZERO) {
                    GlassCircleButton(
                        style = GlassStyle.Inset,
                        icon = GlassIcons.Restart,
                        description = "Watch from Start",
                        onClick = { playOnClick(Duration.ZERO) },
                        sizePx = 66,
                    )
                }
                HeroTrailerButton(trailers, trailersPending, awaitTrailers, trailerOnClick)
                GlassCircleButton(
                    style = GlassStyle.Inset,
                    icon = if (movie.favorite) Icons.Filled.Check else Icons.Filled.Add,
                    description = if (movie.favorite) "In Favourites" else "Add to Favourites",
                    onClick = favoriteOnClick,
                    sizePx = 66,
                )
                GlassCircleButton(
                    style = GlassStyle.Inset,
                    icon = GlassIcons.MoreHoriz,
                    description = "More",
                    onClick = moreOnClick,
                    sizePx = 66,
                )
            }
        },
    )
}

/**
 * About: a card with the description (select for all of it) and, when Jellyfin has them, cards
 * for the critics' and audience scores.
 */
@Composable
fun AboutSection(
    item: BaseItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** The ratings ticked in Settings; only those get a card. */
    toggles: Set<DisplayToggle> = LocalInterfaceCustomization.current.enabledDisplayToggles,
) {
    val dto = item.data
    val text = remember(item) { item.aboutText() }
    Column(modifier = modifier) {
        SectionTitle("About")
        Row(
            modifier = Modifier.padding(start = GlassLayout.SAFE_X.ap, top = 20.ap, bottom = 20.ap),
            horizontalArrangement = Arrangement.spacedBy(GlassLayout.TILE_GAP.ap),
        ) {
            AboutCard(
                title = item.name ?: "",
                text = text,
                onClick = onClick,
                onFocus = {},
            )
            dto.criticRating?.takeIf { DisplayToggle.CRITIC_RATING in toggles }?.let {
                RatingCard(score = "${it.toInt()}%", label = "Tomatometer", onClick = onClick, onFocus = {})
            }
            dto.communityRating?.takeIf { DisplayToggle.COMMUNITY_RATING in toggles }?.let {
                RatingCard(score = "%.1f".format(it), label = "Audience Rating", onClick = onClick, onFocus = {})
            }
        }
    }
}

/**
 * The About card's text: the description, else the tagline, else the genres and studio, else a
 * short format summary ("4K · Dolby Vision · 5.1"). The card stays either way, as it is the way
 * into the full details (format, video, audio, subtitles).
 */
private fun BaseItem.aboutText(): String {
    val dto = data
    dto.overview?.takeIf { it.isNotBlank() }?.let { return it }
    dto.taglines?.firstOrNull { it.isNotBlank() }?.let { return it }
    val genres = dto.genres.orEmpty().filter { it.isNotBlank() }.take(3).joinToString(", ")
    val studio = dto.studios?.firstNotNullOfOrNull { it.name?.takeIf { n -> n.isNotBlank() } }
    joinDots(genres, studio).takeIf { it.isNotBlank() }?.let { return it }
    return mediaBadges(null).joinToString(DOT)
}
