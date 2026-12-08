package com.orbin.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.inter_latin_variable
import com.orbin.ui.tokens.OrbinMetrics

/**
 * Latin uses the bundled Inter variable font (weight axis only; the OFL text ships beside it).
 * Glyphs Inter does not cover, including CJK and emoji, stay on the platform font cascade.
 * Noto is not bundled.
 */
@Composable
fun rememberLatinFontFamily(): FontFamily {
    val regular = fontAt(OrbinMetrics.body.weight)
    val medium = fontAt(OrbinMetrics.meta.weight)
    val semibold = fontAt(OrbinMetrics.title.weight)
    val bold = fontAt(OrbinMetrics.header.weight)
    val extraBold = fontAt(OrbinMetrics.newLabel.weight)
    return FontFamily(regular, medium, semibold, bold, extraBold)
}

@Composable
private fun fontAt(weight: Int): Font =
    org.jetbrains.compose.resources.Font(
        Res.font.inter_latin_variable,
        weight = FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
    )
