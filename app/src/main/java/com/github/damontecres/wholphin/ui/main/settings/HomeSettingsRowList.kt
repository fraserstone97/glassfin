package com.github.damontecres.wholphin.ui.main.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import com.github.damontecres.wholphin.ui.glass.bold
import com.github.damontecres.wholphin.ui.glass.semibold
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.HomeRowConfigDisplay
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.rememberInt
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.launch

enum class MoveDirection {
    UP,
    DOWN,
}

private const val POS_ADD_ROW = 0
private const val POS_SOURCE = POS_ADD_ROW + 1
private const val POS_SETTINGS = POS_SOURCE + 1
private const val POS_PRESETS = POS_SETTINGS + 1

@Composable
fun HomeSettingsRowList(
    state: HomePageSettingsState,
    onClick: (Int, HomeRowConfigDisplay) -> Unit,
    onClickAdd: () -> Unit,
    onClickSettings: () -> Unit,
    onClickPresets: () -> Unit,
    onClickMove: (MoveDirection, Int) -> Unit,
    onClickDelete: (Int) -> Unit,
    onClickSourceSettings: () -> Unit,
    modifier: Modifier,
) {
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val itemsBeforeRows = POS_PRESETS + 1 // +1 for divider
    val focusRequesters =
        remember(state.rows.size) { List(itemsBeforeRows + state.rows.size) { FocusRequester() } }

    var position by rememberInt(0)

    LaunchedEffect(Unit) {
        // The rows are laid out lazily: bring the one left back into view, wait a frame, then
        // focus it (else focus fell back to Add Row).
        if (position > 0) listState.scrollToItem(position)
        androidx.compose.runtime.withFrameNanos { }
        focusRequesters.getOrNull(position)?.tryRequestFocus()
    }
    Column(modifier = modifier) {
        TitleText(stringResource(R.string.customize_home))
        HomeSettingsLazyColumn(
            state = listState,
            modifier =
                modifier
                    .fillMaxHeight()
                    // Entering the list (on opening, or coming back from a row's page) lands
                    // on the row last used.
                    .focusRestorer(focusRequesters.getOrElse(position) { focusRequesters[POS_ADD_ROW] }),
        ) {
            item {
                HomeSettingsListItem(
                    selected = false,
                    headlineText = stringResource(R.string.add_row),
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        position = POS_ADD_ROW
                        onClickAdd.invoke()
                    },
                    modifier = Modifier.focusRequester(focusRequesters[POS_ADD_ROW]),
                )
            }
            item {
                HomeSettingsListItem(
                    selected = false,
                    headlineText = "Source",
                    leadingContent = {
                        Text(
                            text = stringResource(R.string.fa_download),
                            fontFamily = FontAwesome,
                        )
                    },
                    supportingContent = {
                        Text(text = stringResource(state.source.stringResId))
                    },
                    onClick = {
                        position = POS_SOURCE
                        onClickSourceSettings.invoke()
                    },
                    modifier = Modifier.focusRequester(focusRequesters[POS_SOURCE]),
                )
            }
            item {
                HomeSettingsListItem(
                    selected = false,
                    headlineText = stringResource(R.string.settings),
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        position = POS_SETTINGS
                        onClickSettings.invoke()
                    },
                    modifier = Modifier.focusRequester(focusRequesters[POS_SETTINGS]),
                )
            }
            item {
                HomeSettingsListItem(
                    selected = false,
                    headlineText = stringResource(R.string.display_presets),
                    supportingContent = {
                        Text(
                            text = stringResource(R.string.display_presets_description),
                        )
                    },
                    leadingContent = {
                        Text(
                            text = stringResource(R.string.fa_sliders),
                            fontFamily = FontAwesome,
                        )
                    },
                    onClick = {
                        position = POS_PRESETS
                        onClickPresets.invoke()
                    },
                    modifier = Modifier.focusRequester(focusRequesters[POS_PRESETS]),
                )
            }
            item {
                SubTitleText(stringResource(R.string.home_rows) + " (${state.rows.size})")
            }
            itemsIndexed(state.rows, key = { _, row -> row.id }) { index, row ->
                HomeRowConfigContent(
                    config = row,
                    moveUpAllowed = index > 0,
                    moveDownAllowed = index != state.rows.lastIndex,
                    deleteAllowed = state.rows.size > 1,
                    onClickMove = {
                        onClickMove.invoke(it, index)
                        val newIndex = if (it == MoveDirection.UP) index - 1 else index + 1
                        scope.launch {
                            val scrollIndex = itemsBeforeRows + newIndex
                            if (scrollIndex < listState.firstVisibleItemIndex ||
                                scrollIndex > listState.layoutInfo.visibleItemsInfo.lastIndex
                            ) {
                                listState.animateScrollToItem(scrollIndex)
                            }
                        }
                        // At either end the arrow that moved the row can't be focused any more:
                        // keep focus on the row itself.
                        if (newIndex == 0 || newIndex == state.rows.lastIndex) {
                            scope.launch {
                                androidx.compose.runtime.withFrameNanos { }
                                focusRequesters.getOrNull(itemsBeforeRows + newIndex)?.tryRequestFocus()
                            }
                        }
                    },
                    onClickDelete = {
                        if (index != state.rows.lastIndex) {
                            focusManager.moveFocus(FocusDirection.Down)
                        } else {
                            focusManager.moveFocus(FocusDirection.Up)
                        }
                        onClickDelete.invoke(index)
                    },
                    onClick = {
                        position = itemsBeforeRows + index
                        onClick.invoke(index, row)
                    },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .focusRequester(focusRequesters[itemsBeforeRows + index]),
                )
            }
        }
    }
}

@Composable
fun HomeRowConfigContent(
    config: HomeRowConfigDisplay,
    moveUpAllowed: Boolean,
    moveDownAllowed: Boolean,
    deleteAllowed: Boolean,
    onClick: () -> Unit,
    onClickMove: (MoveDirection) -> Unit,
    onClickDelete: () -> Unit,
    modifier: Modifier,
) {
    Box(
        modifier = modifier,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp, max = 88.dp),
        ) {
            HomeSettingsListItem(
                selected = false,
                headlineText = config.title.getString(),
                onClick = onClick,
                modifier = Modifier.weight(1f),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.wrapContentWidth(),
            ) {
                RowEditButton(Icons.Filled.KeyboardArrowUp, "Move Up", moveUpAllowed) { onClickMove.invoke(MoveDirection.UP) }
                RowEditButton(Icons.Filled.KeyboardArrowDown, "Move Down", moveDownAllowed) { onClickMove.invoke(MoveDirection.DOWN) }
                RowEditButton(Icons.Filled.Delete, "Remove Row", deleteAllowed, onClickDelete)
            }
        }
    }
}

/** A small round glass button beside a row; greyed and skipped by focus when not allowed. */
@Composable
internal fun RowEditButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    allowed: Boolean,
    onClick: () -> Unit,
) {
    com.github.damontecres.wholphin.ui.glass.GlassCircleButton(
        icon = icon,
        description = description,
        onClick = { if (allowed) onClick() },
        sizePx = 56,
        style = com.github.damontecres.wholphin.ui.glass.GlassStyle.GlassDark,
        modifier =
            Modifier
                .graphicsLayer { alpha = if (allowed) 1f else 0.3f }
                .focusProperties { canFocus = allowed },
    )
}

/** A Customise Home page title: Apple's bold headline in the panel, on the rows' text inset. */
@Composable
fun TitleText(
    title: String,
    modifier: Modifier = Modifier,
) {
    androidx.compose.foundation.text.BasicText(
        text = title,
        style = com.github.damontecres.wholphin.ui.glass.GlassType.Headline.bold,
        color = { com.github.damontecres.wholphin.ui.glass.GlassColors.Label },
        maxLines = 2,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = 11.dp, top = 6.dp, bottom = 6.dp),
    )
}

/** A group header: tvOS's small uppercase grey label. */
@Composable
fun SubTitleText(
    title: String,
    modifier: Modifier = Modifier,
) {
    androidx.compose.foundation.text.BasicText(
        text = title.uppercase(),
        style = com.github.damontecres.wholphin.ui.glass.GlassType.Caption2.semibold,
        color = { com.github.damontecres.wholphin.ui.glass.GlassColors.LabelSecondary },
        maxLines = 1,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = 11.dp, top = 12.dp, bottom = 4.dp),
    )
}
