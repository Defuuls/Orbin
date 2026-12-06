package com.orbin.ios

import com.orbin.core.model.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSUserDefaults
import kotlin.concurrent.Volatile

/**
 * Swift bridge for the native interface's Settings tab: publishes every shared setting as
 * [NativeSettingSection]s and writes changes through the same store the full Orbin settings use.
 */
private const val DISARM_TIMEOUT_MS = 4_000L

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
                AppGraph.scope.launch(Dispatchers.Default) {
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

    @Volatile
    private var latest: AppSettings? = null

    @Volatile
    private var latestBackup: BackupState = BackupState.Idle

    @Volatile
    private var latestCloudSync: CloudSyncState? = null

    @Volatile
    private var listener: ((List<NativeSettingSection>) -> Unit)? = null

    @Volatile
    private var appearanceListener: ((String, Boolean, String) -> Unit)? = null

    @Volatile
    private var displayListener: ((Boolean, Boolean, String, String) -> Unit)? = null

    private var job: Job? = null
    private var appearanceJob: Job? = null
    private var displayJob: Job? = null
    private var disarmJob: Job? = null

    /** Calls [onChange] now and after every settings change until [stopObserving]. */
    fun observe(onChange: (List<NativeSettingSection>) -> Unit) {
        listener = onChange
        job?.cancel()
        cloudSync.onForeground()
        job =
            AppGraph.scope.launch(Dispatchers.Default) {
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
                    publishOnMain(settings, backupState, cloudState)
                }
            }
    }

    /** Calls [onChange] with `(themeMode, amoled, accentTheme)` whenever appearance settings change. */
    fun observeAppearance(onChange: (String, Boolean, String) -> Unit) {
        appearanceListener = onChange
        appearanceJob?.cancel()
        appearanceJob =
            AppGraph.scope.launch(Dispatchers.Default) {
                AppGraph.settingsStore.settings
                    .map { Triple(it.themeMode.name, it.amoled, it.accentTheme.name) }
                    .distinctUntilChanged()
                    .collect { (themeMode, amoled, accentTheme) ->
                        withContext(Dispatchers.Main) {
                            appearanceListener?.invoke(themeMode, amoled, accentTheme)
                        }
                    }
            }
    }

    /** Calls [onChange] with `(compactPosts, largeCards, commentTheme, textSize)` whenever display prefs change. */
    fun observeDisplay(onChange: (Boolean, Boolean, String, String) -> Unit) {
        displayListener = onChange
        displayJob?.cancel()
        displayJob =
            AppGraph.scope.launch(Dispatchers.Default) {
                AppGraph.settingsStore.settings
                    .map {
                        (it.iosCompactPosts to it.iosLargeCards) to (it.iosCommentTheme to it.iosTextSize)
                    }.distinctUntilChanged()
                    .collect { (flags, strings) ->
                        withContext(Dispatchers.Main) {
                            displayListener?.invoke(
                                flags.first,
                                flags.second,
                                strings.first,
                                strings.second,
                            )
                        }
                    }
            }
    }

    fun setIosDisplayPreferences(
        compactPosts: Boolean,
        largeCards: Boolean,
        commentTheme: String,
        textSize: String,
    ) {
        AppGraph.scope.launch(Dispatchers.Default) {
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
                    AppGraph.scope.launch(Dispatchers.Default) {
                        kotlinx.coroutines.delay(DISARM_TIMEOUT_MS)
                        actions.disarm()
                        val currentSettings = latest ?: return@launch
                        publishOnMain(currentSettings, latestBackup, latestCloudSync)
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
                    AppGraph.scope.launch(Dispatchers.Default) { clearNativeVideoCache() }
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

    private fun publish() {
        val settings = latest ?: return
        listener?.invoke(buildSections(settings, latestBackup, latestCloudSync))
    }

    private suspend fun publishOnMain(
        settings: AppSettings,
        backupState: BackupState,
        cloudState: CloudSyncState?,
    ) {
        val sections = buildSections(settings, backupState, cloudState)
        withContext(Dispatchers.Main) {
            listener?.invoke(sections)
        }
    }

    private fun buildSections(
        settings: AppSettings,
        backupState: BackupState,
        cloudState: CloudSyncState?,
    ): List<NativeSettingSection> =
        actions.sections(
            settings = settings,
            version = AppVersion(AppGraph.appVersion, AppGraph.appBuild),
            backup = backupState,
            cloudSync = cloudState,
        )
}
