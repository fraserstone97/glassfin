package com.github.damontecres.wholphin.ui.playback.overlay

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.ifElse
import kotlin.math.abs

/**
 * Shows a rotating indicator when seeking. Displays the amount of seconds in the [durationMs].
 */
@Composable
fun SkipIndicator(
    durationMs: Long,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backward = durationMs < 0
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(durationMs, backward, onFinish) {
        rotation.animateTo(
            targetValue = rotation.value + if (backward) -270f else 270f,
            animationSpec =
                tween(
                    durationMillis = 800,
                ),
        )
        onFinish()
    }

    Box(modifier = modifier.size(55.dp, 55.dp)) {
        Image(
            modifier =
                Modifier
                    .fillMaxSize()
                    // The turn is read while drawing, so it redraws without recomposing
                    .graphicsLayer { rotationZ = rotation.value }
                    .ifElse(backward, Modifier.scale(scaleX = -1f, scaleY = 1f)),
            painter = painterResource(id = R.drawable.circular_arrow_right),
            contentDescription = null,
        )
        Text(
            modifier = Modifier.align(Alignment.Center),
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 13.sp,
            style = MaterialTheme.typography.bodySmall,
            text = abs(durationMs / 1000).toString(),
        )
    }
}
