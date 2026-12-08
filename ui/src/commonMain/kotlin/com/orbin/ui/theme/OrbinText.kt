package com.orbin.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.orbin.ui.tokens.OrbinMetrics
import com.orbin.ui.tokens.TypeStep

internal const val TABULAR_FIGURES = "tnum"

@Immutable
data class TextRoles(
    val caption: TextStyle,
    val meta: TextStyle,
    val label: TextStyle,
    val body: TextStyle,
    val title: TextStyle,
    val header: TextStyle,
    val display: TextStyle,
    val figures: TextStyle,
) {
    val headline: TextStyle
        get() = header
}

fun textRoles(family: FontFamily): TextRoles {
    val meta = style(family, OrbinMetrics.meta, features = null)
    return TextRoles(
        caption = style(family, OrbinMetrics.caption, features = null),
        meta = meta,
        label = style(family, OrbinMetrics.label, features = null),
        body = style(family, OrbinMetrics.body, features = null),
        title = style(family, OrbinMetrics.title, features = null),
        header = style(family, OrbinMetrics.header, features = null),
        display = style(family, OrbinMetrics.display, features = null),
        figures = meta.copy(fontFeatureSettings = TABULAR_FIGURES),
    )
}

private fun style(
    family: FontFamily,
    step: TypeStep,
    features: String?,
): TextStyle =
    TextStyle(
        fontFamily = family,
        fontSize = step.size.sp,
        lineHeight = step.line.sp,
        fontWeight = FontWeight(step.weight),
        fontFeatureSettings = features,
    )
