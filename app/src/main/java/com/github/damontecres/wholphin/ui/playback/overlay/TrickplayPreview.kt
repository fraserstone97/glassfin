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
import org.jellyfin.sdk.model.api.TrickplayInfo

/**
 * The scrub preview: the trickplay picture for [seekProgressMs] (when there are pictures) over
 * its time. [images] shares sheets already loaded for the bar; without it the preview loads its
 * own.
 */
@Composable
fun TrickplayPreview(
    seekProgressMs: Long,
    trickplayInfo: TrickplayInfo?,
    trickplayUrlFor: (Int) -> String?,
    modifier: Modifier = Modifier,
    images: TrickplayImages? = null,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.ap),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier,
    ) {
        val sheets = images ?: rememberTrickplayImages(trickplayInfo, trickplayUrlFor)
        if (sheets != null) {
            SeekPreviewImage(
                images = sheets,
                seekProgressMs = seekProgressMs,
            )
        }
        val seekProgressSec = seekProgressMs / 1000L
        val seekText = remember(seekProgressSec) { clockTime(seekProgressSec * 1000) }
        BasicText(
            text = seekText,
            // Tabular figures, so the time holds still over the playhead as it counts
            style =
                GlassType.Headline.semibold.copy(
                    shadow = Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 8f),
                    fontFeatureSettings = "tnum",
                ),
            color = { Color.White },
        )
    }
}
