@file:Suppress("MagicNumber")

package com.orbin.ui.feed

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Reply mark used until the shared icon set has a chat glyph.
 * The file count uses [com.orbin.ui.chrome.OrbinIcons.Image].
 */
internal val FeedReplyMark: ImageVector =
    ImageVector
        .Builder(
            name = "FeedReply",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(4f, 4f)
                lineTo(20f, 4f)
                lineTo(20f, 15f)
                lineTo(12f, 15f)
                lineTo(8f, 20f)
                lineTo(8f, 15f)
                lineTo(4f, 15f)
                close()
            }
        }.build()
