package com.github.damontecres.wholphin.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import com.github.damontecres.wholphin.ui.glass.GlassSpinner
import com.github.damontecres.wholphin.ui.glass.LocalGlassTabBarFocused
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@Composable
fun CircularProgress(modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        GlassSpinner(
            modifier =
                Modifier
                    .fillMaxSize()
                    .align(Alignment.Center),
            sizePx = null,
        )
    }
}

/**
 * Fill the space with a loading indicator and take focus
 */
@Composable
fun LoadingPage(
    modifier: Modifier = Modifier,
    focusEnabled: Boolean = true,
) {
    val focusRequester = remember { FocusRequester() }
    val tabBarFocused = LocalGlassTabBarFocused.current
    if (focusEnabled) {
        // Glassfin: a tab still loading leaves focus on the tab bar, as tvOS does; taking it here
        // would throw it into the page once the spinner goes.
        LaunchedEffect(Unit) { if (!tabBarFocused()) focusRequester.tryRequestFocus() }
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusable(focusEnabled),
    ) {
        GlassSpinner(Modifier.align(Alignment.Center))
    }
}

/**
 * Fill the space and take focus, showing a loading indicator after the specified delay
 */
@Composable
fun DelayedLoadingPage(
    modifier: Modifier = Modifier,
    focusEnabled: Boolean = true,
    delay: Duration = 300.milliseconds,
) {
    val focusRequester = remember { FocusRequester() }
    val tabBarFocused = LocalGlassTabBarFocused.current
    if (focusEnabled) {
        LaunchedEffect(Unit) { if (!tabBarFocused()) focusRequester.tryRequestFocus() }
    }
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(delay)
        show = true
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusable(focusEnabled),
    ) {
        if (show) {
            GlassSpinner(Modifier.align(Alignment.Center))
        }
    }
}

/** Glassfin: a page shows a spinner only if loading takes longer than this, as on tvOS. */
val PAGE_SPINNER_DELAY = 1.seconds

private const val PAGE_FADE_MS = 250

/**
 * Glassfin: as on tvOS, a page opens at once and its content fades in when it is ready (with
 * [DelayedLoadingPage] and [PAGE_SPINNER_DELAY] while it loads). Call this before choosing what to
 * show and give the returned modifier to the loaded content. A page that is already loaded, such
 * as one gone back to, shows at once.
 */
@Composable
fun Modifier.fadeInWhenLoaded(loaded: Boolean): Modifier {
    val alpha = remember { Animatable(if (loaded) 1f else 0f) }
    LaunchedEffect(loaded) {
        if (loaded) alpha.animateTo(1f, tween(PAGE_FADE_MS, easing = LinearOutSlowInEasing))
    }
    // ModulateAlpha fades each draw instead of the page through an offscreen layer, which is
    // cheaper on the TV's GPU; nothing on these pages overlaps enough for the difference to show.
    return graphicsLayer {
        this.alpha = alpha.value
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}
