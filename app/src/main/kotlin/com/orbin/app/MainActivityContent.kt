package com.orbin.app

import android.Manifest
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orbin.app.navigation.Route
import com.orbin.app.update.UpdateDialog
import com.orbin.app.update.UpdateDialogActions
import com.orbin.core.model.AppSettings
import com.orbin.uinext.components.LocalReaderReplyFontFamily
import com.orbin.uinext.components.NextPlatform
import com.orbin.uinext.components.NextTheme
import com.orbin.uinext.components.canonicalNextPalette
import com.orbin.uinext.components.next
import com.orbin.uinext.components.reader
import com.orbin.uinext.components.withCustomAccent
import com.orbin.uinext.screens.LockScreen
import com.orbin.uisync.theme.ReaderThemeConfig
import kotlinx.coroutines.launch

// What MainActivity draws once it is past safe mode and the version guard: the app itself, its
// update prompt, and the notification-permission request.

@Composable
internal fun RequestNotificationPermissionWhenUnlocked(
    ready: Boolean,
    shouldLock: Boolean,
    unlocked: Boolean,
) {
    var notificationPermissionRequested by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { }

    LaunchedEffect(ready, shouldLock, unlocked) {
        val shouldRequest =
            shouldRequestNotificationPermission(
                ready = ready,
                shouldLock = shouldLock,
                unlocked = unlocked,
                alreadyRequested = notificationPermissionRequested,
            )
        if (shouldRequest) {
            notificationPermissionRequested = true
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

/** Runs the launch update check once the app is [visible], and shows the update dialog. */
@Composable
internal fun AppUpdateDialog(
    viewModel: MainViewModel,
    visible: Boolean,
) {
    val state by viewModel.updateState.collectAsStateWithLifecycle()
    LaunchedEffect(visible) {
        if (visible) viewModel.checkForUpdateOnLaunch(BuildConfig.VERSION_NAME)
    }
    val actions =
        remember(viewModel) {
            UpdateDialogActions(
                onUpdate = viewModel::update,
                onDismiss = viewModel::dismissUpdate,
                onCancel = viewModel::cancelUpdate,
                onOpenSettings = viewModel::openInstallPermissionSettings,
                onInstall = viewModel::installUpdate,
            )
        }
    if (visible) UpdateDialog(state, actions)
}

@Composable
internal fun AppContent(
    settings: AppSettings,
    ready: Boolean,
    isOnline: Boolean,
    shouldLock: Boolean,
    unlocked: Boolean,
    unlockMessage: String?,
    authenticationInProgress: Boolean,
    onRetryUnlock: () -> Unit,
    pendingRoute: Route?,
    onPendingRouteHandled: () -> Unit,
    onOnboardingCompleted: () -> Unit,
    updateDialog: @Composable () -> Unit,
) {
    // Root installs NextTheme once. Nested no-arg NextTheme calls short-circuit, so Next screens
    // do not pay a second MaterialTheme. Reachable destinations draw through NextTheme; nested
    // Material sliders / snackbars / pull-to-refresh were replaced with Next controls, so the
    // MaterialOrbinTheme adapter is gone.
    // Night mode on a timer decides light or dark while it is on; otherwise the theme setting does.
    val dark = rememberNightModeNow(settings.nightSchedule) ?: settings.themeMode.isDark()
    val pickedColor =
        settings.customColorArgb?.let {
            androidx.compose.ui.graphics
                .Color(it.toInt())
        }
    val settingsRedesign = com.orbin.presentation.ScreenFlags.SETTINGS
    val nextPalette =
        if (settingsRedesign) {
            canonicalNextPalette(dark, settings.amoled, com.orbin.core.model.AccentTheme.ORBIN.name)
        } else {
            canonicalNextPalette(
                dark,
                settings.amoled,
                settings.accentTheme.name,
            ).withCustomAccent(pickedColor)
        }
    val elementFonts = rememberReaderElementFonts(settings.readerFonts)
    val syncConfig =
        remember(
            settingsRedesign,
            settings.syncDynamicColor,
            settings.amoled,
            settings.accentTheme,
            nextPalette.accent,
            pickedColor,
        ) {
            if (settingsRedesign) {
                // Violet only. Wallpaper, the saved accent, and a custom colour stay stored.
                com.orbin.uisync.theme.ReaderThemeConfig(
                    dynamicColor = false,
                    amoled = settings.amoled,
                    seedArgb = DefaultReaderSeedArgb,
                )
            } else {
                // A picked color or accent wins over wallpaper color; the Orbin accent keeps the default seed.
                val customAccent =
                    pickedColor != null || settings.accentTheme != com.orbin.core.model.AccentTheme.ORBIN
                com.orbin.uisync.theme.ReaderThemeConfig(
                    dynamicColor = settings.syncDynamicColor && !customAccent,
                    amoled = settings.amoled,
                    seedArgb =
                        if (customAccent) {
                            nextPalette.accent.toArgb().toLong() and 0xFFFFFFFFL
                        } else {
                            DefaultReaderSeedArgb
                        },
                )
            }
        }
    val renderContent: @Composable () -> Unit = {
        // Exactly one appearance owner: a skipped parent must not compete with Home's
        // white icons or leave them behind when a light lock/loading surface replaces it.
        if (!ready || (shouldLock && !unlocked)) SystemBarAppearance()
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = next.background,
        ) {
            if (ready && (!shouldLock || unlocked)) {
                val context = LocalContext.current
                val currentSettings by rememberUpdatedState(settings)
                val uriHandler = remember(context) { OrbinUriHandler(context, { currentSettings }) }
                OrbinAppProviders(uriHandler) {
                    OrbinApp(
                        startWithOnboarding = !settings.onboardingCompleted,
                        isOnline = isOnline,
                        pendingRoute = pendingRoute,
                        onPendingRouteHandled = onPendingRouteHandled,
                        onOnboardingCompleted = onOnboardingCompleted,
                        transparentStatusBar = settings.androidReader.transparentStatusBar,
                    )
                }
                // Draws over the reader without taking touches; the lock screen stays undimmed.
                if (settings.dimScreen) DimOverlay()
            }

            if (ready && shouldLock && !unlocked) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = reader.background,
                ) {
                    LockScreen(
                        message = unlockMessage,
                        unlocking = authenticationInProgress,
                        onUnlock = onRetryUnlock,
                    )
                }
            }

            if (ready) updateDialog()
        }
    }

    NextTheme(
        darkTheme = nextPalette.dark,
        amoled = nextPalette.amoled,
        palette = nextPalette,
        platform = NextPlatform.ANDROID,
        showSavedMediaTab = settings.showSavedMediaTab,
    ) {
        val density = LocalDensity.current
        val fontScale = density.fontScale * settings.androidReader.fontSize.scale
        CompositionLocalProvider(
            LocalReaderReplyFontFamily provides elementFonts.replies,
            LocalDensity provides Density(density.density, fontScale),
        ) {
            com.orbin.uisync.theme.ReaderTheme(
                darkTheme = nextPalette.dark,
                config = syncConfig,
                explicitOverride = true,
                fonts = elementFonts.feed,
            ) {
                IncognitoKeyboardEffect(settings.androidReader.incognitoKeyboard)
                renderContent()
            }
        }
    }
}

private fun shouldRequestNotificationPermission(
    ready: Boolean,
    shouldLock: Boolean,
    unlocked: Boolean,
    alreadyRequested: Boolean,
): Boolean = ready && (unlocked || !shouldLock) && !alreadyRequested

private val DefaultReaderSeedArgb: Long = ReaderThemeConfig().seedArgb

/** The "Dim screen" layer: a dark veil the reader can still be used through. */
@Composable
private fun DimOverlay() {
    androidx.compose.foundation.layout.Box(
        Modifier
            .fillMaxSize()
            .background(
                androidx.compose.ui.graphics.Color.Black
                    .copy(alpha = DIM_SCREEN_ALPHA),
            ),
    )
}

private const val DIM_SCREEN_ALPHA = 0.6f

@Composable
private fun IncognitoKeyboardEffect(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(enabled, view) {
        if (!enabled) {
            view.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_AUTO
            return@DisposableEffect onDispose { }
        }
        view.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        val listener =
            android.view.ViewTreeObserver.OnGlobalLayoutListener {
                fun mark(target: View) {
                    if (target is EditText) {
                        target.imeOptions = target.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                        target.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
                    }
                    if (target is android.view.ViewGroup) {
                        for (i in 0 until target.childCount) mark(target.getChildAt(i))
                    }
                }
                mark(view)
            }
        listener.onGlobalLayout()
        view.viewTreeObserver.addOnGlobalLayoutListener(listener)
        onDispose {
            if (view.viewTreeObserver.isAlive) {
                view.viewTreeObserver.removeOnGlobalLayoutListener(listener)
            }
            view.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_AUTO
        }
    }
}
