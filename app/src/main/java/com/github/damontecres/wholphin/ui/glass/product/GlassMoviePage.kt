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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import com.github.damontecres.wholphin.data.ExtrasItem
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.detail.movie.MovieState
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
    val badges = remember(movie, state.chosenStreams) { movie.mediaBadges(state.chosenStreams) }
    val credits = remember(movie) { movie.credits() }
    val info = remember(movie, state.chosenStreams) { movie.informationRows(resources, state.chosenStreams) }

    val sections =
        remember(state.trailers, state.extras, state.chapters, state.similar, state.people, movie) {
            buildList {
                // Glassfin: no Trailers shelf (the trailer button by Play is enough)
                if (state.extras.isNotEmpty()) {
                    add(
                        ProductSection("extras", focusCentrePx = shelfCentre(LockupShape.Landscape)) { mod ->
                            GlassShelf(title = "Bonus Content", items = state.extras, shape = LockupShape.Landscape, modifier = mod) { i, e, onFocus ->
                                ExtraTile(extra = e, onClick = { onClickExtra(i, e) }, onFocus = onFocus)
                            }
                        },
                    )
                }
                if (state.chapters.isNotEmpty()) {
                    add(
                        ProductSection("chapters", focusCentrePx = shelfCentre(LockupShape.LandscapeSmall)) { mod ->
                            GlassShelf(title = "Chapters", items = state.chapters, shape = LockupShape.LandscapeSmall, modifier = mod) { _, c, onFocus ->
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
                        },
                    )
                }
                if (state.similar.isNotEmpty()) {
                    add(
                        ProductSection("related", focusCentrePx = shelfCentre(LockupShape.Poster)) { mod ->
                            GlassShelf(title = "Related", items = state.similar, shape = LockupShape.Poster, modifier = mod) { i, item, onFocus ->
                                PosterTile(
                                    item = item,
                                    onClick = { onClickItem(i, item) },
                                    onLongClick = { onLongClickItem(i, item) },
                                    onFocus = onFocus,
                                )
                            }
                        },
                    )
                }
                if (state.people.isNotEmpty()) {
                    add(
                        ProductSection("cast", focusCentrePx = shelfCentre(LockupShape.Person)) { mod ->
                            GlassShelf(title = "Cast & Crew", items = state.people, shape = LockupShape.Person, modifier = mod) { i, p, onFocus ->
                                PersonTile(
                                    person = p,
                                    onClick = { onClickPerson(p) },
                                    onLongClick = { onLongClickPerson(i, p) },
                                    onFocus = onFocus,
                                )
                            }
                        },
                    )
                }
                add(
                    ProductSection("about", focusCentrePx = SHELF_HEAD + 140) { mod ->
                        AboutSection(item = movie, onClick = overviewOnClick, modifier = mod)
                    },
                )
            }
        }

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
                rating = dto.officialRating,
                description = dto.overview,
                credits = credits,
                modifier = mod,
                metadata = {
                    MetadataText(joinDots(dto.productionYear?.toString(), com.github.damontecres.wholphin.ui.glass.formatRuntime(dto.runTimeTicks?.ticks)))
                    dto.criticRating?.let { CriticScore(it.toInt()) }
                    badges.forEach { ProductBadge(it) }
                },
            ) {
                GlassButton(
                    text = if (resume > Duration.ZERO) "Resume" else "Play",
                    icon = Icons.Filled.PlayArrow,
                    onClick = { playOnClick(resume) },
                    focusRequester = playFocus,
                )
                if (resume > Duration.ZERO) {
                    GlassCircleButton(
                        icon = GlassIcons.Restart,
                        description = "Watch from Start",
                        onClick = { playOnClick(Duration.ZERO) },
                        sizePx = 66,
                    )
                }
                TrailerCircleButton(state.trailers, trailerOnClick)
                GlassCircleButton(
                    icon = if (movie.favorite) Icons.Filled.Check else Icons.Filled.Add,
                    description = if (movie.favorite) "In Favourites" else "Add to Favourites",
                    onClick = favoriteOnClick,
                    sizePx = 66,
                )
                GlassCircleButton(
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
) {
    val dto = item.data
    Column(modifier = modifier) {
        SectionTitle("About")
        Row(
            modifier = Modifier.padding(start = GlassLayout.SAFE_X.ap, top = 20.ap, bottom = 20.ap),
            horizontalArrangement = Arrangement.spacedBy(GlassLayout.TILE_GAP.ap),
        ) {
            AboutCard(
                title = item.name ?: "",
                text = dto.overview?.takeIf { it.isNotBlank() } ?: dto.taglines?.firstOrNull() ?: "No description.",
                onClick = onClick,
                onFocus = {},
            )
            dto.criticRating?.let {
                RatingCard(score = "${it.toInt()}%", label = "Tomatometer", onClick = onClick, onFocus = {})
            }
            dto.communityRating?.let {
                RatingCard(score = "%.1f".format(it), label = "Audience Rating", onClick = onClick, onFocus = {})
            }
        }
    }
}
