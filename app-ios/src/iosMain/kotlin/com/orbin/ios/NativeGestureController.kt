package com.orbin.ios

import com.orbin.core.model.AppSettings
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Swipes, context menus and Back for the native SwiftUI reader, read from the shared swipe settings.
 * The decisions are the pure functions in `NativeGestures.kt`; this only holds the latest settings.
 */
object NativeGestureController {
    @kotlin.concurrent.Volatile
    internal var latest: AppSettings = AppSettings.Default
        private set
    private var onChanged: (() -> Unit)? = null

    internal fun update(settings: AppSettings) {
        latest = settings
        onChanged?.invoke()
    }

    /** Calls [listener] whenever the swipe, back or launch settings may have changed. */
    fun observeGestureSettings(listener: () -> Unit) {
        onChanged = listener
        listener()
    }

    /** [inThread]: the row is inside a thread, where swipe anywhere to go back may own rightward drags. */
    fun swipeState(
        isReply: Boolean,
        inThread: Boolean,
        offset: Float,
    ): NativeSwipeState {
        val backOwnsLeading = inThread && latest.swipeAnywhereToGoBack
        return nativeSwipeState(latest.swipeSettings, nativeSwipeTarget(isReply), offset, backOwnsLeading)
    }

    fun edgeHasActions(
        isReply: Boolean,
        inThread: Boolean,
        leading: Boolean,
    ): Boolean =
        nativeEdgeHasActions(
            latest.swipeSettings,
            nativeSwipeTarget(isReply),
            leading,
            inThread && latest.swipeAnywhereToGoBack,
        )

    fun shortSwipeThreshold(): Float = latest.swipeSettings.thresholds.short

    fun longSwipeThreshold(): Float = latest.swipeSettings.thresholds.long

    fun contextMenu(
        isReply: Boolean,
        hasMedia: Boolean,
    ): List<NativeGestureAction> = nativeContextMenu(latest.swipeSettings, nativeSwipeTarget(isReply), hasMedia)

    fun swipeChoices(isReply: Boolean): List<NativeGestureAction> = nativeSwipeChoices(nativeSwipeTarget(isReply))

    fun swipeSlot(
        isReply: Boolean,
        leading: Boolean,
        long: Boolean,
    ): NativeGestureAction = nativeSwipeSlot(latest.swipeSettings, nativeSwipeTarget(isReply), leading, long)

    /** Saves one slot through the shared swipe settings, which also keep the older post format in step. */
    fun setSwipeSlot(
        isReply: Boolean,
        leading: Boolean,
        long: Boolean,
        actionName: String,
    ) {
        AppGraph.scope.launch {
            val stored = AppGraph.settingsStore.settings.first()
            val current = stored.swipeSettings
            val target = nativeSwipeTarget(isReply)
            AppGraph.settingsStore.setSwipeSettings(nativeWithSwipeSlot(current, target, leading, long, actionName))
        }
    }

    fun isSwipeAnywhereToGoBack(): Boolean = latest.swipeAnywhereToGoBack

    fun setSwipeAnywhereToGoBack(enabled: Boolean) {
        AppGraph.scope.launch { AppGraph.settingsStore.setSwipeAnywhereToGoBack(enabled) }
    }

    fun backSwipeCommits(
        translationX: Float,
        translationY: Float,
    ): Boolean {
        val settings = latest
        val enabled = settings.swipeAnywhereToGoBack
        return nativeBackSwipeCommits(enabled, settings.swipeSettings, translationX, translationY)
    }
}

/** The Jump Bar, favorites and the launch board for the native SwiftUI reader. */
object NativeJumpController {
    // The last board list; swapped whole, never changed in place.
    @kotlin.concurrent.Volatile
    private var lastBoards: List<NativeBoardRecord> = emptyList()

    internal fun remember(boards: List<NativeBoardRecord>) {
        lastBoards = boards
    }

    /** The Jump Bar rows for [query], over the last loaded board list. */
    fun jumpBarEntries(query: String): List<NativeJumpEntry> {
        val active = NativeGestureController.latest.activeProviderId
        val first = AppGraph.providers.firstOrNull()
        val fallback = active.ifEmpty { first?.metadata?.id?.value }
        return nativeJumpBarEntries(query, lastBoards, fallback)
    }

    /** Adds or removes a favorite board, from the Jump Bar or from inside the board. */
    fun setFavorite(
        providerId: String,
        boardCode: String,
        favorite: Boolean,
    ) {
        lastBoards =
            lastBoards.map {
                if (it.providerId == providerId && it.code == boardCode) it.copy(isFavorite = favorite) else it
            }
        AppGraph.scope.launch {
            AppGraph.boardPreferences.setFavoriteBoard(ProviderId(providerId), BoardId(boardCode), favorite)
        }
    }

    fun isFavorite(
        providerId: String,
        boardCode: String,
    ): Boolean = lastBoards.any { it.providerId == providerId && it.code == boardCode && it.isFavorite }

    /** The feed to open on launch, read from the stored settings once they are loaded. */
    fun loadLaunchTarget(onResult: (NativeLaunchTarget) -> Unit) {
        AppGraph.scope.launch {
            val stored = AppGraph.settingsStore.settings.first()
            onResult(nativeLaunchTarget(stored.nativeLaunchBoard))
        }
    }

    fun launchBoardValue(): String = NativeGestureController.latest.nativeLaunchBoard

    fun setLaunchEntry(entry: NativeJumpEntry) {
        val value = nativeLaunchValue(entry)
        AppGraph.scope.launch { AppGraph.settingsStore.setNativeLaunchBoard(value) }
    }
}
