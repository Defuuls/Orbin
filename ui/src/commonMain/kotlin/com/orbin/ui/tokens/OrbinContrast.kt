package com.orbin.ui.tokens

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * How far a ground moves toward an accent. The reply rail does not use it: that rail is muted,
 * the same colour at every depth.
 */
object DepthRamp {
    val steps: FloatArray = floatArrayOf(0f, 0.04f, 0.08f, 0.12f)
}

data class ContrastSample(
    val name: String,
    val foreground: Color,
    val background: Color,
    val minimum: Double,
)

fun depthSurface(
    base: Color,
    tint: Color,
    depth: Int,
): Color {
    val index = depth.coerceIn(0, DepthRamp.steps.lastIndex)
    return blendOpaque(base, tint, DepthRamp.steps[index])
}

fun blendOpaque(
    base: Color,
    tint: Color,
    amount: Float,
): Color {
    val keep = 1f - amount
    return Color(
        red = base.red * keep + tint.red * amount,
        green = base.green * keep + tint.green * amount,
        blue = base.blue * keep + tint.blue * amount,
        alpha = 1f,
    )
}

fun composite(
    front: Color,
    back: Color,
): Color {
    val alpha = front.alpha
    val keep = 1f - alpha
    return Color(
        red = front.red * alpha + back.red * keep,
        green = front.green * alpha + back.green * keep,
        blue = front.blue * alpha + back.blue * keep,
        alpha = 1f,
    )
}

fun contrastRatio(
    foreground: Color,
    background: Color,
): Double {
    val lighter = max(relativeLuminance(foreground), relativeLuminance(background))
    val darker = min(relativeLuminance(foreground), relativeLuminance(background))
    return (lighter + CONTRAST_OFFSET) / (darker + CONTRAST_OFFSET)
}

/** Body text on every surface, for every built-in accent. Mark is excluded; it is not text. */
fun textSurfaceSamples(): List<ContrastSample> =
    Accents.builtIn.flatMap { accent ->
        PaletteMode.entries.flatMap { mode -> textSamples(accent, mode) }
    }

private fun textSamples(
    accent: AccentChoice,
    mode: PaletteMode,
): List<ContrastSample> {
    val scheme = schemeFor(mode, accent, immersive = false)
    val surfaces = surfacesOf(scheme)
    val inks =
        listOf(
            "text" to scheme.text,
            "muted" to scheme.muted,
            "accent" to scheme.accentText,
            "live" to scheme.live,
            "danger" to scheme.danger,
            "caution" to scheme.caution,
            "positive" to scheme.positive,
        )
    val painted =
        inks.flatMap { (inkName, ink) ->
            surfaces.map { (surfaceName, surface) ->
                ContrastSample("${accent.id}/${mode.name}/$inkName/$surfaceName", ink, surface, TEXT_MINIMUM)
            }
        }
    val onFill =
        ContrastSample(
            "${accent.id}/${mode.name}/onFill",
            scheme.accent.onFill,
            scheme.accent.fill,
            TEXT_MINIMUM,
        )
    return painted + onFill
}

/** Icon, focus ring, and gradient stop. Non-text UI needs 3:1, not body-text 4.5:1. */
fun markSurfaceSamples(): List<ContrastSample> {
    val samples = mutableListOf<ContrastSample>()
    for (accent in Accents.builtIn) {
        for (mode in PaletteMode.entries) {
            val scheme = schemeFor(mode, accent, immersive = false)
            for ((surfaceName, surface) in surfacesOf(scheme)) {
                samples +=
                    ContrastSample(
                        "${accent.id}/${mode.name}/mark/$surfaceName",
                        scheme.accent.mark,
                        surface,
                        MARK_MINIMUM,
                    )
            }
        }
    }
    return samples
}

fun scrimSamples(backings: List<Color>): List<ContrastSample> {
    val scheme = schemeFor(PaletteMode.Dark, Accents.Violet, immersive = false)
    return backings.map { backing ->
        ContrastSample("caption on scrim", scheme.onMedia, composite(scheme.scrim, backing), TEXT_MINIMUM)
    }
}

private fun surfacesOf(scheme: UiScheme): List<Pair<String, Color>> =
    listOf(
        "ground" to scheme.ground,
        "surface" to scheme.surface,
        "raised" to scheme.raised,
    )

private fun relativeLuminance(color: Color): Double {
    fun channel(value: Float): Double {
        val scaled = value.toDouble()
        return if (scaled <= SRGB_BREAK) {
            scaled / SRGB_SCALE
        } else {
            ((scaled + SRGB_OFFSET) / SRGB_DIVISOR).pow(SRGB_GAMMA)
        }
    }
    return LUMA_RED * channel(color.red) + LUMA_GREEN * channel(color.green) + LUMA_BLUE * channel(color.blue)
}

private const val TEXT_MINIMUM = 4.5
private const val MARK_MINIMUM = 3.0
private const val CONTRAST_OFFSET = 0.05
private const val SRGB_BREAK = 0.04045
private const val SRGB_SCALE = 12.92
private const val SRGB_OFFSET = 0.055
private const val SRGB_DIVISOR = 1.055
private const val SRGB_GAMMA = 2.4
private const val LUMA_RED = 0.2126
private const val LUMA_GREEN = 0.7152
private const val LUMA_BLUE = 0.0722
