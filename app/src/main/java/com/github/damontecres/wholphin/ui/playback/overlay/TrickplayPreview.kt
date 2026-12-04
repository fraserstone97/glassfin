package com.github.damontecres.wholphin.ui.playback.overlay

import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.semibold
import com.github.damontecres.wholphin.ui.glass.GlassType
import androidx.compose.ui.graphics.Shadow
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import org.jellyfin.sdk.model.api.TrickplayInfo

@Composable
fun TrickplayPreview(
    seekProgressMs: Long,
    trickplayInfo: TrickplayInfo?,
    trickplayUrlFor: (Int) -> String?,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.ap),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier,
    ) {
        if (trickplayInfo != null) {
            val tilesPerImage = trickplayInfo.tileWidth * trickplayInfo.tileHeight
            val index =
                (seekProgressMs / trickplayInfo.interval).toInt() / tilesPerImage
            val imageUrl = remember(index) { trickplayUrlFor(index) }

            if (imageUrl != null) {
                SeekPreviewImage(
                    modifier = Modifier,
                    previewImageUrl = imageUrl,
                    seekProgressMs = seekProgressMs,
                    trickPlayInfo = trickplayInfo,
                )
            }
        }
        val resources = LocalResources.current
        val seekProgressSec = seekProgressMs / 1000L
        val seekText = remember(seekProgressSec) { clockTime(seekProgressSec * 1000) }
        BasicText(
            text = seekText,
            style = GlassType.Headline.semibold.copy(shadow = Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 8f)),
            color = { Color.White },
        )
    }
}
