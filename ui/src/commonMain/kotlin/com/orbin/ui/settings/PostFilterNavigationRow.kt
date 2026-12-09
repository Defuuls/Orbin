package com.orbin.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics

internal const val POST_FILTER_OPEN = "post-filter-open"

@Composable
internal fun PostFilterNavigationRow(
    label: String,
    onOpen: () -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val focus = remember { FocusRequester() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.ROW_SETTINGS_MIN.dp)
            .testTag(POST_FILTER_OPEN)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                val enter = event.key == Key.Enter || event.key == Key.NumPadEnter
                if (enter && event.type == KeyEventType.KeyUp) {
                    onOpen()
                    true
                } else {
                    false
                }
            }.clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(label, modifier = Modifier.weight(1f), style = roles.label.copy(color = scheme.text))
        Image(
            imageVector = OrbinIcons.Back,
            contentDescription = null,
            modifier = Modifier.size(OrbinMetrics.ICON_SMALL.dp).graphicsLayer { scaleX = -1f },
            colorFilter = ColorFilter.tint(scheme.muted),
        )
    }
}
