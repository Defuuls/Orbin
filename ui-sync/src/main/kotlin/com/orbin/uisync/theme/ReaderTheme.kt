package com.orbin.uisync.theme

import android.app.UiModeManager
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.orbin.core.designsystem.theme.VioletRoles
import com.orbin.core.designsystem.theme.inkOnFill
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * The Android reader's theme, aligned with Android 16+ Material 3 Expressive, and the shape a theme
 * is saved, shared and imported in (see [toJson] and [fromJson]):
 * - Wallpaper-driven [dynamicDarkColorScheme] / [dynamicLightColorScheme] (API 35+ baseline)
 * - System contrast level awareness ([UiModeManager.getContrast]) for custom seed fallbacks
 * - Full tonal surfaceContainer hierarchy & AMOLED pure-black preservation
 * - Expressive motion physics ([MotionScheme.expressive]) and shape scale
 */
@Immutable
@Serializable
data class ReaderThemeConfig(
    val name: String = "Orbin",
    val dynamicColor: Boolean = true,
    val amoled: Boolean = false,
    val expressiveMotion: Boolean = true,
    val seedArgb: Long = VioletRoles.FILL_ARGB,
    val quoteColorArgb: Long = 0xFF2E7D32,
    val opBadgeArgb: Long = 0xFF0369A1,
    /** The accent theme's stable name, used when [customColor] is false. */
    val accent: String = "ORBIN",
    /** Whether [seedArgb] is a color the reader picked rather than the default seed. */
    val customColor: Boolean = false,
    /** Font names for post titles, body text and replies (`ReaderFont` names; unknown reads as default). */
    val titleFont: String = DEFAULT_FONT,
    val bodyFont: String = DEFAULT_FONT,
    val replyFont: String = DEFAULT_FONT,
) {
    fun toJson(): String = ReaderThemeJson.encodeToString(this)

    companion object {
        const val DEFAULT_FONT = "DEFAULT"

        private val ReaderThemeJson =
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            }

        fun fromJson(raw: String): Result<ReaderThemeConfig> =
            runCatching { ReaderThemeJson.decodeFromString<ReaderThemeConfig>(raw) }
    }
}

@Immutable
data class ReaderExtendedColors(
    val quote: Color,
    val opBadge: Color,
    val unreadHighlight: Color,
    val cardBorder: Color,
)

val LocalReaderExtendedColors =
    staticCompositionLocalOf {
        ReaderExtendedColors(
            quote = Color(0xFF2E7D32),
            opBadge = Color(0xFF0369A1),
            unreadHighlight = VioletRoles.unreadHighlight,
            cardBorder = Color(0x14000000),
        )
    }

private val ReaderExpressiveShapes =
    Shapes(
        extraSmall = RoundedCornerShape(6.dp),
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(22.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )

private val LocalReaderThemeInstalled = staticCompositionLocalOf { false }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ReaderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    config: ReaderThemeConfig = ReaderThemeConfig(),
    explicitOverride: Boolean = false,
    fonts: ReaderElementFonts = ReaderElementFonts(),
    content: @Composable () -> Unit,
) {
    if (LocalReaderThemeInstalled.current && !explicitOverride) {
        content()
        return
    }
    val context = LocalContext.current
    val systemContrast = readSystemContrast(context)

    val baseScheme: ColorScheme =
        when {
            config.dynamicColor -> {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }

            else ->
                nonDynamicScheme(
                    dark = darkTheme,
                    seed = Color(config.seedArgb),
                    contrast = systemContrast,
                    violetRoles = !config.customColor && config.seedArgb == VioletRoles.FILL_ARGB,
                )
        }

    val colorScheme =
        if (darkTheme && config.amoled) {
            baseScheme.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceDim = Color.Black,
                surfaceBright = Color(0xFF1C1C22),
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(0xFF0A0A0C),
                surfaceContainer = Color(0xFF0E0E10),
                surfaceContainerHigh = Color(0xFF151519),
                surfaceContainerHighest = Color(0xFF1C1C22),
            )
        } else {
            baseScheme
        }

    val extended =
        ReaderExtendedColors(
            quote = if (config.dynamicColor) colorScheme.tertiary else Color(config.quoteColorArgb),
            opBadge = if (config.dynamicColor) colorScheme.secondary else Color(config.opBadgeArgb),
            unreadHighlight =
                if (!config.dynamicColor && !config.customColor && config.seedArgb == VioletRoles.FILL_ARGB) {
                    VioletRoles.unreadHighlight
                } else {
                    colorScheme.primaryContainer.copy(alpha = if (darkTheme) 0.28f else 0.40f)
                },
            cardBorder = colorScheme.outlineVariant.copy(alpha = if (systemContrast >= 0.5f) 0.70f else 0.35f),
        )

    val motionScheme =
        if (config.expressiveMotion) MotionScheme.expressive() else MotionScheme.standard()

    CompositionLocalProvider(
        LocalReaderExtendedColors provides extended,
        LocalReaderThemeInstalled provides true,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = motionScheme,
            shapes = ReaderExpressiveShapes,
            // Null inherits the surrounding typography, as before any font was picked.
            typography = if (fonts.isDefault) null else fonts.applyTo(MaterialTheme.typography),
            content = content,
        )
    }
}

/**
 * Font families for the parts of the feed: [titles] for post titles (Material title and headline
 * styles) and [body] for previews and body text (Material body styles). Null keeps the default face.
 * Replies in a thread are drawn by the shared reader and take their font from `LocalReaderReplyFontFamily`.
 */
@Immutable
data class ReaderElementFonts(
    val titles: FontFamily? = null,
    val body: FontFamily? = null,
) {
    val isDefault: Boolean get() = titles == null && body == null

    fun applyTo(base: Typography): Typography {
        val withTitles =
            titles?.let { family ->
                base.copy(
                    headlineLarge = base.headlineLarge.copy(fontFamily = family),
                    headlineMedium = base.headlineMedium.copy(fontFamily = family),
                    headlineSmall = base.headlineSmall.copy(fontFamily = family),
                    titleLarge = base.titleLarge.copy(fontFamily = family),
                    titleMedium = base.titleMedium.copy(fontFamily = family),
                    titleSmall = base.titleSmall.copy(fontFamily = family),
                )
            } ?: base
        return body?.let { family ->
            withTitles.copy(
                bodyLarge = withTitles.bodyLarge.copy(fontFamily = family),
                bodyMedium = withTitles.bodyMedium.copy(fontFamily = family),
                bodySmall = withTitles.bodySmall.copy(fontFamily = family),
            )
        } ?: withTitles
    }
}

private fun readSystemContrast(context: Context): Float {
    val uiModeManager = context.getSystemService(UiModeManager::class.java) ?: return 0f
    return runCatching { uiModeManager.contrast }.getOrDefault(0f)
}

private const val HIGH_CONTRAST_THRESHOLD = 0.5f
private const val LIGHT_BG_HEX = 0xFFF4F5F7
private const val LIGHT_INK_HEX = 0xFF14161F
private const val LIGHT_SURFACE_LOW_HEX = 0xFFF8F9FA
private const val LIGHT_SURFACE_HEX = 0xFFF1F3F5
private const val LIGHT_SURFACE_HIGH_HEX = 0xFFEBEDF0
private const val LIGHT_SURFACE_HIGHEST_HEX = 0xFFE3E6EA
private const val DARK_BG_HEX = 0xFF0B0D11
private const val DARK_INK_HEX = 0xFFE8EAF0
private const val DARK_SURFACE_LOWEST_HEX = 0xFF07080B
private const val DARK_SURFACE_LOW_HEX = 0xFF101218
private const val DARK_SURFACE_HEX = 0xFF141520
private const val DARK_SURFACE_HIGH_HEX = 0xFF1B1D2B
private const val DARK_SURFACE_HIGHEST_HEX = 0xFF232638

/** Non-dynamic Orbin schemes after the violet text and fill override. Visible to tests. */
internal fun nonDynamicFallbackScheme(
    dark: Boolean,
    contrast: Float = 0f,
): ColorScheme = nonDynamicScheme(dark = dark, contrast = contrast)

/**
 * A non-dynamic scheme. [onPrimary] is white in every case. The default violet seed also splits
 * text ([ColorScheme.primary]) from the fill ([ColorScheme.primaryContainer]).
 */
internal fun nonDynamicScheme(
    dark: Boolean,
    seed: Color = Color(VioletRoles.FILL_ARGB),
    contrast: Float = 0f,
    violetRoles: Boolean = seed == Color(VioletRoles.FILL_ARGB),
): ColorScheme {
    val seeded =
        if (dark) fallbackDarkColorScheme(seed, contrast) else fallbackLightColorScheme(seed, contrast)
    val fill = if (violetRoles) VioletRoles.fill else seed
    val withFill =
        seeded.copy(
            primaryContainer = fill,
            onPrimaryContainer = inkOnFill(fill),
        )
    return if (violetRoles) applyDefaultVioletRoles(withFill, dark) else withFill
}

/**
 * A Material seed of [VioletRoles.fill] does not produce the text role. Primary stays the text
 * role; the filled control is [ColorScheme.primaryContainer] with white [ColorScheme.onPrimaryContainer].
 * [ColorScheme.onPrimary] is white too, so a control that still reads it is not the old orange ink.
 */
internal fun applyDefaultVioletRoles(
    scheme: ColorScheme,
    dark: Boolean,
): ColorScheme {
    val text = if (dark) VioletRoles.textOnDark else VioletRoles.textOnLight
    return scheme.copy(
        primary = text,
        onPrimary = VioletRoles.onFill,
        primaryContainer = VioletRoles.fill,
        onPrimaryContainer = VioletRoles.onFill,
    )
}

private fun fallbackLightColorScheme(
    seed: Color,
    contrast: Float,
): ColorScheme {
    val highContrast = contrast >= HIGH_CONTRAST_THRESHOLD
    return lightColorScheme(
        primary = seed,
        onPrimary = Color.White,
        background = if (highContrast) Color.White else Color(LIGHT_BG_HEX),
        onBackground = if (highContrast) Color.Black else Color(LIGHT_INK_HEX),
        surface = if (highContrast) Color.White else Color(LIGHT_BG_HEX),
        onSurface = if (highContrast) Color.Black else Color(LIGHT_INK_HEX),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(LIGHT_SURFACE_LOW_HEX),
        surfaceContainer = Color(LIGHT_SURFACE_HEX),
        surfaceContainerHigh = Color(LIGHT_SURFACE_HIGH_HEX),
        surfaceContainerHighest = Color(LIGHT_SURFACE_HIGHEST_HEX),
    )
}

private fun fallbackDarkColorScheme(
    seed: Color,
    contrast: Float,
): ColorScheme {
    val highContrast = contrast >= HIGH_CONTRAST_THRESHOLD
    return darkColorScheme(
        primary = seed,
        onPrimary = Color.White,
        background = if (highContrast) Color.Black else Color(DARK_BG_HEX),
        onBackground = if (highContrast) Color.White else Color(DARK_INK_HEX),
        surface = if (highContrast) Color.Black else Color(DARK_BG_HEX),
        onSurface = if (highContrast) Color.White else Color(DARK_INK_HEX),
        surfaceContainerLowest = Color(DARK_SURFACE_LOWEST_HEX),
        surfaceContainerLow = Color(DARK_SURFACE_LOW_HEX),
        surfaceContainer = Color(DARK_SURFACE_HEX),
        surfaceContainerHigh = Color(DARK_SURFACE_HIGH_HEX),
        surfaceContainerHighest = Color(DARK_SURFACE_HIGHEST_HEX),
    )
}
