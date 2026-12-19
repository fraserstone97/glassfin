package com.github.damontecres.wholphin.ui.glass

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextAlign
import com.github.damontecres.wholphin.ui.tryRequestFocus

/**
 * Apple's empty page: a bold title and one grey line, centred, nothing else. With [takeFocus] the
 * page still takes focus (invisibly) so Back and the sidebar behave as on a full page; without it
 * focus stays where it is, for an empty area under controls that can fill it (a library's Filter).
 */
@Composable
fun GlassEmptyState(
    title: String,
    message: String?,
    modifier: Modifier = Modifier,
    takeFocus: Boolean = true,
) {
    val focus = remember { FocusRequester() }
    if (takeFocus) LaunchedEffect(Unit) { focus.tryRequestFocus() }
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .then(if (takeFocus) Modifier.focusRequester(focus).focusable() else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(
                text = title,
                style = GlassType.Title3.bold.copy(textAlign = TextAlign.Center),
                color = { GlassColors.Label },
            )
            if (!message.isNullOrBlank()) {
                BasicText(
                    text = message,
                    style = GlassType.Callout.copy(textAlign = TextAlign.Center),
                    color = { GlassColors.LabelSecondary },
                    modifier = Modifier.padding(top = 16.ap).widthIn(max = 1400.ap),
                )
            }
        }
    }
}
