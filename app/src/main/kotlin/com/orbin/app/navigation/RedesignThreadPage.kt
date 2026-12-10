package com.orbin.app.navigation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.orbin.app.redesign.LocalAppServices
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.nav.OpenThreadStore
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.thread.ThreadEffect
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadViewModel
import com.orbin.ui.catalog.LocalCatalogDetailClose
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.thread.ThreadWithArchive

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
            ThreadViewModel(bindings.sites, key, title, bindings.ports, archives = bindings.archives)
        }
    val state by model.state.collectAsStateWithLifecycle()
    val effect = (state as? ScreenState.Content)?.data?.effect
    val context = LocalContext.current
    val links = LocalUriHandler.current
    LaunchedEffect(effect) {
        when (val current = effect) {
            is ThreadEffect.OpenViewer -> onOpenMedia(current.index)
            is ThreadEffect.OpenLink -> links.openUri(current.url)
            is ThreadEffect.Share -> shareText(context, current.text)
            is ThreadEffect.Copy -> copyText(context, current.text)
            ThreadEffect.Close -> close()
            null -> return@LaunchedEffect
        }
        model.onIntent(ThreadIntent.ConsumeEffect)
    }
    ThreadWithArchive(model, onClose = close)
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
            ThreadViewModel(bindings.sites, key, title, bindings.ports, archives = bindings.archives)
        }
    val state by model.state.collectAsStateWithLifecycle()
    val effect = (state as? ScreenState.Content)?.data?.effect
    val context = LocalContext.current
    val links = LocalUriHandler.current
    LaunchedEffect(effect) {
        when (val current = effect) {
            is ThreadEffect.OpenViewer -> onOpenMedia(current.index)
            is ThreadEffect.OpenLink -> links.openUri(current.url)
            is ThreadEffect.Share -> shareText(context, current.text)
            is ThreadEffect.Copy -> copyText(context, current.text)
            ThreadEffect.Close -> onBack()
            null -> return@LaunchedEffect
        }
        model.onIntent(ThreadIntent.ConsumeEffect)
    }
    BackHandler { model.onIntent(ThreadIntent.Close) }
    OrbinTheme {
        ThreadWithArchive(model, onClose = onBack)
    }
}

private fun shareText(
    context: Context,
    text: String,
) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun copyText(
    context: Context,
    text: String,
) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("post", text))
}
