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
    fun whiteOnVioletFillMeetsBodyContrastInEveryTheme() {
        for (mode in PaletteMode.entries) {
            val fill = schemeFor(mode, Accents.Violet, immersive = false).violetFill
            assertEquals(Color(VIOLET_FILL), fill)
            assertTrue(contrastRatio(Color.White, fill) >= TEXT_MINIMUM)
        }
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
    fun typeScaleMatchesTheFinalRoles() {
        assertEquals(TYPE_STEPS, OrbinMetrics.typeSteps.size)
        assertStep(OrbinMetrics.caption, CAPTION_SIZE, CAPTION_LINE, WEIGHT_BOLD)
        assertStep(OrbinMetrics.meta, META_SIZE, META_LINE, WEIGHT_MEDIUM)
        assertStep(OrbinMetrics.label, LABEL_SIZE, LABEL_LINE, WEIGHT_SEMIBOLD)
        assertStep(OrbinMetrics.body, BODY_SIZE, BODY_LINE, WEIGHT_REGULAR)
        assertStep(OrbinMetrics.title, TITLE_SIZE, TITLE_LINE, WEIGHT_SEMIBOLD)
        assertStep(OrbinMetrics.header, HEADER_SIZE, HEADER_LINE, WEIGHT_BOLD)
        assertStep(OrbinMetrics.display, DISPLAY_SIZE, DISPLAY_LINE, WEIGHT_BOLD)
        assertEquals(OrbinMetrics.header, OrbinMetrics.headline)
        assertMarker(OrbinMetrics.opLabel)
        assertMarker(OrbinMetrics.newLabel)
        val shortLine =
            OrbinMetrics.typeSteps.filter { step ->
                step.line.toFloat() / step.size.toFloat() < MIN_LINE_RATIO
            }
        assertEquals(emptyList<TypeStep>(), shortLine)
    }

    @Test
    fun listThumbnailHasOneSource() {
        assertEquals(COMPACT_THUMB, OrbinMetrics.LIST_THUMB_SIZE)
        assertEquals(OrbinMetrics.LIST_THUMB_SIZE, OrbinMetrics.compact.thumbnail)
        assertEquals(LIST_THUMB_RADIUS, OrbinMetrics.LIST_THUMB_RADIUS)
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

    @Test
    fun handoffGraceStaysAtLeastTheOpenDuration() {
        assertEquals(VIEWER_OPEN, OrbinMotion.HANDOFF_GRACE)
        assertTrue(OrbinMotion.HANDOFF_GRACE >= OrbinMotion.viewerOpen)
        assertTrue(OrbinMotion.HANDOFF_GRACE > OrbinMotion.viewerReducedCrossfade)
    }

    @Test
    fun offSwitchUsesPlainColoursAndStaysDistinctFromDisabled() {
        val light = schemeFor(PaletteMode.Light, Accents.Violet, immersive = false)
        val dark = schemeFor(PaletteMode.Dark, Accents.Violet, immersive = false)
        val amoled = schemeFor(PaletteMode.Amoled, Accents.Violet, immersive = false)
        assertEquals(Color(LIGHT_OFF_THUMB), light.switchOffThumb)
        assertEquals(Color(LIGHT_OFF_TRACK), light.switchOffTrack)
        assertEquals(Color(LIGHT_OFF_RING), light.switchOffRing)
        assertEquals(Color(DARK_OFF_THUMB), dark.switchOffThumb)
        assertEquals(Color(DARK_OFF_TRACK), dark.switchOffTrack)
        assertEquals(Color(DARK_OFF_RING), dark.switchOffRing)
        assertEquals(dark.switchOffThumb, amoled.switchOffThumb)
        assertEquals(dark.switchOffTrack, amoled.switchOffTrack)
        assertEquals(dark.switchOffRing, amoled.switchOffRing)
        for (scheme in listOf(light, dark, amoled)) {
            assertEquals(OPAQUE, scheme.switchOffThumb.alpha)
            assertEquals(OPAQUE, scheme.switchOffTrack.alpha)
            assertEquals(OPAQUE, scheme.switchOffRing.alpha)
            assertTrue(contrastRatio(scheme.switchOffThumb, scheme.switchOffTrack) >= MARK_MINIMUM)
            assertTrue(contrastRatio(scheme.switchOffRing, scheme.switchOffTrack) >= MARK_MINIMUM)
        }
        assertEquals(Color(VIOLET_FILL), light.accent.fill)
        assertEquals(Color(WHITE), light.accent.onFill)
        assertEquals(DISABLED_ROW_ALPHA, OrbinMetrics.DISABLED_ROW_ALPHA)
        assertTrue(OrbinMetrics.DISABLED_ROW_ALPHA < OPAQUE)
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
    fun badgeIsBlackAtSeventyPercentInEveryTheme() {
        val expected = Color(0xB3000000)
        for (mode in PaletteMode.entries) {
            assertEquals(expected, schemeFor(mode, Accents.Violet, immersive = false).badge)
        }
        assertEquals(0f, expected.red)
        assertEquals(0f, expected.green)
        assertEquals(0f, expected.blue)
        assertEquals(BADGE_ALPHA, expected.alpha)
    }

    @Test
    fun placeholderIsTheLightSheetAndRaisedInDarkThemes() {
        val light = schemeFor(PaletteMode.Light, Accents.Violet, immersive = false)
        val dark = schemeFor(PaletteMode.Dark, Accents.Violet, immersive = false)
        val amoled = schemeFor(PaletteMode.Amoled, Accents.Violet, immersive = false)
        assertEquals(Color(LIGHT_PLACEHOLDER), light.placeholder)
        assertEquals(dark.raised, dark.placeholder)
        assertEquals(amoled.raised, amoled.placeholder)
        assertTrue(light.placeholder != light.raised)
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

private fun assertStep(
    step: TypeStep,
    size: Int,
    line: Int,
    weight: Int,
) {
    assertEquals(size, step.size)
    assertEquals(line, step.line)
    assertEquals(weight, step.weight)
}

private fun assertMarker(step: TypeStep) {
    assertEquals(CAPTION_SIZE, step.size)
    assertEquals(CAPTION_LINE, step.line)
    assertEquals(NEW_LABEL_WEIGHT, step.weight)
    assertEquals(EMPHASIS_TRACKING, step.tracking)
}

private const val GRID = 4
private const val TYPE_STEPS = 7
private const val CAPTION_SIZE = 11
private const val CAPTION_LINE = 14
private const val META_SIZE = 12
private const val META_LINE = 16
private const val LABEL_SIZE = 13
private const val LABEL_LINE = 16
private const val BODY_SIZE = 14
private const val BODY_LINE = 20
private const val TITLE_SIZE = 15
private const val TITLE_LINE = 20
private const val HEADER_SIZE = 17
private const val HEADER_LINE = 22
private const val DISPLAY_SIZE = 22
private const val DISPLAY_LINE = 28
private const val WEIGHT_REGULAR = 400
private const val WEIGHT_MEDIUM = 500
private const val WEIGHT_SEMIBOLD = 600
private const val WEIGHT_BOLD = 700
private const val NEW_LABEL_WEIGHT = 800
private const val EMPHASIS_TRACKING = 0.4f
private const val MIN_LINE_RATIO = 1.2f
private const val COMPACT_THUMB = 64
private const val LIST_THUMB_RADIUS = 4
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
private const val TEXT_MINIMUM = 4.5
private const val KNOWN_BLACK_WHITE = 21.0
private const val RATIO_TOLERANCE = 0.05
private const val MARK_MINIMUM = 3.0
private const val OPAQUE = 1f
private const val DISABLED_ROW_ALPHA = 0.38f
private const val LIGHT_OFF_THUMB = 0xFF8F89AD
private const val LIGHT_OFF_TRACK = 0xFFFFFFFF
private const val LIGHT_OFF_RING = 0xFF726B90
private const val DARK_OFF_THUMB = 0xFFB9B3D9
private const val DARK_OFF_TRACK = 0xFF262432
private const val DARK_OFF_RING = 0xFF7A73AE
private const val VIOLET_FILL = 0xFF7C3AED
private const val WHITE = 0xFFFFFFFF
private const val BADGE_ALPHA = 0xB3 / 255f
private const val LIGHT_PLACEHOLDER = 0xFFECEAF5
