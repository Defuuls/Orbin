package com.orbin.presentation.settings

import androidx.lifecycle.viewModelScope
import com.orbin.core.common.concurrent.FanOut
import com.orbin.core.common.concurrent.FanOutOutcome
import com.orbin.core.model.AppSettings
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.ProviderId
import com.orbin.core.model.allowsSystemNetworkFeatures
import com.orbin.domain.link.LinkPolicy
import com.orbin.domain.sites.SiteListModel
import com.orbin.domain.sites.keptThreadKeys
import com.orbin.presentation.ScreenViewModel
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.state.PartialFailure
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.toUiError
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Settings state. The schema in [SettingsCatalog] is the only list of rows.
 * Intents are the only way in.
 */
class SettingsViewModel(
    sites: ProviderRegistry,
    private val stores: SettingsStores,
    private val services: SettingsServices = object : SettingsServices {},
    private val device: SettingPlatform = SettingPlatform.ANDROID,
    private val versionName: String = "",
    redesign: Boolean = ScreenFlags.SETTINGS,
) : ScreenViewModel<SettingsPage, SettingsIntent>(sites) {
    private val chrome = MutableStateFlow(Chrome())
    private val pages = MutableStateFlow<ScreenState<SettingsPage>>(ScreenState.Loading)
    private var boardJob: Job? = null
    private val tasks by lazy { SettingsTasks(stores, services, versionName, chrome, ::refreshCaches, redesign) }

    private val siteModel =
        SiteListModel(
            stores.userSites,
            sites,
            stores.addSite,
            keptThreadKeys(stores.bookmarks, stores.history),
            viewModelScope,
        )

    private val serviceSnap =
        combine(services.dnsFallback, services.checkOnLaunch, services.deviceSync) { dns, launch, sync ->
            ServiceSnap(dns, launch, sync)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ServiceSnap())

    override val state: StateFlow<ScreenState<SettingsPage>> = pages

    init {
        viewModelScope.launch {
            combine(
                stores.repository.settings,
                chrome,
                siteModel.state,
                serviceSnap,
            ) { settings, local, sitesState, live ->
                publish(settings, local, sitesState, live)
            }.collect { pages.value = it }
        }
        viewModelScope.launch { refreshCaches() }
    }

    override fun onIntent(intent: SettingsIntent) {
        when (intent) {
            is SettingsIntent.Toggle -> toggle(intent.id)
            is SettingsIntent.Choose -> choose(intent.id, intent.index)
            is SettingsIntent.EditText -> edit(intent.id, intent.text)
            is SettingsIntent.Activate -> activate(intent.id)
            is SettingsIntent.OpenLink -> openLink(intent.id)
            SettingsIntent.ConsumeRequest -> chrome.update { it.copy(request = null) }
            is SettingsIntent.Query -> chrome.update { it.copy(query = intent.text) }
            is SettingsIntent.OpenChoice -> openChoice(intent.id)
            SettingsIntent.CloseChoice -> chrome.update { it.copy(openChoiceId = null) }
            is SettingsIntent.SiteDraft -> chrome.update { it.copy(siteDraft = intent.text) }
            SettingsIntent.AddSite -> addSite()
            is SettingsIntent.PickEngine -> pickEngine(intent.id)
            SettingsIntent.CancelEngine -> siteModel.cancelChoice()
            is SettingsIntent.RemoveSite -> siteModel.remove(ProviderId(intent.id))
            SettingsIntent.DismissNotice -> dismiss()
            is SettingsIntent.ThemeName -> chrome.update { it.copy(themeName = intent.text) }
            is SettingsIntent.ImportDraft -> chrome.update { it.copy(importText = intent.text) }
            SettingsIntent.Retry -> retry()
            SettingsIntent.Appeared -> launch { refreshCaches() }
            SettingsIntent.OpenPostFilters -> openPostFilters()
            SettingsIntent.ClosePostFilters -> closePostFilters()
            is SettingsIntent.PostFilter -> editFilter(intent.intent)
        }
    }

    private fun toggle(id: String) {
        val spec = SettingsCatalog.toggle(id) ?: return
        val snap = currentSnap() ?: return
        if (!spec.enabled(snap)) return
        val next = !spec.read(snap)
        launch {
            spec.write(stores.repository, snap, next)
            if (id == "strictDns") {
                services.setStrictMode(next)
                if (!next) {
                    chrome.update { current -> current.copy(notice = current.notice.withoutStrictDnsNotice()) }
                }
            }
            if (id == "updateOnLaunch") services.setCheckOnLaunch(next)
            if (id == "cloudSyncEnable") services.setDeviceSyncEnabled(next)
        }
    }

    private fun choose(
        id: String,
        index: Int,
    ) {
        if (id == "playbackScope") {
            scopeOptions().getOrNull(index)?.let { option ->
                chrome.update { it.copy(playbackScope = option.scope, openChoiceId = null) }
            }
        } else {
            applyChoice(id, index)
        }
    }

    private fun applyChoice(
        id: String,
        index: Int,
    ) {
        val spec = SettingsCatalog.choice(id) ?: return
        val snap = currentSnap() ?: return
        val inRange = index in spec.options(snap).indices
        if (spec.enabled(snap) && inRange) {
            launch {
                spec.write(stores.repository, snap, index)
                chrome.update { it.copy(openChoiceId = null) }
            }
        }
    }

    private fun edit(
        id: String,
        text: String,
    ) {
        val spec = SettingsCatalog.text(id) ?: return
        val snap = currentSnap() ?: return
        launch { spec.write(stores.repository, snap, text) }
    }

    private fun openPostFilters() {
        chrome.update { it.copy(postFiltersOpen = true, filterDraft = PostFilterEditorDraft()) }
    }

    private fun closePostFilters() {
        chrome.update { it.copy(postFiltersOpen = false, filterDraft = PostFilterEditorDraft()) }
    }

    private fun editFilter(intent: PostFilterEditorIntent) {
        when (intent) {
            is PostFilterEditorIntent.Draft,
            is PostFilterEditorIntent.Regex,
            is PostFilterEditorIntent.Kind,
            is PostFilterEditorIntent.Action,
            -> chrome.update { it.copy(filterDraft = reducePostFilterDraft(it.filterDraft, intent)) }
            PostFilterEditorIntent.Save -> saveFilter()
            is PostFilterEditorIntent.Remove -> removeFilter(intent.index)
        }
    }

    private fun saveFilter() {
        val rules = currentSnap()?.settings?.postFilterRules ?: return
        val next = postFilterRulesAfterSave(rules, chrome.value.filterDraft) ?: return
        if (next === rules) {
            chrome.update { it.copy(filterDraft = PostFilterEditorDraft()) }
            return
        }
        launch {
            stores.repository.setPostFilterRules(next)
            chrome.update { it.copy(filterDraft = PostFilterEditorDraft()) }
        }
    }

    private fun removeFilter(index: Int) {
        val rules = currentSnap()?.settings?.postFilterRules ?: return
        if (index !in rules.indices) return
        val next = buildList { rules.forEachIndexed { i, rule -> if (i != index) add(rule) } }
        launch { stores.repository.setPostFilterRules(next) }
    }

    private fun openLink(id: String) {
        val spec = SettingsCatalog.link(id) ?: return
        val snap = currentSnap() ?: return
        if (!spec.platform.visibleOn(snap.device)) return
        val blocked = spec.destination == LinkDestination.EXTERNAL && !snap.settings.allowsSystemNetworkFeatures
        val request = if (blocked) null else linkRequest(spec, snap)
        chrome.update { current ->
            when {
                blocked -> current.copy(request = null, notice = SettingsNotice.Plain(SettingsCopy.LINK_DNS))
                request is SettingsRequest.OpenExternal ->
                    current.copy(request = request, notice = current.notice.withoutStrictDnsNotice())
                request != null -> current.copy(request = request)
                else -> current
            }
        }
    }

    private fun activate(id: String) {
        if (id in CONFIRM && chrome.value.pendingConfirm != id) {
            chrome.update { it.copy(pendingConfirm = id, notice = SettingsNotice.Plain(SettingsCopy.CONFIRM_AGAIN)) }
            return
        }
        chrome.update { it.copy(pendingConfirm = null) }
        launch { runAction(id) }
    }

    private fun openChoice(id: String) {
        if (id == "playbackScope") loadBoards()
        chrome.update { it.copy(openChoiceId = id) }
    }

    private fun addSite() {
        val draft = chrome.value.siteDraft
        chrome.update { it.copy(siteDraft = "") }
        siteModel.add(draft)
    }

    private fun pickEngine(id: String) {
        val engine = EngineKind.entries.firstOrNull { it.name == id } ?: return
        siteModel.pick(engine)
    }

    private fun dismiss() {
        siteModel.clearMessage()
        chrome.update { it.copy(notice = null, pendingConfirm = null) }
    }

    private fun retry() {
        loadBoards()
        launch { refreshCaches() }
    }

    private fun currentSnap(): SettingsSnapshot? {
        val content = pages.value as? ScreenState.Content ?: return null
        return content.data.snapshot
    }

    private fun scopeOptions(): List<PlaybackScopeOption> = scopeOptions(sites.all(), chrome.value)

    private suspend fun refreshCaches() {
        val images = runCatching { services.imageCacheBytes() }.getOrDefault(0)
        val videos = runCatching { services.videoCacheBytes() }.getOrDefault(0)
        chrome.update { it.copy(imageLabel = formatBytes(images), videoLabel = formatBytes(videos)) }
    }

    private fun loadBoards() {
        if (boardJob?.isActive == true) return
        val pending = sites.all().filter { it.metadata.id.value !in chrome.value.boards }
        if (pending.isEmpty()) return
        boardJob =
            viewModelScope.launch {
                val outcomes =
                    FanOut.run(pending) { provider ->
                        provider.metadata.id.value to boardsOf(provider)
                    }
                val loaded = chrome.value.boards.toMutableMap()
                val failures = mutableListOf<PartialFailure>()
                outcomes.forEach { outcome ->
                    when (outcome) {
                        is FanOutOutcome.Done -> loaded[outcome.value.first] = outcome.value.second
                        is FanOutOutcome.Failed ->
                            failures +=
                                PartialFailure(
                                    outcome.site.metadata.id,
                                    outcome.site.metadata.displayName,
                                    outcome.error.toUiError(),
                                )
                    }
                }
                chrome.update { it.copy(boards = loaded, failures = failures) }
            }
    }

    private suspend fun publish(
        settings: AppSettings,
        local: Chrome,
        sitesState: com.orbin.domain.sites.SiteListState,
        live: ServiceSnap,
    ): ScreenState<SettingsPage> {
        val snapshot =
            SettingsSnapshot(
                settings = settings,
                device = device,
                dnsFallback = live.dnsFallback,
                checkUpdatesOnLaunch = live.checkOnLaunch,
                imageCacheLabel = local.imageLabel,
                videoCacheLabel = local.videoLabel,
                updateDetail = local.updateDetail,
                updateName = local.updateName,
                deviceSync = live.sync,
                versionName = versionName,
                playbackScope = local.playbackScope,
                playbackScopes = scopeOptions(sites.all(), local),
                providers = sites.all().map { ProviderOption(it.metadata.id.value, it.metadata.displayName) },
                layoutName = settings.syncViewMode.label,
            )
        val page =
            SettingsPage(
                rows = SettingsCatalog.rows(snapshot),
                query = local.query,
                openChoiceId = local.openChoiceId,
                siteDraft = local.siteDraft,
                sites = sitesState.sites.map { SiteRow(it.id.value, it.host, it.readable) },
                removedHosts = sitesState.removedHosts,
                addingSite = sitesState.adding,
                engines =
                    sitesState.choice
                        ?.engines
                        .orEmpty()
                        .map { EngineOption(it.name, engineCopy(it)) },
                notice = local.notice ?: noticeFor(sitesState.message),
                pendingConfirm = local.pendingConfirm,
                themeName = local.themeName,
                importText = local.importText,
                postFilterEditor =
                    if (local.postFiltersOpen) {
                        postFilterEditorPage(settings.postFilterRules, local.filterDraft)
                    } else {
                        null
                    },
                snapshot = snapshot,
                request = local.request,
            )
        return ScreenState.Content(page, partialFailures = local.failures)
    }

    private suspend fun runAction(id: String) {
        tasks.run(id, chrome.value.playbackScope)
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private companion object {
        val CONFIRM =
            setOf(
                "clearActivity",
                "clearDownloadHistory",
                "clearMediaCache",
                "clearImageCache",
                "clearVideoCache",
                "cloudSyncDelete",
            )
    }
}

private data class ServiceSnap(
    val dnsFallback: Boolean = false,
    val checkOnLaunch: Boolean = true,
    val sync: DeviceSyncState = DeviceSyncState(),
)

internal fun scopeOptions(
    providers: List<ImageBoardProvider>,
    local: Chrome,
): List<PlaybackScopeOption> {
    val siteOptions =
        providers.map { provider ->
            PlaybackScopeOption(PlaybackScope(provider.metadata.id.value), provider.metadata.displayName)
        }
    val boardOptions = providers.flatMap { provider -> local.boards[provider.metadata.id.value].orEmpty() }
    return listOf(PlaybackScopeOption(PlaybackScope(), "App defaults")) + siteOptions + boardOptions
}

private suspend fun boardsOf(provider: ImageBoardProvider): List<PlaybackScopeOption> =
    provider.getBoards().map { board ->
        PlaybackScopeOption(
            PlaybackScope(provider.metadata.id.value, board.id.value),
            "${provider.metadata.displayName} /${board.id.value}/",
        )
    }

private const val KIB = 1024L
private const val MIB = KIB * KIB

internal fun formatBytes(bytes: Long): String =
    when {
        bytes <= 0L -> "0 B"
        bytes >= MIB -> "${bytes / MIB} MB"
        else -> "${bytes / KIB} KB"
    }

internal data class Chrome(
    val query: String = "",
    val openChoiceId: String? = null,
    val siteDraft: String = "",
    val notice: SettingsNotice? = null,
    val pendingConfirm: String? = null,
    val themeName: String = "",
    val importText: String = "",
    val imageLabel: String = "",
    val videoLabel: String = "",
    val updateDetail: SettingsCopy = SettingsCopy.UP_TO_DATE,
    val updateName: String = "",
    val playbackScope: PlaybackScope = PlaybackScope(),
    val boards: Map<String, List<PlaybackScopeOption>> = emptyMap(),
    val failures: List<PartialFailure> = emptyList(),
    val postFiltersOpen: Boolean = false,
    val filterDraft: PostFilterEditorDraft = PostFilterEditorDraft(),
    val request: SettingsRequest? = null,
)

private fun SettingsNotice?.withoutStrictDnsNotice(): SettingsNotice? =
    takeUnless { it == SettingsNotice.Plain(SettingsCopy.LINK_DNS) }

private fun linkRequest(
    spec: LinkSpec,
    snap: SettingsSnapshot,
): SettingsRequest? =
    when (spec.destination) {
        LinkDestination.IN_APP -> SettingsRequest.OpenHistory
        LinkDestination.EXTERNAL -> externalLink(spec, snap)
    }

/** Null when the address is not an https URL [LinkPolicy] accepts. Strict DNS is handled by the caller. */
private fun externalLink(
    spec: LinkSpec,
    snap: SettingsSnapshot,
): SettingsRequest? {
    val safe = spec.url?.let(LinkPolicy::sanitize) ?: return null
    return SettingsRequest.OpenExternal(url = safe, inAppBrowser = spec.inAppBrowser == snap.device)
}
