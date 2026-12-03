package com.orbin.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.uinext.components.NextSlider
import com.orbin.uinext.components.OrbinDialog
import com.orbin.uinext.components.OrbinDialogTitle
import com.orbin.uinext.components.OrbinFilledButton
import com.orbin.uinext.components.OrbinTextButton
import com.orbin.uinext.components.reader
import com.orbin.uinext.tokens.OrbinType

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
    val start = hsv(initialArgb ?: DEFAULT_PICK)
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
        Text("Hue", style = OrbinType.meta, color = reader.inkMuted)
        Box(
            Modifier
                .fillMaxWidth()
                .height(12.dp)
                .background(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        (0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) },
                    ),
                    RoundedCornerShape(6.dp),
                ),
        )
        NextSlider(hue, { hue = it }, 0f..359f, contentDescription = "Hue")
        Text("Saturation", style = OrbinType.meta, color = reader.inkMuted)
        NextSlider(saturation, { saturation = it }, 0f..1f, contentDescription = "Saturation")
        Text("Brightness", style = OrbinType.meta, color = reader.inkMuted)
        NextSlider(brightness, { brightness = it }, 0f..1f, contentDescription = "Brightness")
        androidx.compose.foundation.layout.FlowRow(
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

/** Orbin's own orange, where the picker starts when nothing is picked yet. */
private const val DEFAULT_PICK = 0xFFC2410CL
