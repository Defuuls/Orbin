package com.orbin.app

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.lifecycleScope
import com.orbin.app.navigation.Route
import com.orbin.app.redesign.AppServices
import com.orbin.app.redesign.AppServicesSource
import com.orbin.app.redesign.LocalAppServices
import com.orbin.app.routing.IntentRoute
import com.orbin.app.routing.parseRoute
import com.orbin.app.update.LocalDataNoticeDialog
import com.orbin.core.common.lock.AppLockController
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.secureRecentsForNsfw
import com.orbin.data.notification.NotificationLaunchToken
import com.orbin.domain.repository.DiagnosticsRepository
import com.orbin.domain.repository.VersionGuardRepository
import com.orbin.domain.repository.WhatsNewRepository
import com.orbin.ui.chrome.LocalWindowDirectory
import com.orbin.ui.chrome.LocalWindowId
import com.orbin.ui.chrome.WindowDirectory
import com.orbin.uinext.screens.SetupThemeOption
import com.orbin.uinext.screens.UpdateThemeConfig
import com.orbin.uinext.screens.WhatsNewOnUpdate
import com.orbin.uisync.input.VolumeKeyNavigation
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Single-activity host. Sets up the splash screen, edge-to-edge layout, and the Compose content,
 * theming the whole tree from persisted settings.
 */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject
    lateinit var appLockController: AppLockController

    /**
     * Built on first read. Constructing [AppServices] creates the video client, the DNS monitor,
     * the updater, backup and downloads; the redesigned routes are off, so a cold start must not
     * do that work until one of them asks.
     */
    @Inject
    lateinit var appServices: dagger.Lazy<AppServices>

    private val resolveAppServices = AppServicesSource { appServices.get() }

    @Inject
    lateinit var diagnosticsRepository: DiagnosticsRepository

    @Inject
    lateinit var versionGuardRepository: VersionGuardRepository

    @Inject
    lateinit var whatsNew: dagger.Lazy<WhatsNewRepository>

    @Inject
    lateinit var lockedExitCleanup: LockedExitCleanup

    /**
     * Registered eagerly: the safe-mode screen may be the very first thing composed, and a
     * launcher registered after the activity is started throws.
     */
    private val exportDiagnosticsLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            uri ?: return@registerForActivityResult
            lifecycleScope.launch {
                val report = diagnosticsRepository.exportReport()
                if (report == null) {
                    withContext(Dispatchers.IO) { runCatching { contentResolver.delete(uri, null, null) } }
                    android.widget.Toast
                        .makeText(
                            this@MainActivity,
                            "No diagnostic reports to export",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    return@launch
                }
                val wrote =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            contentResolver.openOutputStream(uri)?.use { it.write(report.toByteArray()) }
                            true
                        }.getOrDefault(false)
                    }
                if (!wrote) {
                    withContext(Dispatchers.IO) { runCatching { contentResolver.delete(uri, null, null) } }
                    android.widget.Toast
                        .makeText(this@MainActivity, "Failed to export diagnostics", android.widget.Toast.LENGTH_SHORT)
                        .show()
                }
            }
        }

    private var safeMode by mutableStateOf(false)
    private var safeModeDismissed by mutableStateOf(false)

    private var downgradeBlocked by mutableStateOf(false)

    private var pendingRoute by mutableStateOf<Route?>(null)
    private var pendingRouteConsumed = false

    private var relockOnResume by mutableStateOf(false)
    private var unlocked by mutableStateOf(false)
    private var biometricLockActive = false
    private var authenticationInProgress by mutableStateOf(false)
    private var activeBiometricPrompt: BiometricPrompt? = null
    private var authTimeoutRunnable: Runnable? = null
    private var authenticationSession = 0
    private val mainHandler = Handler(Looper.getMainLooper())

    /** This activity is one window. A second activity keeps its own record. */
    private val windowDirectory = WindowDirectory()
    private val windowKey = "activity-${System.identityHashCode(this)}"

    /** The recovery UI shown when startup has been crash-looping. */
    @Composable
    private fun SafeMode() {
        SideEffect {
            setSecureContent(enabled = true)
        }
        SafeModeScreen(
            onExportDiagnostics = { exportDiagnostics() },
            onResetLocalData = {
                lifecycleScope.launch {
                    diagnosticsRepository.resetLocalData()
                    safeModeDismissed = true
                    safeMode = false
                }
            },
            onContinueAnyway = {
                safeModeDismissed = true
                safeMode = false
            },
        )
    }

    /** The dead end shown when this build is older than one that has already run here. */
    @Composable
    private fun DowngradeBlocked() {
        DowngradeBlockedScreen(
            currentVersionCode = versionGuardRepository.currentVersionCode(),
            highestVersionCode = versionGuardRepository.highestVersionCodeSeen(),
            onClose = { finish() },
        )
    }

    /**
     * A launch that stays up this long counts as working, clearing the crash-loop counter. Long
     * enough that a startup crash would already have happened, short enough that a user who waits
     * out one bad launch isn't held in safe mode afterwards.
     *
     * The downgrade high-water mark is raised by the same signal, and deliberately not at process
     * start: a build that crash-loops on startup would otherwise raise the mark on its way down,
     * blocking the working build the user came from and turning a bad release into an
     * unrecoverable one.
     */
    @Composable
    private fun MarkLaunchSucceededAfterDelay() {
        LaunchedEffect(Unit) {
            delay(LAUNCH_SUCCESS_DELAY_MILLIS)
            diagnosticsRepository.markLaunchSucceeded()
            versionGuardRepository.recordSuccessfulLaunch()
        }
    }

    private fun exportDiagnostics() {
        exportDiagnosticsLauncher.launch(DIAGNOSTICS_FILE_NAME)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            safeModeDismissed = savedInstanceState.getBoolean(KEY_SAFE_MODE_DISMISSED, false)
            unlocked = savedInstanceState.getBoolean(KEY_UNLOCKED, false)
            relockOnResume = savedInstanceState.getBoolean(KEY_RELOCK_ON_RESUME, false)
            pendingRouteConsumed = savedInstanceState.getBoolean(KEY_PENDING_ROUTE_CONSUMED, false)
        }
        // After super.onCreate: Hilt field injection for an @AndroidEntryPoint activity happens
        // there, so reading an injected dependency any earlier throws. Still before setContent,
        // which is all safe mode needs.
        safeMode = !safeModeDismissed && diagnosticsRepository.isCrashLooping()
        downgradeBlocked = versionGuardRepository.isDowngrade()
        // Fail-closed: keep FLAG_SECURE enabled from the very first frame until persisted
        // settings load and confirm screen security is disabled.
        setSecureContent(enabled = true)
        if (!pendingRouteConsumed) {
            handleIncomingIntent(intent)
        }

        setContent {
            ActivityRoot()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_SAFE_MODE_DISMISSED, safeModeDismissed)
        outState.putBoolean(KEY_UNLOCKED, unlocked)
        outState.putBoolean(KEY_RELOCK_ON_RESUME, relockOnResume)
        outState.putBoolean(KEY_PENDING_ROUTE_CONSUMED, pendingRouteConsumed)
    }

    /**
     * Publishes this window's size. A resize keeps the tab, the favourite, and the open item.
     * The catalog writes that open item into the same record.
     */
    @Composable
    private fun TrackWindow(
        directory: WindowDirectory,
        id: String,
    ) {
        val configuration = LocalConfiguration.current
        val width = configuration.screenWidthDp.dp
        val height = configuration.screenHeightDp.dp
        SideEffect {
            if (directory.session(id) == null) {
                directory.attach(id, width, height)
            } else {
                directory.resize(id, width, height)
            }
        }
    }

    @Composable
    private fun ActivityRoot() {
        // Ahead of safe mode: a build that must not run must not run, and safe mode's recovery
        // actions (resetting local data) would be the wrong thing to offer for a problem that
        // is not about local state at all.
        if (downgradeBlocked) {
            DowngradeBlocked()
            return
        }

        // Before the view model, the theme or anything else that reads local state: a crash
        // loop is most likely caused by that state, so safe mode must not depend on it.
        if (safeMode) {
            SafeMode()
            return
        }

        MarkLaunchSucceededAfterDelay()

        val viewModel: MainViewModel = hiltViewModel()
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        val settings = uiState.settings
        val ready = uiState.ready
        val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
        val shouldLock = uiState.shouldLock
        var previousShouldLock by remember { mutableStateOf<Boolean?>(null) }
        var unlockMessage by remember { mutableStateOf<String?>(null) }

        fun requestUnlock() {
            if (!shouldLock || authenticationInProgress) return
            authenticateToUnlock(
                onUnlocked = {
                    unlockMessage = null
                    unlocked = true
                },
                onAuthenticationError = { message ->
                    unlockMessage = message
                },
                onAuthenticationFailed = {
                    unlockMessage = getString(R.string.lock_error_not_recognized)
                },
            )
        }

        RequestNotificationPermissionWhenUnlocked(
            ready = ready,
            shouldLock = shouldLock,
            unlocked = unlocked,
        )
        SideEffect {
            biometricLockActive = shouldLock
        }

        // A "lock now" request from anywhere in the UI (e.g. the feed's failsafe button)
        // reuses the exact same re-lock path a background/foreground cycle takes: requesting
        // it when biometric lock isn't enabled is a no-op, same as it would be on resume.
        LaunchedEffect(Unit) {
            appLockController.lockRequests.collect { relockOnResume = true }
        }

        // BiometricPrompt silently fails to appear (no callback, no exception - just no
        // dialog) if authenticate() is called before the activity is genuinely RESUMED, which
        // a plain LaunchedEffect can't guarantee since Compose's first composition can run
        // before onResume finishes. Track the real lifecycle state so the prompt is only ever
        // requested once the activity has actually reached RESUMED.
        val lifecycleOwner = LocalLifecycleOwner.current
        val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()

        if (ready) {
            val enabledMidSession = previousShouldLock == false && shouldLock && !relockOnResume
            if (enabledMidSession && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)) {
                unlocked = true
            }
            previousShouldLock = shouldLock
        }

        LaunchedEffect(
            ready,
            shouldLock,
            relockOnResume,
            lifecycleState,
            settings.screenPrivacyEnabled,
            settings.secureRecentsForNsfw,
        ) {
            if (!ready) return@LaunchedEffect

            setSecureContent(enabled = shouldLock || settings.screenPrivacyEnabled || settings.secureRecentsForNsfw)

            if (shouldLock) {
                if (relockOnResume) {
                    relockOnResume = false
                    unlocked = false
                    unlockMessage = null
                }
                if (!unlocked && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)) {
                    requestUnlock()
                }
            } else {
                relockOnResume = false
                unlocked = false
                unlockMessage = null
            }
        }

        CompositionLocalProvider(
            LocalAppServices provides resolveAppServices,
            LocalWindowDirectory provides windowDirectory,
            LocalWindowId provides windowKey,
        ) {
            TrackWindow(windowDirectory, windowKey)
            AppContent(
                settings = settings,
                ready = ready,
                isOnline = isOnline,
                shouldLock = shouldLock,
                unlocked = unlocked,
                unlockMessage = unlockMessage,
                authenticationInProgress = authenticationInProgress,
                onRetryUnlock = { requestUnlock() },
                pendingRoute = pendingRoute,
                onPendingRouteHandled = {
                    pendingRoute = null
                    pendingRouteConsumed = true
                },
                onOnboardingCompleted = viewModel::onOnboardingCompleted,
                // Offered once the reader can see the app: never over onboarding or the lock screen.
                updateDialog = {
                    val visible = settings.onboardingCompleted && (!shouldLock || unlocked)
                    AppUpdateDialog(viewModel, visible)
                    val whatsNewRepo = whatsNew.get()
                    WhatsNewOnUpdate(
                        lastSeen = whatsNewRepo.lastSeen,
                        onSeen = whatsNewRepo::markSeen,
                        visible = visible,
                        themeConfig =
                            UpdateThemeConfig(
                                theme =
                                    when {
                                        settings.themeMode == AppThemeMode.SYSTEM -> SetupThemeOption.SYSTEM
                                        settings.themeMode == AppThemeMode.LIGHT -> SetupThemeOption.LIGHT
                                        settings.amoled -> SetupThemeOption.AMOLED
                                        else -> SetupThemeOption.DARK
                                    },
                                onThemeChange = { option ->
                                    when (option) {
                                        SetupThemeOption.SYSTEM -> viewModel.setTheme(AppThemeMode.SYSTEM, false)
                                        SetupThemeOption.LIGHT -> viewModel.setTheme(AppThemeMode.LIGHT, false)
                                        SetupThemeOption.DARK -> viewModel.setTheme(AppThemeMode.DARK, false)
                                        SetupThemeOption.AMOLED -> viewModel.setTheme(AppThemeMode.DARK, true)
                                    }
                                },
                            ),
                    )
                    LocalDataNoticeDialog(visible, onOpenSettings = { pendingRoute = Route.Settings })
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    /** An open thread can take the volume keys to step between posts (Settings → Volume keys). */
    @android.annotation.SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        VolumeKeyNavigation.onKeyEvent(event) || super.dispatchKeyEvent(event)

    override fun onStop() {
        cancelActiveAuthentication()
        super.onStop()
        if (!isChangingConfigurations) {
            com.orbin.domain.privacy.PrivacySession
                .forgetSession()
        }
        if (biometricLockActive && !isChangingConfigurations) {
            unlocked = false
            // Cancel defensively rather than relying on the system to always deliver a
            // cancellation callback before the activity fully stops — that race can leave
            // authenticationInProgress stuck true, which would silently block every future
            // unlock attempt (automatic and manual).
            relockOnResume = true
        }
        if (!isChangingConfigurations) lockedExitCleanup.onLeavingApp(lockEnabled = biometricLockActive)
    }

    override fun onDestroy() {
        windowDirectory.detach(windowKey)
        cancelActiveAuthentication()
        super.onDestroy()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        intent ?: return
        val route = intent.parseRoute { NotificationLaunchToken.matches(this, it) }
        pendingRoute =
            when (route) {
                is IntentRoute.Thread ->
                    Route.Thread(route.provider, route.board, route.thread, route.title)
                IntentRoute.FeedShortcut -> Route.NextFeed
                IntentRoute.DownloadsShortcut -> Route.Downloads
                IntentRoute.WatchedShortcut -> Route.Watched
                IntentRoute.BoardsShortcut -> Route.BoardGallery
                IntentRoute.Unknown -> return
            }
    }

    private fun authenticateToUnlock(
        onUnlocked: () -> Unit,
        onAuthenticationError: (String) -> Unit,
        onAuthenticationFailed: () -> Unit,
    ) {
        if (authenticationInProgress) return
        authenticationInProgress = true
        val session = ++authenticationSession

        // A strong biometric, or the device's own PIN, pattern or password as the backup when
        // there is no biometric or it is not recognised. Both go through the Keystore-backed
        // cipher below, so neither path unlocks on the prompt's callback alone.
        val authenticators =
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val canAuthenticate = BiometricManager.from(this).canAuthenticate(authenticators)
        if (canAuthenticate != BiometricManager.BIOMETRIC_SUCCESS) {
            finishAuthentication(session)
            onAuthenticationError(getString(R.string.lock_biometric_unavailable))
            return
        }

        val cipher =
            runCatching { AppLockCrypto.createUnlockCipher() }
                .getOrElse {
                    // Enrolled biometrics changed since the key was created; the old key is
                    // permanently invalidated. Drop it so a fresh one is generated (and gated by
                    // the current enrollment) on the next attempt.
                    AppLockCrypto.invalidate()
                    finishAuthentication(session)
                    onAuthenticationError(getString(R.string.lock_error_canceled))
                    return
                }

        authTimeoutRunnable?.let(mainHandler::removeCallbacks)
        val timeout =
            Runnable {
                val promptToCancel = activeBiometricPrompt
                if (finishAuthentication(session)) {
                    promptToCancel?.cancelAuthentication()
                    onAuthenticationError(getString(R.string.lock_error_timeout))
                }
            }
        authTimeoutRunnable = timeout
        mainHandler.postDelayed(timeout, AUTHENTICATION_TIMEOUT_MS)

        val prompt =
            BiometricPrompt(
                this,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        mainHandler.removeCallbacks(timeout)
                        if (finishAuthentication(session)) {
                            // The callback firing isn't proof enough on its own; only treat this
                            // as unlocked once the Keystore-backed cipher actually completes,
                            // since that is what the TEE/StrongBox gates on a genuine biometric
                            // match.
                            val resultCipher = result.cryptoObject?.cipher
                            val verified =
                                resultCipher != null &&
                                    runCatching { AppLockCrypto.verify(resultCipher) }.isSuccess
                            if (verified) {
                                onUnlocked()
                            } else {
                                onAuthenticationError(getString(R.string.lock_error_canceled))
                            }
                        }
                    }

                    override fun onAuthenticationError(
                        errorCode: Int,
                        errString: CharSequence,
                    ) {
                        mainHandler.removeCallbacks(timeout)
                        if (finishAuthentication(session)) {
                            onAuthenticationError(
                                errString.toString().ifBlank { getString(R.string.lock_error_canceled) },
                            )
                        }
                    }

                    override fun onAuthenticationFailed() {
                        onAuthenticationFailed()
                    }
                },
            )
        activeBiometricPrompt = prompt
        val promptInfo =
            BiometricPrompt.PromptInfo
                .Builder()
                .setTitle(getString(R.string.lock_prompt_title))
                .setSubtitle(getString(R.string.lock_prompt_subtitle))
                // The system adds "Use PIN" itself; a cancel button is not allowed with it.
                .setAllowedAuthenticators(authenticators)
                .build()

        runCatching { prompt.authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher)) }
            .onFailure {
                mainHandler.removeCallbacks(timeout)
                if (finishAuthentication(session)) {
                    onAuthenticationError(getString(R.string.lock_error_canceled))
                }
            }
    }

    private fun cancelActiveAuthentication() {
        authTimeoutRunnable?.let(mainHandler::removeCallbacks)
        authTimeoutRunnable = null
        activeBiometricPrompt?.cancelAuthentication()
        activeBiometricPrompt = null
        authenticationInProgress = false
        authenticationSession++
    }

    private fun finishAuthentication(session: Int): Boolean {
        if (session != authenticationSession) return false
        authTimeoutRunnable?.let(mainHandler::removeCallbacks)
        authTimeoutRunnable = null
        activeBiometricPrompt = null
        authenticationInProgress = false
        return true
    }

    private fun setSecureContent(enabled: Boolean) {
        val secureFlag = WindowManager.LayoutParams.FLAG_SECURE
        if (enabled) {
            window.setFlags(secureFlag, secureFlag)
        } else {
            window.clearFlags(secureFlag)
        }
    }

    private companion object {
        private const val AUTHENTICATION_TIMEOUT_MS = 30_000L
        private const val DIAGNOSTICS_FILE_NAME = "orbin-diagnostics.txt"

        /** How long a launch must stay up before it counts as working. */
        private const val LAUNCH_SUCCESS_DELAY_MILLIS = 15_000L

        private const val KEY_SAFE_MODE_DISMISSED = "safe_mode_dismissed"
        private const val KEY_UNLOCKED = "unlocked"
        private const val KEY_RELOCK_ON_RESUME = "relock_on_resume"
        private const val KEY_PENDING_ROUTE_CONSUMED = "pending_route_consumed"
    }
}
