package com.orbin.feature.gallery

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.uinext.components.ReaderMediaSpeedOptions
import com.orbin.uinext.components.reader
import com.orbin.uinext.tokens.ReaderSize

/** The viewer's Neko-style overflow menu retains Orbin's real file actions. */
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
    onFileInfo: ((MediaAttachment) -> Unit)? = null,
    onImageSearch: ((MediaAttachment) -> Unit)? = null,
    autoAdvance: Boolean = false,
    onAutoAdvanceChange: ((Boolean) -> Unit)? = null,
    onShowMediaFilter: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val actions =
        listOf<Pair<String, () -> Unit>>(
            stringResource(R.string.gallery_open_in_browser) to
                { uriHandler.openUri(attachment.sourceUrl) },
            stringResource(R.string.gallery_share) to
                {
                    if (onShare != null) onShare(attachment) else context.shareLink(attachment.sourceUrl)
                },
            stringResource(R.string.gallery_copy_link) to { context.copyLink(attachment.sourceUrl) },
            stringResource(R.string.gallery_download) to { onSave(attachment) },
        ) +
            if (attachment.type == MediaType.IMAGE && onCopyImage != null) {
                listOf(stringResource(R.string.gallery_copy_image) to { onCopyImage(attachment) })
            } else {
                emptyList()
            }
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopEnd) {
        Box(Modifier.padding(top = ReaderSize.appBar, end = 4.dp)) {
            DropdownMenu(
                expanded = true,
                onDismissRequest = onDismiss,
                shape = RoundedCornerShape(22.dp),
                containerColor = reader.surfaceVariant,
                shadowElevation = 8.dp,
            ) {
                onShowMediaFilter?.let { showFilter ->
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.gallery_media_filter), color = reader.ink) },
                        onClick = {
                            onDismiss()
                            showFilter()
                        },
                    )
                }
                onFileInfo?.let { showInfo ->
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.gallery_file_information), color = reader.ink) },
                        onClick = {
                            onDismiss()
                            showInfo(attachment)
                        },
                    )
                }
                onImageSearch?.let { search ->
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.gallery_image_search), color = reader.ink) },
                        onClick = {
                            onDismiss()
                            search(attachment)
                        },
                    )
                }
                onSaveRemaining?.let { downloadRest ->
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.gallery_download_rest), color = reader.ink) },
                        onClick = {
                            onDismiss()
                            downloadRest()
                        },
                    )
                }
                onAutoAdvanceChange?.let { change ->
                    DropdownMenuItem(
                        text = {
                            val label =
                                when {
                                    autoAdvance -> R.string.gallery_auto_advance_off
                                    else -> R.string.gallery_auto_advance_on
                                }
                            Text(stringResource(label))
                        },
                        onClick = {
                            onDismiss()
                            change(!autoAdvance)
                        },
                    )
                }
                if (playbackSpeed != null && onPlaybackSpeedChange != null) {
                    ReaderMediaSpeedOptions(playbackSpeed) { speed ->
                        onDismiss()
                        onPlaybackSpeedChange(speed)
                    }
                }
                actions.forEach { (label, action) ->
                    DropdownMenuItem(
                        text = { Text(label, color = reader.ink) },
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        onClick = {
                            onDismiss()
                            action()
                        },
                    )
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
