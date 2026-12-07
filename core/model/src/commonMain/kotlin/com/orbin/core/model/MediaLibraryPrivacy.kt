package com.orbin.core.model

/** Board metadata must belong to the record's qualified provider/board at the call site. */
fun MediaLibraryRecord.isVisibleInLibrary(board: Board?): Boolean {
    val known = board?.takeIf { it.id.value == boardId }
    return !PermanentContentFilter.matchesAny(listOf(providerId, boardId, fileName)) &&
        known?.isPermanentlyFiltered() != true
}

fun MediaLibraryRecord.isCoveredInLibrary(
    settings: AppSettings,
    board: Board?,
): Boolean =
    settings.coverNsfwMedia &&
        (board?.takeIf { it.id.value == boardId }?.isNsfw != false) ||
        settings.coverViolentMedia &&
        (isSpoiler || ViolentMediaCover.matches(fileName))
