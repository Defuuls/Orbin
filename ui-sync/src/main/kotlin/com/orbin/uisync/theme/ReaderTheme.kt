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
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.orbin.core.designsystem.theme.OrbinDesignTokens
import com.orbin.core.designsystem.theme.OrbinFlatColors
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * The Android reader's theme, aligned with Android 16+ Material 3 Expressive, and the shape a theme
 * is saved, shared and imported in (see [toJson] and [fromJson]):
 * - The flat navy (dark) and beige (light) palettes from [OrbinDesignTokens]; no wallpaper colour
 * - System contrast level awareness ([UiModeManager.getContrast]) lifts text to pure black or white
 * - Solid surfaces only, with AMOLED pure-black grounds
 * - Expressive motion physics ([MotionScheme.expressive]) and shape scale
 */
@Immutable
@Serializable
data class ReaderThemeConfig(
    val name: String = "Orbin",
    val dynamicColor: Boolean = true,
    val amoled: Boolean = false,
    val expressiveMotion: Boolean = true,
    val seedArgb: Long = OrbinDesignTokens.Dark.accent,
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
            unreadHighlight = Color(0x1FFB923C),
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

    // The flat design fixes its palette: wallpaper colours would repaint the approved navy and beige,
    // so the stored dynamic-colour choice is kept but no longer applied.
    val flat = OrbinDesignTokens.colors(darkTheme, config.amoled)
    val accent = if (config.customColor) Color(config.seedArgb) else Color(flat.accentFill)
    val colorScheme: ColorScheme = flatColorScheme(flat, accent, systemContrast)

    val extended =
        ReaderExtendedColors(
            quote = Color(flat.quote),
            opBadge = Color(flat.opBadge),
            unreadHighlight = Color(flat.raised),
            cardBorder = Color(flat.divider),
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

/** Every Material role taken from one flat token set: solid surfaces, no tonal elevation. */
private fun flatColorScheme(
    flat: OrbinFlatColors,
    accent: Color,
    contrast: Float,
): ColorScheme {
    val highContrast = contrast >= HIGH_CONTRAST_THRESHOLD
    val text = if (highContrast) (if (flat.dark) Color.White else Color.Black) else Color(flat.text)
    val background = Color(flat.background)
    val card = Color(flat.card)
    val raised = Color(flat.raised)
    val onAccent = if (accent == Color(flat.accentFill)) Color(flat.onAccent) else readableOn(accent)
    val base = if (flat.dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = raised,
        onPrimaryContainer = text,
        inversePrimary = accent,
        secondary = accent,
        onSecondary = onAccent,
        secondaryContainer = raised,
        onSecondaryContainer = text,
        tertiary = Color(flat.quote),
        onTertiary = background,
        tertiaryContainer = raised,
        onTertiaryContainer = text,
        error = Color(flat.error),
        onError = Color(flat.onError),
        errorContainer = background,
        onErrorContainer = Color(flat.error),
        background = background,
        onBackground = text,
        surface = background,
        onSurface = text,
        surfaceVariant = card,
        onSurfaceVariant = Color(flat.textSecondary),
        surfaceTint = Color.Transparent,
        surfaceBright = raised,
        surfaceDim = background,
        surfaceContainerLowest = background,
        surfaceContainerLow = card,
        surfaceContainer = card,
        surfaceContainerHigh = raised,
        surfaceContainerHighest = raised,
        outline = Color(flat.textSecondary),
        outlineVariant = Color(flat.divider),
        inverseSurface = text,
        inverseOnSurface = background,
        scrim = Color(flat.mediaBackdrop),
    )
}

private const val LIGHT_ACCENT_LUMINANCE = 0.179f

private fun readableOn(fill: Color): Color = if (fill.luminance() > LIGHT_ACCENT_LUMINANCE) Color.Black else Color.White
