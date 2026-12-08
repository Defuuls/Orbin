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
 * Durations are 100, 200, 300, and 450 ms. Reduce Motion replaces every one of them,
 * including swipe springs, with a linear crossfade at the standard duration.
 */
object OrbinMotion {
    const val SWIFT = 100
    const val STANDARD = 200
    const val EMPHASIZED = 300
    const val SETTLE = 450

    private const val STANDARD_X1 = 0.2f
    private const val STANDARD_Y1 = 0f
    private const val STANDARD_X2 = 0f
    private const val STANDARD_Y2 = 1f
    private const val EMPHASIZED_X1 = 0.05f
    private const val EMPHASIZED_Y1 = 0.7f
    private const val EMPHASIZED_X2 = 0.1f
    private const val EMPHASIZED_Y2 = 1f

    val STANDARD_EASING: Easing = CubicBezierEasing(STANDARD_X1, STANDARD_Y1, STANDARD_X2, STANDARD_Y2)
    val EMPHASIZED_EASING: Easing = CubicBezierEasing(EMPHASIZED_X1, EMPHASIZED_Y1, EMPHASIZED_X2, EMPHASIZED_Y2)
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
