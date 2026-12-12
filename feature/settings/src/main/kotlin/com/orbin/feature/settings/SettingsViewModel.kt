package com.orbin.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orbin.core.common.concurrent.FanOut
import com.orbin.core.common.concurrent.FanOutOutcome
import com.orbin.core.common.network.DnsPrivacyMonitor
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.DohProvider
import com.orbin.core.model.FormFactor
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.PlaybackSettings
import com.orbin.core.model.PostFilterKind
import com.orbin.core.model.PostFilterRule
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SharpPreviewsMode
import com.orbin.core.model.ThreadLayout
import com.orbin.core.model.UpdateStatus
import com.orbin.data.backup.BackupService
import com.orbin.data.backup.BackupSummary
import com.orbin.domain.repository.AppUpdater
import com.orbin.domain.repository.DownloadRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.ImageCacheRepository
import com.orbin.domain.repository.InMemoryThreadMemoryRepository
import com.orbin.domain.repository.SearchRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.domain.repository.ThreadMemoryRepository
import com.orbin.domain.repository.UpdateRepository
import com.orbin.domain.repository.VideoCacheRepository
import com.orbin.domain.repository.WebSearchDataRepository
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderMetadata
import com.orbin.provider.api.ProviderRegistry
import com.orbin.uinext.screens.SettingFilterRule
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Exposes settings and update actions for the settings screen. */
@Suppress("TooManyFunctions")
@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val repository: SettingsRepository,
        private val historyRepository: HistoryRepository,
        private val searchRepository: SearchRepository,
        private val downloadRepository: DownloadRepository,
        private val backupService: BackupService,
        private val updateRepository: UpdateRepository,
        private val appUpdater: AppUpdater,
        private val dnsPrivacyMonitor: DnsPrivacyMonitor,
        private val registry: ProviderRegistry,
        private val imageCacheRepository: ImageCacheRepository = EmptyImageCacheRepository,
        private val videoCacheRepository: VideoCacheRepository = EmptyVideoCacheRepository,
        private val threadMemoryRepository: ThreadMemoryRepository = InMemoryThreadMemoryRepository(),
        private val webSearchDataRepository: WebSearchDataRepository = EmptyWebSearchDataRepository,
    ) : ViewModel() {
        private val _backupStatus = MutableStateFlow<BackupStatus?>(null)
        private val _themeMessage = MutableStateFlow<String?>(null)

        /** What saving or importing a theme last did, for a snackbar. */
        val themeMessage: StateFlow<String?> = _themeMessage.asStateFlow()
        private val _updateCheck = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
        private val _imageCacheUsageBytes = MutableStateFlow(0L)
        private val _videoCacheUsageBytes = MutableStateFlow(0L)

        /** Each site's boards as playback scopes, once loaded; see [loadPlaybackBoards]. */
        private val loadedBoardScopes = MutableStateFlow<Map<ProviderId, List<PlaybackScopeChoice>>>(emptyMap())
        private var playbackBoardsJob: Job? = null

        /**
         * App defaults, then each current site, then the boards of the sites loaded so far. A site the
         * reader removes leaves the list (its saved playback settings are kept).
         */
        internal val playbackScopes: StateFlow<List<PlaybackScopeChoice>> =
            combine(registry.providers, loadedBoardScopes) { sites, boards -> playbackScopes(sites, boards) }
                .stateIn(viewModelScope, SharingStarted.Eagerly, playbackScopes(registry.all(), emptyMap()))

        private fun playbackScopes(
            sites: List<ImageBoardProvider>,
            boards: Map<ProviderId, List<PlaybackScopeChoice>>,
        ): List<PlaybackScopeChoice> {
            val siteScopes =
                sites.map { PlaybackScopeChoice(PlaybackScope(it.metadata.id.value), it.metadata.displayName) }
            val boardScopes = sites.flatMap { boards[it.metadata.id].orEmpty() }
            return (listOf(PlaybackScopeChoice(PlaybackScope(), "App defaults")) + siteScopes + boardScopes)
                .distinctBy { it.scope }
        }

        /**
         * Load real site directories only when a reader opens the scope chooser: several sites at once,
         * at most [FanOut.MAX_PARALLEL] at a time. Sites already loaded are not asked again, so a
         * later visit retries only the ones that failed, and picks up sites added since.
         */
        internal fun loadPlaybackBoards() {
            if (playbackBoardsJob?.isActive == true) return
            val pending = registry.all().filter { it.metadata.id !in loadedBoardScopes.value }
            if (pending.isEmpty()) return
            playbackBoardsJob =
                viewModelScope.launch {
                    // A failed site stays out of the map, so its site and app scopes remain usable
                    // offline and the next visit tries it again.
                    FanOut
                        .run(pending) { provider -> provider.metadata.id to boardScopes(provider) }
                        .forEach { outcome ->
                            if (outcome is FanOutOutcome.Done) loadedBoardScopes.update { it + outcome.value }
                        }
                }
        }

        private suspend fun boardScopes(provider: ImageBoardProvider): List<PlaybackScopeChoice> =
            provider.getBoards().map { board ->
                PlaybackScopeChoice(
                    PlaybackScope(provider.metadata.id.value, board.id.value),
                    "${provider.metadata.displayName} · /${board.id.value}/",
                )
            }

        fun setPlaybackSettings(
            scope: PlaybackScope,
            settings: PlaybackSettings?,
        ) = update { repository.setPlaybackSettings(scope, settings) }

        val imageCacheUsageBytes: StateFlow<Long> = _imageCacheUsageBytes.asStateFlow()
        val videoCacheUsageBytes: StateFlow<Long> = _videoCacheUsageBytes.asStateFlow()

        /** Whether the app looks for a new release when it opens. */
        val checkUpdatesOnLaunch: StateFlow<Boolean> = appUpdater.checkOnLaunch

        fun setCheckUpdatesOnLaunch(enabled: Boolean) = appUpdater.setCheckOnLaunch(enabled)

        /** State of a manual update check, for the button and its result message. */
        val updateCheck: StateFlow<UpdateCheckState> = _updateCheck.asStateFlow()

        /** Result of the last export or import, for a snackbar. Cleared by [clearBackupStatus]. */
        val backupStatus: StateFlow<BackupStatus?> = _backupStatus.asStateFlow()

        /**
         * True while DNS lookups are going through the system resolver because the chosen DoH
         * resolver is unreachable. Encrypted DNS cannot be switched off, so this is the only way a
         * user learns their lookups have stopped being private.
         */
        val dnsFallbackActive: StateFlow<Boolean> =
            dnsPrivacyMonitor.usingSystemFallback
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

        /** Whether a blocked encrypted DNS resolver makes lookups fail instead of falling back. */
        val strictDns: StateFlow<Boolean> =
            dnsPrivacyMonitor.strictMode
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

        fun setStrictDns(enabled: Boolean) {
            dnsPrivacyMonitor.setStrictMode(enabled)
            update { repository.setStrictDohEnabled(enabled) }
        }

        val settings: StateFlow<AppSettings> =
            repository.settings
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AppSettings.Default)

        /** The sites the reader can pick as active, in display order, following added and removed sites. */
        val providers: StateFlow<ImmutableList<ProviderMetadata>> =
            registry.providers
                .map { sites -> sites.map { it.metadata }.toImmutableList() }
                .stateIn(
                    viewModelScope,
                    SharingStarted.Eagerly,
                    registry.all().map { it.metadata }.toImmutableList(),
                )

        private val defaultProviderMetadata: ProviderMetadata = registry.default().metadata

        /** The site currently selected as active, or the default one if it isn't in the list (any more). */
        val activeProvider: StateFlow<ProviderMetadata> =
            combine(settings, providers) { appSettings, sites ->
                sites.firstOrNull { it.id.value == appSettings.activeProviderId } ?: defaultProviderMetadata
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), defaultProviderMetadata)

        init {
            refreshImageCacheUsage()
            refreshVideoCacheUsage()
        }

        fun setActiveProvider(id: ProviderId) = update { repository.setActiveProviderId(id) }

        fun setDeepMediaScan(enabled: Boolean) = update { repository.setDeepMediaScan(enabled) }

        fun setOpenThreadComments(enabled: Boolean) = update { repository.setOpenThreadComments(enabled) }

        fun setFeedColumns(
            formFactor: FormFactor,
            columns: Int,
        ) = update { repository.setFeedColumns(formFactor, columns) }

        fun setCatalogMode(mode: CatalogMode) = update { repository.setCatalogMode(mode) }

        fun setSharpPreviews(mode: SharpPreviewsMode) = update { repository.setSharpPreviews(mode) }

        fun setVideoCacheMegabytes(megabytes: Int) =
            update {
                repository.setVideoCacheMegabytes(megabytes)
                videoCacheRepository.setMaxCacheBytes(megabytes.toLong() * BYTES_PER_MIB)
                _videoCacheUsageBytes.value = videoCacheRepository.usageBytes()
            }

        fun setThemeMode(mode: AppThemeMode) = update { repository.setThemeMode(mode) }

        fun setAccentTheme(theme: AccentTheme) = update { repository.setAccentTheme(theme) }

        fun setThreadLayout(layout: ThreadLayout) = update { repository.setThreadLayout(layout) }

        fun setAutoScrollToLastSeen(enabled: Boolean) = update { repository.setAutoScrollToLastSeen(enabled) }

        fun setShowStickyThreads(enabled: Boolean) = update { repository.setShowStickyThreads(enabled) }

        fun setHiddenThreadPatterns(patterns: List<String>) = update { repository.setHiddenThreadPatterns(patterns) }

        fun setPostFilterRules(rules: List<PostFilterRule>) = update { repository.setPostFilterRules(rules) }

        fun commitFilters(
            id: String,
            rules: List<SettingFilterRule>,
        ) {
            when (id) {
                "hiddenThreadPatterns" -> setHiddenThreadPatterns(rules.map { it.pattern })
                "postFilterRules" ->
                    setPostFilterRules(
                        rules.mapNotNull { rule ->
                            PostFilterKind.entries.firstOrNull { it.name == rule.kind }?.let {
                                PostFilterRule(
                                    it,
                                    rule.pattern,
                                    rule.regex,
                                    com.orbin.core.model.PostFilterAction.entries
                                        .firstOrNull { action -> action.name == rule.action }
                                        ?: com.orbin.core.model.PostFilterAction.HIDE,
                                )
                            }
                        },
                    )
            }
        }

        fun setHistorySessionOnly(enabled: Boolean) = update { repository.setHistorySessionOnly(enabled) }

        fun setPrivateSavedFiles(enabled: Boolean) = update { repository.setPrivateSavedFiles(enabled) }

        fun setAskBeforePhotos(enabled: Boolean) = update { repository.setAskBeforePhotos(enabled) }

        fun setShowSavedMediaTab(enabled: Boolean) = update { repository.setShowSavedMediaTab(enabled) }

        fun setFullscreenAutoAdvance(enabled: Boolean) = update { repository.setFullscreenAutoAdvance(enabled) }

        fun setAmoled(enabled: Boolean) = update { repository.setAmoled(enabled) }

        fun setSyncViewMode(mode: com.orbin.core.model.SyncViewMode) = update { repository.setSyncViewMode(mode) }

        fun setSwipeSettings(settings: com.orbin.core.model.SwipeSettings) =
            update { repository.setSwipeSettings(settings) }

        fun setThreadReadingSettings(settings: com.orbin.core.model.ThreadReadingSettings) =
            update { repository.setThreadReadingSettings(settings) }

        fun setSyncNavigationStyle(style: com.orbin.core.model.SyncNavigationStyle) =
            update {
                repository.setSyncNavigationStyle(style)
            }

        fun setSyncFabAction(action: com.orbin.core.model.SyncFabAction) =
            update {
                repository.setSyncFabAction(action)
            }

        fun setSyncDynamicColor(enabled: Boolean) = update { repository.setSyncDynamicColor(enabled) }

        fun setHideBarsOnScroll(enabled: Boolean) = update { repository.setHideBarsOnScroll(enabled) }

        fun setBackOpensDrawer(enabled: Boolean) = update { repository.setBackOpensDrawer(enabled) }

        fun setAndroidReaderSettings(settings: com.orbin.core.model.AndroidReaderSettings) =
            update { repository.setAndroidReaderSettings(settings) }

        fun updateAndroidReader(
            transform: com.orbin.core.model.AndroidReaderSettings.() -> com.orbin.core.model.AndroidReaderSettings,
        ) {
            val current = settings.value.androidReader
            setAndroidReaderSettings(current.transform())
        }

        fun setTintedMediaBackground(enabled: Boolean) = update { repository.setTintedMediaBackground(enabled) }

        fun setMediaPreload(preload: com.orbin.core.model.MediaPreload) = update { repository.setMediaPreload(preload) }

        fun setMarkReadOnScroll(enabled: Boolean) = update { repository.setMarkReadOnScroll(enabled) }

        fun setPeekMediaOnLongPress(enabled: Boolean) = update { repository.setPeekMediaOnLongPress(enabled) }

        fun setCardAutoplay(mode: com.orbin.core.model.CardAutoplayMode) = update { repository.setCardAutoplay(mode) }

        fun setNightSchedule(schedule: com.orbin.core.model.NightSchedule) =
            update { repository.setNightSchedule(schedule) }

        /** A picked color (0xAARRGGBB), or null to go back to the accent theme. */
        fun setCustomColor(argb: Long?) = update { repository.setCustomColor(argb) }

        fun setReaderFonts(fonts: com.orbin.core.model.ReaderFonts) = update { repository.setReaderFonts(fonts) }

        /** Saves the current look under [name]; a saved theme of the same name is replaced. */
        fun saveCurrentTheme(name: String) =
            update {
                val current = repository.settings.first()
                val theme = ThemeSharing.current(current, name)
                repository.setSavedThemes(ThemeSharing.withSaved(current.savedThemes, theme))
                _themeMessage.value = "Saved \u201c${theme.name}\u201d"
            }

        /** Applies a pasted theme and keeps it with the saved ones; says so when the text is not a theme. */
        fun importTheme(raw: String) =
            update {
                val theme = ThemeSharing.parse(raw)
                if (theme == null) {
                    _themeMessage.value = "That text isn\u2019t an Orbin theme"
                } else {
                    applyTheme(theme)
                    repository.setSavedThemes(ThemeSharing.withSaved(repository.settings.first().savedThemes, theme))
                    _themeMessage.value = "Imported \u201c${theme.name}\u201d"
                }
            }

        fun applySavedTheme(theme: com.orbin.uisync.theme.ReaderThemeConfig) = update { applyTheme(theme) }

        fun removeSavedTheme(theme: com.orbin.uisync.theme.ReaderThemeConfig) =
            update {
                repository.setSavedThemes(
                    repository.settings
                        .first()
                        .savedThemes
                        .filterNot { ThemeSharing.parse(it)?.name == theme.name },
                )
            }

        fun clearThemeMessage() {
            _themeMessage.value = null
        }

        private suspend fun applyTheme(theme: com.orbin.uisync.theme.ReaderThemeConfig) {
            val applied = ThemeSharing.applied(theme)
            repository.setAmoled(applied.amoled)
            repository.setSyncDynamicColor(applied.dynamicColor)
            repository.setAccentTheme(applied.accent)
            repository.setCustomColor(applied.customColorArgb)
            repository.setReaderFonts(applied.fonts)
        }

        fun setApolloSwipeConfig(config: com.orbin.core.model.ApolloSwipeConfig) =
            update {
                repository.setApolloSwipeConfig(config)
            }

        fun refreshImageCacheUsage() =
            update {
                _imageCacheUsageBytes.value = imageCacheRepository.usageBytes()
            }

        fun clearImageCache() =
            update {
                imageCacheRepository.clear()
                _imageCacheUsageBytes.value = imageCacheRepository.usageBytes()
            }

        fun refreshVideoCacheUsage() =
            update {
                _videoCacheUsageBytes.value = videoCacheRepository.usageBytes()
            }

        /** Cache-only action: never mutates browsing, transfers, or owned saved-media metadata. */
        fun clearMediaCache(onComplete: (Boolean) -> Unit = {}) =
            update {
                var cleared = true
                listOf<suspend () -> Unit>(imageCacheRepository::clear, videoCacheRepository::clear).forEach { clear ->
                    try {
                        clear()
                    } catch (failure: CancellationException) {
                        throw failure
                    } catch (_: Exception) {
                        cleared = false
                    }
                }
                _imageCacheUsageBytes.value = imageCacheRepository.usageBytes()
                _videoCacheUsageBytes.value = videoCacheRepository.usageBytes()
                onComplete(cleared)
            }

        fun clearVideoCache() =
            update {
                videoCacheRepository.clear()
                _videoCacheUsageBytes.value = videoCacheRepository.usageBytes()
            }

        fun setBiometricLock(enabled: Boolean) = update { repository.setBiometricLockEnabled(enabled) }

        fun setScreenPrivacy(enabled: Boolean) = update { repository.setScreenPrivacyEnabled(enabled) }

        fun setDohProvider(provider: DohProvider) = update { repository.setDohProvider(provider) }

        fun setSaveSearchHistory(enabled: Boolean) = update { repository.setSaveSearchHistory(enabled) }

        fun setSaveBrowsingHistory(enabled: Boolean) = update { repository.setSaveBrowsingHistory(enabled) }

        internal fun clearLocalActivity(onComplete: (Set<ActivityClearPart>) -> Unit = {}) =
            update {
                val failed = linkedSetOf<ActivityClearPart>()

                suspend fun runStep(
                    part: ActivityClearPart,
                    block: suspend () -> Unit,
                ) {
                    try {
                        block()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (
                        @Suppress("TooGenericExceptionCaught") _: Throwable,
                    ) {
                        failed += part
                    }
                }
                runStep(ActivityClearPart.HISTORY) { historyRepository.clear() }
                runStep(ActivityClearPart.READING) { threadMemoryRepository.clear() }
                runStep(ActivityClearPart.SEARCHES) { searchRepository.clearRecentQueries() }
                runStep(ActivityClearPart.DOWNLOADS) { downloadRepository.clearHistory() }
                runStep(ActivityClearPart.WEB_SEARCH) { webSearchDataRepository.clear() }
                runStep(ActivityClearPart.IMAGES) {
                    imageCacheRepository.clear()
                    _imageCacheUsageBytes.value = imageCacheRepository.usageBytes()
                }
                runStep(ActivityClearPart.VIDEOS) {
                    videoCacheRepository.clear()
                    _videoCacheUsageBytes.value = videoCacheRepository.usageBytes()
                }
                onComplete(failed)
            }

        fun exportBackup(
            appVersionName: String,
            sink: suspend (String) -> Unit,
        ) = update {
            _backupStatus.value =
                runCatching { sink(backupService.exportToJson(appVersionName)) }
                    .onFailure { if (it is CancellationException) throw it }
                    .fold(
                        onSuccess = { BackupStatus.Exported },
                        onFailure = { BackupStatus.Failed("Could not write the backup file") },
                    )
        }

        fun importBackup(source: suspend () -> String) =
            update {
                _backupStatus.value =
                    runCatching { source() }
                        .mapCatching { backupService.importFromJson(it).getOrThrow() }
                        .onFailure { if (it is CancellationException) throw it }
                        .fold(
                            onSuccess = { BackupStatus.Imported(it) },
                            onFailure = { BackupStatus.Failed("That file is not a valid Orbin backup") },
                        )
            }

        fun exportBackupArchive(
            appVersionName: String,
            sink: suspend (String) -> Unit,
        ) = update {
            _backupStatus.value =
                runCatching {
                    val file = backupService.createArchive(appVersionName)
                    try {
                        sink(file)
                    } finally {
                        backupService.discardArchive(file)
                    }
                }.onFailure { if (it is CancellationException) throw it }.fold(
                    onSuccess = { BackupStatus.Exported },
                    onFailure = { BackupStatus.Failed("Could not write the backup file") },
                )
        }

        fun importBackupArchive(source: suspend () -> String) =
            update {
                _backupStatus.value =
                    runCatching {
                        val file = source()
                        try {
                            backupService.importFromFile(file).getOrThrow()
                        } finally {
                            backupService.discardArchive(file)
                        }
                    }.onFailure { if (it is CancellationException) throw it }.fold(
                        onSuccess = { BackupStatus.Imported(it) },
                        onFailure = { BackupStatus.Failed("That file is not a valid Orbin backup") },
                    )
            }

        fun checkForUpdate(currentVersionName: String) =
            update {
                _updateCheck.value = UpdateCheckState.Checking
                _updateCheck.value =
                    when (val result = updateRepository.checkForUpdate(currentVersionName)) {
                        is OrbinResult.Success -> {
                            // A newer release opens the same in-app update dialog the launch check does.
                            (result.data as? UpdateStatus.Available)?.let(appUpdater::offer)
                            UpdateCheckState.Result(result.data)
                        }
                        is OrbinResult.Failure -> UpdateCheckState.Failed(result.error.message)
                    }
            }

        fun clearBackupStatus() {
            _backupStatus.value = null
        }

        fun clearUpdateCheck() {
            _updateCheck.value = UpdateCheckState.Idle
        }

        private fun update(block: suspend () -> Unit) {
            viewModelScope.launch { block() }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val BYTES_PER_MIB = 1024L * 1024L
        }
    }

private object EmptyImageCacheRepository : ImageCacheRepository {
    override suspend fun usageBytes(): Long = 0L

    override suspend fun clear() = Unit
}

private object EmptyVideoCacheRepository : VideoCacheRepository {
    override suspend fun usageBytes(): Long = 0L

    override suspend fun clear() = Unit

    override suspend fun clearExceptOpenVideos() = Unit

    override suspend fun setMaxCacheBytes(bytes: Long) = Unit
}

private object EmptyWebSearchDataRepository : WebSearchDataRepository {
    override suspend fun clear() = Unit
}

sealed interface BackupStatus {
    data object Exported : BackupStatus

    data class Imported(
        val summary: BackupSummary,
    ) : BackupStatus

    data class Failed(
        val message: String,
    ) : BackupStatus
}

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState

    data object Checking : UpdateCheckState

    data class Result(
        val status: UpdateStatus,
    ) : UpdateCheckState

    data class Failed(
        val message: String,
    ) : UpdateCheckState
}
