package com.orbin.presentation.nav

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo
import com.orbin.core.model.ProviderId
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Key [Navigator] uses inside its [SavedStateHandle]. Process death reads the same string back. */
internal const val NAVIGATOR_STATE_KEY = "orbin.presentation.navigator"

private val navigatorJson = Json { ignoreUnknownKeys = true }

/**
 * The shared back stack.
 *
 * The host keeps this [ViewModel] across configuration changes, so each entry's [BackStackEntry]
 * and its ViewModels stay. Process death keeps only [SavedStateHandle]: a new [Navigator] restores
 * the destinations and ids, with fresh ViewModel stores. System back is a [NavigationEventHandler]
 * on [navigationEventDispatcher], the same non-Compose dispatcher the UI gesture layer uses.
 *
 * [panes] is the split the iPad and foldable layouts will read. Compact shows the top entry only.
 *
 * Site lookups read [ProviderRegistry.providers]. A site that disappears becomes
 * [Destination.Unavailable] instead of a crash, and its bookmarks stay where they are.
 */
class Navigator(
    private val sites: ProviderRegistry,
    private val savedState: SavedStateHandle,
) : ViewModel(),
    NavigationEventDispatcherOwner {
    private val entries = mutableListOf<BackStackEntry>()
    private var nextId = 1L
    private val backStackState = MutableStateFlow<List<BackStackEntry>>(emptyList())

    /** Entries from the root to the top. */
    val backStack: StateFlow<List<BackStackEntry>> = backStackState.asStateFlow()

    /** False on the root, so system back is not offered when there is nowhere to go. */
    val isBackEnabled: Boolean
        get() = backHandler.isBackEnabled

    override val navigationEventDispatcher: NavigationEventDispatcher = NavigationEventDispatcher()

    private val backHandler =
        object : NavigationEventHandler<NavigationEventInfo>(
            initialInfo = NavigationEventInfo.None,
            isBackEnabled = false,
        ) {
            override fun onBackCompleted() {
                pop()
            }
        }

    init {
        restore()
        if (entries.isEmpty()) entries += BackStackEntry(nextId++, Destination.Feed)
        navigationEventDispatcher.addHandler(backHandler)
        publish()
        viewModelScope.launch { sites.providers.collect { listed -> reconcile(listed) } }
    }

    fun push(destination: Destination): BackStackEntry {
        val entry = BackStackEntry(nextId++, destination)
        entries += entry
        publish()
        return entry
    }

    /** Pops the top entry and clears its ViewModels. The root stays. */
    fun pop(): Boolean {
        if (entries.size <= 1) return false
        entries.removeAt(entries.lastIndex).clearModels()
        publish()
        return true
    }

    /**
     * Pops back to the root, clearing every popped entry's ViewModels, as reselecting a tab does.
     *
     * @return false when already on the root.
     */
    fun popToRoot(): Boolean {
        if (entries.size <= 1) return false
        while (entries.size > 1) entries.removeAt(entries.lastIndex).clearModels()
        publish()
        return true
    }

    /** Pushes the destination [link] resolves to, including a removed site's error. */
    fun open(link: String): Destination {
        val destination = resolveDeepLink(link, sites.providers.value.map { it.metadata })
        push(destination)
        return destination
    }

    /**
     * Compact shows the top entry. Medium (foldable) and expanded (iPad) keep the latest list
     * entry beside the latest detail entry. Drawing that layout is later.
     */
    fun panes(width: WindowWidth): VisiblePanes {
        val stack = entries.toList()
        return when (width) {
            WindowWidth.Compact -> VisiblePanes(stack.last(), detail = null)
            WindowWidth.Medium, WindowWidth.Expanded -> split(stack)
        }
    }

    override fun onCleared() {
        navigationEventDispatcher.dispose()
        entries.forEach { it.clearModels() }
        super.onCleared()
    }

    private fun split(stack: List<BackStackEntry>): VisiblePanes {
        val detail = stack.lastOrNull { it.destination.pane == Pane.Detail }
        val primary = stack.lastOrNull { it.destination.pane == Pane.List } ?: stack.first()
        return VisiblePanes(primary, detail)
    }

    private fun reconcile(listed: List<ImageBoardProvider>) {
        val ids = listed.map { it.metadata.id }.toSet()
        var changed = false
        for (entry in entries) {
            when (val destination = entry.destination) {
                is Destination.Unavailable ->
                    if (destination.providerId in ids) {
                        entry.revive()
                        changed = true
                    }
                else -> {
                    val id = destination.referencedSite() ?: continue
                    if (id !in ids) {
                        entry.suspendMissing(id)
                        changed = true
                    }
                }
            }
        }
        if (changed) publish()
    }

    private fun publish() {
        backHandler.isBackEnabled = entries.size > 1
        savedState[NAVIGATOR_STATE_KEY] = navigatorJson.encodeToString(snapshot())
        backStackState.value = entries.toList()
    }

    private fun restore() {
        val saved = savedState.get<String>(NAVIGATOR_STATE_KEY)?.let(::decode) ?: return
        nextId = maxOf(saved.nextId, (saved.entries.maxOfOrNull { it.id } ?: 0L) + 1L)
        saved.entries.forEach { entries += BackStackEntry(it.id, it.destination, it.suspended) }
    }

    private fun snapshot(): SavedNavigator =
        SavedNavigator(
            nextId = nextId,
            entries = entries.map { SavedEntry(it.id, it.destination, it.suspended) },
        )

    private fun decode(raw: String): SavedNavigator? =
        try {
            navigatorJson.decodeFromString(raw)
        } catch (_: SerializationException) {
            null
        }
}

private fun Destination.referencedSite(): ProviderId? =
    when (this) {
        is Destination.Board -> providerId
        is Destination.Thread -> key.provider
        is Destination.Site -> providerId
        Destination.Feed, is Destination.Unavailable, Destination.Unrecognized -> null
    }

@Serializable
private data class SavedNavigator(
    val nextId: Long,
    val entries: List<SavedEntry>,
)

@Serializable
private data class SavedEntry(
    val id: Long,
    val destination: Destination,
    val suspended: Destination? = null,
)
