package com.orbin.uisync.theme

import android.app.UiModeManager
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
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
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Sync for Reddit v22 theme configuration, aligned with Android 16+ Material 3 Expressive:
 * - Wallpaper-driven [dynamicDarkColorScheme] / [dynamicLightColorScheme] (API 35+ baseline)
 * - System contrast level awareness ([UiModeManager.getContrast]) for custom seed fallbacks
 * - Full tonal surfaceContainer hierarchy & AMOLED pure-black preservation
 * - Expressive motion physics ([MotionScheme.expressive]) and shape scale
 */
@Immutable
@Serializable
data class SyncThemeConfig(
    val name: String = "Orbin Sync",
    val dynamicColor: Boolean = true,
    val amoled: Boolean = false,
    val expressiveMotion: Boolean = true,
    val seedArgb: Long = 0xFFC2410C,
    val quoteColorArgb: Long = 0xFF2E7D32,
    val opBadgeArgb: Long = 0xFF0369A1,
) {
    fun toJson(): String = SyncThemeJson.encodeToString(this)

    companion object {
        private val SyncThemeJson = Json { ignoreUnknownKeys = true }

        fun fromJson(raw: String): Result<SyncThemeConfig> =
            runCatching { SyncThemeJson.decodeFromString<SyncThemeConfig>(raw) }
    }
}

@Immutable
data class SyncExtendedColors(
    val quote: Color,
    val opBadge: Color,
    val unreadHighlight: Color,
    val cardBorder: Color,
)

val LocalSyncExtendedColors =
    staticCompositionLocalOf {
        SyncExtendedColors(
            quote = Color(0xFF2E7D32),
            opBadge = Color(0xFF0369A1),
            unreadHighlight = Color(0x1FFB923C),
            cardBorder = Color(0x14000000),
        )
    }

private val SyncExpressiveShapes =
    Shapes(
        extraSmall = RoundedCornerShape(6.dp),
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(22.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SyncTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    config: SyncThemeConfig = SyncThemeConfig(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val systemContrast = readSystemContrast(context)

    val baseScheme: ColorScheme =
        when {
            config.dynamicColor -> {
                // minSdk is 35 (Android 15+), so dynamic color schemes are always available and
                // automatically incorporate Android 14–16+ wallpaper HCT palettes & contrast levels.
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }

            darkTheme -> fallbackDarkColorScheme(Color(config.seedArgb), systemContrast)

            else -> fallbackLightColorScheme(Color(config.seedArgb), systemContrast)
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
        SyncExtendedColors(
            quote = if (config.dynamicColor) colorScheme.tertiary else Color(config.quoteColorArgb),
            opBadge = if (config.dynamicColor) colorScheme.secondary else Color(config.opBadgeArgb),
            unreadHighlight = colorScheme.primaryContainer.copy(alpha = if (darkTheme) 0.28f else 0.40f),
            cardBorder = colorScheme.outlineVariant.copy(alpha = if (systemContrast >= 0.5f) 0.70f else 0.35f),
        )

    val motionScheme =
        if (config.expressiveMotion) MotionScheme.expressive() else MotionScheme.standard()

    CompositionLocalProvider(LocalSyncExtendedColors provides extended) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = motionScheme,
            shapes = SyncExpressiveShapes,
            content = content,
        )
    }
}

private fun readSystemContrast(context: Context): Float {
    val uiModeManager = context.getSystemService(UiModeManager::class.java) ?: return 0f
    return runCatching { uiModeManager.contrast }.getOrDefault(0f)
}

private fun fallbackLightColorScheme(
    seed: Color,
    contrast: Float,
): ColorScheme {
    val highContrast = contrast >= 0.5f
    return lightColorScheme(
        primary = seed,
        onPrimary = Color.White,
        background = if (highContrast) Color.White else Color(0xFFF4F5F7),
        onBackground = if (highContrast) Color.Black else Color(0xFF14161F),
        surface = if (highContrast) Color.White else Color(0xFFF4F5F7),
        onSurface = if (highContrast) Color.Black else Color(0xFF14161F),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF8F9FA),
        surfaceContainer = Color(0xFFF1F3F5),
        surfaceContainerHigh = Color(0xFFEBEDF0),
        surfaceContainerHighest = Color(0xFFE3E6EA),
    )
}

private fun fallbackDarkColorScheme(
    seed: Color,
    contrast: Float,
): ColorScheme {
    val highContrast = contrast >= 0.5f
    return darkColorScheme(
        primary = seed,
        onPrimary = Color(0xFF2B0D00),
        background = if (highContrast) Color.Black else Color(0xFF0B0D11),
        onBackground = if (highContrast) Color.White else Color(0xFFE8EAF0),
        surface = if (highContrast) Color.Black else Color(0xFF0B0D11),
        onSurface = if (highContrast) Color.White else Color(0xFFE8EAF0),
        surfaceContainerLowest = Color(0xFF07080B),
        surfaceContainerLow = Color(0xFF101218),
        surfaceContainer = Color(0xFF141520),
        surfaceContainerHigh = Color(0xFF1B1D2B),
        surfaceContainerHighest = Color(0xFF232638),
    )
}
