package com.orbin.ui.tokens

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ContrastTest {
    @Test
    fun textOnEverySurfaceMeetsBodyContrast() {
        val failures =
            textSurfaceSamples().filter { sample ->
                contrastRatio(sample.foreground, sample.background) < sample.minimum
            }
        assertEquals(emptyList<String>(), failures.map { it.name })
    }

    @Test
    fun markOnEverySurfaceMeetsNonTextContrast() {
        val failures =
            markSurfaceSamples().filter { sample ->
                contrastRatio(sample.foreground, sample.background) < sample.minimum
            }
        assertEquals(emptyList<String>(), failures.map { it.name })
    }

    @Test
    fun captionScrimMeetsContrastOverBrightAndDarkMedia() {
        val backings = listOf(Color.White, Color.Black, Color(0xFFFFFF00))
        val failures =
            scrimSamples(backings).filter { sample ->
                contrastRatio(sample.foreground, sample.background) < sample.minimum
            }
        assertEquals(emptyList<String>(), failures.map { "${it.name} ${contrastRatio(it.foreground, it.background)}" })
    }

    @Test
    fun blackOnWhiteIsTheKnownRatio() {
        val ratio = contrastRatio(Color.Black, Color.White)
        assertTrue(abs(ratio - KNOWN_BLACK_WHITE) < RATIO_TOLERANCE)
    }
}

class MetricsTest {
    @Test
    fun gridUnitsAreMultiplesOfFour() {
        assertTrue(OrbinMetrics.gridUnits.isNotEmpty())
        val offenders = OrbinMetrics.gridUnits.filter { it % GRID != 0 }
        assertEquals(emptyList<Int>(), offenders)
    }

    @Test
    fun typeScaleHasSevenStepsFromCaptionToDisplay() {
        assertEquals(TYPE_STEPS, OrbinMetrics.typeSteps.size)
        assertEquals(CAPTION, OrbinMetrics.caption.size)
        assertEquals(DISPLAY, OrbinMetrics.display.size)
    }

    @Test
    fun compactThumbnailFitsSeveralRows() {
        assertEquals(COMPACT_THUMB, OrbinMetrics.compact.thumbnail)
    }

    @Test
    fun touchTargetsMeetPlatformMinimums() {
        assertEquals(ANDROID_TOUCH, OrbinMetrics.TOUCH_ANDROID)
        assertEquals(IOS_TOUCH, OrbinMetrics.TOUCH_IOS)
    }

    @Test
    fun viewerOpenAndCloseUseTheDesignCurves() {
        assertEquals(VIEWER_OPEN, OrbinMotion.viewerOpen)
        assertEquals(VIEWER_CLOSE, OrbinMotion.viewerClose)
        assertEquals(VIEWER_REDUCED, OrbinMotion.viewerReducedCrossfade)
        assertEquals(DECELERATE_X1, OrbinMotion.DECELERATE_X1)
        assertEquals(DECELERATE_Y1, OrbinMotion.DECELERATE_Y1)
        assertEquals(DECELERATE_X2, OrbinMotion.DECELERATE_X2)
        assertEquals(DECELERATE_Y2, OrbinMotion.DECELERATE_Y2)
        assertEquals(ACCELERATE_X1, OrbinMotion.ACCELERATE_X1)
        assertEquals(ACCELERATE_Y1, OrbinMotion.ACCELERATE_Y1)
        assertEquals(ACCELERATE_X2, OrbinMotion.ACCELERATE_X2)
        assertEquals(ACCELERATE_Y2, OrbinMotion.ACCELERATE_Y2)
        val decelerate =
            CubicBezierEasing(
                OrbinMotion.DECELERATE_X1,
                OrbinMotion.DECELERATE_Y1,
                OrbinMotion.DECELERATE_X2,
                OrbinMotion.DECELERATE_Y2,
            )
        val accelerate =
            CubicBezierEasing(
                OrbinMotion.ACCELERATE_X1,
                OrbinMotion.ACCELERATE_Y1,
                OrbinMotion.ACCELERATE_X2,
                OrbinMotion.ACCELERATE_Y2,
            )
        assertEquals(decelerate.transform(CURVE_SAMPLE), OrbinMotion.DECELERATE.transform(CURVE_SAMPLE))
        assertEquals(accelerate.transform(CURVE_SAMPLE), OrbinMotion.ACCELERATE.transform(CURVE_SAMPLE))
        val open = viewerMotionSpec<Float>(opening = true, reduceMotion = false)
        val close = viewerMotionSpec<Float>(opening = false, reduceMotion = false)
        check(open is TweenSpec<Float>)
        check(close is TweenSpec<Float>)
        assertEquals(VIEWER_OPEN, open.durationMillis)
        assertEquals(VIEWER_CLOSE, close.durationMillis)
        assertEquals(OrbinMotion.DECELERATE, open.easing)
        assertEquals(OrbinMotion.ACCELERATE, close.easing)
    }

    @Test
    fun viewerReducedMotionIsOneShortCrossfade() {
        val open = viewerMotionSpec<Float>(opening = true, reduceMotion = true)
        val close = viewerMotionSpec<Float>(opening = false, reduceMotion = true)
        check(open is TweenSpec<Float>)
        check(close is TweenSpec<Float>)
        assertEquals(VIEWER_REDUCED, open.durationMillis)
        assertEquals(VIEWER_REDUCED, close.durationMillis)
        assertEquals(LinearEasing, open.easing)
        assertEquals(LinearEasing, close.easing)
    }
}

class AppearanceTest {
    @Test
    fun systemFollowsDarkAndLightWithoutBecomingAmoled() {
        assertEquals(PaletteMode.Dark, resolvePaletteMode(AppearancePreference.System, systemIsDark = true))
        assertEquals(PaletteMode.Light, resolvePaletteMode(AppearancePreference.System, systemIsDark = false))
        assertEquals(PaletteMode.Amoled, resolvePaletteMode(AppearancePreference.Amoled, systemIsDark = false))
        assertEquals(PaletteMode.Light, resolvePaletteMode(AppearancePreference.Light, systemIsDark = true))
    }

    @Test
    fun immersiveGroundIsBlackInEveryAppearance() {
        for (mode in PaletteMode.entries) {
            val scheme = schemeFor(mode, Accents.Violet, immersive = true)
            assertEquals(Color.Black, scheme.ground)
        }
    }

    @Test
    fun builtInAccentIsVioletOnly() {
        assertEquals(listOf(VIOLET), Accents.builtIn.map { it.id })
        val scheme = schemeFor(PaletteMode.Dark, Accents.Violet, immersive = false)
        assertEquals(Accents.Violet.fill, scheme.accent.fill)
    }

    @Test
    fun coveredMediaDoesNotRequestUntilRevealed() {
        assertEquals(
            false,
            com.orbin.ui.media
                .mediaRequestAllowed(spoiler = true, revealed = false),
        )
        assertEquals(
            true,
            com.orbin.ui.media
                .mediaRequestAllowed(spoiler = true, revealed = true),
        )
        assertEquals(
            true,
            com.orbin.ui.media
                .mediaRequestAllowed(spoiler = false, revealed = false),
        )
    }

    @Test
    fun reduceMotionReplacesTheSwipeSpringWithACrossfade() {
        val reduced = motionSpec<Float>(MotionKind.Swipe, reduceMotion = true)
        val live = motionSpec<Float>(MotionKind.Swipe, reduceMotion = false)
        check(reduced is TweenSpec<Float>)
        assertEquals(OrbinMotion.STANDARD, reduced.durationMillis)
        assertTrue(live is SpringSpec<Float>)
    }
}

private const val GRID = 4
private const val TYPE_STEPS = 7
private const val CAPTION = 12
private const val DISPLAY = 28
private const val COMPACT_THUMB = 64
private const val ANDROID_TOUCH = 48
private const val IOS_TOUCH = 44
private const val VIOLET = "violet"
private const val VIEWER_OPEN = 220
private const val VIEWER_CLOSE = 180
private const val VIEWER_REDUCED = 120
private const val DECELERATE_X1 = 0.05f
private const val DECELERATE_Y1 = 0.7f
private const val DECELERATE_X2 = 0.1f
private const val DECELERATE_Y2 = 1f
private const val ACCELERATE_X1 = 0.3f
private const val ACCELERATE_Y1 = 0f
private const val ACCELERATE_X2 = 0.8f
private const val ACCELERATE_Y2 = 0.15f
private const val CURVE_SAMPLE = 0.4f
private const val KNOWN_BLACK_WHITE = 21.0
private const val RATIO_TOLERANCE = 0.05
