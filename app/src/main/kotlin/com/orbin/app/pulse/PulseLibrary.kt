package com.orbin.app.pulse

import com.orbin.core.model.Bookmark
import com.orbin.core.model.Clip
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.SavedThreadSummary
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.stream.StreamIds
import com.orbin.core.model.stream.StreamText
import com.orbin.uipulse.PulseLineUi

/**
 * The lenses that list what the reader keeps: watched threads, saved threads, history and clips.
 * Each is a plain list of the same stream lines the feed uses, so filtering and the controls work
 * the same everywhere. An item that cannot be addressed has no line.
 */
private fun threadLine(
    key: ThreadKey,
    title: String,
    age: String,
    trailing: String = "",
    unread: Boolean = false,
): PulseLineUi? {
    val id = threadId(key) ?: return null
    return PulseLineUi(
        id = id,
        age = age,
        title = StreamText.headline(title, null, key.thread.value, HEADLINE_MAX),
        sub = "/${key.board.value}/",
        trailing = trailing,
        unread = unread,
    )
}

/** Watched threads, those with new replies first, then the ones watched longest ago last. */
internal fun watchedLines(
    bookmarks: List<Bookmark>,
    nowMillis: Long,
): List<PulseLineUi> =
    bookmarks
        .filter { it.isWatched }
        .sortedWith(compareByDescending<Bookmark> { it.hasUnread }.thenByDescending { it.createdAtMillis })
        .mapNotNull { bookmark ->
            threadLine(
                key = bookmark.key,
                title = bookmark.title,
                age = StreamText.age(nowMillis, bookmark.createdAtMillis),
                trailing = if (bookmark.hasUnread) "+${bookmark.unreadCount}" else "",
                unread = bookmark.hasUnread,
            )
        }.distinctBy { it.id }

internal fun savedLines(
    saved: List<SavedThreadSummary>,
    nowMillis: Long,
): List<PulseLineUi> =
    saved
        .mapNotNull { item ->
            threadLine(
                key = item.key,
                title = item.title,
                age = StreamText.age(nowMillis, item.savedAtMillis),
                trailing = item.postCount.toString(),
            )
        }.distinctBy { it.id }

internal fun historyLines(
    history: List<HistoryEntry>,
    nowMillis: Long,
): List<PulseLineUi> =
    history
        .sortedByDescending { it.lastVisitedMillis }
        .mapNotNull { entry ->
            threadLine(
                key = entry.key,
                title = entry.title,
                age = StreamText.age(nowMillis, entry.lastVisitedMillis),
            )
        }.distinctBy { it.id }

/** Clips, newest first. The link is shown as text on the line; tapping the line copies it. */
internal fun clipLines(
    clips: List<Clip>,
    nowMillis: Long,
): List<PulseLineUi> =
    clips
        .sortedByDescending { it.createdAtMillis }
        .mapNotNull { clip ->
            val id = StreamIds.clip(clip.url) ?: return@mapNotNull null
            PulseLineUi(
                id = id,
                age = StreamText.age(nowMillis, clip.createdAtMillis),
                title = StreamText.clip(clip.title.ifBlank { clip.url }, HEADLINE_MAX),
                sub = clip.url,
                trailing = clip.source,
            )
        }.distinctBy { it.id }
