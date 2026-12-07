package com.orbin.ui.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Type roles. System fonts on both platforms, so the app carries no font files. */
@Immutable
data class OrbinType(
    val title: TextStyle = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    val rowTitle: TextStyle = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
    val body: TextStyle = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    val meta: TextStyle = TextStyle(fontSize = 13.sp, lineHeight = 17.sp),
    val label: TextStyle = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
)

/** Spacing and shape scale. */
object OrbinSpace {
    val gutter = 16.dp
    val gap = 12.dp
    val tight = 6.dp
    val radius = 14.dp
    val touch = 48.dp
}

private val LocalColors = staticCompositionLocalOf { OrbinColors.Dark }
private val LocalType = staticCompositionLocalOf { OrbinType() }

/** The theme every new screen draws under. */
@Composable
fun OrbinTheme(
    colors: OrbinColors = OrbinColors.Dark,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalColors provides colors, LocalType provides OrbinType(), content = content)
}

object Orbin {
    val colors: OrbinColors
        @Composable @ReadOnlyComposable
        get() = LocalColors.current

    val type: OrbinType
        @Composable @ReadOnlyComposable
        get() = LocalType.current
}
