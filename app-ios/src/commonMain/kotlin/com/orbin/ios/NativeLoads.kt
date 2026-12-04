package com.orbin.ios

import com.orbin.core.model.Bookmark
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.ThreadKey
import com.orbin.provider.api.ProviderMetadata

/** A site the native reader could not load, and why, for the message it shows instead of nothing. */
data class NativeSiteFailure(
    val site: String,
    val detail: String,
    val network: Boolean,
)

/**
 * What the native views say when sites failed, or null when none did. When nothing loaded the
 * message leads; when some sites did, it is a short note. A network failure also says what most
 * often causes it on iOS: Orbin requires encrypted DNS, so a network or VPN that blocks the chosen
 * resolver stops every request.
 */
fun nativeLoadFailureMessage(
    failures: List<NativeSiteFailure>,
    anyRows: Boolean,
): String? {
    if (failures.isEmpty()) return null
    val sites = failures.map { it.site }.distinct().joinToString(", ")
    if (anyRows) return "Couldn't load $sites."
    val hint =
        if (failures.any { it.network }) {
            " Orbin only connects over encrypted DNS. If this network or a VPN blocks it, pick another " +
                "encrypted DNS provider in Settings, or switch networks."
        } else {
            ""
        }
    return "Couldn't load $sites.$hint (${failures.first().detail})"
}

/** The Saved hub's sections. */
enum class NativeLibraryKind { WATCHED, SAVED, DOWNLOADS, HISTORY }

/**
 * A Saved hub section from what the reader keeps on the device, not from whatever the feed loaded:
 * watched or saved threads from bookmarks, saved media downloads, or reading history, most recent first.
 */
fun nativeLibraryRecords(
    section: NativeLibraryKind,
    bookmarks: List<Bookmark>,
    history: List<HistoryEntry>,
    sites: Map<String, ProviderMetadata>,
    nowMillis: Long,
    downloads: List<com.orbin.core.model.MediaLibraryRecord> = emptyList(),
): List<NativeFeedRecord> {
    val byKey = bookmarks.associateBy { it.key }

    fun record(
        key: ThreadKey,
        title: String,
        thumbnail: String?,
        at: Long,
    ): NativeFeedRecord {
        val bookmark = byKey[key]
        val meta = sites[key.provider.value]
        return NativeFeedRecord(
            id = nativeThreadId(key),
            providerId = key.provider.value,
            boardCode = key.board.value,
            threadId = key.thread.value,
            siteLabel = meta?.displayName ?: key.provider.value,
            title = title,
            excerpt = "",
            timeLabel = nativeRelativeTime(at, nowMillis),
            replyCount = bookmark?.latestReplyCount ?: 0,
            fileCount = 0,
            isWatched = bookmark?.isWatched == true,
            isSaved = bookmark != null,
            isUnread = bookmark?.hasUnread == true,
            thumbnailUrl = thumbnail,
            webUrl = meta?.let { nativeThreadWebUrl(it, key) },
        )
    }
    return when (section) {
        NativeLibraryKind.WATCHED ->
            bookmarks
                .filter { it.isWatched }
                .sortedByDescending { it.createdAtMillis }
                .map { record(it.key, it.title, it.thumbnailUrl, it.createdAtMillis) }
        NativeLibraryKind.SAVED ->
            bookmarks
                .sortedByDescending { it.createdAtMillis }
                .map { record(it.key, it.title, it.thumbnailUrl, it.createdAtMillis) }
        NativeLibraryKind.DOWNLOADS ->
            downloads
                .sortedByDescending { it.savedAtMillis }
                .map { item ->
                    val meta = sites[item.providerId]
                    val board = item.boardId.orEmpty()
                    val thread = item.threadId ?: 0L
                    NativeFeedRecord(
                        id = "download:${item.id}",
                        providerId = item.providerId,
                        boardCode = board,
                        threadId = thread,
                        siteLabel = meta?.displayName ?: item.providerId,
                        title = item.fileName,
                        excerpt = item.sourceUrl,
                        timeLabel = nativeRelativeTime(item.savedAtMillis, nowMillis),
                        replyCount = 0,
                        fileCount = 1,
                        isWatched = false,
                        isSaved = true,
                        isUnread = false,
                        thumbnailUrl = item.sourceUrl.takeIf { it.isNotBlank() },
                        webUrl = item.sourceUrl.takeIf { it.isNotBlank() },
                    )
                }
        NativeLibraryKind.HISTORY ->
            history
                .sortedByDescending { it.lastVisitedMillis }
                .map { record(it.key, it.title, it.thumbnailUrl, it.lastVisitedMillis) }
    }
}
