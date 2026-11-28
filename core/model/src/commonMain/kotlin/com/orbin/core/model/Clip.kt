package com.orbin.core.model

/**
 * A link the reader set aside. [url] identifies it, so a link is clipped at most once. [source] is
 * a short human label for where it came from (for example `/g/ 42`), or empty when unknown.
 */
data class Clip(
    val url: String,
    val title: String,
    val source: String = "",
    val createdAtMillis: Long,
)
