package com.github.damontecres.wholphin.ui.glass.product

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import com.github.damontecres.wholphin.data.ExtrasItem
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.detail.series.EpisodeList
import com.github.damontecres.wholphin.ui.detail.series.SeasonEpisodeIds
import com.github.damontecres.wholphin.ui.glass.GlassButton
import com.github.damontecres.wholphin.ui.glass.GlassCircleButton
import com.github.damontecres.wholphin.ui.glass.GlassIcons
import com.github.damontecres.wholphin.ui.glass.GlassLayout
import com.github.damontecres.wholphin.ui.glass.GlassShelf
import com.github.damontecres.wholphin.ui.glass.GlassTab
import com.github.damontecres.wholphin.ui.glass.LockupShape
import com.github.damontecres.wholphin.ui.glass.PlaceholderTile
import com.github.damontecres.wholphin.ui.glass.PosterTile
import com.github.damontecres.wholphin.ui.glass.TileArt
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.appleSeasonEpisode
import com.github.damontecres.wholphin.ui.glass.glassUrl
import com.github.damontecres.wholphin.ui.glass.headerLine
import com.github.damontecres.wholphin.ui.glass.metadataLine
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay
import java.util.UUID

/** Season tabs sit where a shelf title would; the episode row follows. */
private const val SEASON_TABS_H = 20 + 49 + 14

/**
 * The Apple TV app's show page: hero with "Resume S2, E3" / "Play S1, E1", then the season tabs
 * over that season's episodes, Trailers, Bonus Content, Related, Cast & Crew, About and
 * Information.
 */
@Composable
fun GlassSeriesContent(
    series: BaseItem,
    nextUp: BaseItem?,
    seasons: List<BaseItem?>,
    episodes: EpisodeList,
    trailers: List<Trailer>,
    extras: List<ExtrasItem>,
    similar: List<BaseItem>,
    people: List<Person>,
    onSelectSeason: (season: BaseItem, episodeId: UUID?, episodeNumber: Int?) -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onPlayEpisode: (BaseItem) -> Unit,
    onLongClickEpisode: (Int, BaseItem) -> Unit,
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
    initialEpisode: SeasonEpisodeIds? = null,
) {
    val imageUrlService = LocalImageUrlService.current
    val resources = LocalResources.current
    val density = LocalDensity.current.density
    val dto = series.data
    val playFocus = remember { FocusRequester() }
    val backdrop =
        remember(series.id) {
            imageUrlService.glassUrl(series, TileArt.Backdrop, (GlassLayout.SCREEN_W * density / 2f).toInt(), (GlassLayout.SCREEN_H * density / 2f).toInt())
        }
    val credits = remember(series) { series.credits() }
    val info = remember(series) { series.informationRows(resources, null).filter { it.first != "Run Time" } }
    val badges = remember(nextUp) { nextUp?.mediaBadges(null).orEmpty() }
    val seasonCount = seasons.size

    // The season on show: the asked-for episode's, else the next-up episode's, else the first.
    var seasonIndex by rememberSaveable { mutableIntStateOf(-1) }
    val loadedSeasons = seasons.filterNotNull()
    LaunchedEffect(nextUp?.id, loadedSeasons.size) {
        if (seasonIndex >= 0 || loadedSeasons.isEmpty()) return@LaunchedEffect
        val asked =
            initialEpisode?.let { want ->
                seasons
                    .indexOfFirst { it != null && it.id == want.seasonId }
                    .takeIf { it >= 0 }
                    ?: seasons.indexOfFirst { it != null && want.seasonNumber != null && it.indexNumber == want.seasonNumber }.takeIf { it >= 0 }
            }
        if (asked != null) {
            seasonIndex = asked
            return@LaunchedEffect
        }
        // Wait briefly for next up so the page opens on the right season.
        if (nextUp == null) delay(600)
        val target = nextUp?.data?.seasonId
        seasonIndex = seasons.indexOfFirst { it != null && it.id == target }.takeIf { it >= 0 } ?: 0
    }
    LaunchedEffect(seasonIndex) {
        val season = seasons.getOrNull(seasonIndex) ?: return@LaunchedEffect
        when {
            initialEpisode != null && initialEpisode.seasonId == season.id && initialEpisode.episodeId != null -> {
                onSelectSeason(season, initialEpisode.episodeId, initialEpisode.episodeNumber)
            }

            nextUp != null && nextUp.data.seasonId == season.id -> {
                onSelectSeason(season, nextUp.id, nextUp.data.indexNumber)
            }

            else -> {
                onSelectSeason(season, null, null)
            }
        }
    }

    val label =
        when {
            nextUp == null -> "Play"
            (nextUp.data.userData?.playbackPositionTicks ?: 0L) > 0L -> "Resume ${nextUp.data.appleSeasonEpisode() ?: ""}".trim()
            else -> "Play ${nextUp.data.appleSeasonEpisode() ?: ""}".trim()
        }

    val currentEpisodes by rememberUpdatedState(episodes)
    val currentSeasons by rememberUpdatedState(seasons)
    // Whether focus was on the episodes (not the season tabs), so coming back from playing one
    // lands on it again.
    var episodesInRow by rememberSaveable { mutableStateOf(false) }
    val episodeRowFocus = remember { FocusRequester() }
    val episodeTileFocus = remember { FocusRequester() }
    val sections =
        remember(trailers, extras, similar, people, series, seasonCount) {
            buildList {
                if (seasonCount > 0) {
                    add(
                        ProductSection(
                            "episodes",
                            focusCentrePx = SEASON_TABS_H + LockupShape.Landscape.h / 2,
                            tileFocus = episodeTileFocus,
                            // The season tabs come first, so only go back into the row if focus was there.
                            restoreFocus = {
                                episodesInRow &&
                                    (
                                        runCatching { episodeTileFocus.requestFocus() }.getOrDefault(false) ||
                                            runCatching { episodeRowFocus.requestFocus() }.getOrDefault(false)
                                    )
                            },
                        ) { mod ->
                            EpisodesSection(
                                seasons = currentSeasons,
                                selected = seasonIndex,
                                onSelect = { seasonIndex = it },
                                rowFocus = episodeRowFocus,
                                onRowFocus = { episodesInRow = it },
                                episodes = currentEpisodes,
                                onPlayEpisode = onPlayEpisode,
                                onLongClickEpisode = onLongClickEpisode,
                                modifier = mod,
                            )
                        },
                    )
                }
                // Glassfin: no Trailers shelf (the trailer button by Play is enough)
                if (extras.isNotEmpty()) {
                    add(
                        ProductSection("extras", focusCentrePx = shelfCentre(LockupShape.Landscape)) { mod ->
                            GlassShelf(title = "Bonus Content", items = extras, shape = LockupShape.Landscape, modifier = mod) { i, e, onFocus ->
                                ExtraTile(extra = e, onClick = { onClickExtra(i, e) }, onFocus = onFocus)
                            }
                        },
                    )
                }
                if (similar.isNotEmpty()) {
                    add(
                        ProductSection("related", focusCentrePx = shelfCentre(LockupShape.Poster)) { mod ->
                            GlassShelf(title = "Related", items = similar, shape = LockupShape.Poster, modifier = mod) { i, item, onFocus ->
                                PosterTile(item = item, onClick = { onClickItem(i, item) }, onLongClick = { onLongClickItem(i, item) }, onFocus = onFocus)
                            }
                        },
                    )
                }
                if (people.isNotEmpty()) {
                    add(
                        ProductSection("cast", focusCentrePx = shelfCentre(LockupShape.Person)) { mod ->
                            GlassShelf(title = "Cast & Crew", items = people, shape = LockupShape.Person, modifier = mod) { i, p, onFocus ->
                                PersonTile(person = p, onClick = { onClickPerson(p) }, onLongClick = { onLongClickPerson(i, p) }, onFocus = onFocus)
                            }
                        },
                    )
                }
                add(
                    ProductSection("about", focusCentrePx = SHELF_HEAD + 140) { mod ->
                        AboutSection(item = series, onClick = overviewOnClick, modifier = mod)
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
                logoItem = series,
                title = series.name ?: "",
                header = dto.headerLine(),
                rating = dto.officialRating,
                description = dto.overview,
                credits = credits,
                modifier = mod,
                metadata = {
                    MetadataText(dto.metadataLine(seasonCount.takeIf { it > 0 }))
                    dto.criticRating?.let { CriticScore(it.toInt()) }
                    badges.forEach { ProductBadge(it) }
                },
            ) {
                GlassButton(text = label, icon = Icons.Filled.PlayArrow, onClick = onPlay, focusRequester = playFocus)
                GlassCircleButton(icon = GlassIcons.Shuffle, description = "Shuffle", onClick = onShuffle, sizePx = 66)
                TrailerCircleButton(trailers, trailerOnClick)
                GlassCircleButton(
                    icon = if (series.favorite) Icons.Filled.Check else Icons.Filled.Add,
                    description = if (series.favorite) "In Favourites" else "Add to Favourites",
                    onClick = favoriteOnClick,
                    sizePx = 66,
                )
                GlassCircleButton(icon = GlassIcons.MoreHoriz, description = "More", onClick = moreOnClick, sizePx = 66)
            }
        },
    )
}

/**
 * Season tabs ("Season 1", "Specials") over the season's episodes. A tab is chosen when focus
 * rests on it, as tvOS does; Down goes to the episodes (the row's art reaches up behind the
 * tabs, so focus search can't see it as below them).
 */
@Composable
private fun EpisodesSection(
    seasons: List<BaseItem?>,
    selected: Int,
    onSelect: (Int) -> Unit,
    rowFocus: FocusRequester,
    onRowFocus: (Boolean) -> Unit,
    episodes: EpisodeList,
    onPlayEpisode: (BaseItem) -> Unit,
    onLongClickEpisode: (Int, BaseItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabFocus = remember(seasons.size) { List(seasons.size) { FocusRequester() } }
    var pending by remember { mutableIntStateOf(-1) }
    val currentSelected by rememberUpdatedState(selected)
    LaunchedEffect(pending) {
        if (pending >= 0 && pending != currentSelected) {
            delay(260)
            onSelect(pending)
        }
    }
    val list = (episodes as? EpisodeList.Success)?.episodes
    val rowState = rememberLazyListState()
    // Open the row at the next-up episode, once per season (not again when progress refreshes).
    var scrolledFor by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(episodes) {
        val e = episodes as? EpisodeList.Success ?: return@LaunchedEffect
        val key = "${e.seasonId}:${e.initialEpisodeIndex}"
        if (scrolledFor == key) return@LaunchedEffect
        scrolledFor = key
        rowState.scrollToItem(e.initialEpisodeIndex.coerceAtLeast(0))
    }
    Column(modifier = modifier) {
        LazyRow(
            modifier =
                Modifier
                    .padding(top = 20.ap, bottom = 14.ap)
                    .onKeyEvent {
                        it.type == KeyEventType.KeyDown && it.key == Key.DirectionDown && rowFocus.tryRequestFocus()
                    }.focusRestorer(tabFocus.getOrNull(selected) ?: FocusRequester.Default)
                    .focusGroup(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = (GlassLayout.SAFE_X - 26).ap),
            horizontalArrangement = Arrangement.spacedBy(2.ap),
        ) {
            itemsIndexed(seasons) { i, season ->
                GlassTab(
                    title = season?.name ?: "Season ${i + 1}",
                    selected = i == selected,
                    onFocus = {
                        pending = i
                        onRowFocus(false)
                    },
                    onClick = {
                        pending = -1
                        onSelect(i)
                    },
                    focusRequester = tabFocus[i],
                )
            }
        }
        val items: List<BaseItem?> = list ?: List(4) { null }
        // A new season starts a fresh row (its remembered tile belongs to the old one).
        androidx.compose.runtime.key((episodes as? EpisodeList.Success)?.seasonId) {
            GlassShelf(
                title = null,
                items = items,
                shape = LockupShape.Landscape,
                rowState = rowState,
                focusRequester = rowFocus,
                onShelfFocus = { if (it) onRowFocus(true) },
                key = { i, item -> item?.id ?: "p$i" },
            ) { i, item, onFocus ->
                if (item == null) {
                    PlaceholderTile(LockupShape.Landscape, reserveCaption = false)
                } else {
                    EpisodeTile(
                        item = item,
                        onClick = { onPlayEpisode(item) },
                        onLongClick = { onLongClickEpisode(i, item) },
                        onFocus = onFocus,
                    )
                }
            }
        }
    }
}
