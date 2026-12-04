package com.orbin.feature.gallery

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.orbin.core.designsystem.theme.OrbinDesignTokens
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.uinext.tokens.OrbinType

private val SPEED_OPTIONS = listOf(0.5f, 1f, 1.25f, 1.5f, 2f)

/** Flat overflow bottom sheet (`⋯`) retaining Orbin's real file and playback actions. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun MediaActionsMenu(
    attachment: MediaAttachment,
    onSave: (MediaAttachment) -> Unit,
    onDismiss: () -> Unit,
    onCopyImage: ((MediaAttachment) -> Unit)? = null,
    /** Shares the file itself; when absent, Share falls back to sharing the link. */
    onShare: ((MediaAttachment) -> Unit)? = null,
    onSaveRemaining: (() -> Unit)? = null,
    playbackSpeed: Float? = null,
    onPlaybackSpeedChange: ((Float) -> Unit)? = null,
    loopEnabled: Boolean? = null,
    onLoopChange: ((Boolean) -> Unit)? = null,
    onEnterPip: (() -> Unit)? = null,
    qualityLabel: String? = null,
    onQualityClick: (() -> Unit)? = null,
    onFileInfo: ((MediaAttachment) -> Unit)? = null,
    onImageSearch: ((MediaAttachment) -> Unit)? = null,
    autoAdvance: Boolean = false,
    onAutoAdvanceChange: ((Boolean) -> Unit)? = null,
    onShowMediaFilter: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val darkTheme = isSystemInDarkTheme()
    val accentPalette = OrbinDesignTokens.colors(dark = darkTheme)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val surface = Color(OrbinDesignTokens.Dark.raised)
    val card = Color(OrbinDesignTokens.Dark.card)
    val divider = Color(OrbinDesignTokens.Dark.divider)
    val ink = Color(OrbinDesignTokens.Dark.text)
    val inkSecondary = Color(OrbinDesignTokens.Dark.textSecondary)

    val actions =
        buildList {
            if (loopEnabled != null && onLoopChange != null) {
                add(
                    Triple(
                        stringResource(R.string.gallery_loop),
                        if (loopEnabled) "On" else "Off",
                    ) { onLoopChange(!loopEnabled) },
                )
            }
            if (onEnterPip != null && (attachment.type == MediaType.VIDEO || attachment.type == MediaType.AUDIO)) {
                add(Triple(stringResource(R.string.gallery_pip), null, onEnterPip))
            }
            val width = attachment.width
            val height = attachment.height
            val resolvedQuality =
                qualityLabel
                    ?: buildString {
                        append(attachment.extension.ifBlank { "Source" }.uppercase())
                        if (width != null && height != null) {
                            append(" · $width×$height")
                        }
                    }
            add(
                Triple(
                    stringResource(R.string.gallery_quality),
                    resolvedQuality,
                ) {
                    onQualityClick?.invoke() ?: onFileInfo?.invoke(attachment)
                },
            )
            add(
                Triple(
                    stringResource(R.string.gallery_copy_link),
                    null,
                ) { context.copyLink(attachment.sourceUrl) },
            )
            add(
                Triple(
                    stringResource(R.string.gallery_share),
                    null,
                ) {
                    if (onShare != null) onShare(attachment) else context.shareLink(attachment.sourceUrl)
                },
            )
            add(Triple(stringResource(R.string.gallery_download), null) { onSave(attachment) })
            if (attachment.type == MediaType.IMAGE && onCopyImage != null) {
                add(Triple(stringResource(R.string.gallery_copy_image), null) { onCopyImage(attachment) })
            }
            add(
                Triple(
                    stringResource(R.string.gallery_open_in_browser),
                    null,
                ) { uriHandler.openUri(attachment.sourceUrl) },
            )
            onShowMediaFilter?.let { showFilter ->
                add(Triple(stringResource(R.string.gallery_media_filter), null, showFilter))
            }
            onFileInfo?.let { showInfo ->
                add(Triple(stringResource(R.string.gallery_file_information), null) { showInfo(attachment) })
            }
            onImageSearch?.let { search ->
                add(Triple(stringResource(R.string.gallery_image_search), null) { search(attachment) })
            }
            onSaveRemaining?.let { downloadRest ->
                add(Triple(stringResource(R.string.gallery_download_rest), null, downloadRest))
            }
            onAutoAdvanceChange?.let { change ->
                val label =
                    if (autoAdvance) R.string.gallery_auto_advance_off else R.string.gallery_auto_advance_on
                add(Triple(stringResource(label), null) { change(!autoAdvance) })
            }
        }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = surface,
        contentColor = ink,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 8.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(OrbinDesignTokens.PILL_CORNER.dp))
                    .background(divider),
            )
        },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = attachment.originalFileName.ifBlank { attachment.id },
                style = OrbinType.labelMedium,
                color = inkSecondary,
                maxLines = 1,
            )
            if (playbackSpeed != null && onPlaybackSpeedChange != null) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(OrbinDesignTokens.CARD_CORNER.dp))
                            .background(card)
                            .border(
                                BorderStroke(OrbinDesignTokens.HAIRLINE.dp, divider),
                                RoundedCornerShape(OrbinDesignTokens.CARD_CORNER.dp),
                            ).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.gallery_speed),
                        style = OrbinType.labelMedium,
                        color = ink,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SPEED_OPTIONS.forEach { speed ->
                            val selected = playbackSpeed == speed
                            val chipShape = RoundedCornerShape(OrbinDesignTokens.CONTROL_CORNER.dp)
                            val label = if (speed == 1f) "1×" else "$speed×"
                            Box(
                                modifier =
                                    Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                                        .clip(chipShape)
                                        .background(if (selected) Color(accentPalette.accentFill) else surface)
                                        .border(
                                            BorderStroke(
                                                OrbinDesignTokens.HAIRLINE.dp,
                                                if (selected) Color(accentPalette.accentFill) else divider,
                                            ),
                                            chipShape,
                                        ).clickable(role = Role.Button) {
                                            onDismiss()
                                            onPlaybackSpeedChange(speed)
                                        }.padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) Color(accentPalette.onAccent) else ink,
                                    style = OrbinType.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(OrbinDesignTokens.CARD_CORNER.dp))
                        .background(card)
                        .border(
                            BorderStroke(OrbinDesignTokens.HAIRLINE.dp, divider),
                            RoundedCornerShape(OrbinDesignTokens.CARD_CORNER.dp),
                        ),
            ) {
                actions.forEachIndexed { index, (label, value, action) ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable(role = Role.Button) {
                                    onDismiss()
                                    action()
                                }.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = label,
                            color = ink,
                            style = OrbinType.body,
                        )
                        if (value != null) {
                            Text(
                                text = value,
                                color = inkSecondary,
                                style = OrbinType.labelMedium,
                            )
                        }
                    }
                    if (index < actions.lastIndex) {
                        HorizontalDivider(thickness = OrbinDesignTokens.HAIRLINE.dp, color = divider)
                    }
                }
            }
        }
    }
}

internal fun Context.shareLink(url: String) {
    val send =
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
    startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

internal fun Context.copyLink(url: String) {
    val clipboard = getSystemService(ClipboardManager::class.java) ?: return
    val clip = ClipData.newPlainText("Orbin link", url)
    clip.description.extras =
        android.os.PersistableBundle().apply {
            putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    clipboard.setPrimaryClip(clip)
}
