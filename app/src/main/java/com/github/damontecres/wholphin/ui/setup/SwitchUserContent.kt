package com.github.damontecres.wholphin.ui.setup

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.services.SetupDestination
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.serverSupportedMessage
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.LoadingState
import kotlinx.coroutines.launch

@Composable
fun SwitchUserContent(
    server: JellyfinServer,
    modifier: Modifier = Modifier,
    viewModel: SwitchUserViewModel =
        hiltViewModel<SwitchUserViewModel, SwitchUserViewModel.Factory>(
            creationCallback = { it.create(server) },
        ),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        viewModel.init()
    }

    val state by viewModel.state.collectAsState()

    val currentUser by viewModel.serverRepository.currentUserFlow.collectAsState(null)
    var showAddUser by remember { mutableStateOf(false) }
    var addUser by remember(server) { mutableStateOf<JellyfinUser?>(null) }
    var username by remember(addUser) { mutableStateOf(addUser?.name ?: "") }

    fun showAddUserDialog(user: JellyfinUser?) {
        addUser = user
        showAddUser = true
    }

    fun hideAddUserDialog() {
        addUser = null
        showAddUser = false
    }

    fun trySwitchUser(user: JellyfinUser) {
        val result = viewModel.trySwitchUser(user)
        scope.launch {
            when (val r = result.await()) {
                is SwitchUserResult.Error -> {
                    Toast.makeText(context, r.errorMessage, Toast.LENGTH_LONG).show()
                    if (r.showLogin) {
                        showAddUserDialog(user)
                    }
                }

                SwitchUserResult.Success -> {
                    // no-op, view model will navigate
                }
            }
        }
    }

    LaunchedEffect(state.switchUserState) {
        if (!showAddUser) {
            when (val s = state.switchUserState) {
                is LoadingState.Error -> {
                    val msg = s.message ?: s.exception?.localizedMessage
                    Toast.makeText(context, "Error: $msg", Toast.LENGTH_LONG).show()
                }

                else -> {}
            }
        }
    }
    var switchUserWithPin by remember { mutableStateOf<JellyfinUser?>(null) }

    when (val st = state.loading) {
        is LoadingState.Error -> {
            ErrorMessage(st, modifier)
        }

        LoadingState.Loading,
        LoadingState.Pending,
        -> {
            LoadingPage(modifier)
        }

        LoadingState.Success -> {
            Box(modifier = modifier) {
                // Glassfin: tvOS's "Who's Watching?".
                com.github.damontecres.wholphin.ui.glass.setup.GlassProfilePicker(
                    users = state.users,
                    currentUserId = currentUser?.id,
                    serverName = server.name ?: server.url,
                    onSwitchUser = { user ->
                        if (user.accessToken == null || user.requireLogin) {
                            showAddUserDialog(user)
                        } else if (user.hasPin) {
                            switchUserWithPin = user
                        } else {
                            trySwitchUser(user)
                        }
                    },
                    onAddUser = { showAddUserDialog(null) },
                    onRemoveUser = { user -> viewModel.removeUser(user) },
                    onSwitchServer = {
                        viewModel.setupNavigationManager.navigateTo(SetupDestination.ServerList)
                    },
                )
                val resources = LocalResources.current
                val message =
                    remember(resources, state.serverVersionSupported) {
                        resources.serverSupportedMessage(
                            state.serverVersionSupported,
                            state.serverVersion,
                        )
                    }
                SwitchErrorMessage(message)
            }
        }
    }

    if (showAddUser) {
        var useQuickConnect by remember { mutableStateOf(state.quickConnectEnabled) }
        LaunchedEffect(Unit) {
            viewModel.clearSwitchUserState()
            viewModel.resetAttempts()
            if (useQuickConnect) {
                viewModel.initiateQuickConnect(server, addUser)
            }
        }
        // Glassfin: tvOS's sign-in step, full screen over the setup backdrop.
        val serverName = server.name ?: server.url
        val cancel = {
            viewModel.cancelQuickConnect()
            hideAddUserDialog()
        }
        com.github.damontecres.wholphin.ui.glass.setup.GlassSetupSheet(
            title = if (addUser != null) "Sign In as ${addUser?.name ?: ""}" else "Add User",
            subtitle = serverName,
            onDismissRequest = cancel,
        ) {
            val firstFocus = remember { FocusRequester() }
            if (useQuickConnect) {
                LaunchedEffect(Unit) { firstFocus.tryRequestFocus() }
                val code = state.quickConnectStatus?.code
                if (state.quickConnectStatus == null && state.switchUserState !is LoadingState.Error) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        com.github.damontecres.wholphin.ui.glass.GlassSpinner(sizePx = 40)
                        com.github.damontecres.wholphin.ui.glass.setup.SetupText("Getting a Quick Connect code…")
                    }
                } else if (state.quickConnectStatus != null) {
                    com.github.damontecres.wholphin.ui.glass.setup.SetupText(
                        "On a phone or computer signed in to Jellyfin, open your profile, choose " +
                            "Quick Connect and enter this code.",
                    )
                    com.github.damontecres.wholphin.ui.glass.setup.QuickConnectCode(code ?: "––––––")
                }
                UserStateError(state.switchUserState)
                com.github.damontecres.wholphin.ui.glass.GlassButton(
                    text = "Use Username and Password",
                    onClick = {
                        viewModel.cancelQuickConnect()
                        viewModel.clearSwitchUserState()
                        useQuickConnect = false
                    },
                    focusRequester = firstFocus,
                    modifier = Modifier.padding(top = 24.dp),
                )
            } else {
                var password by remember { mutableStateOf("") }
                val onSubmit = {
                    viewModel.login(
                        server,
                        addUser,
                        username,
                        password,
                    )
                }
                val passwordFocusRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    if (username.isBlank()) {
                        firstFocus.tryRequestFocus()
                    } else {
                        passwordFocusRequester.tryRequestFocus()
                    }
                }
                LaunchedEffect(password) {
                    viewModel.clearSwitchUserState()
                }
                val failed = state.switchUserState is LoadingState.Error
                com.github.damontecres.wholphin.ui.glass.GlassTextField(
                    value = username,
                    onValueChange = { username = it },
                    placeholder = stringResource(R.string.username),
                    isError = failed,
                    focusRequester = firstFocus,
                    keyboardOptions =
                        KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Next,
                        ),
                    keyboardActions = KeyboardActions(onNext = { passwordFocusRequester.tryRequestFocus() }),
                )
                com.github.damontecres.wholphin.ui.glass.GlassTextField(
                    value = password,
                    onValueChange = { password = it },
                    placeholder = stringResource(R.string.password),
                    password = true,
                    isError = failed,
                    focusRequester = passwordFocusRequester,
                    keyboardOptions =
                        KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Go,
                        ),
                    keyboardActions = KeyboardActions(onGo = { onSubmit.invoke() }),
                )
                UserStateError(state.switchUserState)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    modifier = Modifier.padding(top = 12.dp),
                ) {
                    com.github.damontecres.wholphin.ui.glass.GlassButton(
                        text = "Sign In",
                        onClick = { onSubmit.invoke() },
                        enabled = username.isNotNullOrBlank(),
                    )
                    if (state.quickConnectEnabled) {
                        com.github.damontecres.wholphin.ui.glass.GlassButton(
                            text = "Use Quick Connect",
                            onClick = {
                                viewModel.clearSwitchUserState()
                                useQuickConnect = true
                                viewModel.initiateQuickConnect(server, addUser)
                            },
                        )
                    }
                }
            }
            if (state.loginAttempts > 2) {
                com.github.damontecres.wholphin.ui.glass.setup.SetupText("Trouble signing in?", Modifier.padding(top = 24.dp))
                com.github.damontecres.wholphin.ui.glass.GlassButton(
                    text = stringResource(R.string.show_debug_info),
                    onClick = { viewModel.navigationManager.navigateTo(Destination.Debug) },
                )
            }
        }
    }
    switchUserWithPin?.let { user ->
        PinEntryDialog(
            onDismissRequest = { switchUserWithPin = null },
            onClickServerAuth = {
                showAddUserDialog(user)
                switchUserWithPin = null
            },
            onTextChange = {
                if (it == user.pin) {
                    trySwitchUser(user)
                }
            },
            pin = user.pin,
        )
    }
}

@Composable
private fun UserStateError(
    userState: LoadingState,
    modifier: Modifier = Modifier,
) {
    when (val s = userState) {
        is LoadingState.Error -> {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = modifier,
            ) {
                s.message?.let {
                    com.github.damontecres.wholphin.ui.glass.setup.SetupText(it, color = ErrorRed)
                }
                if (s.exception != null) {
                    s.exception.localizedMessage?.let {
                        com.github.damontecres.wholphin.ui.glass.setup.SetupText(it, color = ErrorRed)
                    }
                    s.exception.cause?.localizedMessage?.let {
                        com.github.damontecres.wholphin.ui.glass.setup.SetupText("Cause: $it", color = ErrorRed)
                    }
                }
            }
        }

        else -> {}
    }
}

private val ErrorRed = androidx.compose.ui.graphics.Color(0xFFFF453A)
