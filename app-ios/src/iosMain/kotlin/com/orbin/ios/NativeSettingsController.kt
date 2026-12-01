package com.orbin.ios

import com.orbin.core.model.AppSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import platform.Foundation.NSUserDefaults

/**
 * Swift bridge for the native interface's Settings tab: publishes every shared setting as
 * [NativeSettingSection]s and writes changes through the same store the full Orbin settings use.
 */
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
    private val actions by lazy {
        NativeSettings(reader) { on ->
            AppGraph.scope.launch {
                // Turning the lock on needs the owner, exactly as the full settings ask.
                if (!on || DeviceOwnerAuthenticator().authenticate() == AuthResult.Success) {
                    AppGraph.settingsStore.setBiometricLockEnabled(on)
                }
            }
        }
    }
    private var latest: AppSettings? = null
    private var listener: ((List<NativeSettingSection>) -> Unit)? = null
    private var appearanceListener: ((String, Boolean, String) -> Unit)? = null
    private var job: Job? = null
    private var appearanceJob: Job? = null

    /** Calls [onChange] now and after every settings change until [stopObserving]. */
    fun observe(onChange: (List<NativeSettingSection>) -> Unit) {
        listener = onChange
        job?.cancel()
        job =
            AppGraph.scope.launch {
                AppGraph.settingsStore.settings.collect { settings ->
                    latest = settings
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
                AppGraph.settingsStore.settings.collect { settings ->
                    appearanceListener?.invoke(
                        settings.themeMode.name,
                        settings.amoled,
                        settings.accentTheme.name,
                    )
                }
            }
    }

    fun stopObserving() {
        job?.cancel()
        job = null
        listener = null
        actions.disarm()
    }

    fun toggle(id: String) {
        val settings = latest ?: return
        if (actions.activate(id, settings)) {
            if (id == SettingIds.CLEAR_ACTIVITY && !actions.clearArmed) {
                NSUserDefaults.standardUserDefaults.removeObjectForKey("orbin.native.hiddenThreads")
            }
            Haptics.light()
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
        listener?.invoke(actions.sections(settings, AppVersion(AppGraph.appVersion, AppGraph.appBuild)))
    }
}
