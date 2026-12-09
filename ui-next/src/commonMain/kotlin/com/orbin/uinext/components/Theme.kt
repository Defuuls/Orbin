package com.orbin.uinext.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.orbin.core.designsystem.theme.OrbinShapes
import com.orbin.core.designsystem.theme.inkOnFill
import com.orbin.uinext.tokens.LocalNextFontFamily
import com.orbin.uinext.tokens.OrbinType

/**
 * The palette the entire interface is drawn from.
 *
 * Shared semantic colors mapped consistently to Material color roles.
 * Every role is adapted from the normative reader color tokens in [canonicalNextPalette].
 *
 * Every color that carries text clears WCAG AA 4.5:1 against its paired background.
 * [accentContainer] / [onAccentContainer] are the M3 primaryContainer pair, used for
 * selected chips, nav indicators, and tonal card highlights.
 */
@Immutable
data class NextPalette(
    /** Page background — M3 `background`. Flat, matte, no gradient. */
    val background: Color,
    /** Card / list-item ground — M3 `surfaceContainerLow`. */
    val raised: Color,
    /** Sheet / dialog ground — M3 `surfaceContainer`. */
    val elevated: Color,
    /** Primary text — M3 `onBackground`. */
    val ink: Color,
    /** Secondary text — M3 `onSurfaceVariant`. */
    val muted: Color,
    /** Hint text — the reader's same accessible muted ink. */
    val faint: Color,
    /** Separator line — M3 `outlineVariant`. Very soft, no hard border. */
    val hairline: Color,
    /** Interactive accent — M3 `primary`. */
    val accent: Color,
    /** Soft accent fill for chips / selected rows — M3 `primaryContainer`. */
    val accentSoft: Color,
    /** Text/icons on solid [accentFill] — M3 `onPrimary`. White on the violet fill. */
    val onAccent: Color,
    /** Filled buttons, the switch track, and the picker swatch. */
    val accentFill: Color,
    /** Non-text marks: indicators, the nav pill, and rings. */
    val accentMark: Color,
    /** Tonal container for selected indicators — M3 `primaryContainer`. */
    val accentContainer: Color,
    /** Text/icons inside [accentContainer] — M3 `onPrimaryContainer`. */
    val onAccentContainer: Color,
    /** Destructive / error color — WCAG AA compliant. */
    val destructive: Color,
    /** Text/icons on solid [destructive] fill — WCAG AA compliant. */
    val onDestructive: Color,
    /** App bar ground and foreground. */
    val appBar: Color,
    val onAppBar: Color,
    /** Thumbnail placeholders, count pills and skeleton fills. */
    val surfaceVariant: Color,
    /** Quoted lines, author names and post references. */
    val quote: Color,
    val author: Color,
    val quoteLink: Color,
    val dark: Boolean,
    val amoled: Boolean = false,
    val accentTheme: NextAccentTheme = NextAccentTheme.ORBIN,
    /** A color the reader picked in place of [accentTheme]'s accent (Android), or null. */
    val customAccent: Color? = null,
)

enum class NextPlatform { IOS, ANDROID }

val LocalNextPlatform = staticCompositionLocalOf { NextPlatform.ANDROID }

val LocalNext = staticCompositionLocalOf { LightPalette }

private val LocalNextThemed = staticCompositionLocalOf { false }
private val LocalNextFontScale = staticCompositionLocalOf { 1f }

/** Shorthand for the palette in scope. */
val next: NextPalette
    @Composable get() = LocalNext.current

/**
 * Installs the shared reader palette in [LocalNext] and [MaterialTheme].
 *
 * Platform controls adapt to native press feedback while retaining the same semantic colors.
 * The rounded reader palette follows the requested brightness and AMOLED mode.
 * Text uses the iOS system face or bundled Android Roboto at the inherited text scale.
 *
 * Nesting: screens wrap themselves in a no-arg [NextTheme] so they render correctly in isolation
 * (tests, previews). If an outer shell already installed the theme, the no-arg call short-circuits
 * and inherits — no recomposition cost, no parameter compounding.
 */
@Composable
fun NextTheme(
    darkTheme: Boolean? = null,
    amoled: Boolean? = null,
    fontScale: Float? = null,
    palette: NextPalette? = null,
    platform: NextPlatform? = null,
    showSavedMediaTab: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val inherited = LocalNext.current.takeIf { LocalNextThemed.current }
    val inheritedScale = LocalNextFontScale.current

    val noOverrides =
        darkTheme == null &&
            amoled == null &&
            fontScale == null &&
            palette == null &&
            platform == null &&
            showSavedMediaTab == null
    if (inherited != null && noOverrides) {
        content()
        return
    }

    val resolvedPlatform = platform ?: LocalNextPlatform.current
    val fontFamily = rememberReaderFontFamily(resolvedPlatform)
    val dark = darkTheme ?: palette?.dark ?: inherited?.dark ?: isSystemInDarkTheme()
    val black = amoled ?: palette?.amoled ?: inherited?.amoled ?: false
    val scale = fontScale ?: inheritedScale
    val savedMediaTabVisible = showSavedMediaTab ?: LocalOrbinSavedMediaTabVisible.current
    val inputState = if (inherited != null) LocalReaderInputState.current else remember { ReaderInputState() }

    val resolvedPalette =
        (palette ?: inherited)?.takeIf { it.dark == dark && it.amoled == (dark && black) }
            ?: canonicalNextPalette(
                dark,
                black,
                palette?.accentTheme ?: inherited?.accentTheme ?: NextAccentTheme.ORBIN,
            )

    // Every Material role comes from the reader palette, including error containers. Mode
    // overrides resolve the complete palette so AMOLED blackens every ground together.
    val m3Scheme = materialColorScheme(resolvedPalette, dark, black)

    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalNextFontFamily provides fontFamily,
        LocalOrbinSavedMediaTabVisible provides savedMediaTabVisible,
        LocalReaderInputState provides inputState,
        LocalNextPlatform provides resolvedPlatform,
        LocalNext provides resolvedPalette,
        LocalNextThemed provides true,
        LocalNextFontScale provides scale,
        LocalDensity provides Density(density.density, density.fontScale * scale / inheritedScale),
    ) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = OrbinType.material,
            shapes = OrbinShapes,
        ) {
            // Press: highlight flash on iOS (HIG list-row feel); Material ripple on Android.
            val indication =
                if (LocalNextPlatform.current == NextPlatform.IOS) {
                    NextHighlightIndication
                } else {
                    ripple(color = resolvedPalette.accent)
                }
            CompositionLocalProvider(
                LocalIndication provides indication,
            ) {
                content()
            }
        }
    }
}

/** A Material color scheme with every role a component reads taken from [palette]. */
internal fun materialColorScheme(
    palette: NextPalette,
    dark: Boolean,
    black: Boolean,
): ColorScheme {
    val background = if (dark && black) Color.Black else palette.background
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = palette.accent,
        onPrimary = palette.onAccent,
        primaryContainer = palette.accentFill,
        onPrimaryContainer = inkOnFill(palette.accentFill),
        inversePrimary = palette.accentSoft,
        secondary = palette.accent,
        onSecondary = palette.onAccent,
        secondaryContainer = palette.accentContainer,
        onSecondaryContainer = palette.onAccentContainer,
        tertiary = palette.accent,
        onTertiary = palette.onAccent,
        tertiaryContainer = palette.accentContainer,
        onTertiaryContainer = palette.onAccentContainer,
        error = palette.destructive,
        onError = palette.onDestructive,
        errorContainer = palette.background,
        onErrorContainer = palette.destructive,
        background = background,
        onBackground = palette.ink,
        surface = palette.raised,
        onSurface = palette.ink,
        surfaceVariant = palette.surfaceVariant,
        onSurfaceVariant = palette.muted,
        surfaceTint = palette.accent,
        surfaceBright = palette.elevated,
        surfaceDim = background,
        surfaceContainerLowest = background,
        surfaceContainerLow = palette.raised,
        surfaceContainer = palette.elevated,
        surfaceContainerHigh = palette.elevated,
        surfaceContainerHighest = palette.elevated,
        outline = palette.muted,
        outlineVariant = palette.hairline,
        inverseSurface = palette.ink,
        inverseOnSurface = background,
        scrim = Color.Black,
    )
}

// ── Board hue system ───────────────────────────────────────────────────────

/** One board colour: light ground and dark ground values. */
@Immutable
internal data class BoardHue(
    val light: Color,
    val dark: Color,
)

/**
 * Ten board hues — all clear 4.5:1 AA contrast on their respective grounds.
 * `PaletteContrastTest` verifies all twenty values.
 */
internal val BoardHues =
    listOf(
        BoardHue(light = Color(0xFF255EB0), dark = Color(0xFF74A9F8)), // cobalt blue
        BoardHue(light = Color(0xFF855A04), dark = Color(0xFFE9B54C)), // signal amber
        BoardHue(light = Color(0xFF166E4C), dark = Color(0xFF5FC79A)), // phosphor green
        BoardHue(light = Color(0xFF6D45C0), dark = Color(0xFFB18CF0)), // ultraviolet
        BoardHue(light = Color(0xFFB83A6E), dark = Color(0xFFEE87B4)), // laser magenta
        BoardHue(light = Color(0xFF116C74), dark = Color(0xFF5CC6D0)), // telemetry cyan
        BoardHue(light = Color(0xFFA6491F), dark = Color(0xFFEE9468)), // international rust
        BoardHue(light = Color(0xFF4A54C6), dark = Color(0xFF93A0F5)), // deep indigo
        BoardHue(light = Color(0xFF5F6F14), dark = Color(0xFFB6CB55)), // tactical olive
        BoardHue(light = Color(0xFF8C3A8C), dark = Color(0xFFD98BD9)), // anodized plum
    )

private val PinnedBoardHues =
    mapOf("/g/" to 0, "/ck/" to 1, "/p/" to 2, "/lit/" to 3, "/aco/" to 4)

internal fun boardHueIndex(board: String): Int = PinnedBoardHues[board] ?: board.hashCode().mod(BoardHues.size)

/**
 * Placeholder artwork for unloaded thumbnails.
 *
 * Industrial anodized slate and brushed titanium gradients varied by position.
 */
@Composable
fun placeholderArt(seed: Int): Brush {
    // Built once: every placeholder tile in a scrolled list used to allocate its colour table
    // and gradient on each composition.
    val brushes = if (next.dark) DarkPlaceholderArt else LightPlaceholderArt
    return brushes[((seed % brushes.size) + brushes.size) % brushes.size]
}

private val DarkPlaceholderArt: List<Brush> =
    listOf(
        Color(0xFF1C2029) to Color(0xFF12151C),
        Color(0xFF231C1A) to Color(0xFF161211),
        Color(0xFF1A2226) to Color(0xFF11171A),
        Color(0xFF20221C) to Color(0xFF141612),
        Color(0xFF221E26) to Color(0xFF151318),
    ).map { (start, end) -> Brush.linearGradient(listOf(start, end)) }

private val LightPlaceholderArt: List<Brush> =
    listOf(
        Color(0xFFE4E1D8) to Color(0xFFD5D1C7),
        Color(0xFFE8DDD5) to Color(0xFFD8C8BD),
        Color(0xFFDCE2E4) to Color(0xFFC8D1D4),
        Color(0xFFE0E2D8) to Color(0xFFCFD2C4),
        Color(0xFFE5DFD5) to Color(0xFFD4CCC0),
    ).map { (start, end) -> Brush.linearGradient(listOf(start, end)) }
