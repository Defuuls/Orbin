package com.orbin.ui.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.library_more
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/** One icon action on the library bar or in its menu. [label] is required. */
internal data class LibraryBarAction(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
)

/**
 * 48 dp hit target around a 24 dp icon. The icon is [tint], which defaults to muted text
 * rather than the accent.
 */
@Composable
internal fun LibraryIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
) {
    val scheme = LocalScheme.current
    Box(
        modifier
            .size(OrbinMetrics.ICON_BUTTON.dp)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(OrbinMetrics.ICON_DEFAULT.dp),
            colorFilter = ColorFilter.tint(tint ?: scheme.muted),
        )
    }
}

/**
 * Library's own top bar until the shared bar lands. Icons are muted. The menu is text in the
 * same composition so a screenshot can see it.
 */
@Composable
internal fun LibraryTopBar(
    title: String,
    back: LibraryBarAction?,
    actions: List<LibraryBarAction>,
    overflow: List<LibraryBarAction>,
    modifier: Modifier = Modifier,
    insets: WindowInsets = WindowInsets.statusBars,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    var menu by remember { mutableStateOf(false) }
    val more = stringResource(Res.string.library_more)
    Column(modifier.fillMaxWidth().background(scheme.ground)) {
        Spacer(Modifier.windowInsetsTopHeight(insets))
        Row(
            Modifier.fillMaxWidth().heightIn(min = OrbinMetrics.TOP_BAR.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (back != null) {
                LibraryIconButton(icon = back.icon, label = back.label, onClick = back.onClick)
            } else {
                Spacer(Modifier.width(OrbinMetrics.SCREEN.dp))
            }
            BasicText(
                text = title,
                modifier = Modifier.weight(1f).testTag(LibraryTags.TITLE),
                style = roles.header.copy(color = scheme.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                softWrap = false,
            )
            actions.take(TRAILING_LIMIT).forEach { action ->
                LibraryIconButton(icon = action.icon, label = action.label, onClick = action.onClick)
            }
            if (overflow.isNotEmpty()) {
                LibraryIconButton(icon = LibraryIcons.Overflow, label = more, onClick = { menu = !menu })
            }
        }
        if (menu) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Column(
                    Modifier
                        .padding(end = OrbinMetrics.SCREEN.dp, bottom = OrbinMetrics.TIGHT.dp)
                        .clip(RoundedCornerShape(OrbinMetrics.SHEET_RADIUS.dp))
                        .background(scheme.raised)
                        .testTag(LibraryTags.MENU),
                ) {
                    overflow.forEach { item ->
                        Box(
                            Modifier
                                .heightIn(min = OrbinMetrics.ICON_BUTTON.dp)
                                .clickable {
                                    menu = false
                                    item.onClick()
                                }.padding(horizontal = OrbinMetrics.SCREEN.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            BasicText(
                                text = item.label,
                                style = roles.label.copy(color = scheme.text),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val TRAILING_LIMIT = 2
