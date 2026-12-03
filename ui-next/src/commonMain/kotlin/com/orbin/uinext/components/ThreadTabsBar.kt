package com.orbin.uinext.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.uinext.tokens.NextMaterials
import com.orbin.uinext.tokens.OrbinRadius
import com.orbin.uinext.tokens.OrbinType
import com.orbin.uinext.tokens.ReaderSpace

data class ThreadTabChip(
    val id: String,
    val label: String,
    val unreadCount: Int = 0,
)

/** Compact horizontal tab strip for switching between open threads in one tap. */
@Composable
fun ThreadTabsBar(
    tabs: List<ThreadTabChip>,
    activeId: String?,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tabs.isEmpty()) return
    val colors = reader
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(colors.appBar)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = ReaderSpace.gutter, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            val selected = tab.id == activeId
            val shape = RoundedCornerShape(OrbinRadius.pill)
            Row(
                modifier =
                    Modifier
                        .clip(shape)
                        .background(
                            if (selected) {
                                colors.accent.copy(alpha = NextMaterials.SELECTED_FILL_LIGHT)
                            } else {
                                colors.background
                            },
                        ).border(
                            width = 1.dp,
                            color = if (selected) colors.accent else colors.hairline,
                            shape = shape,
                        ).padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier =
                        Modifier
                            .clickable(role = Role.Tab, onClick = { onSelect(tab.id) })
                            .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = tab.label,
                        style = OrbinType.postDetails.withReaderFont(),
                        color = if (selected) colors.accent else colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (tab.unreadCount > 0) {
                        Text(
                            text = tab.unreadCount.toString(),
                            style = OrbinType.postDetails.withReaderFont(),
                            color = colors.accent,
                        )
                    }
                }
                androidx.compose.foundation.layout.Box(
                    modifier =
                        Modifier
                            .size(48.dp)
                            .clickable(role = Role.Button, onClick = { onClose(tab.id) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = ReaderIcons.Close,
                        contentDescription = "Close ${tab.label}",
                        tint = colors.inkMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
