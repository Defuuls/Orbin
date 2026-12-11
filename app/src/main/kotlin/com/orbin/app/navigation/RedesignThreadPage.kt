package com.orbin.app.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.orbin.app.redesign.AppServices
import com.orbin.app.redesign.LocalAppServices
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.platform.ShareSheet
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.media.RevealedMedia
import com.orbin.presentation.nav.OpenThreadStore
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.thread.ThreadEffect
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadViewModel
import com.orbin.ui.catalog.LocalCatalogDetailClose
import com.orbin.ui.state.HandleRequests
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.thread.LocalInlineVideo
import com.orbin.ui.thread.ThreadWithArchive
import kotlinx.coroutines.awaitCancellation

/**
 * Shows the shared Thread screen when its flag is on, and the previous screen otherwise.
 * The flag stays off, so readers keep the previous screen.
 */
@Composable
internal fun OrbinThreadPage(
    provider: String,
    board: String,
    thread: Long,
    title: String,
    onBack: () -> Unit,
    onOpenMedia: (Int) -> Unit,
    legacy: @Composable () -> Unit,
) {
    if (!ScreenFlags.THREAD) {
        legacy()
    } else {
        RedesignThreadPage(
            provider = provider,
            board = board,
            thread = thread,
            title = title,
            onBack = onBack,
            onOpenMedia = onOpenMedia,
        )
    }
}

/**
 * The shared Thread screen inside the catalog's detail pane. Its back closes that pane.
 * [store] is the route's, so this model survives rotation and a width crossing. The route clears
 * it when the pane closes, and a new selection replaces it.
 */
@Composable
internal fun CatalogOpenedThread(
    provider: String,
    board: String,
    thread: Long,
    title: String,
    onOpenMedia: (Int) -> Unit,
    store: OpenThreadStore,
) {
    val close = LocalCatalogDetailClose.current
    val services = LocalAppServices.current.get()
    val bindings = remember(services) { services.threadHostBindings() }
    val key = ThreadKey(ProviderId(provider), BoardId(board), ThreadId(thread))
    val model =
        store.modelFor(key) {
            ThreadViewModel(
                bindings.sites,
                key,
                title,
                bindings.ports,
                archives = bindings.archives,
                revealedSession = RevealedMedia.shared,
            )
        }
    val state by model.state.collectAsStateWithLifecycle()
    val effect = (state as? ScreenState.Content)?.data?.effect
    val links = LocalUriHandler.current
    HandleRequests(effect, consume = { model.onIntent(ThreadIntent.ConsumeEffect) }) { current ->
        handleThreadEffect(current, services, links, onOpenMedia, onClose = { close() })
    }
    WatchThreadWhileResumed(model)
    CompositionLocalProvider(LocalInlineVideo provides threadInlinePlayer) {
        ThreadWithArchive(model, onClose = close)
    }
}

@Composable
private fun RedesignThreadPage(
    provider: String,
    board: String,
    thread: Long,
    title: String,
    onBack: () -> Unit,
    onOpenMedia: (Int) -> Unit,
) {
    val services = LocalAppServices.current.get()
    val bindings = remember(services) { services.threadHostBindings() }
    val key = ThreadKey(ProviderId(provider), BoardId(board), ThreadId(thread))
    val model =
        viewModel(key = "$provider/$board/$thread") {
            ThreadViewModel(
                bindings.sites,
                key,
                title,
                bindings.ports,
                archives = bindings.archives,
                revealedSession = RevealedMedia.shared,
            )
        }
    val state by model.state.collectAsStateWithLifecycle()
    val effect = (state as? ScreenState.Content)?.data?.effect
    val links = LocalUriHandler.current
    HandleRequests(effect, consume = { model.onIntent(ThreadIntent.ConsumeEffect) }) { current ->
        handleThreadEffect(current, services, links, onOpenMedia, onClose = { onBack() })
    }
    BackHandler { model.onIntent(ThreadIntent.Close) }
    WatchThreadWhileResumed(model)
    OrbinTheme {
        CompositionLocalProvider(LocalInlineVideo provides threadInlinePlayer) {
            ThreadWithArchive(model, onClose = onBack)
        }
    }
}

/** Live refresh runs only while the activity is resumed, matching the previous thread screen. */
@Composable
private fun WatchThreadWhileResumed(model: ThreadViewModel) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(model, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            model.onIntent(ThreadIntent.Shown)
            try {
                awaitCancellation()
            } finally {
                model.onIntent(ThreadIntent.Hidden)
            }
        }
    }
}

/** What the Android thread does with each effect, in the catalog's pane and on its own page alike. */
private fun handleThreadEffect(
    effect: ThreadEffect,
    services: AppServices,
    links: UriHandler,
    onOpenMedia: (Int) -> Unit,
    onClose: () -> Unit,
) {
    when (effect) {
        is ThreadEffect.OpenViewer -> {
            handOffInlinePlayback(effect)
            onOpenMedia(effect.index)
        }
        is ThreadEffect.OpenLink -> links.openUri(effect.url)
        is ThreadEffect.Share -> shareThreadPage(services.android.shareSheet, effect.text)
        is ThreadEffect.Copy -> services.android.clipboard.copyText(effect.text)
        ThreadEffect.Close -> onClose()
    }
}

/** What the redesigned thread page asks the sheet to offer. Blank text opens nothing. */
internal fun shareThreadPage(
    sheet: ShareSheet,
    text: String,
): Boolean = sheet.shareText(text)
