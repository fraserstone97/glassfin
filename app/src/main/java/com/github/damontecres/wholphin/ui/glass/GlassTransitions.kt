package com.github.damontecres.wholphin.ui.glass

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope

/**
 * The Apple TV app's page transitions (R9 §1–2, read from Apple's own TV app): a 300 ms linear
 * crossfade with no scale or movement. Opening, the new page fades in on top while the page
 * beneath stays fully opaque, so nothing dips to black; closing, the top page fades out over the
 * one beneath, which never fades. Only one page is ever translucent, which keeps the TV's GPU work
 * to a single faded layer.
 */
object GlassTransitions {
    const val PAGE_MS = 300

    /** The timing of a page fade: linear over [PAGE_MS]. */
    fun <T> pageFadeSpec(): FiniteAnimationSpec<T> = tween(PAGE_MS, easing = LinearEasing)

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

/**
 * The page transition the current page is part of: its enter and exit states while it opens or
 * closes. Null outside a page of a [PageFades] NavDisplay.
 */
internal val LocalPageTransition = staticCompositionLocalOf<Transition<EnterExitState>?> { null }

/**
 * The [GlassTransitions] crossfade for one NavDisplay, drawn by the pages themselves: give
 * NavDisplay [push] and [pop] as its transition specs and add [decorator] last to its entry
 * decorators.
 *
 * Opening, only the new page fades in; closing, only the closing page fades out. Either way the
 * page beneath is drawn as it is, and the fading page is drawn with modulated alpha (each of its
 * draws faded in place) rather than through an offscreen copy of the whole page, which is what
 * Compose's own fadeIn and fadeOut render on every frame of the fade.
 *
 * The "pagefade" switch ([GlassDebug]) goes back to Compose's own fades, [GlassTransitions.push]
 * and [GlassTransitions.pop], to compare the two on the TV:
 *
 *     adb shell am broadcast -a app.glasshome.glassfin.GLASS_DEBUG --es off pagefade
 */
@Stable
class PageFades {
    // Whether the transition NavDisplay is setting up is a pop. NavDisplay asks for a spec while
    // it composes the pages of a new transition, before they draw, and [Page] reads this as it
    // draws. It isn't snapshot state: the fading page redraws every frame of the fade anyway.
    private var popping = false

    /** NavDisplay's transitionSpec: the new page fades in over the old one. */
    fun push(): ContentTransform {
        popping = false
        return if (GlassDebug.skip(SWITCH)) GlassTransitions.push else held(1f)
    }

    /** NavDisplay's popTransitionSpec: the closing page fades out over the page it uncovers. */
    fun pop(): ContentTransform {
        popping = true
        return if (GlassDebug.skip(SWITCH)) GlassTransitions.pop else held(-1f)
    }

    // No enter or exit transition of its own: each [Page] fades itself, and its fade keeps the
    // page beneath on screen until the fade ends. NavDisplay sets the z-order from the direction.
    private fun held(zIndex: Float) =
        ContentTransform(
            targetContentEnter = EnterTransition.None,
            initialContentExit = ExitTransition.None,
            targetContentZIndex = zIndex,
            sizeTransform = null,
        )

    /** Draws each page of the NavDisplay with its fade: add it last to NavDisplay's decorators. */
    fun <T : Any> decorator(): NavEntryDecorator<T> = NavEntryDecorator { entry -> Page { entry.Content() } }

    @Composable
    private fun Page(content: @Composable () -> Unit) {
        val transition = LocalNavAnimatedContentScope.current.transition
        val alpha =
            transition.animateFloat(
                transitionSpec = { GlassTransitions.pageFadeSpec() },
                label = "PageFade",
            ) { if (it == EnterExitState.Visible) 1f else 0f }
        val own = !GlassDebug.skip(SWITCH)
        // Set once this page starts closing on a pop, so a push that interrupts the pop (Back,
        // then OK straight away) lets it finish fading out instead of bringing it back opaque.
        val closing = remember { ClosingLatch() }
        CompositionLocalProvider(LocalPageTransition provides transition) {
            Box(
                modifier =
                    if (own) {
                        Modifier.graphicsLayer {
                            val target = transition.targetState
                            if (target == EnterExitState.Visible) {
                                closing.set = false
                            } else if (popping) {
                                closing.set = true
                            }
                            this.alpha = pageAlpha(target, popping, closing.set) { alpha.value }
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
                    } else {
                        Modifier
                    },
                propagateMinConstraints = true,
            ) {
                content()
            }
        }
    }

    // Plain field, written and read only while the page draws.
    private class ClosingLatch {
        var set = false
    }

    companion object {
        const val SWITCH = "pagefade"

        /**
         * A page's alpha during a transition: opening ([popping] false), the page becoming
         * visible takes the fade and the page it covers stays at 1; closing, the page going takes
         * the fade and the page it uncovers stays at 1. A page already [closing] on a pop keeps
         * fading out if a push interrupts the pop. [faded] is the page's own fade, 0 to 1 as it
         * opens and 1 to 0 as it goes.
         */
        internal inline fun pageAlpha(
            target: EnterExitState,
            popping: Boolean,
            closing: Boolean,
            faded: () -> Float,
        ): Float {
            val visible = target == EnterExitState.Visible
            return if (visible != popping || (closing && !visible)) faded() else 1f
        }
    }
}
