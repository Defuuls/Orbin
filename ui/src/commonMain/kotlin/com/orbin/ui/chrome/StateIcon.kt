package com.orbin.ui.chrome

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.tokens.OrbinMetrics

/** The 56 dp state circle. The glyph is drawn at the 28 dp state minimum. */
@Composable
fun StateIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    Box(
        modifier
            .size(OrbinMetrics.STATE_ICON.dp)
            .clip(CircleShape)
            .background(scheme.raised),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(OrbinMetrics.ICON_STATE_MIN.dp),
            colorFilter = ColorFilter.tint(scheme.muted),
        )
    }
}
