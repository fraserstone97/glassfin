package com.github.damontecres.wholphin.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.filter.DiscoverSort
import com.github.damontecres.wholphin.data.filter.DiscoverSortAndDirection
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.data.SortAndDirection
import com.github.damontecres.wholphin.ui.data.flip
import com.github.damontecres.wholphin.ui.data.getStringRes
import com.github.damontecres.wholphin.ui.glass.GlassButton
import com.github.damontecres.wholphin.ui.glass.GlassIcons
import com.github.damontecres.wholphin.ui.glass.GlassMenuPanel
import com.github.damontecres.wholphin.ui.glass.GlassMenuRow
import com.github.damontecres.wholphin.ui.glass.GlassMenuSeparator
import com.github.damontecres.wholphin.ui.tryRequestFocus
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder

/** A row of the Sort menu: a field to sort by or a direction, [checked] on the current one. */
sealed interface SortMenuRow {
    val checked: Boolean

    data class By(
        val sort: ItemSortBy,
        override val checked: Boolean,
    ) : SortMenuRow

    data class Direction(
        val direction: SortOrder,
        override val checked: Boolean,
    ) : SortMenuRow
}

/** The Sort menu: one row per option with the current one ticked, then Ascending and Descending. */
fun sortMenuRows(
    sortOptions: List<ItemSortBy>,
    current: SortAndDirection,
): List<SortMenuRow> =
    sortOptions.map { SortMenuRow.By(it, it == current.sort) } +
        listOf(SortOrder.ASCENDING, SortOrder.DESCENDING).map { SortMenuRow.Direction(it, it == current.direction) }

/** The sort that choosing this row gives, from [current]. */
fun SortMenuRow.applyTo(current: SortAndDirection): SortAndDirection =
    when (this) {
        is SortMenuRow.By -> current.copy(sort = sort)
        is SortMenuRow.Direction -> current.copy(direction = direction)
    }

/**
 * Glass capsule showing the current sort ("Name ↑") that opens a Glass menu under it: the sort
 * options with a tick on the current one, then Ascending and Descending. Choosing a row applies
 * it and closes the menu. Long pressing the button reverses the current sort.
 */
@Composable
fun SortByButton(
    sortOptions: List<ItemSortBy>,
    current: SortAndDirection,
    onSortChange: (SortAndDirection) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val sortName = stringResource(getStringRes(current.sort))
    val arrow = if (current.direction == SortOrder.ASCENDING) "\u2191" else "\u2193"
    GlassButton(
        text = "$sortName $arrow",
        icon = GlassIcons.Sort,
        onClick = { open = true },
        onLongClick = { onSortChange(current.flip()) },
        description = "Sort By, $sortName, ${if (current.direction == SortOrder.ASCENDING) "Ascending" else "Descending"}",
        modifier = modifier,
    )
    if (open) {
        val rows = remember(sortOptions, current) { sortMenuRows(sortOptions, current) }
        val focus = remember(rows.size) { List(rows.size) { FocusRequester() } }
        val ticked = remember(rows) { rows.indexOfFirst { it is SortMenuRow.By && it.checked }.coerceAtLeast(0) }
        // Opens scrolled to the ticked row (with a few above it), so it's there to take focus.
        val listState = rememberLazyListState(initialFirstVisibleItemIndex = (ticked - 3).coerceAtLeast(0))
        val dismiss = { open = false }
        HeaderMenu(onDismissRequest = dismiss) { originOf ->
            LaunchedEffect(Unit) {
                withFrameNanos { }
                focus.getOrNull(ticked)?.tryRequestFocus()
            }
            GlassMenuPanel(title = "Sort By", originOf = originOf, listState = listState) {
                itemsIndexed(rows) { index, row ->
                    GlassMenuRow(
                        title =
                            when (row) {
                                is SortMenuRow.By -> stringResource(getStringRes(row.sort))
                                is SortMenuRow.Direction -> if (row.direction == SortOrder.ASCENDING) "Ascending" else "Descending"
                            },
                        checked = row.checked,
                        onClick = {
                            dismiss()
                            val chosen = row.applyTo(current)
                            if (chosen != current) onSortChange(chosen)
                        },
                        focusRequester = focus[index],
                    )
                    // A hairline between the fields and the directions.
                    if (row is SortMenuRow.By && rows.getOrNull(index + 1) is SortMenuRow.Direction) {
                        GlassMenuSeparator()
                    }
                }
            }
        }
    }
}

@Composable
fun SortAndDirection.toAnnotatedString() =
    buildAnnotatedString {
        withStyle(SpanStyle(fontFamily = FontAwesome)) {
            append(
                stringResource(
                    if (direction == SortOrder.ASCENDING) {
                        R.string.fa_caret_up
                    } else {
                        R.string.fa_caret_down
                    },
                ),
            )
        }
        append(" ")
        append(stringResource(getStringRes(sort)))
    }

// TODO code duplicated from SortByButton
@Composable
fun DiscoverSortByButton(
    sortOptions: List<DiscoverSort>,
    current: DiscoverSortAndDirection,
    onSortChange: (DiscoverSortAndDirection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentSort = current.sort
    val currentDirection = current.direction
    var sortByDropDown by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        TextButton(
            onClick = { sortByDropDown = true },
            onLongClick = {
                onSortChange.invoke(current.flip())
            },
        ) {
            Text(
                text = current.toAnnotatedString(),
            )
        }

        DropdownMenu(
            expanded = sortByDropDown,
            onDismissRequest = { sortByDropDown = false },
        ) {
            sortOptions
//                .sortedBy { it.name }
                .forEach { sortOption ->
                    TvDropdownMenuItem(
                        leadingIcon = {
                            if (sortOption == currentSort) {
                                if (currentDirection == SortOrder.ASCENDING) {
                                    Text(
                                        text = stringResource(R.string.fa_caret_up),
                                        fontFamily = FontAwesome,
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.fa_caret_down),
                                        fontFamily = FontAwesome,
                                    )
                                }
                            }
                        },
                        text = {
                            Text(
                                text = stringResource(sortOption.stringRes),
                            )
                        },
                        onClick = {
                            sortByDropDown = false
                            val newDirection =
                                if (currentSort == sortOption) {
                                    currentDirection.flip()
                                } else {
                                    currentDirection
                                }
                            onSortChange.invoke(
                                DiscoverSortAndDirection(
                                    sortOption,
                                    newDirection,
                                ),
                            )
                        },
                    )
                }
        }
    }
}

@Composable
fun DiscoverSortAndDirection.toAnnotatedString() =
    buildAnnotatedString {
        withStyle(SpanStyle(fontFamily = FontAwesome)) {
            append(
                stringResource(
                    if (direction == SortOrder.ASCENDING) {
                        R.string.fa_caret_up
                    } else {
                        R.string.fa_caret_down
                    },
                ),
            )
        }
        append(" ")
        append(stringResource(sort.stringRes))
    }
