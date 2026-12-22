package com.github.damontecres.wholphin.ui.glass.product

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.ChosenStreams
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.preferences.DisplayToggle
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.glass.GlassStyle
import com.github.damontecres.wholphin.ui.glass.GlassButton
import com.github.damontecres.wholphin.ui.glass.GlassCircleButton
import com.github.damontecres.wholphin.ui.glass.GlassColors
import com.github.damontecres.wholphin.ui.glass.GlassIcons
import com.github.damontecres.wholphin.ui.glass.GlassLayout
import com.github.damontecres.wholphin.ui.glass.GlassShelf
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.LockupShape
import com.github.damontecres.wholphin.ui.glass.TileArt
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.bold
import com.github.damontecres.wholphin.ui.glass.glassUrl
import com.github.damontecres.wholphin.ui.glass.metadataLine
import com.github.damontecres.wholphin.ui.util.LocalInterfaceCustomization
import org.jellyfin.sdk.model.extensions.ticks
import kotlin.time.Duration

/**
 * An episode's product page: the show's logo over the episode's title, "Season 2, Episode 3",
 * Play/Resume and Go to Show, then the season's other episodes, Cast & Crew, About and
 * Information.
 */
@Composable
fun GlassEpisodeContent(
    ep: BaseItem,
    chosenStreams: ChosenStreams?,
    episodes: List<BaseItem>,
    people: List<Person>,
    playOnClick: (Duration) -> Unit,
    goToShow: (() -> Unit)?,
    overviewOnClick: () -> Unit,
    favoriteOnClick: () -> Unit,
    moreOnClick: () -> Unit,
    onPlayEpisode: (BaseItem) -> Unit,
    onLongClickEpisode: (Int, BaseItem) -> Unit,
    onClickPerson: (Person) -> Unit,
    onLongClickPerson: (Int, Person) -> Unit,
    modifier: Modifier = Modifier,
) {
    val imageUrlService = LocalImageUrlService.current
    val resources = LocalResources.current
    val density = LocalDensity.current.density
    val dto = ep.data
    val playFocus = remember { FocusRequester() }
    val resume = dto.userData?.playbackPositionTicks?.ticks ?: Duration.ZERO
    val backdrop =
        remember(ep.id) {
            imageUrlService.glassUrl(ep, TileArt.Backdrop, (GlassLayout.SCREEN_W * density / 2f).toInt(), (GlassLayout.SCREEN_H * density / 2f).toInt())
        }
    val toggles = LocalInterfaceCustomization.current.enabledDisplayToggles
    val badges = remember(ep, chosenStreams) { ep.mediaBadges(chosenStreams) }
    val credits = remember(ep) { ep.credits() }
    val info =
        remember(ep, chosenStreams, toggles) {
            ep.informationRows(resources, chosenStreams, officialRating = DisplayToggle.OFFICIAL_RATING in toggles)
        }
    val header =
        remember(ep) {
            val s = dto.parentIndexNumber
            val e = dto.indexNumber
            when {
                s == 0 && e != null -> "Special $e"
                s != null && e != null -> "Season $s, Episode $e"
                e != null -> "Episode $e"
                else -> null
            }
        }

    val currentEpisodes by rememberUpdatedState(episodes)
    // Read inside the sections, so a refreshed episode (new progress after playing) doesn't
    // rebuild every shelf.
    val currentEp by rememberUpdatedState(ep)
    val currentOverviewOnClick by rememberUpdatedState(overviewOnClick)
    val focus = rememberSectionFocus()
    // Each section is kept until its own data changes (the shelves arrive together, after the
    // page has settled), and the rest of the page is left alone.
    val episodesSection =
        remember(episodes.isNotEmpty()) {
            if (episodes.isEmpty()) return@remember null
            focus.section("episodes", focusCentrePx = shelfCentre(LockupShape.Landscape)) { mod ->
                MoreEpisodes(
                    title = currentEp.data.seasonName ?: "More Episodes",
                    current = currentEp,
                    episodes = currentEpisodes,
                    onPlayEpisode = onPlayEpisode,
                    onLongClickEpisode = onLongClickEpisode,
                    modifier = mod,
                )
            }
        }
    val castSection =
        remember(people) {
            if (people.isEmpty()) return@remember null
            focus.section("cast", focusCentrePx = shelfCentre(LockupShape.Person)) { mod ->
                GlassShelf(title = "Cast & Crew", items = people, shape = LockupShape.Person, modifier = mod) { i, p, onFocus ->
                    PersonTile(person = p, onClick = { onClickPerson(p) }, onLongClick = { onLongClickPerson(i, p) }, onFocus = onFocus)
                }
            }
        }
    val aboutSection =
        remember(toggles) {
            focus.section("about", focusCentrePx = SHELF_HEAD + 140) { mod ->
                AboutSection(item = currentEp, onClick = { currentOverviewOnClick() }, toggles = toggles, modifier = mod)
            }
        }
    val sections =
        remember(episodesSection, castSection, aboutSection) {
            listOfNotNull(episodesSection, castSection, aboutSection)
        }

    GlassProductPage(
        backdropUrl = backdrop,
        playFocus = playFocus,
        sections = sections,
        modifier = modifier,
        footer = { InformationBlock("Information", info) },
        hero = { mod ->
            ProductHero(
                logoItem = ep,
                title = dto.seriesName ?: ep.name ?: "",
                header = header,
                rating = dto.officialRating.takeIf { DisplayToggle.OFFICIAL_RATING in toggles },
                description = dto.overview,
                credits = credits,
                descriptionLines = 3,
                modifier = mod,
                above = {
                    Text(
                        text = ep.name ?: "",
                        style = GlassType.Headline.bold,
                        color = GlassColors.Label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 24.ap).widthIn(max = 1000.ap),
                    )
                },
                metadata = {
                    MetadataText(dto.metadataLine())
                    dto.communityRating?.takeIf { DisplayToggle.COMMUNITY_RATING in toggles }?.let { MetadataText("★ %.1f".format(it)) }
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
                if (goToShow != null) {
                    GlassCircleButton(style = GlassStyle.Inset, icon = GlassIcons.Tv, description = "Go to Show", onClick = goToShow, sizePx = 66)
                }
                GlassCircleButton(
                    style = GlassStyle.Inset,
                    icon = if (ep.favorite) Icons.Filled.Check else Icons.Filled.Add,
                    description = if (ep.favorite) "In Favourites" else "Add to Favourites",
                    onClick = favoriteOnClick,
                    sizePx = 66,
                )
                GlassCircleButton(style = GlassStyle.Inset, icon = GlassIcons.MoreHoriz, description = "More", onClick = moreOnClick, sizePx = 66)
            }
        },
    )
}

/** The season's episodes, opened at the one on show. */
@Composable
private fun MoreEpisodes(
    title: String,
    current: BaseItem,
    episodes: List<BaseItem>,
    onPlayEpisode: (BaseItem) -> Unit,
    onLongClickEpisode: (Int, BaseItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The row starts at the episode on show, so the first frame builds the right tiles.
    val rowState =
        key(current.id) {
            val start = remember { episodes.indexOfFirst { it.id == current.id }.coerceAtLeast(0) }
            rememberLazyListState(initialFirstVisibleItemIndex = start)
        }
    GlassShelf(
        title = title,
        items = episodes,
        shape = LockupShape.Landscape,
        rowState = rowState,
        modifier = modifier,
        key = { _, item -> item.id },
    ) { i, item, onFocus ->
        EpisodeTile(
            item = item,
            onClick = { onPlayEpisode(item) },
            onLongClick = { onLongClickEpisode(i, item) },
            onFocus = onFocus,
        )
    }
}
