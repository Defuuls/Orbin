package com.orbin.core.model

/** Board metadata must belong to the record's qualified provider/board at the call site. */
fun MediaLibraryRecord.isVisibleInLibrary(board: Board?): Boolean {
    val known = board?.takeIf { it.id.value == boardId }
    return !PermanentContentFilter.matchesAny(listOf(providerId, boardId, fileName)) &&
        known?.isPermanentlyFiltered() != true
}

/** Only the poster's own spoiler covers a saved file; the app adds no covers of its own. */
fun MediaLibraryRecord.isCoveredInLibrary(): Boolean = isSpoiler
