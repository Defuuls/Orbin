package com.orbin.ios

import com.orbin.core.model.AccentStrength
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.BoardId
import com.orbin.core.model.BoardOverrideSettings
import com.orbin.core.model.CardAutoplayMode
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.MAX_CARD_IMAGE_SHARE_PERCENT
import com.orbin.core.model.MAX_DIM_OVERLAY_LEVEL
import com.orbin.core.model.MIN_CARD_IMAGE_SHARE_PERCENT
import com.orbin.core.model.NsfwMode
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.ProviderId
import com.orbin.core.model.StickyThreadsMode
import com.orbin.core.model.SyncViewMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import platform.Foundation.NSUserDefaults

/**
 * Swift bridge for the native interface's Settings tab: publishes every shared setting as
 * [NativeSettingSection]s and writes changes through the same store the full Orbin settings use.
 */
private const val DISARM_TIMEOUT_MS = 4_000L

@Suppress("TooManyFunctions")
object NativeSettingsController {
    private val reader by lazy {
        ReaderSettings(
            AppGraph.settingsStore,
            AppGraph.history,
            AppGraph.scope,
            downloadDao = AppGraph.downloadDao,
            threadMemory = AppGraph.threadMemory,
        )
    }
    private val backup by lazy {
        ensureNativeUiAppStarted()
        nativeUiBackup()
    }
    private val cloudSync by lazy {
        ensureNativeUiAppStarted()
        nativeUiCloudSync()
    }
    private val actions by lazy {
        NativeSettings(
            reader = reader,
            setAppLock = { on ->
                AppGraph.scope.launch {
                    // Turning the lock on needs the owner, exactly as the full settings ask.
                    if (!on || DeviceOwnerAuthenticator().authenticate() == AuthResult.Success) {
                        AppGraph.settingsStore.setBiometricLockEnabled(on)
                    }
                }
            },
            exportBackup = { backup.export() },
            importBackup = { backup.import() },
            setCloudSyncEnabled = { enabled -> cloudSync.setEnabled(enabled) },
            syncCloudNow = { cloudSync.syncNow() },
            deleteCloudData = { cloudSync.deleteCloudData() },
        )
    }
    private var latest: AppSettings? = null
    private var latestBackup: BackupState = BackupState.Idle
    private var latestCloudSync: CloudSyncState? = null
    private var listener: ((List<NativeSettingSection>) -> Unit)? = null
    private var appearanceListener: ((String, Boolean, String) -> Unit)? = null
    private var displayListener: ((Boolean, Boolean, String, String) -> Unit)? = null
    private var flatSettingsListener: ((NativeFlatSettings) -> Unit)? = null
    private var job: Job? = null
    private var appearanceJob: Job? = null
    private var displayJob: Job? = null
    private var flatSettingsJob: Job? = null
    private var boardOverrideJob: Job? = null
    private var disarmJob: Job? = null

    /** Calls [onChange] now and after every settings change until [stopObserving]. */
    fun observe(onChange: (List<NativeSettingSection>) -> Unit) {
        listener = onChange
        job?.cancel()
        cloudSync.onForeground()
        job =
            AppGraph.scope.launch {
                combine(
                    AppGraph.settingsStore.settings,
                    backup.state,
                    cloudSync.state,
                ) { settings, backupState, cloudState ->
                    Triple(settings, backupState, cloudState)
                }.collect { (settings, backupState, cloudState) ->
                    latest = settings
                    latestBackup = backupState
                    latestCloudSync = cloudState
                    publish()
                }
            }
    }

    /** Calls [onChange] with `(themeMode, amoled, accentTheme)` whenever appearance settings change. */
    fun observeAppearance(onChange: (String, Boolean, String) -> Unit) {
        appearanceListener = onChange
        appearanceJob?.cancel()
        appearanceJob =
            AppGraph.scope.launch {
                AppGraph.settingsStore.settings
                    .map { Triple(it.themeMode.name, it.amoled, it.accentTheme.name) }
                    .distinctUntilChanged()
                    .collect { (themeMode, amoled, accentTheme) ->
                        appearanceListener?.invoke(themeMode, amoled, accentTheme)
                    }
            }
    }

    /** Calls [onChange] with `(compactPosts, largeCards, commentTheme, textSize)` whenever display prefs change. */
    fun observeDisplay(onChange: (Boolean, Boolean, String, String) -> Unit) {
        displayListener = onChange
        displayJob?.cancel()
        displayJob =
            AppGraph.scope.launch {
                AppGraph.settingsStore.settings
                    .map {
                        (it.iosCompactPosts to it.iosLargeCards) to (it.iosCommentTheme to it.iosTextSize)
                    }.distinctUntilChanged()
                    .collect { (flags, strings) ->
                        displayListener?.invoke(
                            flags.first,
                            flags.second,
                            strings.first,
                            strings.second,
                        )
                    }
            }
    }

    fun setIosDisplayPreferences(
        compactPosts: Boolean,
        largeCards: Boolean,
        commentTheme: String,
        textSize: String,
    ) {
        AppGraph.scope.launch {
            AppGraph.settingsStore.setIosDisplayPreferences(compactPosts, largeCards, commentTheme, textSize)
        }
    }

    fun stopObserving() {
        job?.cancel()
        job = null
        disarmJob?.cancel()
        disarmJob = null
        listener = null
        actions.disarm()
    }

    fun toggle(id: String) {
        val settings = latest ?: return
        val wasArmed = actions.clearArmed || actions.cloudDeleteArmed
        if (actions.activate(id, settings, latestCloudSync)) {
            val isNowArmed = actions.clearArmed || actions.cloudDeleteArmed
            if (isNowArmed) {
                disarmJob?.cancel()
                disarmJob =
                    AppGraph.scope.launch {
                        kotlinx.coroutines.delay(DISARM_TIMEOUT_MS)
                        actions.disarm()
                        publish()
                    }
                Haptics.light()
            } else {
                disarmJob?.cancel()
                disarmJob = null
                if (id == SettingIds.CLEAR_ACTIVITY) {
                    NSUserDefaults.standardUserDefaults.removeObjectForKey("orbin.native.hiddenThreads")
                    NSUserDefaults.standardUserDefaults.removeObjectForKey("orbin.native.selectedThreadId")
                    NativeUiThreads.clear()
                    platform.Foundation.NSNotificationCenter.defaultCenter.postNotificationName(
                        "OrbinClearNativeCaches",
                        `object` = null,
                    )
                    AppGraph.scope.launch { clearNativeVideoCache() }
                }
                if (wasArmed) Haptics.success() else Haptics.light()
            }
            publish()
        }
    }

    fun select(
        id: String,
        index: Int,
    ) {
        val settings = latest ?: return
        if (actions.select(id, index, settings)) {
            Haptics.light()
            publish()
        }
    }

    fun observeFlatSettings(onChange: (NativeFlatSettings) -> Unit) {
        flatSettingsListener = onChange
        flatSettingsJob?.cancel()
        flatSettingsJob =
            AppGraph.scope.launch {
                AppGraph.settingsStore.settings
                    .map { it.toNativeFlat() }
                    .distinctUntilChanged()
                    .collect { flatSettingsListener?.invoke(it) }
            }
    }

    fun setThemeMode(mode: String) {
        AppThemeMode.entries.firstOrNull { it.name == mode }?.let { target ->
            AppGraph.scope.launch { AppGraph.settingsStore.setThemeMode(target) }
        }
    }

    fun setAmoled(enabled: Boolean) {
        AppGraph.scope.launch { AppGraph.settingsStore.setAmoled(enabled) }
    }

    fun setSnapToCards(enabled: Boolean) {
        AppGraph.scope.launch { AppGraph.settingsStore.setSnapToCards(enabled) }
    }

    fun setFlingSkipsCards(enabled: Boolean) {
        AppGraph.scope.launch { AppGraph.settingsStore.setFlingSkipsCards(enabled) }
    }

    fun setSnapAnimationSpeed(speed: Float) {
        AppGraph.scope.launch { AppGraph.settingsStore.setSnapAnimationSpeed(speed) }
    }

    fun setNsfwMode(mode: String) {
        NsfwMode.entries.firstOrNull { it.name == mode }?.let { target ->
            AppGraph.scope.launch { AppGraph.settingsStore.setNsfwMode(target) }
        }
    }

    fun setDimOverlayLevel(level: Float) {
        AppGraph.scope.launch { AppGraph.settingsStore.setDimOverlayLevel(level.coerceIn(0f, MAX_DIM_OVERLAY_LEVEL)) }
    }

    fun setRoundedCorners(enabled: Boolean) {
        AppGraph.scope.launch { AppGraph.settingsStore.setRoundedCorners(enabled) }
    }

    /** -1 = follow system, 0 = off, 1 = on. */
    fun setReduceMotionMode(mode: Int) {
        val override =
            when (mode) {
                0 -> false
                1 -> true
                else -> null
            }
        AppGraph.scope.launch { AppGraph.settingsStore.setReduceMotionOverride(override) }
    }

    fun setCardImageSharePercent(percent: Int) {
        AppGraph.scope.launch {
            AppGraph.settingsStore.setCardImageSharePercent(
                percent.coerceIn(MIN_CARD_IMAGE_SHARE_PERCENT, MAX_CARD_IMAGE_SHARE_PERCENT),
            )
        }
    }

    fun setStickyThreadsMode(mode: String) {
        StickyThreadsMode.entries.firstOrNull { it.name == mode }?.let { target ->
            AppGraph.scope.launch { AppGraph.settingsStore.setStickyThreadsMode(target) }
        }
    }

    fun setAutoCollapseDepth(depth: Int) {
        AppGraph.scope.launch { AppGraph.settingsStore.setAutoCollapseDepth(depth.coerceAtLeast(0)) }
    }

    fun setWatchedArchiveDays(days: Int) {
        AppGraph.scope.launch { AppGraph.settingsStore.setWatchedArchiveDays(days.coerceAtLeast(1)) }
    }

    fun setHistoryRetentionDays(days: Int) {
        AppGraph.scope.launch { AppGraph.settingsStore.setHistoryRetentionDays(days.coerceAtLeast(1)) }
    }

    fun setSunsetSunriseTheme(enabled: Boolean) {
        AppGraph.scope.launch { AppGraph.settingsStore.setSunsetSunriseTheme(enabled) }
    }

    fun setAccentStrength(strength: String) {
        AccentStrength.entries.firstOrNull { it.name == strength }?.let { target ->
            AppGraph.scope.launch { AppGraph.settingsStore.setAccentStrength(target) }
        }
    }

    fun setDeveloperOverlay(enabled: Boolean) {
        AppGraph.scope.launch { AppGraph.settingsStore.setDeveloperOverlay(enabled) }
    }

    fun setOnboardingCompleted(completed: Boolean) {
        AppGraph.scope.launch { AppGraph.settingsStore.setOnboardingCompleted(completed) }
    }

    fun setPlaybackDefaults(
        autoplay: Boolean,
        startMuted: Boolean,
        loopVideos: Boolean,
    ) {
        AppGraph.scope.launch {
            val current =
                AppGraph.settingsStore.settings
                    .first()
                    .playbackPreferences.defaults
            AppGraph.settingsStore.setPlaybackSettings(
                PlaybackScope(),
                current.copy(autoplay = autoplay, startMuted = startMuted, loopVideos = loopVideos),
            )
        }
    }

    @Suppress("CyclomaticComplexMethod")
    fun resetSection(sectionId: String) {
        AppGraph.scope.launch {
            val d = AppSettings.Default
            when (sectionId) {
                "appearance" -> {
                    AppGraph.settingsStore.setThemeMode(d.themeMode)
                    AppGraph.settingsStore.setAmoled(d.amoled)
                    AppGraph.settingsStore.setSunsetSunriseTheme(d.sunsetSunriseTheme)
                    AppGraph.settingsStore.setAccentStrength(d.accentStrength)
                    AppGraph.settingsStore.setRoundedCorners(d.roundedCorners)
                    AppGraph.settingsStore.setDimOverlayLevel(d.dimOverlayLevel)
                }
                "feed" -> {
                    AppGraph.settingsStore.setSnapToCards(d.snapToCards)
                    AppGraph.settingsStore.setFlingSkipsCards(d.flingSkipsCards)
                    AppGraph.settingsStore.setSnapAnimationSpeed(d.snapAnimationSpeed)
                    AppGraph.settingsStore.setCardImageSharePercent(d.cardImageSharePercent)
                    AppGraph.settingsStore.setStickyThreadsMode(d.stickyThreadsMode)
                }
                "threads" -> {
                    AppGraph.settingsStore.setAutoCollapseDepth(d.autoCollapseDepth)
                    AppGraph.settingsStore.setSwipeAnywhereToGoBack(d.swipeAnywhereToGoBack)
                    AppGraph.settingsStore.setOpenThreadComments(d.openThreadComments)
                }
                "media" -> {
                    AppGraph.settingsStore.setPlaybackSettings(PlaybackScope(), d.playbackPreferences.defaults)
                    AppGraph.settingsStore.setNsfwMode(d.nsfwMode)
                    AppGraph.settingsStore.setCoverViolentMedia(d.coverViolentMedia)
                }
                "gestures" -> {
                    AppGraph.settingsStore.setSwipeSettings(d.swipeSettings)
                    AppGraph.settingsStore.setSwipeAnywhereToGoBack(d.swipeAnywhereToGoBack)
                }
                "accessibility" -> {
                    AppGraph.settingsStore.setReduceMotionOverride(d.reduceMotionOverride)
                    AppGraph.settingsStore.setIosDisplayPreferences(
                        d.iosCompactPosts,
                        d.iosLargeCards,
                        d.iosCommentTheme,
                        d.iosTextSize,
                    )
                }
                "saved" -> {
                    AppGraph.settingsStore.setWatchedArchiveDays(d.watchedArchiveDays)
                    AppGraph.settingsStore.setHistoryRetentionDays(d.historyRetentionDays)
                    AppGraph.settingsStore.setPrivateSavedFiles(d.privateSavedFiles)
                    AppGraph.settingsStore.setAskBeforePhotos(d.askBeforePhotos)
                }
                "privacy" -> {
                    AppGraph.settingsStore.setBiometricLockEnabled(d.biometricLockEnabled)
                    AppGraph.settingsStore.setScreenPrivacyEnabled(d.screenPrivacyEnabled)
                    AppGraph.settingsStore.setHistorySessionOnly(d.historySessionOnly)
                    AppGraph.settingsStore.setSaveSearchHistory(d.saveSearchHistory)
                    AppGraph.settingsStore.setSaveBrowsingHistory(d.saveBrowsingHistory)
                    AppGraph.settingsStore.setStrictDohEnabled(d.strictDohEnabled)
                    AppGraph.settingsStore.setDohProvider(d.dohProvider)
                }
                "developer" -> {
                    AppGraph.settingsStore.setDeveloperOverlay(d.developerOverlay)
                }
            }
        }
    }

    fun observeBoardOverride(
        providerId: String,
        boardCode: String,
        onChange: (NativeBoardOverride?) -> Unit,
    ) {
        boardOverrideJob?.cancel()
        boardOverrideJob =
            AppGraph.scope.launch {
                AppGraph.boardPreferences
                    .observeBoardOverride(ProviderId(providerId), BoardId(boardCode))
                    .distinctUntilChanged()
                    .collect { override ->
                        onChange(override?.toNative())
                    }
            }
    }

    fun setBoardOverride(
        providerId: String,
        boardCode: String,
        cardLayout: String?,
        defaultSort: String?,
        nsfwMode: String?,
        cardAutoplay: String?,
        autoCollapseDepth: Int,
    ) {
        AppGraph.scope.launch {
            val settings =
                BoardOverrideSettings(
                    enabled = true,
                    cardLayout = cardLayout?.let { name -> SyncViewMode.entries.firstOrNull { it.name == name } },
                    defaultSort = defaultSort?.let { name -> CatalogSort.entries.firstOrNull { it.name == name } },
                    nsfwMode = nsfwMode?.let { name -> NsfwMode.entries.firstOrNull { it.name == name } },
                    cardAutoplay =
                        cardAutoplay?.let { name ->
                            CardAutoplayMode.entries.firstOrNull { it.name == name }
                        },
                    autoCollapseDepth = autoCollapseDepth.takeIf { it >= 0 },
                )
            AppGraph.boardPreferences.setBoardOverride(ProviderId(providerId), BoardId(boardCode), settings)
        }
    }

    fun useGlobalBoardSettings(
        providerId: String,
        boardCode: String,
    ) {
        AppGraph.scope.launch {
            AppGraph.boardPreferences.setBoardOverride(ProviderId(providerId), BoardId(boardCode), null)
        }
    }

    private fun publish() {
        val settings = latest ?: return
        listener?.invoke(
            actions.sections(
                settings = settings,
                version = AppVersion(AppGraph.appVersion, AppGraph.appBuild),
                backup = latestBackup,
                cloudSync = latestCloudSync,
            ),
        )
    }
}

data class NativeFlatSettings(
    val themeMode: String,
    val amoled: Boolean,
    val accentTheme: String,
    val snapToCards: Boolean,
    val flingSkipsCards: Boolean,
    val snapAnimationSpeed: Float,
    val nsfwMode: String,
    val dimOverlayLevel: Float,
    val roundedCorners: Boolean,
    val reduceMotionMode: Int,
    val cardImageSharePercent: Int,
    val stickyThreadsMode: String,
    val autoCollapseDepth: Int,
    val watchedArchiveDays: Int,
    val historyRetentionDays: Int,
    val sunsetSunriseTheme: Boolean,
    val accentStrength: String,
    val developerOverlay: Boolean,
    val onboardingCompleted: Boolean,
    val startMuted: Boolean,
    val loopVideos: Boolean,
    val autoplay: Boolean,
    val coverViolentMedia: Boolean,
    val strictDohEnabled: Boolean,
    val openLinksInApp: Boolean,
)

data class NativeBoardOverride(
    val enabled: Boolean,
    val cardLayout: String?,
    val defaultSort: String?,
    val nsfwMode: String?,
    val cardAutoplay: String?,
    val autoCollapseDepth: Int,
)

private fun AppSettings.toNativeFlat(): NativeFlatSettings =
    NativeFlatSettings(
        themeMode = themeMode.name,
        amoled = amoled,
        accentTheme = accentTheme.name,
        snapToCards = snapToCards,
        flingSkipsCards = flingSkipsCards,
        snapAnimationSpeed = snapAnimationSpeed,
        nsfwMode = nsfwMode.name,
        dimOverlayLevel = dimOverlayLevel,
        roundedCorners = roundedCorners,
        reduceMotionMode =
            when (reduceMotionOverride) {
                false -> 0
                true -> 1
                null -> -1
            },
        cardImageSharePercent = cardImageSharePercent,
        stickyThreadsMode = stickyThreadsMode.name,
        autoCollapseDepth = autoCollapseDepth,
        watchedArchiveDays = watchedArchiveDays,
        historyRetentionDays = historyRetentionDays,
        sunsetSunriseTheme = sunsetSunriseTheme,
        accentStrength = accentStrength.name,
        developerOverlay = developerOverlay,
        onboardingCompleted = onboardingCompleted,
        startMuted = playbackPreferences.defaults.startMuted,
        loopVideos = playbackPreferences.defaults.loopVideos,
        autoplay = playbackPreferences.defaults.autoplay,
        coverViolentMedia = coverViolentMedia,
        strictDohEnabled = strictDohEnabled,
        openLinksInApp = openLinksInApp,
    )

private fun BoardOverrideSettings.toNative(): NativeBoardOverride =
    NativeBoardOverride(
        enabled = enabled,
        cardLayout = cardLayout?.name,
        defaultSort = defaultSort?.name,
        nsfwMode = nsfwMode?.name,
        cardAutoplay = cardAutoplay?.name,
        autoCollapseDepth = autoCollapseDepth ?: -1,
    )
