package com.orbin.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.ui_back
import com.orbin.ui.resources.ui_more
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/**
 * One icon action in a top bar or its overflow menu. [label] is required.
 * A [secondary] action is muted. Every other icon is color.text. Violet is not used here.
 */
data class BarAction(
    val icon: ImageVector,
    val label: String,
    val secondary: Boolean = false,
    val tag: String? = null,
    val onClick: () -> Unit,
)

object ChromeTags {
    const val TOP_BAR = "orbin-top-bar"
    const val TITLE = "orbin-top-title"
    const val BOTTOM_NAV = "orbin-bottom-nav"
    const val TABS = "orbin-tabs"
    const val TAB_ROW = "orbin-tab-row"
    const val SHEET = "orbin-sheet"
    const val SHEET_CLOSE = "orbin-sheet-close"
    const val SHEET_CHECK = "orbin-sheet-check"
    const val TAB_HAIRLINE = "orbin-tab-hairline"
    const val NAV_BAR = "orbin-nav-bar"
    const val NAV_HAIRLINE = "orbin-nav-hairline"
    const val NAV_PILL = "orbin-nav-pill"

    fun tab(id: String) = "orbin-tab-$id"

    fun tabLabel(id: String) = "orbin-tab-label-$id"

    fun tabUnderline(id: String) = "orbin-tab-underline-$id"

    fun tabVisual(id: String) = "orbin-tab-visual-$id"

    fun navItem(tab: String) = "orbin-nav-item-$tab"

    fun navLabel(tab: String) = "orbin-nav-label-$tab"

    fun sheetRow(label: String) = "orbin-sheet-row-$label"
}

/**
 * 48 dp bar under the status inset. The title is one line and ellipsizes.
 * At most two trailing icon buttons, then an optional overflow menu. No text buttons.
 */
@Composable
fun OrbinTopBar(
    title: String,
    modifier: Modifier = Modifier,
    back: BarAction? = null,
    actions: List<BarAction> = emptyList(),
    overflow: List<BarAction> = emptyList(),
    overflowTag: String? = null,
    insets: WindowInsets = WindowInsets.statusBars,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    var menu by remember { mutableStateOf(false) }
    val more = stringResource(Res.string.ui_more)
    Column(modifier.fillMaxWidth().background(scheme.ground).testTag(ChromeTags.TOP_BAR)) {
        Spacer(Modifier.windowInsetsTopHeight(insets))
        Row(
            Modifier.fillMaxWidth().heightIn(min = OrbinMetrics.TOP_BAR.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (back != null) {
                OrbinIconButton(
                    icon = back.icon,
                    label = back.label,
                    onClick = back.onClick,
                    tint = iconTint(back.secondary),
                    modifier = Modifier.tagged(back.tag),
                )
            } else {
                Spacer(Modifier.width(OrbinMetrics.SCREEN.dp))
            }
            BasicText(
                text = title,
                modifier = Modifier.weight(1f).testTag(ChromeTags.TITLE),
                style = roles.header.copy(color = scheme.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                softWrap = false,
            )
            actions.take(TRAILING_LIMIT).forEach { action ->
                OrbinIconButton(
                    icon = action.icon,
                    label = action.label,
                    onClick = action.onClick,
                    tint = iconTint(action.secondary),
                    modifier = Modifier.tagged(action.tag),
                )
            }
            if (overflow.isNotEmpty()) {
                Box {
                    OrbinIconButton(
                        icon = OrbinIcons.Overflow,
                        label = more,
                        onClick = { menu = true },
                        tint = scheme.text,
                        modifier = Modifier.tagged(overflowTag),
                    )
                    if (menu) {
                        Popup(alignment = Alignment.TopEnd, onDismissRequest = { menu = false }) {
                            Column(
                                Modifier
                                    .clip(RoundedCornerShape(OrbinMetrics.SHEET_RADIUS.dp))
                                    .background(scheme.raised),
                            ) {
                                overflow.forEach { item ->
                                    BasicText(
                                        text = item.label,
                                        modifier =
                                            Modifier
                                                .tagged(item.tag)
                                                .clickable {
                                                    menu = false
                                                    item.onClick()
                                                }.padding(OrbinMetrics.SCREEN.dp),
                                        style = roles.label.copy(color = scheme.text),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Default back action. Callers pass their own [onClick]; the label stays "Back". */
@Composable
fun backAction(onClick: () -> Unit): BarAction =
    BarAction(OrbinIcons.Back, stringResource(Res.string.ui_back), onClick = onClick)

private fun Modifier.tagged(tag: String?): Modifier = if (tag == null) this else testTag(tag)

@Composable
private fun iconTint(secondary: Boolean) = if (secondary) LocalScheme.current.muted else LocalScheme.current.text

private const val TRAILING_LIMIT = 2
