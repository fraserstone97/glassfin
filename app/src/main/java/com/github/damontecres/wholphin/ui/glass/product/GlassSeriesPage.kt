package com.github.damontecres.wholphin.ui.glass.product

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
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
import com.github.damontecres.wholphin.preferences.DisplayToggle
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.detail.series.EpisodeList
import com.github.damontecres.wholphin.ui.detail.series.SeasonEpisodeIds
import com.github.damontecres.wholphin.ui.glass.GlassStyle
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
import com.github.damontecres.wholphin.ui.util.LocalInterfaceCustomization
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
    initialSeasonIndex: Int,
    episodes: EpisodeList,
    trailers: List<Trailer>,
    trailersPending: Boolean,
    awaitTrailers: suspend () -> List<Trailer>,
    extras: List<ExtrasItem>,
    similar: List<BaseItem>,
    people: List<Person>,
    onSelectSeason: (season: BaseItem, episodeId: UUID?, episodeNumber: Int?) -> Unit,
    onPrefetchSeason: (season: BaseItem, episodeId: UUID?, episodeNumber: Int?) -> Unit,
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
    val toggles = LocalInterfaceCustomization.current.enabledDisplayToggles
    val credits = remember(series) { series.credits() }
    val info =
        remember(series, toggles) {
            series
                .informationRows(resources, null, officialRating = DisplayToggle.OFFICIAL_RATING in toggles)
                .filter { it.first != "Run Time" }
        }
    val badges = remember(nextUp) { nextUp?.mediaBadges(null).orEmpty() }
    val seasonCount = seasons.size

    // The season on show. The first is chosen with the page's data (the asked-for episode's,
    // else the next-up episode's, else the first), so the page opens on it.
    var seasonIndex by rememberSaveable { mutableIntStateOf(initialSeasonIndex) }
    val currentNextUp by rememberUpdatedState(nextUp)

    // The episode a season's row opens at: the asked-for one or next up, when it is in that season.
    fun openingEpisode(season: BaseItem): Pair<UUID?, Int?> {
        val next = currentNextUp
        return when {
            initialEpisode != null && initialEpisode.seasonId == season.id && initialEpisode.episodeId != null -> {
                initialEpisode.episodeId to initialEpisode.episodeNumber
            }

            next != null && next.data.seasonId == season.id -> {
                next.id to next.data.indexNumber
            }

            else -> {
                null to null
            }
        }
    }
    LaunchedEffect(seasonIndex) {
        val season = seasons.getOrNull(seasonIndex) ?: return@LaunchedEffect
        val (episodeId, episodeNumber) = openingEpisode(season)
        onSelectSeason(season, episodeId, episodeNumber)
    }

    val label =
        when {
            nextUp == null -> "Play"
            (nextUp.data.userData?.playbackPositionTicks ?: 0L) > 0L -> "Resume ${nextUp.data.appleSeasonEpisode() ?: ""}".trim()
            else -> "Play ${nextUp.data.appleSeasonEpisode() ?: ""}".trim()
        }

    val currentEpisodes by rememberUpdatedState(episodes)
    val currentSeasons by rememberUpdatedState(seasons)
    // Read inside the sections, so a refreshed show (a new favourite or watched mark) doesn't
    // rebuild every shelf.
    val currentSeries by rememberUpdatedState(series)
    val currentOverviewOnClick by rememberUpdatedState(overviewOnClick)
    val currentOnLongClickEpisode by rememberUpdatedState(onLongClickEpisode)
    // Whether focus was on the episodes (not the season tabs), so coming back from playing one
    // lands on it again.
    var episodesInRow by rememberSaveable { mutableStateOf(false) }
    val episodeRowFocus = remember { FocusRequester() }
    val episodeTileFocus = remember { FocusRequester() }
    val focus = rememberSectionFocus()
    // Each section is kept until its own data changes, so a shelf that arrives later builds only
    // itself and the rest of the page is left alone.
    val episodesSection =
        remember(seasonCount > 0) {
            if (seasonCount == 0) return@remember null
            focus.section(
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
                    onPrefetch = { i ->
                        currentSeasons.getOrNull(i)?.let { season ->
                            val (episodeId, episodeNumber) = openingEpisode(season)
                            onPrefetchSeason(season, episodeId, episodeNumber)
                        }
                    },
                    rowFocus = episodeRowFocus,
                    onRowFocus = { episodesInRow = it },
                    episodes = currentEpisodes,
                    onPlayEpisode = onPlayEpisode,
                    onLongClickEpisode = { i, episode -> currentOnLongClickEpisode(i, episode) },
                    modifier = mod,
                )
            }
        }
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
    val relatedSection =
        remember(similar) {
            if (similar.isEmpty()) return@remember null
            focus.section("related", focusCentrePx = shelfCentre(LockupShape.Poster)) { mod ->
                GlassShelf(title = "Related", items = similar, shape = LockupShape.Poster, modifier = mod) { i, item, onFocus ->
                    PosterTile(item = item, onClick = { onClickItem(i, item) }, onLongClick = { onLongClickItem(i, item) }, onFocus = onFocus)
                }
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
                AboutSection(item = currentSeries, onClick = { currentOverviewOnClick() }, toggles = toggles, modifier = mod)
            }
        }
    val sections =
        remember(episodesSection, extrasSection, relatedSection, castSection, aboutSection) {
            listOfNotNull(episodesSection, extrasSection, relatedSection, castSection, aboutSection)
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
                rating = dto.officialRating.takeIf { DisplayToggle.OFFICIAL_RATING in toggles },
                description = dto.overview,
                credits = credits,
                modifier = mod,
                metadata = {
                    MetadataText(dto.metadataLine(seasonCount.takeIf { it > 0 }))
                    dto.criticRating?.takeIf { DisplayToggle.CRITIC_RATING in toggles }?.let { CriticScore(it.toInt()) }
                    badges.forEach { ProductBadge(it) }
                },
            ) {
                GlassButton(style = GlassStyle.Inset, text = label, icon = Icons.Filled.PlayArrow, onClick = onPlay, focusRequester = playFocus)
                GlassCircleButton(style = GlassStyle.Inset, icon = GlassIcons.Shuffle, description = "Shuffle", onClick = onShuffle, sizePx = 66)
                HeroTrailerButton(trailers, trailersPending, awaitTrailers, trailerOnClick)
                GlassCircleButton(
                    style = GlassStyle.Inset,
                    icon = if (series.favorite) Icons.Filled.Check else Icons.Filled.Add,
                    description = if (series.favorite) "In Favourites" else "Add to Favourites",
                    onClick = favoriteOnClick,
                    sizePx = 66,
                )
                GlassCircleButton(style = GlassStyle.Inset, icon = GlassIcons.MoreHoriz, description = "More", onClick = moreOnClick, sizePx = 66)
            }
        },
    )
}

/**
 * Season tabs ("Season 1", "Specials") over the season's episodes. A tab is chosen when focus
 * rests on it, as tvOS does, and its episodes start loading as soon as it has focus; Down goes
 * to the episodes (the row's art reaches up behind the tabs, so focus search can't see it as
 * below them).
 */
@Composable
private fun EpisodesSection(
    seasons: List<BaseItem?>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onPrefetch: (Int) -> Unit,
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
    // While a newly chosen season loads, the previous season's row stays, dimmed; only a load
    // slower than 250 ms swaps it for placeholders. A quick load never flashes grey tiles.
    val ready = episodes as? EpisodeList.Success
    val wanted = seasons.getOrNull(selected)?.id
    val stale = ready != null && wanted != null && ready.seasonId != wanted
    var slow by remember { mutableStateOf(false) }
    // Timed from the first season chosen while the row is out of date: choosing another one
    // meanwhile never brings the old row back once placeholders have replaced it.
    LaunchedEffect(stale) {
        slow = false
        if (stale) {
            delay(250)
            slow = true
        }
    }
    val shown = ready?.takeUnless { stale && slow }
    // The dim starts a moment late, so a season that was already loaded (its tab had focus)
    // swaps in without the row flickering.
    val dimTarget = if (stale && !slow) 0.4f else 1f
    val dim by animateFloatAsState(dimTarget, tween(150, delayMillis = if (dimTarget < 1f) 60 else 0), label = "season dim")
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
                        onPrefetch(i)
                    },
                    onClick = {
                        pending = -1
                        onSelect(i)
                    },
                    focusRequester = tabFocus[i],
                )
            }
        }
        val items: List<BaseItem?> = shown?.episodes ?: List(4) { null }
        // A new season starts a fresh row (its remembered tile belongs to the old one), already
        // at its opening episode, so the first frame lays out the right tiles.
        androidx.compose.runtime.key(shown?.seasonId) {
            val rowState = rememberLazyListState(initialFirstVisibleItemIndex = shown?.initialEpisodeIndex?.coerceAtLeast(0) ?: 0)
            GlassShelf(
                title = null,
                items = items,
                shape = LockupShape.Landscape,
                rowState = rowState,
                focusRequester = rowFocus,
                onShelfFocus = { if (it) onRowFocus(true) },
                key = { i, item -> item?.id ?: "p$i" },
                // Each draw is faded on its own (no offscreen pass); the tiles don't overlap.
                modifier =
                    Modifier.graphicsLayer {
                        alpha = dim
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
            ) { i, item, onFocus ->
                if (item == null) {
                    // As big as an episode lockup (still and text), so nothing below moves when
                    // the episodes arrive.
                    Column {
                        PlaceholderTile(LockupShape.Landscape, Modifier.width(LockupShape.Landscape.w.ap), reserveCaption = false)
                        Spacer(Modifier.height(EPISODE_TEXT_H.ap))
                    }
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
