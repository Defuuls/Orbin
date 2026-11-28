package com.orbin.app.pulse

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

/** Puts [text] on the clipboard as plain text. Does nothing when the system has no clipboard. */
internal fun Context.copyToClipboard(
    label: String,
    text: String,
) {
    val clipboard = getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}
