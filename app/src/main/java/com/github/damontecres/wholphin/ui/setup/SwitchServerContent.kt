package com.github.damontecres.wholphin.ui.setup

import com.github.damontecres.wholphin.ui.glass.GlassButton
import com.github.damontecres.wholphin.ui.glass.GlassSpinner
import com.github.damontecres.wholphin.ui.glass.GlassTextField
import com.github.damontecres.wholphin.ui.glass.setup.GlassSetupSheet
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.setup.SetupHeader
import com.github.damontecres.wholphin.ui.glass.setup.SetupRow
import com.github.damontecres.wholphin.ui.glass.setup.SetupText
import com.github.damontecres.wholphin.ui.glass.setup.setupBackdrop
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import android.Manifest
import android.content.res.Resources
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.ui.components.DialogItem
import com.github.damontecres.wholphin.ui.components.DialogPopup
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.rememberInt
import com.github.damontecres.wholphin.ui.serverSupportedMessage
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.LoadingState
import org.jellyfin.sdk.model.ServerVersion
import timber.log.Timber

@Composable
fun SwitchServerContent(
    modifier: Modifier = Modifier,
    viewModel: SwitchServerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(Unit) {
        viewModel.init()
    }

    when (val st = state.loading) {
        is LoadingState.Error -> ErrorMessage(st, modifier)

        LoadingState.Loading,
        LoadingState.Pending,
        -> LoadingPage(modifier)

        LoadingState.Success -> SwitchServerContentInternal(state, viewModel, modifier)
    }
}

@Composable
private fun SwitchServerContentInternal(
    state: SwitchServerState,
    viewModel: SwitchServerViewModel,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val focusRequesters =
        remember(state.servers.size) { List(state.servers.size + 1) { FocusRequester() } }
    var showAddServer by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf<JellyfinServer?>(null) }
    var focusedIndex by rememberInt(0)
    // Glassfin: a tvOS setup list — each server a row with its address and status.
    Box(modifier = modifier.fillMaxSize().setupBackdrop()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 190.ap),
        ) {
            SetupHeader(
                title = "Choose a Server",
                subtitle = "Glassfin plays from your Jellyfin server.",
                modifier = Modifier.padding(bottom = 64.ap),
            )
            LaunchedEffect(state.loading) {
                if (state.loading == LoadingState.Success) focusRequesters.firstOrNull()?.tryRequestFocus()
            }
            LazyColumn(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.ap),
                contentPadding = PaddingValues(vertical = 12.ap),
                modifier = Modifier.heightIn(max = 560.ap).focusGroup(),
            ) {
                itemsIndexed(state.servers) { index, server ->
                    val status = server.status
                    SetupRow(
                        title = server.server.name?.ifBlank { null } ?: server.server.url,
                        subtitle = server.server.url,
                        busy = status == ServerConnectionStatus.Pending,
                        trailing =
                            when (status) {
                                is ServerConnectionStatus.Success -> status.systemInfo.version?.let { "Jellyfin $it" }
                                is ServerConnectionStatus.Error -> "Can't Connect"
                                ServerConnectionStatus.Pending -> null
                            },
                        trailingColor = if (status is ServerConnectionStatus.Error) Color(0xFFFF453A) else null,
                        onClick = {
                            when (status) {
                                is ServerConnectionStatus.Success -> viewModel.switchServer(server.server)
                                ServerConnectionStatus.Pending -> Unit
                                is ServerConnectionStatus.Error -> viewModel.testServer(server.server)
                            }
                        },
                        onLongClick = { showDeleteDialog = server.server },
                        onFocus = { focusedIndex = index },
                        focusRequester = focusRequesters[index],
                    )
                }
                item {
                    SetupRow(
                        title = "Add Server…",
                        onClick = { showAddServer = true },
                        onFocus = { focusedIndex = -1 },
                        focusRequester = focusRequesters.last(),
                    )
                }
            }
        }

        val errorMessage =
            remember(resources, focusedIndex, state.servers) {
                val server = state.servers.getOrNull(focusedIndex)
                serverErrorMessage(server, resources)
            }
        errorMessage?.let {
            SetupText(
                text = it,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 120.ap),
            )
        }

        // Delete server dialog
        showDeleteDialog?.let { server ->
            DialogPopup(
                showDialog = true,
                title = server.name ?: server.url,
                dialogItems =
                    listOf(
                        DialogItem(
                            stringResource(R.string.switch_servers),
                            R.string.fa_arrow_left_arrow_right,
                        ) {
                            viewModel.switchServer(server)
                            showDeleteDialog = null
                        },
                        DialogItem(
                            stringResource(R.string.delete),
                            Icons.Default.Delete,
                            Color.Red.copy(alpha = .8f),
                        ) {
                            viewModel.removeServer(server)
                            showDeleteDialog = null
                        },
                    ),
                onDismissRequest = { showDeleteDialog = null },
                dismissOnClick = true,
                waitToLoad = true,
                properties = DialogProperties(),
                elevation = 5.dp,
            )
        }

        if (showAddServer) {
            AddServerDialog(
                onDismissRequest = { showAddServer = false },
                viewModel = viewModel,
            )
        }
    }
}

@Composable
private fun AddServerDialog(
    onDismissRequest: () -> Unit,
    viewModel: SwitchServerViewModel,
) {
    val state by viewModel.state.collectAsState()
    var showEnterAddress by remember { mutableStateOf(false) }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { isGranted ->
            if (isGranted) {
                viewModel.discoverServers()
            } else {
                showEnterAddress = true
            }
        }

    LaunchedEffect(Unit) {
        viewModel.clearAddServerState()
        if (!showEnterAddress) {
            if (viewModel.hasPermission) {
                viewModel.discoverServers()
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
                permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            } else {
                Timber.w(
                    "No ACCESS_LOCAL_NETWORK permission, but API <%s: %s",
                    Build.VERSION_CODES.CINNAMON_BUN,
                    Build.VERSION.SDK_INT,
                )
            }
        }
    }

    val buttonFocusRequester = remember { FocusRequester() }

    // Default focus to first discovered server if available
    LaunchedEffect(showEnterAddress) {
        if (!showEnterAddress) {
            buttonFocusRequester.tryRequestFocus()
        }
    }
    // Servers arrive a moment after the sheet opens, with focus already on Enter Address: move
    // it up to the first one found, as tvOS lists what it finds above the manual option.
    val anyFound = state.discoveredServers.isNotEmpty()
    LaunchedEffect(anyFound) {
        if (anyFound && !showEnterAddress) {
            androidx.compose.runtime.withFrameNanos { }
            buttonFocusRequester.tryRequestFocus()
        }
    }

    val dismiss = {
        showEnterAddress = false
        viewModel.clearAddServerState()
        onDismissRequest.invoke()
    }
    // Glassfin: tvOS's setup step — servers found on the network as rows, or an address field.
    GlassSetupSheet(
        title = "Add Server",
        subtitle = if (showEnterAddress) "Enter the address of your Jellyfin server." else "Servers found on your network",
        onDismissRequest = dismiss,
    ) {
        if (!showEnterAddress) {
            if (state.discoveredServers.isEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    GlassSpinner(sizePx = 40)
                    SetupText("Looking for servers…")
                }
            } else {
                LazyColumn(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.ap),
                    contentPadding = PaddingValues(vertical = 12.ap),
                    modifier = Modifier.heightIn(max = 420.ap),
                ) {
                    items(
                        state.discoveredServers.size,
                        key = { state.discoveredServers[it].url },
                    ) { index ->
                        val server = state.discoveredServers[index]
                        SetupRow(
                            title = server.name?.ifBlank { null } ?: server.url,
                            subtitle = server.url,
                            onClick = { viewModel.addServer(server.url, showToast = true) },
                            focusRequester = if (index == 0) buttonFocusRequester else null,
                        )
                    }
                }
            }
            SetupRow(
                title = "Enter Address…",
                onClick = { showEnterAddress = true },
                focusRequester = if (state.discoveredServers.isEmpty()) buttonFocusRequester else null,
            )
        } else {
            val addServerState = state.addServerState
            var url by remember { mutableStateOf("") }
            val submit = {
                viewModel.addServer(url, showToast = false)
            }
            val textBoxFocusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                textBoxFocusRequester.tryRequestFocus()
            }
            LaunchedEffect(url) {
                viewModel.clearAddServerState()
            }
            GlassTextField(
                value = url,
                onValueChange = { url = it },
                placeholder = "http://jellyfin.local:8096",
                isError = addServerState is LoadingState.Error,
                focusRequester = textBoxFocusRequester,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go,
                    ),
                keyboardActions = KeyboardActions(onGo = { submit.invoke() }),
                modifier = Modifier.testTag("server_url_text"),
            )
            when (val st = addServerState) {
                is LoadingState.Error -> {
                    SetupText(
                        text = st.message ?: st.exception?.localizedMessage ?: "An error occurred",
                        color = Color(0xFFFF453A),
                    )
                }

                else -> {}
            }
            if (addServerState == LoadingState.Loading) {
                GlassSpinner(sizePx = 48)
            } else {
                GlassButton(
                    text = "Connect",
                    onClick = { submit.invoke() },
                    enabled = url.isNotNullOrBlank() && addServerState == LoadingState.Pending,
                )
            }
        }
    }
}

fun serverErrorMessage(
    server: ServerState?,
    resources: Resources,
): String? =
    if (server == null || server.status == ServerConnectionStatus.Pending) {
        null
    } else if (server.status is ServerConnectionStatus.Success) {
        resources.serverSupportedMessage(
            server.versionSupported,
            server.status.systemInfo.version
                ?.let { ServerVersion.fromString(it) },
        )
    } else if (server.status is ServerConnectionStatus.Error) {
        server.status.message
    } else {
        resources.serverSupportedMessage(
            server.versionSupported,
            null,
        )
    }

@Composable
fun BoxScope.SwitchErrorMessage(message: String?) {
    message?.let {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 32.dp, end = 32.dp, bottom = 32.dp)
                    .align(Alignment.BottomCenter),
        )
    }
}
