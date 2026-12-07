package com.orbin.domain.sites

import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadKey
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.UserSiteRepository
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.ProviderRegistry
import com.orbin.provider.api.SiteAddress
import com.orbin.provider.api.SiteDetection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One site in the reader's list. */
data class SiteListEntry(
    val id: ProviderId,
    val host: String,
    val engine: EngineKind,
    /** False for a saved site this build can't read; it stays listed so it can be removed. */
    val readable: Boolean,
)

/** What a screen listing the reader's sites shows. */
data class SiteListState(
    val sites: List<SiteListEntry> = emptyList(),
    /**
     * Sites the reader removed that still have bookmarks or history, by host. Their threads are
     * kept; adding the site again opens them.
     */
    val removedHosts: List<String> = emptyList(),
    /** A site is being looked at; the add button waits. */
    val adding: Boolean = false,
    /** More than one engine answered the last add: the reader picks one, or cancels. */
    val choice: AddSiteResult.ChooseEngine? = null,
    /** What the last add or removal came to, to show once; see [SiteListModel.clearMessage]. */
    val message: String? = null,
)

/**
 * The reader's sites as the Android and iOS site screens show them, with adding, picking an engine
 * and removing. The screens only draw [state] and forward taps, so both behave the same.
 *
 * [threadKeys] are the threads the reader kept (bookmarks and history), for [SiteListState.removedHosts].
 */
class SiteListModel(
    private val sites: UserSiteRepository,
    registry: ProviderRegistry,
    private val addSite: AddSiteUseCase,
    threadKeys: Flow<Set<ThreadKey>>,
    private val scope: CoroutineScope,
) {
    private val transient = MutableStateFlow(SiteListState())

    val state: StateFlow<SiteListState> =
        combine(sites.sites, registry.providers, threadKeys, transient) { saved, listed, kept, local ->
            val listedIds = listed.map { it.metadata.id }.toSet()
            val savedIds = saved.map { it.id }.toSet()
            local.copy(
                sites =
                    saved
                        .sortedBy { it.address.host }
                        .map { SiteListEntry(it.id, it.address.host, it.engine, readable = it.id in listedIds) },
                removedHosts =
                    kept
                        .map { it.provider }
                        .filter { it !in savedIds }
                        .mapNotNull { SiteAddress.fromProviderId(it)?.host }
                        .distinct()
                        .sorted(),
            )
        }.stateIn(scope, SharingStarted.Eagerly, SiteListState())

    /** Looks at the site the reader typed and adds it. Ignored while another add is running. */
    fun add(input: String) = run { addSite(input) }

    /** Adds the pending [SiteListState.choice] with the [engine] the reader picked. */
    fun pick(engine: EngineKind) {
        val choice = transient.value.choice ?: return
        if (engine !in choice.engines) return
        run { addSite.addWithEngine(choice.address, engine) }
    }

    fun cancelChoice() = transient.update { it.copy(choice = null) }

    /** Forgets the site. Its bookmarks and history are kept and wait for it to be added again. */
    fun remove(id: ProviderId) {
        scope.launch {
            val message =
                try {
                    sites.remove(id)
                    null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (
                    @Suppress("TooGenericExceptionCaught", "SwallowedException") failed: Exception,
                ) {
                    SiteListMessages.SAVE_FAILED
                }
            transient.update { it.copy(message = message) }
        }
    }

    fun clearMessage() = transient.update { it.copy(message = null) }

    private fun run(attempt: suspend () -> AddSiteResult) {
        if (transient.value.adding) return
        transient.update { it.copy(adding = true, choice = null, message = null) }
        scope.launch {
            val result =
                try {
                    attempt()
                } catch (cancelled: CancellationException) {
                    transient.update { it.copy(adding = false) }
                    throw cancelled
                } catch (
                    @Suppress("TooGenericExceptionCaught", "SwallowedException") failed: Exception,
                ) {
                    null
                }
            transient.update {
                it.copy(
                    adding = false,
                    choice = result as? AddSiteResult.ChooseEngine,
                    message = SiteListMessages.describe(result),
                )
            }
        }
    }
}

/** The threads the reader kept, in bookmarks and history: what [SiteListModel] needs for removed sites. */
fun keptThreadKeys(
    bookmarks: BookmarkRepository,
    history: HistoryRepository,
): Flow<Set<ThreadKey>> =
    combine(bookmarks.observeBookmarks(), history.observeVisitedKeys()) { saved, visited ->
        saved.map { it.key }.toSet() + visited
    }

/** The words for what adding a site came to, the same on Android and iOS. */
object SiteListMessages {
    const val SAVE_FAILED = "Couldn't save your sites. Try again."

    /** A message for [result], or null when the screen says it another way (an engine to pick). */
    fun describe(result: AddSiteResult?): String? =
        when (result) {
            null -> SAVE_FAILED
            is AddSiteResult.Added -> "Added ${result.site.address.host} (${engineName(result.site.engine)})."
            is AddSiteResult.ChooseEngine -> null
            is AddSiteResult.InvalidAddress -> describe(result.problem)
            AddSiteResult.BuiltIn -> "This site is already built in."
            AddSiteResult.AlreadyAdded -> "This site is already in your list."
            is AddSiteResult.NotReadable -> describe(result.detection)
        }

    fun engineName(engine: EngineKind): String =
        when (engine) {
            EngineKind.VICHAN -> "vichan"
            EngineKind.LYNXCHAN -> "LynxChan"
            EngineKind.TINYIB -> "TinyIB"
            EngineKind.FOURCHAN -> "4chan"
            EngineKind.WAKABA -> "Wakaba"
            EngineKind.GENERIC -> "Other"
        }

    private fun describe(problem: SiteAddress.Problem): String =
        when (problem) {
            SiteAddress.Problem.EMPTY -> "Type a site's address."
            SiteAddress.Problem.NOT_HTTPS -> "Only https:// addresses can be added."
            SiteAddress.Problem.HAS_CREDENTIALS -> "Leave out the user name and password."
            SiteAddress.Problem.HAS_PORT -> "Addresses with a port number can't be added."
            SiteAddress.Problem.IP_ADDRESS -> "Use the site's name, not an IP address."
            SiteAddress.Problem.LOCAL_NAME -> "Sites on your own network can't be added."
            SiteAddress.Problem.ONION -> ".onion sites can't be added."
            SiteAddress.Problem.INVALID_NAME -> "That doesn't look like a site's address."
        }

    private fun describe(detection: SiteDetection): String =
        when (detection) {
            SiteDetection.Blocked ->
                "This site asks for a browser check, so Orbin can't read it."
            is SiteDetection.Redirected -> "This address sends you to ${detection.host}. Add that address instead."
            SiteDetection.NotAnImageboard -> "This site doesn't look like an image board Orbin can read."
            SiteDetection.Unreachable -> "Couldn't reach this site. Check the address and your connection."
            is SiteDetection.Found, is SiteDetection.Ambiguous -> "This site couldn't be added."
        }
}
