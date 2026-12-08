package com.orbin.ui.tokens

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

enum class MotionKind {
    Swift,
    Standard,
    Emphasized,
    Settle,
    Swipe,
}

/**
 * Durations are 100, 200, 300, and 450 ms, plus the media viewer open (220), close (180),
 * and reduced-motion crossfade (120). Reduce Motion replaces ordinary motion, including swipe
 * springs, with a linear crossfade at the standard duration. The viewer uses its own crossfade.
 *
 * Viewer open eases with [DECELERATE] (cubic-bezier(0.05, 0.7, 0.1, 1)). Viewer close eases
 * with [ACCELERATE] (cubic-bezier(0.3, 0, 0.8, 0.15)). Reduce Motion replaces both with a linear
 * crossfade at [VIEWER_REDUCED_CROSSFADE]. The handoff grace stays at least [HANDOFF_GRACE],
 * which is the full open duration, including while that crossfade is on.
 */
object OrbinMotion {
    const val SWIFT = 100
    const val STANDARD = 200
    const val EMPHASIZED = 300
    const val SETTLE = 450

    /** Media viewer open. The video spec reads this name. */
    const val VIEWER_OPEN = 220

    /** Media viewer close. The video spec reads this name. */
    const val VIEWER_CLOSE = 180

    /** Open and close crossfade while Reduce Motion is on. */
    const val VIEWER_REDUCED_CROSSFADE = 120

    /**
     * Player handoff floor. Reduced motion does not shorten it: the grace stays at least as long
     * as [VIEWER_OPEN], not the 120 ms crossfade.
     */
    const val HANDOFF_GRACE = VIEWER_OPEN

    val viewerOpen: Int
        get() = VIEWER_OPEN

    val viewerClose: Int
        get() = VIEWER_CLOSE

    val viewerReducedCrossfade: Int
        get() = VIEWER_REDUCED_CROSSFADE

    private const val STANDARD_X1 = 0.2f
    private const val STANDARD_Y1 = 0f
    private const val STANDARD_X2 = 0f
    private const val STANDARD_Y2 = 1f

    const val DECELERATE_X1 = 0.05f
    const val DECELERATE_Y1 = 0.7f
    const val DECELERATE_X2 = 0.1f
    const val DECELERATE_Y2 = 1f
    const val ACCELERATE_X1 = 0.3f
    const val ACCELERATE_Y1 = 0f
    const val ACCELERATE_X2 = 0.8f
    const val ACCELERATE_Y2 = 0.15f

    val STANDARD_EASING: Easing = CubicBezierEasing(STANDARD_X1, STANDARD_Y1, STANDARD_X2, STANDARD_Y2)
    val DECELERATE: Easing = CubicBezierEasing(DECELERATE_X1, DECELERATE_Y1, DECELERATE_X2, DECELERATE_Y2)
    val ACCELERATE: Easing = CubicBezierEasing(ACCELERATE_X1, ACCELERATE_Y1, ACCELERATE_X2, ACCELERATE_Y2)
    val EMPHASIZED_EASING: Easing = DECELERATE
}

/**
 * Media viewer open or close. Reduce Motion uses one short linear crossfade for both.
 */
fun <T> viewerMotionSpec(
    opening: Boolean,
    reduceMotion: Boolean,
): FiniteAnimationSpec<T> {
    if (reduceMotion) {
        return tween(durationMillis = OrbinMotion.viewerReducedCrossfade, easing = LinearEasing)
    }
    return if (opening) {
        tween(durationMillis = OrbinMotion.viewerOpen, easing = OrbinMotion.DECELERATE)
    } else {
        tween(durationMillis = OrbinMotion.viewerClose, easing = OrbinMotion.ACCELERATE)
    }
}

fun <T> motionSpec(
    kind: MotionKind,
    reduceMotion: Boolean,
): FiniteAnimationSpec<T> {
    if (reduceMotion) {
        return tween(durationMillis = OrbinMotion.STANDARD, easing = LinearEasing)
    }
    return when (kind) {
        MotionKind.Swift -> tween(durationMillis = OrbinMotion.SWIFT, easing = OrbinMotion.STANDARD_EASING)
        MotionKind.Standard -> tween(durationMillis = OrbinMotion.STANDARD, easing = OrbinMotion.STANDARD_EASING)
        MotionKind.Emphasized -> tween(durationMillis = OrbinMotion.EMPHASIZED, easing = OrbinMotion.EMPHASIZED_EASING)
        MotionKind.Settle -> tween(durationMillis = OrbinMotion.SETTLE, easing = OrbinMotion.EMPHASIZED_EASING)
        MotionKind.Swipe ->
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            )
    }
}

fun combinedTextScale(
    systemScale: Float,
    inAppScale: Float,
): Float = systemScale * inAppScale
