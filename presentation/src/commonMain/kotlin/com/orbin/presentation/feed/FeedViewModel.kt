package com.orbin.presentation.feed

import androidx.lifecycle.viewModelScope
import com.orbin.core.common.concurrent.FanOut
import com.orbin.core.common.concurrent.FanOutOutcome
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.ProviderId
import com.orbin.domain.feed.BoardFeed
import com.orbin.presentation.ScreenViewModel
import com.orbin.presentation.state.ScreenState
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

/**
 * Home and board feeds. State is the only thing the screen reads, and [onIntent] is the only way in.
 * Sites come from [ProviderRegistry.providers] and load through [FanOut], a few at a time.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModel(
    sites: ProviderRegistry,
    private val reader: FeedReader,
    initialTarget: FeedTarget = FeedTarget.Home,
    private val now: () -> Long,
) : ScreenViewModel<FeedContent, FeedIntent>(sites) {
    private val session = MutableStateFlow(FeedSession())
    private val target = MutableStateFlow(initialTarget)
    private val refreshTick = MutableStateFlow(0)
    private val load = MutableStateFlow(LoadSnapshot(target = initialTarget))
    private val cache = mutableMapOf<ProviderId, List<BoardFeed>>()
    private var threads: Map<String, CatalogThread> = emptyMap()
    private var generation = 0
    private var shownTarget: FeedTarget? = null

    private val screenJob = SupervisorJob(viewModelScope.coroutineContext[Job])
    private val screenScope = CoroutineScope(viewModelScope.coroutineContext + screenJob)
    private val stateFlow = MutableStateFlow<ScreenState<FeedContent>>(ScreenState.Loading)
    override val state: StateFlow<ScreenState<FeedContent>> = stateFlow.asStateFlow()

    private val effectChannel = Channel<FeedEffect>(capacity = EFFECT_BUFFER)

    /**
     * Each effect is received once. A collector that starts after the screen comes back
     * does not see an effect the previous collector already took.
     */
    val effects: Flow<FeedEffect> = effectChannel.receiveAsFlow()

    init {
        screenScope.launch { observe() }
        screenScope.launch { reload() }
    }

    override fun onIntent(intent: FeedIntent) {
        val posts = (state.value as? ScreenState.Content)?.data?.posts.orEmpty()
        val post = posts.firstOrNull { it.id == intent.intentId() }
        session.update { it.reduce(intent, posts) }
        when (intent) {
            FeedIntent.Refresh -> refresh()
            is FeedIntent.RetrySite -> retry(intent.siteId)
            is FeedIntent.OpenPost -> post?.let { emit(FeedEffect.Open(it)) }
            is FeedIntent.MoveSelection ->
                if (intent.openBeside) {
                    posts.firstOrNull { it.id == session.value.focusId }?.let { emit(FeedEffect.Open(it)) }
                }
            is FeedIntent.PlayPost -> post?.let { emit(FeedEffect.Play(it)) }
            FeedIntent.ChooseBoards -> emit(FeedEffect.ChooseBoards)
            is FeedIntent.SetLayout ->
                screenScope.launch { reader.setSurfaceLayout(target.value.surfaceKey(), intent.layout) }
            FeedIntent.OpenImmersive -> emit(FeedEffect.Immersive)
            is FeedIntent.SetWatched -> post?.let { watch(it, intent.watched) }
            is FeedIntent.SetSaved -> post?.let { save(it, intent.saved) }
            is FeedIntent.SetTarget -> target.value = intent.target
            else -> Unit
        }
    }

    private fun emit(effect: FeedEffect) {
        effectChannel.trySend(effect)
    }

    /** Cancels this screen's scope when the iOS host drops it. */
    fun close() {
        screenJob.cancel()
    }

    internal fun isRunning(): Boolean = screenJob.isActive

    private suspend fun observe() {
        combine(load, reader.snapshot(), session) { loaded, snapshot, current ->
            Triple(loaded, snapshot, current)
        }.collect { (loaded, snapshot, current) ->
            threads =
                loaded.sites.values
                    .flatMap { it.threads }
                    .associateBy { postId(it) }
            stateFlow.value = projectFeed(loaded, snapshot, current, now())
        }
    }

    private suspend fun reload() {
        combine(sites.providers, refreshTick, target) { listed, _, current -> listed to current }
            .collectLatest { (listed, current) ->
                val gen = ++generation
                if (current != shownTarget) {
                    shownTarget = current
                    load.value = LoadSnapshot(ready = false, target = current)
                }
                runLoad(listed, current, gen)
            }
    }

    private suspend fun runLoad(
        listed: List<ImageBoardProvider>,
        current: FeedTarget,
        gen: Int,
    ) {
        try {
            if (listed.isEmpty()) {
                load.value = LoadSnapshot(ready = true, noSites = true, target = current)
                return
            }
            val ids = listed.map { it.metadata.id }.toSet()
            val next =
                load.value.sites
                    .filterKeys { it in ids }
                    .toMutableMap()
            FanOut.run(listed, onOutcome = { _, outcome -> accept(outcome, next, current) }) { site ->
                loadSite(site, current, reader, cache[site.metadata.id])
            }
        } finally {
            if (gen == generation && coroutineContext.isActive) {
                session.update { it.copy(refreshing = false) }
            }
        }
    }

    private fun accept(
        outcome: FanOutOutcome<ImageBoardProvider, SiteCatalog>,
        next: MutableMap<ProviderId, SiteCatalog>,
        current: FeedTarget,
    ) {
        val site = outcome.site
        val id = site.metadata.id
        next[id] =
            when (outcome) {
                is FanOutOutcome.Done -> outcome.value.also { cache[id] = it.boards }
                is FanOutOutcome.Failed -> failedSite(site, outcome.error, next[id])
            }
        load.value = LoadSnapshot(sites = next.toMap(), ready = true, noSites = false, target = current)
    }

    private fun refresh() {
        session.update { it.copy(refreshing = true) }
        refreshTick.value += 1
    }

    private fun retry(id: ProviderId) {
        val site = sites.get(id) ?: return
        screenScope.launch {
            val catalog =
                try {
                    loadSite(site, target.value, reader, cache[id])
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (
                    @Suppress("TooGenericExceptionCaught") error: Exception,
                ) {
                    failedSite(site, error, load.value.sites[id])
                }
            cache[id] = catalog.boards
            load.value = load.value.copy(sites = load.value.sites + (id to catalog), ready = true)
        }
    }

    private fun watch(
        post: FeedPost,
        watched: Boolean,
    ) {
        screenScope.launch { reader.setWatched(post.key, post.title, watched, now()) }
    }

    private fun save(
        post: FeedPost,
        saved: Boolean,
    ) {
        val thread = threads[post.id] ?: return
        screenScope.launch { reader.setSaved(thread, saved) }
    }

    private companion object {
        const val EFFECT_BUFFER = 8
    }
}

private fun FeedIntent.intentId(): String? =
    when (this) {
        is FeedIntent.OpenPost -> id
        is FeedIntent.PlayPost -> id
        is FeedIntent.RevealMedia -> id
        is FeedIntent.HidePost -> id
        is FeedIntent.UnhidePost -> id
        is FeedIntent.SetWatched -> id
        is FeedIntent.SetSaved -> id
        is FeedIntent.OpenMenu -> id
        else -> null
    }

private fun FeedReader.snapshot() =
    combine(
        combine(catalogLayout, layoutOverrides) { catalog, overrides -> catalog to overrides },
        hidePatterns,
        bookmarks,
        savedKeys,
        readKeys,
    ) { layouts, patterns, marks, saved, read ->
        ReaderSnapshot(
            catalog = layouts.first,
            overrides = layouts.second,
            hidePatterns = patterns,
            bookmarks = marks,
            savedKeys = saved,
            readKeys = read,
        )
    }
