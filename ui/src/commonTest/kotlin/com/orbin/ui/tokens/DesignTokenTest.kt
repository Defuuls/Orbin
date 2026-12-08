package com.orbin.ui.tokens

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
private const val KNOWN_BLACK_WHITE = 21.0
private const val RATIO_TOLERANCE = 0.05
