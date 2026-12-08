package com.orbin.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.ui_back
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/** One icon action in the settings bar. [label] is required. */
internal data class SettingsBarAction(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: String,
    val onClick: () -> Unit,
)

internal object SettingsBarTags {
    const val TOP_BAR = "orbin-top-bar"
    const val TITLE = "orbin-top-title"
}

/**
 * 48 dp bar under the status inset. The title is one line and ellipsizes.
 * At most two trailing icon buttons. No text buttons.
 */
@Composable
internal fun SettingsTopBar(
    title: String,
    modifier: Modifier = Modifier,
    back: SettingsBarAction? = null,
    actions: List<SettingsBarAction> = emptyList(),
    insets: WindowInsets = WindowInsets.statusBars,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(modifier.fillMaxWidth().background(scheme.ground).testTag(SettingsBarTags.TOP_BAR)) {
        Spacer(Modifier.windowInsetsTopHeight(insets))
        Row(
            Modifier.fillMaxWidth().heightIn(min = OrbinMetrics.TOP_BAR.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (back != null) {
                SettingsIconButton(icon = back.icon, label = back.label, onClick = back.onClick)
            } else {
                Spacer(Modifier.width(OrbinMetrics.SCREEN.dp))
            }
            BasicText(
                text = title,
                modifier = Modifier.weight(1f).testTag(SettingsBarTags.TITLE),
                style = roles.header.copy(color = scheme.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                softWrap = false,
            )
            actions.take(TRAILING_LIMIT).forEach { action ->
                SettingsIconButton(icon = action.icon, label = action.label, onClick = action.onClick)
            }
        }
    }
}

/** Default back action. Callers pass their own [onClick]; the label stays "Back". */
@Composable
internal fun settingsBackAction(onClick: () -> Unit): SettingsBarAction =
    SettingsBarAction(SettingsIcons.Back, stringResource(Res.string.ui_back), onClick)

private const val TRAILING_LIMIT = 2
