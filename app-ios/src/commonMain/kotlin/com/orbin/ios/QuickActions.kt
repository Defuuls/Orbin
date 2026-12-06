package com.orbin.ios

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Home-screen quick actions open Feed, Boards, or a Library section (Watched or Downloads).
 * The items are declared in the app's Info.plist; the scene delegate hands the
 * tapped one's type to [perform], at launch or while running, and the app opens [pending].
 */
object QuickActions {
    const val FEED = "io.github.defuuls.orbin.feed"
    const val DOWNLOADS = "io.github.defuuls.orbin.downloads"
    const val BOARDS = "io.github.defuuls.orbin.boards"
    const val WATCHED = "io.github.defuuls.orbin.watched"

    private val _pending = MutableStateFlow<QuickActionTab?>(null)
    private val listeners = mutableListOf<(QuickActionTab?) -> Unit>()

    /** The tab a quick action asked for and the app has not opened yet. */
    val pending: StateFlow<QuickActionTab?> = _pending.asStateFlow()

    /** Takes the quick action [type]; false when it is not one of Orbin's. */
    fun perform(type: String): Boolean {
        val tab = tabFor(type) ?: return false
        _pending.value = tab
        listeners.toList().forEach { it(tab) }
        return true
    }

    /** Called once the app has opened [pending]. */
    fun opened() {
        _pending.value = null
        listeners.toList().forEach { it(null) }
    }

    /** Calls [listener] with the current pending tab and on every change; returns a cancel function. */
    fun observePending(listener: (QuickActionTab?) -> Unit): () -> Unit {
        listeners += listener
        listener(_pending.value)
        return { listeners.remove(listener) }
    }

    /** Returns and clears any pending quick action tab, or null if none is waiting. */
    fun consumePending(): QuickActionTab? {
        val current = _pending.value ?: return null
        opened()
        return current
    }

    internal fun tabFor(type: String): QuickActionTab? =
        when (type) {
            FEED -> QuickActionTab.FEED
            DOWNLOADS -> QuickActionTab.DOWNLOADS
            BOARDS -> QuickActionTab.BOARDS
            WATCHED -> QuickActionTab.WATCHED
            else -> null
        }
}

enum class QuickActionTab {
    FEED,
    DOWNLOADS,
    BOARDS,
    WATCHED,
}
