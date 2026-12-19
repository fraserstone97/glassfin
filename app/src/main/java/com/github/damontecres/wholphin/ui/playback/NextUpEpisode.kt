package com.github.damontecres.wholphin.ui.playback

import com.github.damontecres.wholphin.ui.glass.semibold
import com.github.damontecres.wholphin.ui.glass.regular
import com.github.damontecres.wholphin.ui.glass.formatRuntime
import com.github.damontecres.wholphin.ui.glass.bold
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.LockupShape
import com.github.damontecres.wholphin.ui.glass.Lockup
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.GlassImage
import com.github.damontecres.wholphin.ui.glass.GlassIcons
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Card
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.surfaceColorAtElevation
import coil3.ColorImage
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.AspectRatios
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.formatTime
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.Clock
import com.github.damontecres.wholphin.ui.util.LocalClock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

/**
 * Glassfin: the end-of-episode Next Episode panel under the shrunken video, in tvOS's manner: the
 * next still as a lockup with a countdown ring, then its episode line, title, synopsis and length.
 */
@Composable
fun NextUpEpisode(
    title: String?,
    description: String?,
    imageUrl: String?,
    onClick: () -> Unit,
    timeLeft: Duration?,
    modifier: Modifier = Modifier,
    aspectRatio: Float = AspectRatios.WIDE,
    runtime: Duration? = null,
    countdownFrom: Duration? = null,
    episodeLine: String? = null,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.tryRequestFocus() }
    Row(
        horizontalArrangement = Arrangement.spacedBy(56.ap),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.padding(horizontal = 80.ap),
    ) {
        val shape = LockupShape.Landscape
        Lockup(
            shape = shape,
            onClick = onClick,
            reserveCaption = false,
            description = listOfNotNull("Play next episode", title).joinToString(", "),
            focusRequester = focusRequester,
        ) { state ->
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                GlassImage(imageUrl)
                CountdownDisc(timeLeft = timeLeft, total = countdownFrom)
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(6.ap),
            modifier = Modifier.weight(1f),
        ) {
            BasicText(
                text = "NEXT EPISODE",
                style = GlassType.Caption1.semibold,
                color = { Color.White.copy(alpha = 0.55f) },
            )
            episodeLine?.let {
                BasicText(
                    text = it,
                    style = GlassType.Callout.semibold,
                    color = { Color.White.copy(alpha = 0.7f) },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicText(
                text = title ?: "",
                style = GlassType.Title3.bold,
                color = { Color.White },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!description.isNullOrBlank()) {
                BasicText(
                    text = description,
                    style = GlassType.Body.regular,
                    color = { Color.White.copy(alpha = 0.7f) },
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.ap),
                )
            }
            runtime?.let {
                val context = LocalContext.current
                val now by LocalClock.current.now
                val text =
                    remember(now, runtime) {
                        val endsAt = now.plus(runtime.toJavaDuration())
                        "${formatRuntime(runtime) ?: ""} · " +
                            context.getString(R.string.ends_at, formatTime(context, endsAt))
                    }
                BasicText(
                    text = text,
                    style = GlassType.Caption1,
                    color = { Color.White.copy(alpha = 0.55f) },
                    maxLines = 1,
                    modifier = Modifier.padding(top = 6.ap),
                )
            }
        }
    }
}

/** A dark disc on the still: a white ring running down with the seconds left, else a play glyph. */
@Composable
private fun CountdownDisc(
    timeLeft: Duration?,
    total: Duration?,
) {
    val measurer = rememberTextMeasurer()
    // Tabular figures, so the seconds hold still in the ring as they count down
    val style = GlassType.Title3.bold.copy(fontFeatureSettings = "tnum")
    val counting = timeLeft != null && timeLeft > Duration.ZERO
    val fraction =
        if (counting && total != null && total > Duration.ZERO) {
            (timeLeft!!.inWholeMilliseconds.toFloat() / total.inWholeMilliseconds).coerceIn(0f, 1f)
        } else {
            1f
        }
    val ring by animateFloatAsState(fraction, tween(1000, easing = LinearEasing), label = "countdown")
    val play = rememberVectorPainter(GlassIcons.Play)
    Canvas(Modifier.size(96.ap)) {
        val u = density / 2f
        val r = size.minDimension / 2
        drawCircle(Color.Black.copy(alpha = 0.5f), r)
        if (counting) {
            val sw = 5f * u
            drawCircle(Color.White.copy(alpha = 0.25f), r - sw, style = Stroke(sw))
            drawArc(
                Color.White,
                startAngle = -90f,
                sweepAngle = 360f * ring,
                useCenter = false,
                topLeft = Offset(sw, sw),
                size = Size(size.width - 2 * sw, size.height - 2 * sw),
                style = Stroke(sw, cap = StrokeCap.Round),
            )
            val t = measurer.measure(timeLeft!!.inWholeSeconds.toString(), style)
            drawText(t, color = Color.White, topLeft = Offset(center.x - t.size.width / 2f, center.y - t.size.height / 2f))
        } else {
            val g = 44f * u
            translate(center.x - g / 2 + 3f * u, center.y - g / 2) {
                with(play) { draw(Size(g, g), colorFilter = ColorFilter.tint(Color.White)) }
            }
        }
    }
}

@Composable
fun NextUpCard(
    imageUrl: String?,
    onClick: () -> Unit,
    timeLeft: Duration?,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        onClick = onClick,
        interactionSource = interactionSource,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )

            Box(
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .background(
                            AppColors.TransparentBlack50,
                            shape = CircleShape,
                        ),
            ) {
                if (timeLeft != null && timeLeft > Duration.ZERO) {
                    Text(
                        text = timeLeft.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier =
                            Modifier
                                .size(60.dp)
                                .align(Alignment.Center),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalCoilApi::class)
@PreviewTvSpec
@Composable
private fun NextUpEpisodePreview() {
    WholphinTheme(true) {
        val theme = MaterialTheme.colorScheme
        val previewHandler =
            AsyncImagePreviewHandler {
                ColorImage(theme.surfaceVariant.toArgb())
            }
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black),
        ) {
            CompositionLocalProvider(
                LocalAsyncImagePreviewHandler provides previewHandler,
                LocalClock provides Clock(),
            ) {
                NextUpEpisode(
                    title = "Episode Title",
                    description =
                        "This is the description of the episode. It might be long. " +
                            "It might be very, very long and overflow the available space. " +
                            "But it just keeps going and going.",
                    imageUrl = "",
                    onClick = {},
                    aspectRatio = AspectRatios.WIDE,
                    timeLeft = 30.seconds,
                    runtime = 32.minutes + 20.seconds,
                    modifier =
                        Modifier
                            .padding(8.dp)
                            .fillMaxHeight(.4f)
                            .fillMaxWidth(.66f)
                            .align(Alignment.BottomCenter)
                            .background(
                                MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp),
                                shape = RoundedCornerShape(8.dp),
                            ),
                )
            }
        }
    }
}
