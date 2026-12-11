package com.orbin.ui.chrome

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbin.presentation.nav.RootTab
import com.orbin.ui.keyboard.keyboardFocusRing
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.boards_favorites
import com.orbin.ui.resources.ui_nav_boards
import com.orbin.ui.resources.ui_nav_home
import com.orbin.ui.resources.ui_nav_library
import com.orbin.ui.resources.ui_nav_settings
import com.orbin.ui.text.isolateEmbeds
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/**
 * Flat color.ground column for the rail and the labeled sidebar.
 * A hairline runs the full height of the end edge. The rounded translucent rail is not used here.
 * Widths exclude the start safe inset. The column pads that inset, the status bar, and the navigation bar.
 */
@Composable
fun OrbinSideColumn(
    chrome: WindowChrome,
    selected: RootTab,
    onSelect: (RootTab) -> Unit,
    modifier: Modifier = Modifier,
    favorites: List<SideFavorite> = emptyList(),
    selectedFavorite: String? = null,
    onSelectFavorite: (SideFavorite) -> Unit = {},
) {
    val scheme = LocalScheme.current
    val labeled = chrome != WindowChrome.Rail
    val direction = LocalLayoutDirection.current
    val start =
        WindowInsets.safeDrawing
            .only(WindowInsetsSides.Start)
            .asPaddingValues()
            .calculateStartPadding(direction)
    Box(
        modifier
            .width(chrome.columnWidth() + start)
            .fillMaxHeight()
            .background(scheme.ground)
            .testTag(ChromeTags.SIDE_COLUMN)
            .selectableGroup(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState()),
        ) {
            RootTab.entries.forEach { tab ->
                DestinationRow(
                    tab = tab,
                    label = tab.navLabel(),
                    labeled = labeled,
                    selected = selectedFavorite == null && tab == selected,
                    onClick = { onSelect(tab) },
                )
            }
            if (labeled && favorites.isNotEmpty()) {
                FavoritesHeading()
                favorites.forEach { favorite ->
                    FavoriteRow(
                        favorite = favorite,
                        selected = favorite.key == selectedFavorite,
                        onClick = { onSelectFavorite(favorite) },
                    )
                }
            }
        }
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .testTag(ChromeTags.SIDE_HAIRLINE)
                .width(OrbinMetrics.DIVIDER.dp)
                .fillMaxHeight()
                .background(scheme.hairline),
        )
    }
}

@Composable
private fun DestinationRow(
    tab: RootTab,
    label: String,
    labeled: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    SideRow(
        id = tab.name,
        label = label,
        labeled = labeled,
        selected = selected,
        icon = tab.navIcon(),
        tooltip = !labeled,
        onClick = onClick,
    )
}

@Composable
private fun FavoriteRow(
    favorite: SideFavorite,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = LocalScheme.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.ROW_GENERIC_MIN.dp)
            .touchTarget()
            .hoverable(interaction)
            .hoverFill(hovered)
            .startSelectionBar(selected, scheme.accent.mark)
            .keyboardFocusRing(selected, inside = true)
            .testTag(ChromeTags.sideItem(favorite.key))
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ).padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp),
    ) {
        CodeTile(favorite.code)
        BasicText(
            text = favorite.title.isolateEmbeds(),
            modifier = Modifier.weight(1f),
            style = LocalTextRoles.current.title.copy(color = if (selected) scheme.text else scheme.muted),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SideRow(
    id: String,
    label: String,
    labeled: Boolean,
    selected: Boolean,
    icon: ImageVector,
    tooltip: Boolean,
    onClick: () -> Unit,
) {
    val scheme = LocalScheme.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val spoken = if (labeled) Modifier else Modifier.semantics { contentDescription = label }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.ROW_GENERIC_MIN.dp)
            .touchTarget()
            .hoverable(interaction)
            .hoverFill(hovered)
            .startSelectionBar(selected, scheme.accent.mark)
            .keyboardFocusRing(selected, inside = true)
            .testTag(ChromeTags.sideItem(id))
            .then(spoken)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            ).padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (labeled) Arrangement.spacedBy(OrbinMetrics.INSET.dp) else Arrangement.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(OrbinMetrics.ICON_DEFAULT.dp),
            colorFilter = ColorFilter.tint(if (selected) scheme.accentText else scheme.muted),
        )
        if (labeled) {
            BasicText(
                text = label,
                modifier = Modifier.weight(1f),
                style = LocalTextRoles.current.label.copy(color = if (selected) scheme.text else scheme.muted),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (tooltip && hovered) IconTooltip(label)
    }
}

@Composable
private fun FavoritesHeading() {
    BasicText(
        text = stringResource(Res.string.boards_favorites).uppercase(),
        modifier =
            Modifier
                .testTag(ChromeTags.SIDE_FAVORITES)
                .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp)
                .semantics { heading() },
        style =
            LocalTextRoles.current.label.copy(
                color = LocalScheme.current.muted,
                letterSpacing = OrbinMetrics.SECTION_TRACKING.sp,
            ),
    )
}

@Composable
private fun CodeTile(code: String) {
    val scheme = LocalScheme.current
    Box(
        Modifier
            .size(OrbinMetrics.LEADING_ICON.dp)
            .clip(RoundedCornerShape(OrbinMetrics.THUMB_RADIUS.dp))
            .background(scheme.placeholder),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = code.take(TILE_LETTERS),
            maxLines = 1,
            softWrap = false,
            style =
                TextStyle(
                    color = scheme.accentText,
                    fontSize = with(LocalDensity.current) { TILE_FONT.dp.toSp() },
                    textAlign = TextAlign.Center,
                ),
        )
    }
}

@Composable
private fun RootTab.navLabel(): String =
    when (this) {
        RootTab.Home -> stringResource(Res.string.ui_nav_home)
        RootTab.Boards -> stringResource(Res.string.ui_nav_boards)
        RootTab.Library -> stringResource(Res.string.ui_nav_library)
        RootTab.Settings -> stringResource(Res.string.ui_nav_settings)
    }

private fun RootTab.navIcon(): ImageVector =
    when (this) {
        RootTab.Home -> OrbinIcons.Home
        RootTab.Boards -> OrbinIcons.Boards
        RootTab.Library -> OrbinIcons.Library
        RootTab.Settings -> OrbinIcons.Settings
    }

private const val TILE_LETTERS = 3
private const val TILE_FONT = 10
