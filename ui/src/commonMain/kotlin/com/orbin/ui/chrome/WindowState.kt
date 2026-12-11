package com.orbin.ui.chrome

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.orbin.core.model.paneWidths
import com.orbin.presentation.catalog.CatalogKeys
import com.orbin.presentation.catalog.closeDetail
import com.orbin.presentation.catalog.move
import com.orbin.presentation.nav.RootTab
import com.orbin.ui.tokens.OrbinMetrics
import kotlin.math.roundToInt

/**
 * One window's expanded state.
 *
 * A second window is another [WindowState]. [tab], [favoriteKey], and [keys] belong to this
 * window. [resized] changes the size and leaves those three where they are, including across
 * 700 dp, 840 dp, 1200 dp, and the 600 dp height line. Under 700 by 600, [chrome] is the phone
 * class. Crossing the detail floor changes [detailSharesTheRow] and does not clear [keys].
 */
data class WindowState(
    val id: String,
    val width: Dp,
    val height: Dp,
    val tab: RootTab = RootTab.Home,
    val favoriteKey: String? = null,
    val keys: CatalogKeys = CatalogKeys(),
) {
    val split: Boolean get() = showsTwoPanes(width, height)

    val chrome: WindowChrome get() = windowChrome(width, height)

    fun resized(
        width: Dp,
        height: Dp,
    ): WindowState = copy(width = width, height = height)

    /**
     * The list and the detail share the leftover after the rail or sidebar when that detail
     * is at least [OrbinMetrics.DETAIL_MIN]. A phone window is one pane. The open item stays
     * either way.
     */
    fun detailSharesTheRow(): Boolean {
        if (!split) return false
        val leftover = (width - chrome.columnWidth()).coerceAtLeast(0.dp)
        return paneWidths(leftover.value.roundToInt()).threadDp >= OrbinMetrics.DETAIL_MIN
    }
}

/**
 * The windows in this process. Each id is one window. Call from the main thread: the directory
 * is not safe for concurrent use.
 *
 * The first window still attached is the primary. It is the one whose selected tab may be
 * written to the existing process-death key. A later window keeps its own tab in memory.
 */
class WindowDirectory {
    private val windows = linkedMapOf<String, WindowState>()

    fun session(id: String): WindowState? = windows[id]

    fun isPrimary(id: String): Boolean = windows.keys.firstOrNull() == id

    /**
     * Creates [id], or returns it with the new size when it is already open. A second attach
     * does not reset the tab, the favourite, or the open item.
     */
    fun attach(
        id: String,
        width: Dp,
        height: Dp,
        tab: RootTab = RootTab.Home,
    ): WindowState {
        val existing = windows[id]
        if (existing != null) {
            val resized = existing.resized(width, height)
            windows[id] = resized
            return resized
        }
        val created = WindowState(id = id, width = width, height = height, tab = tab)
        windows[id] = created
        return created
    }

    /** Size only. A missing window is ignored so a resize cannot invent one. */
    fun resize(
        id: String,
        width: Dp,
        height: Dp,
    ): WindowState? = update(id) { it.resized(width, height) }

    /** A destination clears the favourite. The open item stays. */
    fun selectTab(
        id: String,
        tab: RootTab,
    ): WindowState? = update(id) { it.copy(tab = tab, favoriteKey = null) }

    /** A favourite leaves the tab and the open item where they are. */
    fun selectFavorite(
        id: String,
        key: String,
    ): WindowState? = update(id) { it.copy(favoriteKey = key) }

    /**
     * `j` or `k`. [WindowState.split] decides [openBeside][com.orbin.presentation.catalog.move]:
     * a two-pane window opens the row beside the list, and a phone window only moves the ring.
     */
    fun move(
        id: String,
        rowIds: List<Long>,
        forward: Boolean,
    ): WindowState? = update(id) { it.copy(keys = it.keys.move(rowIds, forward, openBeside = it.split)) }

    fun closeDetail(id: String): WindowState? = update(id) { it.copy(keys = it.keys.closeDetail()) }

    fun replaceKeys(
        id: String,
        keys: CatalogKeys,
    ): WindowState? = update(id) { it.copy(keys = keys) }

    fun detach(id: String) {
        windows.remove(id)
    }

    private inline fun update(
        id: String,
        transform: (WindowState) -> WindowState,
    ): WindowState? {
        val current = windows[id] ?: return null
        val next = transform(current)
        windows[id] = next
        return next
    }
}

/** Set by the window host. Absent on a screen that keeps its selection locally. */
val LocalWindowDirectory = staticCompositionLocalOf<WindowDirectory?> { null }

/** The id of [LocalWindowDirectory]'s window. Absent with the directory. */
val LocalWindowId = staticCompositionLocalOf<String?> { null }
