package com.orbin.ios

/**
 * Offers the file at [path] to the share sheet: Save to Files, AirDrop, another app.
 * @return false when nothing can show the sheet.
 */
internal expect fun shareFile(path: String): Boolean

/**
 * Shares text content and an optional URL using the host platform's native share interface.
 * @return false when there is nothing to offer, or nothing can show the sheet.
 */
internal expect fun shareContent(
    text: String,
    url: String? = null,
): Boolean

/** A MIME type for [path], or null when the extension is not one Orbin shares. */
internal fun mimeTypeForSharedPath(path: String): String? =
    when (path.substringAfterLast('.', missingDelimiterValue = "").lowercase()) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "webm" -> "video/webm"
        "mp4" -> "video/mp4"
        "json" -> "application/json"
        "zip" -> "application/zip"
        "html", "htm" -> "text/html"
        "txt" -> "text/plain"
        else -> null
    }

/** Puts [text] on the system clipboard. */
internal expect fun copyToClipboard(text: String)
