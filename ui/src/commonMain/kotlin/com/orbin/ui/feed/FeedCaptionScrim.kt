package com.orbin.ui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics

/**
 * Feed stand-in for the shared caption scrim. A 24 dp fade sits above a solid band that wraps
 * the caption. Replace this with CaptionScrim when that component ships in the chrome follow-up.
 */
@Composable
internal fun FeedCaptionScrim(
    caption: String,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(OrbinMetrics.SECTION.dp)
                .background(Brush.verticalGradient(listOf(scheme.scrimClear, scheme.scrim))),
        )
        BasicText(
            text = caption,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(scheme.scrim)
                    .padding(OrbinMetrics.INSET.dp),
            style = LocalTextRoles.current.meta.copy(color = scheme.onMedia),
        )
    }
}
