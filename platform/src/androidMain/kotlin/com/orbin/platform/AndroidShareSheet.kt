package com.orbin.platform

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PersistableBundle
import androidx.core.content.FileProvider
import java.io.File

/**
 * Android's share sheet. Works from the application context: the chooser starts in a new task.
 * Files must sit under a path the app's FileProvider (`<package>.fileprovider`) declares.
 */
class AndroidShareSheet(
    context: Context,
) : ShareSheet {
    private val context = context.applicationContext

    override fun shareText(
        text: String,
        url: String?,
    ): Boolean {
        if (text.isBlank() && normalizedShareLink(url) == null) return false
        return context.openChooser(textSendIntent(text, url))
    }

    override fun shareFile(file: SharedFile): Boolean {
        val uri =
            try {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(file.path))
            } catch (
                @Suppress("SwallowedException") _: IllegalArgumentException,
            ) {
                return false
            }
        return context.openChooser(fileSendIntent(uri, file.mimeType, file.label))
    }
}

/** Android's clipboard. Copied text is marked sensitive, so the system does not show it in previews. */
class AndroidClipboard(
    context: Context,
) : Clipboard {
    private val context = context.applicationContext

    override fun copyText(text: String) {
        if (text.isBlank()) return
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(sensitiveTextClip(text))
    }
}

/** The send intent for a staged file: the receiving app gets read access to that one file only. */
internal fun fileSendIntent(
    uri: Uri,
    mimeType: String?,
    label: String,
): Intent =
    Intent(Intent.ACTION_SEND).apply {
        type = mimeType?.takeIf { it.isNotBlank() } ?: "*/*"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(label, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

/**
 * The send intent for text, with the link on its own line after it, as plain text.
 * Blank text is left out. The link is trimmed, and only an http or https link with a host is kept.
 */
internal fun textSendIntent(
    text: String,
    url: String?,
): Intent =
    Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        val parts = listOfNotNull(text.takeIf { it.isNotBlank() }, normalizedShareLink(url))
        putExtra(Intent.EXTRA_TEXT, parts.joinToString("\n"))
    }

/** Opens the system share sheet; false when no activity can show it. */
internal fun Context.openChooser(send: Intent): Boolean =
    try {
        startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

/** Plain text marked sensitive. The flag is read from Android 13; earlier versions ignore it. */
internal fun sensitiveTextClip(text: String): ClipData =
    ClipData.newPlainText(CLIP_LABEL, text).apply {
        description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    }

internal const val CLIP_LABEL = "Orbin"
