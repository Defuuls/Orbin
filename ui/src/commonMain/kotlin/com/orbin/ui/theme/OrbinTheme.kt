package com.orbin.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import com.orbin.ui.tokens.AccentChoice
import com.orbin.ui.tokens.Accents
import com.orbin.ui.tokens.AppearancePreference
import com.orbin.ui.tokens.OrbinMetrics
import com.orbin.ui.tokens.PaletteMode
import com.orbin.ui.tokens.UiScheme
import com.orbin.ui.tokens.combinedTextScale
import com.orbin.ui.tokens.resolvePaletteMode
import com.orbin.ui.tokens.schemeFor

/**
 * Violet is the only accent. [dynamicColor], [savedAccent], and [customColor] are the stored
 * wallpaper, accent, and custom-colour preferences. None of them is applied or cleared.
 */
@Suppress("UNUSED_PARAMETER", "UnusedParameter")
fun redesignedAccent(
    dynamicColor: Boolean,
    savedAccent: String,
    customColor: Long?,
): AccentChoice = Accents.Violet

enum class DensityChoice {
    Compact,
    Card,
}

/**
 * Light, dark, and AMOLED from the static palette. The default follows the system and never
 * reads wallpaper color. Pass [preference] to override. [accent] replaces violet roles only.
 * [immersive] forces a true black ground for the viewer and the immersive scroll.
 */
@Composable
fun OrbinTheme(
    preference: AppearancePreference = AppearancePreference.System,
    accent: AccentChoice = Accents.Violet,
    density: DensityChoice = DensityChoice.Compact,
    textScale: Float = 1f,
    reduceMotion: Boolean = false,
    immersive: Boolean = false,
    content: @Composable () -> Unit,
) {
    val mode = resolvePaletteMode(preference, isSystemInDarkTheme())
    val scheme = schemeFor(mode, accent, immersive)
    val roles = textRoles(rememberLatinFontFamily())
    val densitySet = if (density == DensityChoice.Compact) OrbinMetrics.compact else OrbinMetrics.card
    val base = LocalDensity.current
    CompositionLocalProvider(
        LocalScheme provides scheme,
        LocalTextRoles provides roles,
        LocalDensitySet provides densitySet,
        LocalReduceMotion provides reduceMotion,
        LocalDensity provides Density(base.density, combinedTextScale(base.fontScale, textScale)),
    ) {
        Box(Modifier.background(scheme.ground), content = { content() })
    }
}

val LocalScheme =
    staticCompositionLocalOf<UiScheme> {
        schemeFor(PaletteMode.Dark, Accents.Violet, immersive = false)
    }

val LocalTextRoles = staticCompositionLocalOf { textRoles(FontFamily.Default) }

val LocalDensitySet = staticCompositionLocalOf { OrbinMetrics.compact }

val LocalReduceMotion = staticCompositionLocalOf { false }
