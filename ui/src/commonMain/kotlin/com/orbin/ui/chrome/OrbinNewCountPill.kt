package com.orbin.ui.chrome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.ui_new_count
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/**
 * "+N new" in color.live. Hidden at 0. The number, and the whole label, are left-to-right
 * isolates so a right-to-left layout still reads "+12 new". 13/16 at weight 700, 12 dp of
 * horizontal padding, and at least 32 dp tall. The label stays on one line.
 */
@Composable
fun OrbinNewCountPill(
    count: Int,
    modifier: Modifier = Modifier,
) {
    if (count == 0) return
    val scheme = LocalScheme.current
    val label = stringResource(Res.string.ui_new_count, "+$count".isolateLtr()).isolateLtr()
    Box(
        modifier
            .testTag(NewCountTags.PILL)
            .wrapContentWidth(unbounded = true)
            .heightIn(min = OrbinMetrics.CHIP.dp)
            .padding(horizontal = OrbinMetrics.INSET.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            modifier = Modifier.testTag(NewCountTags.LABEL),
            style =
                LocalTextRoles.current.label.copy(
                    color = scheme.live,
                    fontWeight = FontWeight.Bold,
                ),
            softWrap = false,
            maxLines = 1,
            overflow = TextOverflow.Visible,
        )
    }
}

object NewCountTags {
    const val PILL = "new-count-pill"
    const val LABEL = "new-count-label"
}
