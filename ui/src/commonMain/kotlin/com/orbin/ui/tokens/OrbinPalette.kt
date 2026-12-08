package com.orbin.ui.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** How the reader asked the app to look. System follows the platform, and does not imply AMOLED. */
enum class AppearancePreference {
    System,
    Light,
    Dark,
    Amoled,
}

enum class PaletteMode {
    Light,
    Dark,
    Amoled,
}

/**
 * A replacement for the violet roles only. Live, danger, caution, and positive colors stay put.
 * Violet is the only built-in choice; callers can still pass another [AccentChoice].
 */
@Immutable
data class AccentChoice(
    val id: String,
    val textOnLight: Color,
    val textOnDark: Color,
    val fill: Color,
    val onFill: Color,
    val mark: Color,
)

object Accents {
    val Violet =
        AccentChoice(
            id = "violet",
            textOnLight = Color(0xFF6B28D0),
            textOnDark = Color(0xFFA78BFA),
            fill = Color(0xFF7C3AED),
            onFill = Color(0xFFFFFFFF),
            mark = Color(0xFF8B5CF6),
        )

    val builtIn: List<AccentChoice> = listOf(Violet)
}

@Immutable
data class SurfaceColors(
    val ground: Color,
    val surface: Color,
    val raised: Color,
    val hairline: Color,
    val scrim: Color,
    val scrimClear: Color,
)

@Immutable
data class InkColors(
    val text: Color,
    val muted: Color,
    val live: Color,
    val danger: Color,
    val caution: Color,
    val positive: Color,
    val onMedia: Color,
)

@Immutable
data class UiScheme(
    val surfaces: SurfaceColors,
    val ink: InkColors,
    val accent: AccentChoice,
    val dark: Boolean,
    val amoled: Boolean,
    val switchOffThumb: Color,
    val switchOffTrack: Color,
    val switchOffRing: Color,
    /** Black at 70%. The same in every theme. */
    val badge: Color,
    /** Skeleton, media placeholder, and spoiler fill. */
    val placeholder: Color,
    /** #7C3AED behind white text. The same in every theme. Glyphs stay [AccentChoice.mark]. */
    val violetFill: Color,
) {
    val ground: Color get() = surfaces.ground
    val surface: Color get() = surfaces.surface
    val raised: Color get() = surfaces.raised
    val hairline: Color get() = surfaces.hairline
    val scrim: Color get() = surfaces.scrim
    val scrimClear: Color get() = surfaces.scrimClear
    val text: Color get() = ink.text
    val muted: Color get() = ink.muted
    val live: Color get() = ink.live
    val danger: Color get() = ink.danger
    val caution: Color get() = ink.caution
    val positive: Color get() = ink.positive
    val onMedia: Color get() = ink.onMedia
    val accentText: Color get() = if (dark) accent.textOnDark else accent.textOnLight
}

fun resolvePaletteMode(
    preference: AppearancePreference,
    systemIsDark: Boolean,
): PaletteMode =
    when (preference) {
        AppearancePreference.System -> if (systemIsDark) PaletteMode.Dark else PaletteMode.Light
        AppearancePreference.Light -> PaletteMode.Light
        AppearancePreference.Dark -> PaletteMode.Dark
        AppearancePreference.Amoled -> PaletteMode.Amoled
    }

/** Immersive reading and the media viewer force a true black ground, in every appearance. */
fun schemeFor(
    mode: PaletteMode,
    accent: AccentChoice,
    immersive: Boolean,
): UiScheme {
    val effective = if (immersive) PaletteMode.Amoled else mode
    val base =
        when (effective) {
            PaletteMode.Light -> lightScheme(accent)
            PaletteMode.Dark -> darkScheme(accent)
            PaletteMode.Amoled -> amoledScheme(accent)
        }
    if (!immersive) return base
    return base.copy(surfaces = base.surfaces.copy(ground = Color.Black))
}

/** Violet to live. Only the active tab, the focus ring, and the immersive progress bar use it. */
fun accentGradient(scheme: UiScheme): Brush = Brush.linearGradient(listOf(scheme.accent.mark, scheme.live))

private val scrim = Color(0xDB000000)
private val scrimClear = Color(0x00000000)

/** White in every theme. Text and icons drawn on media, the caption band, and badges. */
private val onMedia = Color(0xFFFFFFFF)

/** Black at 70% (`0xB3` / 255). Media badges and the caption band. */
private val badge = Color(0xB3000000)

/** #7C3AED. Filled buttons and the new-count pill, behind white text. */
private val violetFill = Color(0xFF7C3AED)

private val lightPlaceholder = Color(0xFFECEAF5)

private val lightSurfaces =
    SurfaceColors(
        ground = Color(0xFFF7F6FC),
        surface = Color(0xFFEEECF8),
        raised = Color(0xFFFFFFFF),
        hairline = Color(0xFFD9D4EE),
        scrim = scrim,
        scrimClear = scrimClear,
    )

private val lightInk =
    InkColors(
        text = Color(0xFF15122B),
        muted = Color(0xFF5A5478),
        live = Color(0xFF0E7490),
        danger = Color(0xFF9F1239),
        caution = Color(0xFF854D0E),
        positive = Color(0xFF065F46),
        onMedia = onMedia,
    )

private val darkSurfaces =
    SurfaceColors(
        ground = Color(0xFF0E0B24),
        surface = Color(0xFF16123A),
        raised = Color(0xFF1E1850),
        hairline = Color(0xFF3A3468),
        scrim = scrim,
        scrimClear = scrimClear,
    )

private val darkInk =
    InkColors(
        text = Color(0xFFF3F1FF),
        muted = Color(0xFFB9B3D9),
        live = Color(0xFF22D3EE),
        danger = Color(0xFFFECDD3),
        caution = Color(0xFFFDE68A),
        positive = Color(0xFF6EE7B7),
        onMedia = onMedia,
    )

private val amoledSurfaces =
    SurfaceColors(
        ground = Color(0xFF000000),
        surface = Color(0xFF0C0A1A),
        raised = Color(0xFF15122B),
        hairline = Color(0xFF2A2448),
        scrim = scrim,
        scrimClear = scrimClear,
    )

/**
 * Off switch, painted as flat colour. The on track stays [AccentChoice.fill] with a white thumb
 * and no ring. Dark and AMOLED share one set.
 */
private val lightSwitchOffThumb = Color(0xFF8F89AD)
private val lightSwitchOffTrack = Color(0xFFFFFFFF)
private val lightSwitchOffRing = Color(0xFF726B90)
private val darkSwitchOffThumb = Color(0xFFB9B3D9)
private val darkSwitchOffTrack = Color(0xFF262432)
private val darkSwitchOffRing = Color(0xFF7A73AE)

private fun lightScheme(accent: AccentChoice) =
    UiScheme(
        surfaces = lightSurfaces,
        ink = lightInk,
        accent = accent,
        dark = false,
        amoled = false,
        switchOffThumb = lightSwitchOffThumb,
        switchOffTrack = lightSwitchOffTrack,
        switchOffRing = lightSwitchOffRing,
        badge = badge,
        placeholder = lightPlaceholder,
        violetFill = violetFill,
    )

private fun darkScheme(accent: AccentChoice) =
    UiScheme(
        surfaces = darkSurfaces,
        ink = darkInk,
        accent = accent,
        dark = true,
        amoled = false,
        switchOffThumb = darkSwitchOffThumb,
        switchOffTrack = darkSwitchOffTrack,
        switchOffRing = darkSwitchOffRing,
        badge = badge,
        placeholder = darkSurfaces.raised,
        violetFill = violetFill,
    )

private fun amoledScheme(accent: AccentChoice) =
    UiScheme(
        surfaces = amoledSurfaces,
        ink = darkInk,
        accent = accent,
        dark = true,
        amoled = true,
        switchOffThumb = darkSwitchOffThumb,
        switchOffTrack = darkSwitchOffTrack,
        switchOffRing = darkSwitchOffRing,
        badge = badge,
        placeholder = amoledSurfaces.raised,
        violetFill = violetFill,
    )
