package com.orbin.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics

object SettingsSwitchTags {
    const val SWITCH = "settings-switch"
}

/**
 * Off: flat track, 1.5 dp ring, dimmed thumb. On: violet fill, white thumb, no ring.
 * The label is not part of this graphic, so turning the switch off does not fade the row.
 */
@Composable
fun SettingsSwitch(
    checked: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val shape = RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp)
    val track = if (checked) scheme.accent.fill else scheme.switchOffTrack
    val thumb = if (checked) scheme.accent.onFill else scheme.switchOffThumb
    val ring = scheme.switchOffRing
    Box(
        modifier
            .testTag(SettingsSwitchTags.SWITCH)
            .size(width = OrbinMetrics.SWITCH_TRACK_WIDTH.dp, height = OrbinMetrics.SWITCH_TRACK_HEIGHT.dp)
            .clip(shape)
            .background(track)
            .drawBehind {
                if (checked) return@drawBehind
                val stroke = OrbinMetrics.SWITCH_OFF_RING.dp.toPx()
                val inset = stroke / 2f
                drawRoundRect(
                    color = ring,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius((size.height - stroke) / 2f),
                    style = Stroke(width = stroke),
                )
            }.padding(OrbinMetrics.SWITCH_INSET.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .size(OrbinMetrics.SWITCH_THUMB.dp)
                .clip(CircleShape)
                .background(thumb),
        )
    }
}

/**
 * Settings row. Off dims only the switch. Disabled fades the label and the switch together,
 * which is the state a reader can tell from off.
 */
@Composable
fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    subtitle: String? = null,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.ROW_SETTINGS_MIN.dp)
            .alpha(if (enabled) 1f else OrbinMetrics.DISABLED_ROW_ALPHA)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            ).padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp)) {
            BasicText(text = label, style = roles.label.copy(color = scheme.text))
            if (subtitle != null) {
                BasicText(text = subtitle, style = roles.meta.copy(color = scheme.muted))
            }
        }
        SettingsSwitch(checked)
    }
}
