package com.orbin.uisync.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.core.designsystem.theme.OrbinDesignTokens

/**
 * Flat top bar for the full-screen media viewer using [OrbinDesignTokens]:
 * solid dark navy/black backdrop, top-left close (X) button, two-line file/position header,
 * and trailing icon actions.
 */
@Composable
fun SyncMediaTopBar(
    filename: String,
    position: String,
    closeLabel: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(Color(OrbinDesignTokens.Dark.background))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = closeLabel,
                    tint = Color(OrbinDesignTokens.Dark.text),
                )
            }
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = filename,
                    color = Color(OrbinDesignTokens.Dark.text),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (position.isNotEmpty()) {
                    Text(
                        text = position,
                        color = Color(OrbinDesignTokens.Dark.textSecondary),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
        HorizontalDivider(
            thickness = OrbinDesignTokens.HAIRLINE.dp,
            color = Color(OrbinDesignTokens.Dark.divider),
        )
    }
}

/** Trailing icon action in [SyncMediaTopBar]. */
@Composable
fun SyncMediaAction(
    imageVector: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
    ) {
        Icon(
            imageVector = imageVector,
            contentDescription = label,
            tint =
                if (enabled) {
                    Color(OrbinDesignTokens.Dark.text)
                } else {
                    Color(OrbinDesignTokens.Dark.disabled)
                },
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * Flat vertical right rail for the full-screen media viewer using [OrbinDesignTokens].
 * No gradients, shadows, or translucency.
 */
@Composable
fun SyncMediaRightRail(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(OrbinDesignTokens.CARD_CORNER.dp)
    Column(
        modifier =
            modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                .padding(end = 12.dp)
                .clip(shape)
                .background(Color(OrbinDesignTokens.Dark.card))
                .border(BorderStroke(OrbinDesignTokens.HAIRLINE.dp, Color(OrbinDesignTokens.Dark.divider)), shape)
                .padding(vertical = 4.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

/**
 * Action button inside [SyncMediaRightRail].
 * Selected state uses [OrbinDesignTokens] accentFill/onAccent for the active theme.
 */
@Composable
fun SyncMediaRailAction(
    imageVector: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    badgeText: String? = null,
    darkTheme: Boolean = isSystemInDarkTheme(),
) {
    val palette = OrbinDesignTokens.colors(dark = darkTheme)
    val containerColor =
        if (selected) {
            Color(palette.accentFill)
        } else {
            Color(OrbinDesignTokens.Dark.card)
        }
    val contentColor =
        when {
            !enabled -> Color(OrbinDesignTokens.Dark.disabled)
            selected -> Color(palette.onAccent)
            else -> Color(OrbinDesignTokens.Dark.text)
        }
    val shape = RoundedCornerShape(OrbinDesignTokens.CONTROL_CORNER.dp)
    Box(
        modifier =
            modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .clip(shape)
                .background(containerColor)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 6.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(
                imageVector = imageVector,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(22.dp),
            )
            if (!badgeText.isNullOrEmpty()) {
                Text(
                    text = badgeText,
                    color = contentColor,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Flat bottom action bar for still images and GIFs in the full-screen viewer.
 */
@Composable
fun SyncMediaBottomActions(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(Color(OrbinDesignTokens.Dark.background))
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
            ),
    ) {
        HorizontalDivider(
            thickness = OrbinDesignTokens.HAIRLINE.dp,
            color = Color(OrbinDesignTokens.Dark.divider),
        )
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}
