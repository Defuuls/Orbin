package com.orbin.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.core.designsystem.theme.OrbinDesignTokens
import com.orbin.uinext.components.NextSlider
import com.orbin.uinext.components.OrbinDialog
import com.orbin.uinext.components.OrbinDialogTitle
import com.orbin.uinext.components.OrbinFilledButton
import com.orbin.uinext.components.OrbinTextButton
import com.orbin.uinext.components.reader
import com.orbin.uinext.tokens.OrbinType
import kotlin.math.abs

/**
 * Picks any color by hue, saturation and brightness, with a preview swatch and its hex code.
 * [onPick] gets 0xAARRGGBB, or null for "no custom color" (back to the accent theme).
 */
@Composable
internal fun ColorPickerDialog(
    initialArgb: Long?,
    onPick: (Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    val start = hsv(initialArgb ?: OrbinDesignTokens.Dark.accent)
    var hue by rememberSaveable { mutableFloatStateOf(start[0]) }
    var saturation by rememberSaveable { mutableFloatStateOf(start[1]) }
    var brightness by rememberSaveable { mutableFloatStateOf(start[2]) }
    val color = Color.hsv(hue, saturation, brightness)
    val argb = color.toArgb().toLong() and 0xFFFFFFFFL
    OrbinDialog(onDismissRequest = onDismiss) {
        OrbinDialogTitle("Custom color")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier
                    .size(48.dp)
                    .background(color, CircleShape)
                    .border(1.dp, reader.hairline, CircleShape)
                    .semantics { contentDescription = "Preview" },
            )
            Text(hexColor(argb), style = OrbinType.body, color = reader.ink)
        }
        Text("Swatches", style = OrbinType.meta, color = reader.inkMuted)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FLAT_SWATCHES.forEach { swatchArgb ->
                val swatchHsv = hsv(swatchArgb)
                val selected = abs(hue - swatchHsv[0]) < SWATCH_HUE_TOLERANCE && saturation > SWATCH_SAT_THRESHOLD
                Box(
                    Modifier
                        .weight(1f)
                        .height(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(swatchArgb))
                        .border(
                            width = 1.dp,
                            color = if (selected) reader.ink else reader.hairline,
                            shape = RoundedCornerShape(6.dp),
                        ).clickable(role = Role.Button) {
                            hue = swatchHsv[0]
                            saturation = swatchHsv[1]
                            brightness = swatchHsv[2]
                        }.semantics { contentDescription = "Swatch ${hexColor(swatchArgb)}" },
                )
            }
        }
        Text("Hue", style = OrbinType.meta, color = reader.inkMuted)
        NextSlider(hue, { hue = it }, 0f..359f, contentDescription = "Hue")
        Text("Saturation", style = OrbinType.meta, color = reader.inkMuted)
        NextSlider(saturation, { saturation = it }, 0f..1f, contentDescription = "Saturation")
        Text("Brightness", style = OrbinType.meta, color = reader.inkMuted)
        NextSlider(brightness, { brightness = it }, 0f..1f, contentDescription = "Brightness")
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (initialArgb != null) OrbinTextButton("No custom color", { onPick(null) })
            OrbinTextButton("Cancel", onDismiss)
            OrbinFilledButton("Use", { onPick(argb) })
        }
    }
}

/** Hue (0..360), saturation and value (0..1) of [argb]. */
private fun hsv(argb: Long): FloatArray {
    val out = FloatArray(HSV_PARTS)
    android.graphics.Color.colorToHSV(argb.toInt(), out)
    return out
}

private const val HSV_PARTS = 3
private const val SWATCH_HUE_TOLERANCE = 12f
private const val SWATCH_SAT_THRESHOLD = 0.25f

private val FLAT_SWATCHES =
    listOf(
        OrbinDesignTokens.Dark.accent,
        OrbinDesignTokens.Light.accent,
        0xFFEF4444L,
        0xFFF59E0BL,
        0xFF10B981L,
        0xFF3B82F6L,
        0xFF6366F1L,
        0xFFEC4899L,
    )
