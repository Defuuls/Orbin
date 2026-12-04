package com.orbin.feature.board

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Pin
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.orbin.core.designsystem.theme.OrbinDesignTokens

/**
 * Orbin board about panel presenting metadata, rules, description,
 * and limits for a given board.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardAboutSheet(
    boardCode: String,
    title: String,
    description: String = "",
    category: String = "",
    isNsfw: Boolean = false,
    pageCount: Int? = null,
    bumpLimit: Int? = null,
    imageLimit: Int? = null,
    maxCommentChars: Int? = null,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        tonalElevation = OrbinDesignTokens.ELEVATION.dp,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape =
            RoundedCornerShape(
                topStart = OrbinDesignTokens.CARD_CORNER.dp,
                topEnd = OrbinDesignTokens.CARD_CORNER.dp,
            ),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(
                    shape = RoundedCornerShape(OrbinDesignTokens.CARD_CORNER.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    tonalElevation = OrbinDesignTokens.ELEVATION.dp,
                    shadowElevation = OrbinDesignTokens.ELEVATION.dp,
                    modifier = Modifier.size(44.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = boardCode.take(3).uppercase(),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "/$boardCode/ — $title",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    if (category.isNotEmpty()) {
                        Text(
                            text = category,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (isNsfw) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(OrbinDesignTokens.CONTROL_CORNER.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    tonalElevation = OrbinDesignTokens.ELEVATION.dp,
                    shadowElevation = OrbinDesignTokens.ELEVATION.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "NSFW / 18+ content allowed on this board",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }

            if (description.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Description",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(
                thickness = OrbinDesignTokens.HAIRLINE.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Spacer(Modifier.height(16.dp))

            Text(
                text = "Board limits & statistics",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            )
            Spacer(Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (bumpLimit != null) {
                    AboutStatRow(
                        icon = Icons.Outlined.Pin,
                        label = "Bump limit",
                        value = "$bumpLimit posts",
                    )
                }
                if (imageLimit != null) {
                    AboutStatRow(
                        icon = Icons.Outlined.Image,
                        label = "Image limit",
                        value = "$imageLimit images",
                    )
                }
                if (pageCount != null) {
                    AboutStatRow(
                        icon = Icons.Outlined.Description,
                        label = "Catalog pages",
                        value = "$pageCount pages",
                    )
                }
                if (maxCommentChars != null) {
                    AboutStatRow(
                        icon = Icons.Outlined.Info,
                        label = "Max comment length",
                        value = "$maxCommentChars characters",
                    )
                }
                if (category.isNotEmpty()) {
                    AboutStatRow(
                        icon = Icons.Outlined.Category,
                        label = "Category",
                        value = category,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AboutStatRow(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        )
    }
}
