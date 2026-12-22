package com.github.damontecres.wholphin.ui.playback.overlay

import com.github.damontecres.wholphin.ui.glass.GlassButton
import com.github.damontecres.wholphin.ui.glass.GlassStyle
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.skipStringRes
import com.github.damontecres.wholphin.ui.theme.PreviewInteractionSource
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import org.jellyfin.sdk.model.api.MediaSegmentType

@Composable
fun SkipSegmentButton(
    type: MediaSegmentType,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource? = null,
) {
    // Glassfin: tvOS's glass capsule ("Skip Intro"), focused white when it appears.
    GlassButton(
        text = stringResource(type.skipStringRes),
        onClick = onClick,
        onLongClick = onLongClick,
        heightPx = 66,
        style = GlassStyle.Player,
        modifier = modifier,
    )
}

@PreviewTvSpec
@Composable
fun SkipSegmentButtonPreview() {
    WholphinTheme {
        val source = remember { PreviewInteractionSource() }
        SkipSegmentButton(
            type = MediaSegmentType.INTRO,
            onClick = {},
            modifier = Modifier.padding(16.dp),
            interactionSource = source,
        )
    }
}
