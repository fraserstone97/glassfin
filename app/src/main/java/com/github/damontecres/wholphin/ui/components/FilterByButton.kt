package com.github.damontecres.wholphin.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSizeIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.surfaceColorAtElevation
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.api.seerr.model.TvShowStatus
import com.github.damontecres.wholphin.data.filter.CommunityRatingFilter
import com.github.damontecres.wholphin.data.filter.DecadeFilter
import com.github.damontecres.wholphin.data.filter.DiscoverFilter
import com.github.damontecres.wholphin.data.filter.DiscoverFilterBy
import com.github.damontecres.wholphin.data.filter.DiscoverMovieContentRatingFilter
import com.github.damontecres.wholphin.data.filter.DiscoverMovieGenreFilter
import com.github.damontecres.wholphin.data.filter.DiscoverMovieStudiosFilter
import com.github.damontecres.wholphin.data.filter.DiscoverRatingFilter
import com.github.damontecres.wholphin.data.filter.DiscoverTvContentRatingFilter
import com.github.damontecres.wholphin.data.filter.DiscoverTvGenreFilter
import com.github.damontecres.wholphin.data.filter.DiscoverTvStatusFilter
import com.github.damontecres.wholphin.data.filter.DiscoverTvStudiosFilter
import com.github.damontecres.wholphin.data.filter.FavoriteFilter
import com.github.damontecres.wholphin.data.filter.FilterValueOption
import com.github.damontecres.wholphin.data.filter.FilterVideoType
import com.github.damontecres.wholphin.data.filter.GenreFilter
import com.github.damontecres.wholphin.data.filter.ItemFilterBy
import com.github.damontecres.wholphin.data.filter.OfficialRatingFilter
import com.github.damontecres.wholphin.data.filter.PlayedFilter
import com.github.damontecres.wholphin.data.filter.StudioFilter
import com.github.damontecres.wholphin.data.filter.VideoTypeFilter
import com.github.damontecres.wholphin.data.filter.YearFilter
import com.github.damontecres.wholphin.data.model.GetItemsFilter
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.glass.GlassCircleButton
import com.github.damontecres.wholphin.ui.glass.GlassColors
import com.github.damontecres.wholphin.ui.glass.GlassIcons
import com.github.damontecres.wholphin.ui.glass.GlassMenuPanel
import com.github.damontecres.wholphin.ui.glass.GlassMenuRow
import com.github.damontecres.wholphin.ui.glass.GlassMenuSeparator
import com.github.damontecres.wholphin.ui.glass.GlassSpinner
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.tryRequestFocus
import java.util.UUID

/** tvOS's red for actions that remove something. */
private val DestructiveRed = Color(0xFFFF453A)

/**
 * Glass circle button for filtering a library (its icon fills in while a filter is on) that opens
 * a Glass menu under it. The menu lists the filters, ticked when in use, each opening a second
 * page of its values to tick on and off ("Clear Filter" there turns that one off); "Clear
 * Filters" at the top turns them all off. Back on a values page returns to the list.
 *
 * @see GetItemsFilter
 * @see ItemFilterBy
 */
@Composable
fun FilterByButton(
    filterOptions: List<ItemFilterBy<*>>,
    current: GetItemsFilter,
    onFilterChange: (GetItemsFilter) -> Unit,
    getPossibleValues: suspend (ItemFilterBy<*>) -> List<FilterValueOption>,
    modifier: Modifier = Modifier,
    onShow: ((Boolean) -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    val filterCount = remember(current, filterOptions) { current.countFilters(filterOptions) }
    GlassCircleButton(
        icon = if (filterCount > 0) GlassIcons.FilterActive else GlassIcons.Filter,
        description = if (filterCount > 0) "Filter, $filterCount on" else "Filter",
        onClick = {
            onShow?.invoke(true)
            open = true
        },
        sizePx = 66,
        modifier = modifier,
    )
    if (open) {
        val dismiss = {
            onShow?.invoke(false)
            open = false
        }
        HeaderMenu(onDismissRequest = dismiss) { originOf ->
            FilterMenu(
                filterOptions = filterOptions,
                current = current,
                filterCount = filterCount,
                onFilterChange = onFilterChange,
                getPossibleValues = getPossibleValues,
                onDismiss = dismiss,
                originOf = originOf,
            )
        }
    }
}

@Composable
private fun FilterMenu(
    filterOptions: List<ItemFilterBy<*>>,
    current: GetItemsFilter,
    filterCount: Int,
    onFilterChange: (GetItemsFilter) -> Unit,
    getPossibleValues: suspend (ItemFilterBy<*>) -> List<FilterValueOption>,
    onDismiss: () -> Unit,
    originOf: () -> TransformOrigin,
) {
    // The filter whose values are showing; null for the list of filters.
    var page by remember { mutableStateOf<ItemFilterBy<*>?>(null) }
    // The filter whose page was last open, to come back to its row.
    var lastPage by remember { mutableStateOf<ItemFilterBy<*>?>(null) }
    val optionFocus = remember(filterOptions) { List(filterOptions.size) { FocusRequester() } }
    val valueFocus = remember { FocusRequester() }

    val shown = page
    var values by remember(shown) { mutableStateOf<List<FilterValueOption>?>(null) }
    LaunchedEffect(shown) { values = shown?.let { getPossibleValues(it) } }

    GlassMenuPanel(
        title = shown?.let { stringResource(it.stringRes) } ?: stringResource(R.string.filter),
        originOf = originOf,
        // Each page starts at its top, except the list coming back from a filter: it opens
        // scrolled to that filter's row (with a few above it), so the row is there to take focus.
        listState =
            remember(shown) {
                val back = if (shown == null) filterOptions.indexOf(lastPage) else -1
                // "Clear Filters" and its hairline come before the filters while one is on.
                val row = if (back >= 0) back + (if (filterCount > 0) 2 else 0) else 0
                LazyListState(firstVisibleItemIndex = (row - 3).coerceAtLeast(0))
            },
        // Back on a values page returns to the list instead of closing the menu.
        modifier =
            Modifier.onPreviewKeyEvent {
                if (page == null || it.key != Key.Back) return@onPreviewKeyEvent false
                if (it.type == KeyEventType.KeyUp) page = null
                true
            },
    ) {
        if (shown == null) {
            if (filterCount > 0) {
                item(key = "clear") {
                    GlassMenuRow(
                        title = "Clear Filters",
                        titleColor = DestructiveRed,
                        onClick = {
                            onFilterChange(current.delete(filterOptions))
                            onDismiss()
                        },
                    )
                }
                item(key = "clearSep") { GlassMenuSeparator() }
            }
            itemsIndexed(filterOptions) { index, option ->
                GlassMenuRow(
                    title = stringResource(option.stringRes),
                    checked = option.get(current) != null,
                    chevron = true,
                    onClick = {
                        lastPage = option
                        page = option
                    },
                    focusRequester = optionFocus[index],
                )
            }
        } else {
            filterValueRows(
                filterOption = shown,
                values = values,
                current = current,
                onFilterChange = onFilterChange,
                onDone = { page = null },
                firstFocus = valueFocus,
            )
        }
    }
    // The list focuses the filter just visited (or the first); a values page its first value,
    // or what stands in for the values until they're in, so Back still finds the page.
    LaunchedEffect(shown, values) {
        withFrameNanos { }
        if (shown == null) {
            optionFocus.getOrNull(filterOptions.indexOf(lastPage).coerceAtLeast(0))?.tryRequestFocus()
        } else {
            valueFocus.tryRequestFocus()
        }
    }
}

/**
 * A filter's values page: "Clear Filter" when it's on, then its values with ticks. Until the
 * values are in (or when there are none) the spinner or "No Results" line holds [firstFocus].
 */
private fun LazyListScope.filterValueRows(
    filterOption: ItemFilterBy<*>,
    values: List<FilterValueOption>?,
    current: GetItemsFilter,
    onFilterChange: (GetItemsFilter) -> Unit,
    onDone: () -> Unit,
    firstFocus: FocusRequester,
) {
    if (filterOption.get(current) != null) {
        item(key = "clearOne") {
            GlassMenuRow(
                title = "Clear Filter",
                titleColor = DestructiveRed,
                onClick = {
                    onFilterChange(filterOption.set(null, current))
                    onDone()
                },
            )
        }
        item(key = "clearOneSep") { GlassMenuSeparator() }
    }
    when {
        values == null -> {
            item(key = "loading") {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.ap)
                        .focusRequester(firstFocus)
                        .focusable(),
                    contentAlignment = Alignment.Center,
                ) {
                    GlassSpinner(sizePx = 36, color = GlassColors.LabelSecondary)
                }
            }
        }

        values.isEmpty() -> {
            item(key = "none") {
                BasicText(
                    text = stringResource(R.string.no_results),
                    style = GlassType.Callout,
                    color = { GlassColors.LabelTertiary },
                    modifier =
                        Modifier
                            .padding(start = 24.ap, top = 12.ap, bottom = 12.ap)
                            .focusRequester(firstFocus)
                            .focusable(),
                )
            }
        }

        else -> {
            // Keyed, so the row keeps focus when the first tick (or the last untick) adds or
            // removes "Clear Filter" above the values.
            itemsIndexed(values, key = { index, _ -> "value$index" }) { index, value ->
                GlassMenuRow(
                    title = filterValueLabel(filterOption, value),
                    checked = isFilterValueSelected(filterOption, current, value),
                    onClick = {
                        onFilterChange(toggleFilterValue(filterOption, current, value))
                        if (!filterOption.supportMultiple) onDone()
                    },
                    focusRequester = if (index == 0) firstFocus else null,
                )
            }
        }
    }
}

/** How a filter's value reads in the menu ("Watched" rather than the server's "True"). */
internal fun filterValueLabel(
    filterOption: ItemFilterBy<*>,
    value: FilterValueOption,
): String =
    when (filterOption) {
        PlayedFilter -> if (value.name.toBoolean()) "Watched" else "Unwatched"
        FavoriteFilter -> if (value.name.toBoolean()) "Favourites" else "Not Favourites"
        CommunityRatingFilter -> "Rated ${value.name}+"
        else -> value.name
    }

/** Whether [value] is one of [filterOption]'s current choices in [filter]. */
internal fun isFilterValueSelected(
    filterOption: ItemFilterBy<*>,
    filter: GetItemsFilter,
    value: FilterValueOption,
): Boolean =
    when (filterOption) {
        GenreFilter -> GenreFilter.get(filter).orEmpty().contains(value.value)
        StudioFilter -> StudioFilter.get(filter).orEmpty().contains(value.value)
        FavoriteFilter -> FavoriteFilter.get(filter) == value.name.toBoolean()
        PlayedFilter -> PlayedFilter.get(filter) == value.name.toBoolean()
        OfficialRatingFilter -> OfficialRatingFilter.get(filter).orEmpty().contains(value.name)
        VideoTypeFilter -> VideoTypeFilter.get(filter).orEmpty().contains(value.value)
        YearFilter -> YearFilter.get(filter).orEmpty().contains(value.value)
        DecadeFilter -> DecadeFilter.get(filter).orEmpty().contains(value.value)
        CommunityRatingFilter -> CommunityRatingFilter.get(filter) == value.value
    }

/**
 * [filter] after choosing [value] for [filterOption]: a list filter gains or loses it (and turns
 * off when empty); a single-choice filter takes it.
 */
internal fun toggleFilterValue(
    filterOption: ItemFilterBy<*>,
    filter: GetItemsFilter,
    value: FilterValueOption,
): GetItemsFilter =
    when (filterOption) {
        GenreFilter -> GenreFilter.set(GenreFilter.get(filter).toggled(value.value as UUID), filter)
        StudioFilter -> StudioFilter.set(StudioFilter.get(filter).toggled(value.value as UUID), filter)
        FavoriteFilter -> FavoriteFilter.set(value.name.toBoolean(), filter)
        PlayedFilter -> PlayedFilter.set(value.name.toBoolean(), filter)
        OfficialRatingFilter -> OfficialRatingFilter.set(OfficialRatingFilter.get(filter).toggled(value.name), filter)
        VideoTypeFilter -> VideoTypeFilter.set(VideoTypeFilter.get(filter).toggled(value.value as FilterVideoType), filter)
        YearFilter -> YearFilter.set(YearFilter.get(filter).toggled(value.value as Int), filter)
        DecadeFilter -> DecadeFilter.set(DecadeFilter.get(filter).toggled(value.value as Int), filter)
        CommunityRatingFilter -> CommunityRatingFilter.set(value.value as? Int, filter)
    }

private fun <E> List<E>?.toggled(element: E): List<E>? =
    orEmpty().let { if (element in it) it - element else it + element }.takeIf { it.isNotEmpty() }

@Composable
fun ExpandableFilterButton(
    filterCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    iconColor: Color = Color.Unspecified,
) {
    val isFocused = interactionSource.collectIsFocusedAsState().value
    Button(
        onClick = onClick,
        modifier =
            modifier.requiredSizeIn(
                minWidth = MinButtonSize,
                minHeight = MinButtonSize,
                maxHeight = MinButtonSize,
            ),
        contentPadding = PaddingValues(0.dp), // DefaultButtonPadding,
        interactionSource = interactionSource,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxHeight()
                    .widthIn(min = if (filterCount > 0 || isFocused) (MinButtonSize - 12.dp) else MinButtonSize),
        ) {
            Text(
                text = stringResource(R.string.fa_filter),
                style = MaterialTheme.typography.titleSmall,
                color = iconColor,
                fontSize = 16.sp,
                fontFamily = FontAwesome,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        AnimatedVisibility(filterCount > 0) {
            Text(
                text = filterCount.toString(),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(end = 4.dp),
            )
        }
        AnimatedVisibility(isFocused) {
            Text(
                text = stringResource(R.string.filter),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp),
            )
        }
    }
}

// TODO this all duplicated code from FilterByButton
@Composable
fun DiscoverFilterByButton(
    filterOptions: List<DiscoverFilterBy<*>>,
    current: DiscoverFilter,
    onFilterChange: (DiscoverFilter) -> Unit,
    getPossibleValues: suspend (DiscoverFilterBy<*>) -> List<FilterValueOption>,
    modifier: Modifier = Modifier,
    onShow: ((Boolean) -> Unit)? = null,
) {
    var dropDown by remember { mutableStateOf(false) }
    var nestedDropDown by remember { mutableStateOf<DiscoverFilterBy<*>?>(null) }
    val filterCount = remember(current, filterOptions) { current.countFilters(filterOptions) }

    Box(modifier = modifier) {
        ExpandableFilterButton(
            filterCount = filterCount,
            onClick = {
                onShow?.invoke(true)
                dropDown = true
            },
            modifier = Modifier,
        )

        DropdownMenu(
            expanded = dropDown,
            containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp),
            onDismissRequest = {
                onShow?.invoke(false)
                dropDown = false
                nestedDropDown = null
            },
        ) {
            if (filterCount > 0) {
                val interactionSource = remember { MutableInteractionSource() }
                val focused by interactionSource.collectIsFocusedAsState()
                TvDropdownMenuItem(
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = Color.Red.copy(alpha = .8f),
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.remove),
                            color = if (focused) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        onFilterChange.invoke(current.delete(filterOptions))
                        dropDown = false
                    },
                    interactionSource = interactionSource,
                    modifier = Modifier,
                )
                HorizontalDivider()
            }
            filterOptions
                .forEachIndexed { index, filterOption ->
                    val focusRequester = remember { FocusRequester() }
                    if (index == 0) {
                        LaunchedEffect(Unit) { focusRequester.tryRequestFocus() }
                    }
                    val currentValue = remember(current) { filterOption.get(current) }
                    TvDropdownMenuItem(
                        leadingIcon = {
                            if (currentValue != null) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Filter active",
                                )
                            }
                        },
                        text = {
                            Text(
                                text = stringResource(filterOption.stringRes),
                            )
                        },
                        onClick = {
                            nestedDropDown = filterOption
                        },
                        modifier = Modifier.focusRequester(focusRequester),
                    )
                }
        }

        DropdownMenu(
            expanded = nestedDropDown != null,
            containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(5.dp),
            offset = DpOffset(80.dp, 16.dp),
            onDismissRequest = {
                nestedDropDown = null
            },
        ) {
            nestedDropDown?.let { filterOption ->
                filterOption as DiscoverFilterBy<Any>
                val currentValue = remember(current) { filterOption.get(current) }

                var possibleValues by remember { mutableStateOf<List<FilterValueOption>?>(null) }
                LaunchedEffect(Unit) {
                    possibleValues = getPossibleValues.invoke(filterOption)
                }

                if (currentValue != null) {
                    val interactionSource = remember { MutableInteractionSource() }
                    val focused by interactionSource.collectIsFocusedAsState()
                    TvDropdownMenuItem(
                        elevation = 5.dp,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                tint = Color.Red.copy(alpha = .8f),
                            )
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.remove),
                                color = if (focused) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            onFilterChange.invoke(filterOption.set(null, current))
                            nestedDropDown = null
                        },
                        interactionSource = interactionSource,
                        modifier = Modifier,
                    )
                    HorizontalDivider()
                }

                if (possibleValues == null) {
                    CircularProgress(Modifier.size(48.dp))
                } else if (possibleValues?.isEmpty() == true) {
                    Text(
                        text = stringResource(R.string.no_results),
                    )
                } else {
                    possibleValues.orEmpty().forEachIndexed { index, value ->
                        val focusRequester = remember { FocusRequester() }
                        if (index == 0) {
                            LaunchedEffect(Unit) { focusRequester.tryRequestFocus() }
                        }

                        val isSelected =
                            remember(currentValue) {
                                when (filterOption) {
                                    DiscoverMovieGenreFilter,
                                    DiscoverTvGenreFilter,
                                    DiscoverMovieStudiosFilter,
                                    DiscoverTvStudiosFilter,
                                    -> {
                                        (currentValue as? List<Int>)
                                            .orEmpty()
                                            .contains(value.value)
                                    }

                                    DiscoverTvStatusFilter -> {
                                        (currentValue as? List<TvShowStatus>)
                                            .orEmpty()
                                            .contains(value.value)
                                    }

                                    DiscoverMovieContentRatingFilter,
                                    DiscoverTvContentRatingFilter,
                                    -> {
                                        (currentValue as? List<String>)
                                            .orEmpty()
                                            .contains(value.value)
                                    }

                                    DiscoverRatingFilter -> {
                                        (currentValue as? Int) == value.value
                                    }
                                }
                            }
                        val interactionSource = remember { MutableInteractionSource() }
                        val focused by interactionSource.collectIsFocusedAsState()
                        TvDropdownMenuItem(
                            elevation = 8.dp,
                            interactionSource = interactionSource,
                            leadingIcon = {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Filter active",
                                    )
                                }
                            },
                            text = {
                                if (filterOption == DiscoverRatingFilter) {
                                    SimpleStarRating(
                                        "${value.name}+",
                                        starColor = if (focused) EmptyStarColor else FilledStarColor,
                                    )
                                } else {
                                    Text(
                                        text = value.name,
                                    )
                                }
                            },
                            onClick = {
                                val newFilter =
                                    when (filterOption) {
                                        DiscoverMovieGenreFilter,
                                        DiscoverTvGenreFilter,
                                        DiscoverMovieStudiosFilter,
                                        DiscoverTvStudiosFilter,
                                        -> {
                                            val list = (currentValue as? List<Int>).orEmpty()
                                            val newValue =
                                                list
                                                    .toMutableList()
                                                    .apply {
                                                        if (isSelected) {
                                                            remove(value.value!!)
                                                        } else {
                                                            add(value.value!! as Int)
                                                        }
                                                    }.takeIf { it.isNotEmpty() }
                                            filterOption.set(newValue, current)
                                        }

                                        DiscoverTvStatusFilter -> {
                                            val list =
                                                (currentValue as? List<TvShowStatus>).orEmpty()
                                            val newValue =
                                                list
                                                    .toMutableList()
                                                    .apply {
                                                        if (isSelected) {
                                                            remove(value.value!!)
                                                        } else {
                                                            add(value.value!! as TvShowStatus)
                                                        }
                                                    }.takeIf { it.isNotEmpty() }
                                            filterOption.set(newValue, current)
                                        }

                                        DiscoverMovieContentRatingFilter,
                                        DiscoverTvContentRatingFilter,
                                        -> {
                                            val list = (currentValue as? List<String>).orEmpty()
                                            val newValue =
                                                list
                                                    .toMutableList()
                                                    .apply {
                                                        if (isSelected) {
                                                            remove(value.value!!)
                                                        } else {
                                                            add(value.value!! as String)
                                                        }
                                                    }.takeIf { it.isNotEmpty() }
                                            filterOption.set(newValue, current)
                                        }

                                        DiscoverRatingFilter -> {
                                            filterOption.set(
                                                value.value as? Int,
                                                current,
                                            )
                                        }
                                    }

                                onFilterChange.invoke(newFilter)
                                if (!filterOption.supportMultiple) {
                                    nestedDropDown = null
                                }
                            },
                            modifier = Modifier.focusRequester(focusRequester),
                        )
                    }
                }
            }
        }
    }
}

@PreviewTvSpec
@Composable
private fun ExpandableFilterButtonPreview() {
    WholphinTheme {
        Column {
            ExpandableFilterButton(
                filterCount = 2,
                onClick = {},
            )

            ExpandableFilterButton(
                filterCount = 0,
                onClick = {},
            )
        }
    }
}
