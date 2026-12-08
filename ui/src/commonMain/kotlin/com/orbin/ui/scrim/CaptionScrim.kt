package com.orbin.ui.scrim

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics

/**
 * White [com.orbin.ui.theme.TextRoles.caption] on a solid band of black at 70%.
 * A 24 dp fade from clear to that black sits directly above the band.
 * The band grows with the text and does not clip it.
 */
@Composable
fun CaptionScrim(
    caption: String,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    Box(modifier.testTag(CaptionTags.SCRIM)) {
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(OrbinMetrics.SECTION.dp)
                    .background(Brush.verticalGradient(listOf(scheme.scrimClear, scheme.badge))),
            )
            BasicText(
                text = caption,
                modifier =
                    Modifier
                        .testTag(CaptionTags.BAND)
                        .fillMaxWidth()
                        .background(scheme.badge)
                        .padding(OrbinMetrics.INSET.dp),
                style = LocalTextRoles.current.caption.copy(color = Color.White),
                overflow = TextOverflow.Visible,
            )
        }
    }
}

object CaptionTags {
    const val SCRIM = "caption-scrim"
    const val BAND = "caption-scrim-band"
}
