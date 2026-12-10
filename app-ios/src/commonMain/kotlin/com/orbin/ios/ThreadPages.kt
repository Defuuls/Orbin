package com.orbin.ios

import com.orbin.core.model.Thread
import com.orbin.domain.repository.ThreadArchive
import com.orbin.domain.repository.ThreadArchiveRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Saving a whole thread as a page on iOS: the shared archive (index.html, style.css and every file)
 * is written to Orbin's folder in the Files app, then offered to the share sheet ([onSaved]) so it
 * can go straight to AirDrop, another folder or another app.
 */
class ThreadPages(
    private val archive: ThreadArchiveRepository,
    private val folder: String,
    private val threadUrl: (Thread) -> String? = { null },
    private val onSaved: (Thread, ThreadArchive) -> Unit = { thread, saved ->
        shareSavedPage(saved.path, threadUrl(thread), ::shareFile) { shareContent("", it) }
    },
) {
    private val _saving = MutableStateFlow(false)

    /** True while a page is being saved, so a second tap does nothing. */
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    /** Saves [thread]; the saved archive, or null if one was already saving or this one failed. */
    suspend fun save(thread: Thread): ThreadArchive? {
        if (!_saving.compareAndSet(expect = false, update = true)) return null
        return try {
            archive.archive(thread, folder).also { saved -> onSaved(thread, saved) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (
            // A full disk or a folder iOS took away: nothing is saved and the tap can be tried again.
            @Suppress("TooGenericExceptionCaught") _: Exception,
        ) {
            null
        } finally {
            _saving.value = false
        }
    }
}

/**
 * Offers the saved page file. When the sheet will not take the file, [url] is shared instead.
 * A missing address, or a local path, is not offered.
 */
internal fun shareSavedPage(
    path: String,
    url: String?,
    shareFile: (String) -> Boolean,
    shareLink: (String) -> Boolean,
) {
    if (shareFile(path)) return
    val link = url?.trim()?.takeIf { it.isThreadWebUrl() } ?: return
    shareLink(link)
}

private fun String.isThreadWebUrl(): Boolean {
    val local = isEmpty() || startsWith('/') || startsWith("file:", ignoreCase = true)
    if (local || any { it.isWhitespace() }) return false
    val scheme = substringBefore(':', missingDelimiterValue = "")
    val http = scheme.equals("http", ignoreCase = true) || scheme.equals("https", ignoreCase = true)
    if (!http || scheme.length == length) return false
    val authority =
        substring(scheme.length)
            .removePrefix("://")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
    val hostOk = authority.isNotEmpty() && '@' !in authority && !authority.startsWith("/")
    return startsWith("$scheme://") && hostOk
}
