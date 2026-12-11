package com.orbin.platform

/** A photo, a video the system Photos library can hold, or anything that stays in app Downloads. */
enum class LibraryMediaKind {
    Photo,
    Video,
    Other,
}

/** Whether [url] is an https address with a host. Anything else is refused before a byte is copied. */
enum class LibrarySource {
    Accepted,
    Refused,
}

/**
 * Still images and the containers Photos can import without a conversion step.
 * WebM stays [LibraryMediaKind.Other]: this module does not transcode video.
 */
fun libraryMediaKind(fileName: String): LibraryMediaKind =
    when (fileName.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg", "png", "gif", "heic", "webp" -> LibraryMediaKind.Photo
        "mp4", "m4v", "mov" -> LibraryMediaKind.Video
        else -> LibraryMediaKind.Other
    }

/** https only, with a host, and with no user-info. Fetching the bytes stays with the caller. */
fun librarySource(url: String): LibrarySource {
    val trimmed = url.trim()
    val scheme = trimmed.substringBefore("://", missingDelimiterValue = "")
    if (!scheme.equals(HTTPS, ignoreCase = true)) return LibrarySource.Refused
    val rest = trimmed.substringAfter("://", "")
    val host = rest.substringBefore('/').substringBefore('?').substringBefore('#')
    val refused = host.isBlank() || host.contains(' ') || host.contains('@') || host.endsWith(':')
    return if (refused) LibrarySource.Refused else LibrarySource.Accepted
}

/**
 * A single path segment. Separators, controls and `..` are removed so the copy cannot leave the
 * downloads directory the caller picked.
 */
internal fun libraryFileName(raw: String): String {
    val base = raw.substringAfterLast('/').substringAfterLast('\\')
    val cleaned =
        base
            .filterNot { it.isISOControl() || it in UNSAFE_NAME_CHARS }
            .replace("..", "_")
            .trim(' ', '.')
            .takeLast(MAX_LIBRARY_NAME)
    return cleaned.ifBlank { FALLBACK_NAME }
}

/** [fileName] when it is free, otherwise `name (2).ext` and onward. */
internal fun libraryCopyName(
    fileName: String,
    taken: Set<String>,
): String {
    if (fileName !in taken) return fileName
    val dot = fileName.lastIndexOf('.')
    val stem = if (dot > 0) fileName.substring(0, dot) else fileName
    val ext = if (dot > 0) fileName.substring(dot) else ""
    for (copy in FIRST_COPY until FIRST_COPY + COPY_SPAN) {
        val candidate = "$stem ($copy)$ext"
        if (candidate !in taken) return candidate
    }
    return "$stem ($COPY_SPAN)$ext"
}

/** Photos or Gallery is refused until [consent] is granted, and never for a file Photos cannot hold. */
internal fun blockedPhotosExport(
    kind: LibraryMediaKind,
    consent: PhotosConsent,
): StoreExport? =
    when {
        kind == LibraryMediaKind.Other -> StoreExport.Denied
        !consent.granted -> StoreExport.Denied
        else -> null
    }

private const val HTTPS = "https"
private const val FALLBACK_NAME = "download"
private const val MAX_LIBRARY_NAME = 200
private const val FIRST_COPY = 2
private const val COPY_SPAN = 50
private const val UNSAFE_NAME_CHARS = "/\\:*?\"<>|"
