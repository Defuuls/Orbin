package com.orbin.ios

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.network.ktor3.KtorNetworkFetcherFactory
import com.orbin.core.model.allowsSystemNetworkFeatures
import com.orbin.platform.IosClipboard
import com.orbin.platform.IosShareSheet
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.media.MediaViewerController
import com.orbin.presentation.media.RevealedMedia
import com.orbin.presentation.media.ViewerActions
import com.orbin.presentation.media.ViewerFile
import com.orbin.presentation.media.ViewerKind
import com.orbin.ui.media.LocalCoilImageLoader
import com.orbin.ui.media.MediaViewerScreen
import com.orbin.ui.theme.OrbinTheme
import platform.UIKit.UIViewController

/**
 * The shared media viewer, or null while [ScreenFlags.MEDIA_VIEWER] is off.
 * Swift keeps the current viewer when this returns null. A play badge calls [onPlay]
 * so the existing player opens. Video stays a still until that player is on screen.
 */
fun sharedMediaViewerController(
    provider: String,
    board: String,
    thread: Long,
    index: Int,
    files: List<IosThreadViewerFile>,
    onClose: () -> Unit,
    onPlay: (String) -> Unit,
    onConfirmSave: (String) -> Unit = {},
): UIViewController? {
    if (!ScreenFlags.MEDIA_VIEWER) return null
    val pages = files.map { it.toViewerPage() }
    return ComposeUIViewController {
        SharedViewer(
            provider = provider,
            board = board,
            thread = thread,
            index = index,
            pages = pages,
            onClose = onClose,
            onPlay = onPlay,
            onConfirmSave = onConfirmSave,
        )
    }
}

@Composable
private fun SharedViewer(
    provider: String,
    board: String,
    thread: Long,
    index: Int,
    pages: List<ViewerFile>,
    onClose: () -> Unit,
    onPlay: (String) -> Unit,
    onConfirmSave: (String) -> Unit,
) {
    val controller =
        remember(pages, index) {
            MediaViewerController(
                files = pages,
                initialIndex = index,
                revealedSession = RevealedMedia.shared,
            )
        }
    LaunchedEffect(controller) {
        RevealedMedia.shared.keys.collect { controller.adoptRevealed(it) }
    }
    val state by controller.state.collectAsState()
    val images = remember { viewerImages() }
    OrbinTheme {
        CompositionLocalProvider(LocalCoilImageLoader provides images) {
            MediaViewerScreen(
                files = pages,
                state = state,
                onIntent = controller::onIntent,
                animateOpen = true,
                modifier = Modifier.fillMaxSize(),
                actions =
                    viewerActions(
                        provider = provider,
                        board = board,
                        thread = thread,
                        onClose = onClose,
                        onPlay = onPlay,
                        onConfirmSave = onConfirmSave,
                    ),
            )
        }
    }
}

@Composable
private fun viewerActions(
    provider: String,
    board: String,
    thread: Long,
    onClose: () -> Unit,
    onPlay: (String) -> Unit,
    onConfirmSave: (String) -> Unit,
): ViewerActions =
    ViewerActions(
        allowBrowser = NativeUiSettings.current.allowsSystemNetworkFeatures,
        onClose = onClose,
        onSave = { file ->
            if (file.url.isNotBlank()) {
                NativeUiMedia.save(provider, board, thread, file.url, false) { result ->
                    if (result == NativeSaveResult.NEEDS_CONFIRMATION) onConfirmSave(file.url)
                }
            }
        },
        onShare = { file, anchor ->
            if (file.url.isNotBlank()) {
                val sheet = IosShareSheet()
                val rect = anchor?.asShareAnchor()
                if (rect == null) sheet.shareText(file.url) else sheet.shareText(file.url, null, rect)
            }
        },
        onCopyLink = { file ->
            if (file.url.isNotBlank()) IosClipboard().copyText(file.url)
        },
        onOpenBrowser = { file ->
            if (NativeUiSettings.current.allowsSystemNetworkFeatures && file.url.isNotBlank()) {
                NativeUiLinks.open(file.url)
            }
        },
        onPlay = { file -> onPlay(file.url) },
    )

private fun IosThreadViewerFile.toViewerPage(): ViewerFile =
    ViewerFile(
        key = key.ifBlank { url },
        name = url.substringAfterLast('/').ifBlank { url },
        url = url,
        still = url,
        width = 0,
        height = 0,
        sizeBytes = 0L,
        kind =
            when {
                audio -> ViewerKind.Audio
                animated -> ViewerKind.Gif
                video -> ViewerKind.Video
                else -> ViewerKind.Image
            },
        spoiler = spoiler,
    )

private fun viewerImages(): ImageLoader =
    ImageLoader
        .Builder(PlatformContext.INSTANCE)
        .components {
            add(KtorNetworkFetcherFactory(httpClient = { AppGraph.client }))
        }.build()
