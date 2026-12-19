package com.github.damontecres.wholphin.ui.playback.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.HiddenFocusBox
import com.github.damontecres.wholphin.ui.formatTime
import com.github.damontecres.wholphin.ui.glass.DOT
import com.github.damontecres.wholphin.ui.glass.GlassImage
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.Lockup
import com.github.damontecres.wholphin.ui.glass.appleSeasonEpisode
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.bold
import com.github.damontecres.wholphin.ui.glass.formatRuntime
import com.github.damontecres.wholphin.ui.glass.home.RatingBox
import com.github.damontecres.wholphin.ui.glass.product.MetadataText
import com.github.damontecres.wholphin.ui.glass.product.ProductBadge
import com.github.damontecres.wholphin.ui.glass.product.mediaBadges
import com.github.damontecres.wholphin.ui.glass.semibold
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.ui.tryRequestFocus
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.extensions.ticks
import java.time.LocalTime

/**
 * tvOS's Info row in the player: the still, then what is playing (series and episode for an
 * episode), its year, rating, running time and when it ends, the file's format badges and the
 * synopsis. Up or a click goes back to the controls; Down opens [downState] (chapters or Up Next)
 * when given.
 */
@Composable
fun InfoRowOverlay(
    item: BaseItem,
    player: Player,
    controllerViewState: ControllerViewState,
    downState: OverlayViewState?,
    onChangeState: (OverlayViewState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val hiddenFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.tryRequestFocus() }
    val context = LocalContext.current
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current.density
    val d = item.data
    val isEpisode = item.type == BaseItemKind.EPISODE
    val url = remember(item.id) { queueStillUrl(imageUrlService, item, density) }
    val overline = if (isEpisode) listOfNotNull(d.seriesName, d.appleSeasonEpisode()).joinToString(DOT) else null
    val title = d.name ?: item.title.orEmpty()
    val badges = remember(item.id) { item.mediaBadges(null) }
    val endsAt =
        remember(item.id) {
            val remainingMs = (player.duration - player.currentPosition).coerceAtLeast(0L)
            val speed = player.playbackParameters.speed.takeIf { it > 0f } ?: 1f
            formatTime(context, LocalTime.now().plusSeconds((remainingMs / speed / 1000f).toLong()))
        }
    val metadata =
        listOfNotNull(
            d.productionYear?.toString(),
            formatRuntime(d.runTimeTicks?.ticks),
            stringResource(R.string.ends_at, endsAt),
        ).joinToString(DOT)

    Column(modifier = modifier) {
        HiddenFocusBox(hiddenFocusRequester) {
            onChangeState.invoke(OverlayViewState.CONTROLLER)
        }
        BasicText(
            text = "Info",
            style = GlassType.Title3.bold,
            color = { Color.White },
            modifier = Modifier.padding(start = 80.ap),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(40.ap),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 80.ap, end = 80.ap, top = 34.ap, bottom = 40.ap),
        ) {
            Lockup(
                shape = ROW_STILL_SHAPE,
                onClick = { onChangeState.invoke(OverlayViewState.CONTROLLER) },
                onFocus = { controllerViewState.pulseControls() },
                reserveCaption = false,
                description = title,
                focusRequester = focusRequester,
                modifier =
                    Modifier.focusProperties {
                        up = hiddenFocusRequester
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    },
            ) {
                Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.08f))) {
                    GlassImage(url)
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(8.ap),
                modifier = Modifier.weight(1f),
            ) {
                overline?.let {
                    BasicText(
                        text = it.uppercase(),
                        style = GlassType.Caption3.semibold,
                        color = { Color.White.copy(alpha = 0.55f) },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicText(
                    text = title,
                    style = GlassType.Headline.bold,
                    color = { Color.White },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.ap),
                ) {
                    MetadataText(metadata)
                    d.officialRating?.let { RatingBox(it) }
                    badges.forEach { ProductBadge(it) }
                }
                d.overview?.takeIf { it.isNotBlank() }?.let {
                    BasicText(
                        text = it,
                        style = GlassType.Callout,
                        color = { Color.White.copy(alpha = 0.75f) },
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (downState != null) {
            // Down from the still opens the next row.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .onFocusChanged {
                        if (it.isFocused) onChangeState.invoke(downState)
                    }.focusable(),
            )
        }
        Spacer(Modifier.height(14.ap))
    }
}
