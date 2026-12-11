package com.orbin.feature.board

import com.orbin.core.model.MediaAttachment

/** The address of the file on the card, or nothing when the card has no file. */
internal fun MediaAttachment?.shareFallbackUrl(): String = this?.sourceUrl.orEmpty()
