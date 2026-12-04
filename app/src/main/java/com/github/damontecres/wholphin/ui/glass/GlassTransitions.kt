package com.github.damontecres.wholphin.ui.glass

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut

/**
 * The Apple TV app's page transitions (R9 §1–2, read from Apple's own TV app): a 300 ms linear
 * crossfade with no scale or movement. Opening, the new page fades in on top while the page
 * beneath stays fully opaque, so nothing dips to black; closing, the top page fades out over the
 * one beneath, which never fades. Only one page is ever translucent, which keeps the TV's GPU work
 * to a single faded layer.
 */
object GlassTransitions {
    const val PAGE_MS = 300

    /** Push: the new page fades in over the old one. */
    val push: ContentTransform
        get() =
            ContentTransform(
                targetContentEnter = fadeIn(tween(PAGE_MS, easing = LinearEasing)),
                initialContentExit = fadeOut(tween(1, delayMillis = PAGE_MS)),
                targetContentZIndex = 1f,
                sizeTransform = null,
            )

    /** Pop: the closing page fades out over the page it uncovers. */
    val pop: ContentTransform
        get() =
            ContentTransform(
                targetContentEnter = EnterTransition.None,
                initialContentExit = fadeOut(tween(PAGE_MS, easing = LinearEasing)),
                targetContentZIndex = -1f,
                sizeTransform = null,
            )
}
