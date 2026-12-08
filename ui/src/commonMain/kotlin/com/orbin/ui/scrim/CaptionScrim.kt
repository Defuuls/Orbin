package com.orbin.ui.scrim

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics

/**
 * Light caption text sits on a solid scrim. The fade above it is decoration.
 * The solid band is what the contrast check measures, over bright and dark media.
 */
@Composable
fun CaptionScrim(
    caption: String,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    Box(modifier) {
        Box(
            Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(listOf(scheme.scrimClear, scheme.scrim))),
        )
        BasicText(
            text = caption,
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .testTag(CaptionScrimTags.BAND)
                    .background(scheme.scrim)
                    .padding(OrbinMetrics.INSET.dp),
            style = LocalTextRoles.current.meta.copy(color = scheme.onMedia),
        )
    }
}

object CaptionScrimTags {
    const val BAND = "caption-scrim-band"
}
