package com.github.damontecres.wholphin.ui.preferences

import android.content.Context
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.components.Button
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.tv.material3.Icon
import com.github.damontecres.wholphin.ui.glass.GlassMenuDialog
import com.github.damontecres.wholphin.ui.glass.GlassMenuPanel
import com.github.damontecres.wholphin.ui.glass.GlassMenuSlotRow
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.main.settings.RowEditButton
import com.github.damontecres.wholphin.ui.tryRequestFocus
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.ServerPreferencesDao
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.NavDrawerPinnedItem
import com.github.damontecres.wholphin.data.model.NavPinType
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.NavDrawerService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrServerRepository
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.main.settings.MoveDirection
import com.github.damontecres.wholphin.ui.nav.NavDrawerItem
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.WholphinDispatchers
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class NavDrawerPin(
    val id: String,
    val title: String,
    val pinned: Boolean,
    val item: NavDrawerItem,
) {
    companion object {
        fun create(
            context: Context,
            items: Map<NavDrawerItem, Boolean>,
        ) {
            items.map { (item, pinned) ->
                NavDrawerPin(item.id, item.name(context), pinned, item)
            }
        }
    }
}

private fun <T> List<T>.move(
    direction: MoveDirection,
    index: Int,
): List<T> =
    toMutableList().apply {
        if (direction == MoveDirection.DOWN) {
            val down = this[index]
            val up = this[index + 1]
            set(index, up)
            set(index + 1, down)
        } else {
            val up = this[index]
            val down = this[index - 1]
            set(index - 1, up)
            set(index, down)
        }
    }

@Composable
fun NavDrawerPreference(
    title: String,
    summary: String?,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    viewModel: NavDrawerPreferencesViewModel = hiltViewModel(),
) {
    val items by viewModel.state.collectAsState()
    var showDialog by remember { mutableStateOf(false) }
    ClickPreference(
        title = title,
        summary = summary,
        onClick = { showDialog = true },
        interactionSource = interactionSource,
        modifier = modifier,
        // Glassfin: it opens a list, so it shows tvOS's chevron
        chevron = true,
    )
    if (showDialog) {
        NavDrawerPreferenceDialog(
            items = items,
            onDismissRequest = {
                viewModel.save()
                showDialog = false
            },
            onClick = { index ->
                val newItems =
                    items.toMutableList().apply {
                        set(index, items[index].let { it.copy(pinned = !it.pinned) })
                    }
                viewModel.update(newItems)
            },
            onMoveUp = { index ->
                viewModel.update(items.move(MoveDirection.UP, index))
            },
            onMoveDown = { index ->
                viewModel.update(items.move(MoveDirection.DOWN, index))
            },
        )
    }
}

/**
 * Choosing which pages show in the sidebar, as a glass menu: each row shows or hides its page
 * (a tick when shown) and the round arrows beside it move it up or down the list.
 */
@Composable
fun NavDrawerPreferenceDialog(
    items: List<NavDrawerPin>,
    onDismissRequest: () -> Unit,
    onClick: (Int) -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // One requester per page, so focus can follow a row that's moved to an end (where the
    // arrow that moved it can no longer be focused).
    val rowFocus = remember { mutableMapOf<String, FocusRequester>() }
    val focusRow: (String) -> Unit = { id ->
        scope.launch {
            withFrameNanos { }
            rowFocus[id]?.tryRequestFocus()
        }
    }
    LaunchedEffect(items.isNotEmpty()) {
        if (items.isNotEmpty()) {
            withFrameNanos { }
            rowFocus[items.first().id]?.tryRequestFocus()
        }
    }
    GlassMenuDialog(
        onDismissRequest = onDismissRequest,
        alignment = Alignment.Center,
        dim = 0.3f,
    ) {
        GlassMenuPanel(
            title = "Sidebar",
            widthPx = 760,
            maxHeightPx = 900,
            origin = TransformOrigin.Center,
            listState = listState,
        ) {
            itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                NavDrawerPreferenceListItem(
                    title = item.title,
                    pinned = item.pinned,
                    moveUpAllowed = index > 0,
                    moveDownAllowed = index < items.lastIndex,
                    onClick = { onClick.invoke(index) },
                    onMoveUp = {
                        onMoveUp.invoke(index)
                        if (index - 1 == 0) focusRow(item.id)
                    },
                    onMoveDown = {
                        onMoveDown.invoke(index)
                        if (index + 1 == items.lastIndex) focusRow(item.id)
                    },
                    focusRequester = rowFocus.getOrPut(item.id) { FocusRequester() },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
fun NavDrawerPreferenceListItem(
    title: String,
    pinned: Boolean,
    moveUpAllowed: Boolean,
    moveDownAllowed: Boolean,
    onClick: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.ap),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
    ) {
        GlassMenuSlotRow(
            onClick = onClick,
            headline = { Text(text = title, maxLines = 1) },
            leading = {
                if (pinned) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        modifier = Modifier.size(30.ap),
                    )
                }
            },
            trailing = { Text(text = if (pinned) "Shown" else "Hidden") },
            focusRequester = focusRequester,
            modifier =
                Modifier
                    .weight(1f)
                    .semantics { contentDescription = "$title, ${if (pinned) "shown" else "hidden"}" },
        )
        RowEditButton(Icons.Filled.KeyboardArrowUp, "Move $title up", moveUpAllowed, onMoveUp)
        RowEditButton(Icons.Filled.KeyboardArrowDown, "Move $title down", moveDownAllowed, onMoveDown)
    }
}

/** Wholphin's small caret button (still used by the music queue). */
@Composable
fun MoveButton(
    @StringRes icon: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) = Button(
    onClick = onClick,
    enabled = enabled,
    modifier = Modifier.size(32.dp),
) {
    Text(
        text = stringResource(icon),
        fontSize = 16.sp,
        fontFamily = FontAwesome,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@HiltViewModel
class NavDrawerPreferencesViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        val navigationManager: NavigationManager,
        val backdropService: BackdropService,
        private val serverRepository: ServerRepository,
        private val navDrawerService: NavDrawerService,
        private val serverPreferencesDao: ServerPreferencesDao,
        private val seerrServerRepository: SeerrServerRepository,
    ) : ViewModel() {
        val state = MutableStateFlow<List<NavDrawerPin>>(listOf())

        init {
            viewModelScope.launchDefault {
                val state = navDrawerService.state.value
                val user = serverRepository.currentUser
                val seerr = seerrServerRepository.active.firstOrNull()
                if (user == null || seerr == null) {
                    return@launchDefault
                }
                val navDrawerPins =
                    withContext(WholphinDispatchers.IO) {
                        serverPreferencesDao
                            .getNavDrawerPinnedItems(user)
                            .associateBy { it.itemId }
                    }
                val allItems = state.let { it.items + it.moreItems }
                val pins =
                    allItems
                        .sortedBy {
                            navDrawerPins[it.id]?.order?.takeIf { it >= 0 } ?: Int.MAX_VALUE
                        }.mapNotNull {
                            if (!seerr && it is NavDrawerItem.Discover) {
                                null
                            } else {
                                // Assume pinned if unknown
                                val pinned = navDrawerPins[it.id]?.type ?: NavPinType.PINNED
                                NavDrawerPin(
                                    it.id,
                                    it.name(context),
                                    pinned == NavPinType.PINNED,
                                    it,
                                )
                            }
                        }
                this@NavDrawerPreferencesViewModel.state.value = pins
            }
        }

        fun update(items: List<NavDrawerPin>) {
            state.update { items }
        }

        fun save() {
            viewModelScope.launchIO(ExceptionHandler(true)) {
                serverRepository.currentUser?.let { user ->
                    serverRepository.currentUserDto?.let { userDto ->
                        if (user.id == userDto.id) {
                            val toSave =
                                state.value.mapIndexed { index, item ->
                                    NavDrawerPinnedItem(
                                        user.rowId,
                                        item.id,
                                        if (item.pinned) NavPinType.PINNED else NavPinType.UNPINNED,
                                        index,
                                    )
                                }
                            serverPreferencesDao.saveNavDrawerPinnedItems(*toSave.toTypedArray())
                            val discoverActive = seerrServerRepository.active.firstOrNull() == true
                            navDrawerService.updateNavDrawer(user, userDto, discoverActive)
                        } else {
                            throw IllegalStateException("User IDs do not match")
                        }
                    }
                }
            }
        }
    }
