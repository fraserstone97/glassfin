package com.github.damontecres.wholphin.ui.search

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.glass.GlassColors
import com.github.damontecres.wholphin.ui.glass.GlassMenuDialog
import com.github.damontecres.wholphin.ui.glass.GlassMenuPanel
import com.github.damontecres.wholphin.ui.glass.GlassMenuSeparator
import com.github.damontecres.wholphin.ui.glass.GlassMenuSlotRow
import com.github.damontecres.wholphin.ui.glass.GlassTextField
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.semibold
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.BaseItemKind

private const val PANEL_W = 760

/**
 * Picking a collection or playlist for a home row, as a glass menu: a search field at the top,
 * then what matches and, below, the library's own suggestions. Each one is a menu row with its
 * size underneath; Select picks it.
 */
@Composable
fun SearchForContent(
    searchType: BaseItemKind,
    onClick: (BaseItem) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchForViewModel =
        hiltViewModel<SearchForViewModel, SearchForViewModel.Factory>(
            key = searchType.serialName,
            creationCallback = {
                it.create(searchType)
            },
        ),
) {
    val state by viewModel.state.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var immediateSearchQuery by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val fieldFocus = remember { FocusRequester() }
    val firstRow = remember { FocusRequester() }

    LifecycleResumeEffect(Unit) {
        onPauseOrDispose {
            viewModel.voiceInputManager.stopListening()
        }
    }

    LaunchedEffect(query) {
        when {
            immediateSearchQuery == query -> {
                immediateSearchQuery = null
            }

            else -> {
                delay(750L)
                viewModel.search(searchType, query)
            }
        }
    }

    // Start on the first suggestion once there is one, else on the field.
    val hasRows = (state.recent as? SearchResult.Success)?.items?.any { it != null } == true
    val hasRowsNow by rememberUpdatedState(hasRows)
    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(1200)
        if (!hasRowsNow) fieldFocus.tryRequestFocus()
    }
    LaunchedEffect(hasRows) {
        if (hasRows) {
            withFrameNanos { }
            firstRow.tryRequestFocus()
        }
    }

    val what =
        when (searchType) {
            BaseItemKind.BOX_SET -> stringResource(R.string.collections)
            BaseItemKind.PLAYLIST -> stringResource(R.string.playlists)
            else -> ""
        }
    val resultsTitle = stringResource(R.string.results)
    val suggestionsTitle = stringResource(R.string.suggestions)
    GlassMenuPanel(
        title = stringResource(R.string.search_for, what),
        widthPx = PANEL_W,
        maxHeightPx = 900,
        origin = TransformOrigin.Center,
        listState = listState,
        modifier = modifier,
    ) {
        item(key = "field") {
            GlassTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search $what",
                widthPx = PANEL_W - 60,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions =
                    KeyboardActions(onSearch = {
                        immediateSearchQuery = query
                        viewModel.search(searchType, query)
                    }),
                focusRequester = fieldFocus,
                modifier = Modifier.padding(start = 10.ap, top = 4.ap, bottom = 12.ap),
            )
        }
        if (query.isNotBlank()) {
            resultRows("results", resultsTitle, state.results, onClick, null)
            item(key = "sep") { GlassMenuSeparator() }
        }
        resultRows("recent", suggestionsTitle, state.recent, onClick, firstRow)
    }
}

private fun LazyListScope.resultRows(
    key: String,
    title: String,
    result: SearchResult,
    onClick: (BaseItem) -> Unit,
    firstRow: FocusRequester?,
) {
    item(key = "$key-title") {
        BasicText(
            text = title,
            style = GlassType.Caption1.semibold,
            color = { GlassColors.LabelSecondary },
            modifier = Modifier.padding(start = 24.ap, top = 8.ap, bottom = 6.ap),
        )
    }
    val items = (result as? SearchResult.Success)?.items?.filterNotNull().orEmpty()
    if (items.isEmpty()) {
        item(key = "$key-status") {
            BasicText(
                text =
                    when (result) {
                        SearchResult.Searching -> "Searching…"
                        is SearchResult.Error -> "Couldn't search: ${result.ex.localizedMessage ?: "error"}"
                        else -> "Nothing Found"
                    },
                style = GlassType.Callout,
                color = { GlassColors.LabelTertiary },
                modifier = Modifier.padding(start = 24.ap, top = 4.ap, bottom = 12.ap),
            )
        }
    } else {
        itemsIndexed(items, key = { _, it -> "$key-${it.id}" }) { i, item ->
            val count = item.data.childCount
            GlassMenuSlotRow(
                onClick = { onClick(item) },
                headline = { Text(text = item.name ?: "", maxLines = 1) },
                supporting =
                    count?.let {
                        { Text(text = if (it == 1) "1 item" else "$it items") }
                    },
                focusRequester = if (i == 0) firstRow else null,
            )
        }
    }
}

@Composable
fun SearchForDialog(
    onDismissRequest: () -> Unit,
    searchType: BaseItemKind,
    onClick: (BaseItem) -> Unit,
) {
    GlassMenuDialog(
        onDismissRequest = onDismissRequest,
        alignment = Alignment.Center,
        // Deeper than a menu's: the picker sits over the busy home preview.
        dim = 0.6f,
    ) {
        SearchForContent(
            searchType = searchType,
            onClick = onClick,
        )
    }
}
