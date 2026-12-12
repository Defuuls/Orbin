package com.orbin.app.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import com.orbin.feature.thread.ThreadVolumeKeySteps
import com.orbin.platform.ShareSheet
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.media.RevealedMedia
import com.orbin.presentation.nav.OpenThreadStore
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.thread.ThreadEffect
import com.orbin.presentation.thread.ThreadFileKindFilter
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadPost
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
    onOpenMediaFiltered: ((Int, String) -> Unit)? = null,
    mediaScrollIndex: Int? = null,
    onMediaScrollConsumed: () -> Unit = {},
    initialPostId: Long? = null,
    onInitialPostConsumed: () -> Unit = {},
    threadTabsBar: (@Composable () -> Unit)? = null,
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
            onOpenMediaFiltered = onOpenMediaFiltered,
            mediaScrollIndex = mediaScrollIndex,
            onMediaScrollConsumed = onMediaScrollConsumed,
            initialPostId = initialPostId,
            onInitialPostConsumed = onInitialPostConsumed,
            threadTabsBar = threadTabsBar,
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
    onOpenMediaFiltered: ((Int, String) -> Unit)? = null,
    mediaScrollIndex: Int? = null,
    onMediaScrollConsumed: () -> Unit = {},
    initialPostId: Long? = null,
    onInitialPostConsumed: () -> Unit = {},
    threadTabsBar: (@Composable () -> Unit)? = null,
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
        handleThreadEffect(current, services, links, onOpenMedia, onOpenMediaFiltered, onClose = { close() })
    }
    WatchThreadWhileResumed(model)
    ThreadVolumeKeys(model)
    CompositionLocalProvider(LocalInlineVideo provides threadInlinePlayer) {
        ThreadWithArchive(
            model,
            onClose = close,
            threadTabsBar = threadTabsBar,
            initialPostId = initialPostId,
            onInitialPostConsumed = onInitialPostConsumed,
            mediaScrollIndex = mediaScrollIndex,
            onMediaScrollConsumed = onMediaScrollConsumed,
        )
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
    onOpenMediaFiltered: ((Int, String) -> Unit)?,
    mediaScrollIndex: Int?,
    onMediaScrollConsumed: () -> Unit,
    initialPostId: Long?,
    onInitialPostConsumed: () -> Unit,
    threadTabsBar: (@Composable () -> Unit)?,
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
        handleThreadEffect(current, services, links, onOpenMedia, onOpenMediaFiltered, onClose = { onBack() })
    }
    BackHandler { model.onIntent(ThreadIntent.Close) }
    WatchThreadWhileResumed(model)
    ThreadVolumeKeys(model)
    OrbinTheme {
        CompositionLocalProvider(LocalInlineVideo provides threadInlinePlayer) {
            ThreadWithArchive(
                model,
                onClose = onBack,
                threadTabsBar = threadTabsBar,
                initialPostId = initialPostId,
                onInitialPostConsumed = onInitialPostConsumed,
                mediaScrollIndex = mediaScrollIndex,
                onMediaScrollConsumed = onMediaScrollConsumed,
            )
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

/** Volume down moves to the next post and volume up to the previous, only while that setting is on. */
@Composable
private fun ThreadVolumeKeys(model: ThreadViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val content = (state as? ScreenState.Content)?.data
    val latest by rememberUpdatedState(content)
    ThreadVolumeKeySteps(content?.volumeKeys == true) { forward ->
        val posts = latest?.posts.orEmpty()
        if (threadVolumeStep(posts, latest?.highlightId, forward) == null) {
            return@ThreadVolumeKeySteps false
        }
        model.onIntent(ThreadIntent.SelectAdjacent(forward))
        true
    }
}

/** The next or previous post id, or null when the key should change the volume instead. */
internal fun threadVolumeStep(
    posts: List<ThreadPost>,
    highlight: Long?,
    forward: Boolean,
): Long? {
    if (posts.isEmpty()) return null
    val index = posts.indexOfFirst { it.id == highlight }
    val next =
        when {
            index < 0 && forward -> 0
            index < 0 -> posts.lastIndex
            forward -> index + 1
            else -> index - 1
        }
    if (next !in posts.indices) return null
    val id = posts[next].id
    return if (id == highlight) null else id
}

/** The existing viewer's filter name, or null when every file should open. */
internal fun galleryFilterName(filter: ThreadFileKindFilter): String? =
    when (filter) {
        ThreadFileKindFilter.All -> null
        ThreadFileKindFilter.Still, ThreadFileKindFilter.Gif -> "IMAGES"
        ThreadFileKindFilter.Video -> "VIDEOS"
    }

/** What the Android thread does with each effect, in the catalog's pane and on its own page alike. */
private fun handleThreadEffect(
    effect: ThreadEffect,
    services: AppServices,
    links: UriHandler,
    onOpenMedia: (Int) -> Unit,
    onOpenMediaFiltered: ((Int, String) -> Unit)?,
    onClose: () -> Unit,
) {
    when (effect) {
        is ThreadEffect.OpenViewer -> {
            handOffInlinePlayback(effect)
            val filter = galleryFilterName(effect.filter)
            if (filter != null && onOpenMediaFiltered != null) {
                onOpenMediaFiltered(effect.index, filter)
            } else {
                onOpenMedia(effect.index)
            }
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
