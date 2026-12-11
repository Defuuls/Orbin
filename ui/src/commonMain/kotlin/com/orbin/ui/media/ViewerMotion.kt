package com.orbin.ui.media

import androidx.compose.animation.core.FiniteAnimationSpec
import com.orbin.ui.tokens.MotionKind
import com.orbin.ui.tokens.motionSpec
import com.orbin.ui.tokens.viewerMotionSpec

/** Open, close, and chrome fades. The durations stay on [com.orbin.ui.tokens.OrbinMotion]; this viewer only reads them. */
internal fun <T> viewerOpenSpec(reduceMotion: Boolean): FiniteAnimationSpec<T> =
    viewerMotionSpec(opening = true, reduceMotion = reduceMotion)

internal fun <T> viewerCloseSpec(reduceMotion: Boolean): FiniteAnimationSpec<T> =
    viewerMotionSpec(opening = false, reduceMotion = reduceMotion)

internal fun <T> viewerChromeSpec(reduceMotion: Boolean): FiniteAnimationSpec<T> =
    motionSpec(MotionKind.Standard, reduceMotion)

internal fun <T> viewerDismissSettle(reduceMotion: Boolean): FiniteAnimationSpec<T> =
    motionSpec(MotionKind.Swipe, reduceMotion)
