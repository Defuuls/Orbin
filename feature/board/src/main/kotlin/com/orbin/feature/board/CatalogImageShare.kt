package com.orbin.feature.board

import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType

/**
 * The file the catalog card draws. A later picture is used when the first file is not one, so a
 * shared card falls back to that picture's address rather than the first file's.
 */
internal fun List<MediaAttachment>.shownOnCard(): MediaAttachment? =
    firstOrNull { it.type == MediaType.IMAGE || it.type == MediaType.ANIMATED_IMAGE } ?: firstOrNull()

/** The address of the file on the card, or nothing when the card has no file. */
internal fun MediaAttachment?.shareFallbackUrl(): String = this?.sourceUrl.orEmpty()
