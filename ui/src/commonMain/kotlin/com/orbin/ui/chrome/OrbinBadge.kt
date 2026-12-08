package com.orbin.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics

/** Text on color.badge. Search, Boards, and media marks share this chip. */
@Composable
fun OrbinBadge(
    label: String,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    Box(
        modifier
            .clip(RoundedCornerShape(OrbinMetrics.BADGE_RADIUS.dp))
            .background(scheme.badge)
            .padding(horizontal = OrbinMetrics.TIGHT.dp, vertical = OrbinMetrics.EDGE.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = LocalTextRoles.current.caption.copy(color = scheme.onMedia),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
