@file:Suppress("MagicNumber")

package com.orbin.ui.search

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.ui.tokens.OrbinMetrics

/**
 * Stand-in for the shared clear control until that chrome is on main. Private to Search.
 * The hit target is 48 dp around the 24 dp mark.
 */
@Composable
internal fun SearchClearButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color,
) {
    Box(
        modifier
            .size(OrbinMetrics.ICON_BUTTON.dp)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = ClearMark,
            contentDescription = null,
            modifier = Modifier.size(OrbinMetrics.ICON_DEFAULT.dp),
            colorFilter = ColorFilter.tint(tint),
        )
    }
}

private val ClearMark: ImageVector =
    ImageVector
        .Builder(
            name = "SearchClear",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(6f, 5f)
                lineTo(5f, 6f)
                lineTo(11f, 12f)
                lineTo(5f, 18f)
                lineTo(6f, 19f)
                lineTo(12f, 13f)
                lineTo(18f, 19f)
                lineTo(19f, 18f)
                lineTo(13f, 12f)
                lineTo(19f, 6f)
                lineTo(18f, 5f)
                lineTo(12f, 11f)
                close()
            }
        }.build()
