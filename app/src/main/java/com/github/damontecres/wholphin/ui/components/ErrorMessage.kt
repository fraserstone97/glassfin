package com.github.damontecres.wholphin.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.services.ServerReportService
import com.github.damontecres.wholphin.ui.glass.GlassButton
import com.github.damontecres.wholphin.ui.glass.GlassColors
import com.github.damontecres.wholphin.ui.glass.GlassLayout
import com.github.damontecres.wholphin.ui.glass.GlassStyle
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.LocalGlassTabBarFocused
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.LoadingState
import dagger.hilt.android.lifecycle.HiltViewModel
import org.jellyfin.sdk.api.client.exception.TimeoutException
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class ErrorViewModel
    @Inject
    constructor(
        private val serverReportService: ServerReportService,
    ) : ViewModel() {
        fun sendLogs() {
            viewModelScope.launchIO { serverReportService.sendAppLogs() }
        }
    }

/**
 * The one line an error shows: the caller's own message when it gave one, otherwise a plain
 * sentence for the kind of failure. Exception text and causes never reach the screen (they're
 * in the logs).
 */
internal fun errorLine(
    message: String?,
    exception: Throwable?,
): String {
    message
        ?.lineSequence()
        ?.firstOrNull { it.isNotBlank() }
        ?.trim()
        ?.let { return it }
    val connection =
        generateSequence(exception) { it.cause }
            .take(8)
            .any { it is IOException || it is TimeoutException }
    return if (connection) "Couldn't connect to the server." else "Something went wrong."
}

/**
 * Shows that something couldn't load, in Glass style and small enough to sit inline (in a row, a
 * dialog or a whole page): one grey Callout line inside the safe area, then a focused Try Again
 * button when [onRetry] is given and a secondary Send Logs button that sends the app's logs to
 * the server. Centred when [modifier] gives it room.
 */
@Composable
fun ErrorMessage(
    message: String?,
    exception: Throwable?,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    viewModel: ErrorViewModel = hiltViewModel(),
) {
    val line = remember(message, exception) { errorLine(message, exception) }
    val retryFocus = remember { FocusRequester() }
    // As other content that loads, it leaves focus on a tab bar the user is moving along.
    val tabBarFocused = LocalGlassTabBarFocused.current
    if (onRetry != null) LaunchedEffect(Unit) { if (!tabBarFocused()) retryFocus.tryRequestFocus() }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(36.ap),
            modifier = Modifier.padding(horizontal = GlassLayout.SAFE_X.ap, vertical = GlassLayout.SAFE_Y.ap),
        ) {
            BasicText(
                text = line,
                style = GlassType.Callout.copy(textAlign = TextAlign.Center),
                color = { GlassColors.LabelSecondary },
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 1200.ap),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(24.ap)) {
                if (onRetry != null) {
                    GlassButton(
                        text = "Try Again",
                        onClick = onRetry,
                        focusRequester = retryFocus,
                    )
                }
                GlassButton(
                    text = "Send Logs",
                    onClick = viewModel::sendLogs,
                    style = GlassStyle.Plain,
                )
            }
        }
    }
}

@Composable
fun ErrorMessage(
    error: LoadingState.Error,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) = ErrorMessage(
    message = error.message,
    exception = error.exception,
    modifier = modifier,
    onRetry = onRetry,
)

@Composable
fun ErrorMessage(
    error: DataLoadingState.Error,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) = ErrorMessage(
    message = error.message,
    exception = error.exception,
    modifier = modifier,
    onRetry = onRetry,
)
