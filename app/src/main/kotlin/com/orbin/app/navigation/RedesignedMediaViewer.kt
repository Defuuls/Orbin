package com.orbin.app.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.orbin.app.redesign.LocalAppServices
import com.orbin.core.model.allowsSystemNetworkFeatures
import com.orbin.domain.media.viewerFiles
import com.orbin.feature.gallery.GalleryContentState
import com.orbin.feature.gallery.GalleryScreen
import com.orbin.feature.gallery.GalleryViewModel
import com.orbin.platform.SaveResult
import com.orbin.platform.ShareAnchor
import com.orbin.presentation.media.MediaViewerController
import com.orbin.presentation.media.RevealedMedia
import com.orbin.presentation.media.ViewerActions
import com.orbin.presentation.media.ViewerAnchor
import com.orbin.presentation.media.ViewerFile
import com.orbin.presentation.media.toViewerFile
import com.orbin.ui.media.MediaViewerScreen
import com.orbin.ui.theme.OrbinTheme
import kotlinx.coroutines.launch

/**
 * The shared viewer, used only while its flag is on. A play badge opens the existing player
 * on the same route and returns to the still when that player closes.
 */
@Composable
internal fun RedesignedMediaViewer(
    gallery: GalleryViewModel,
    onClose: () -> Unit,
    onMediaPageChanged: (Int) -> Unit,
) {
    val content by gallery.content.collectAsStateWithLifecycle()
    val settings by gallery.settings.collectAsStateWithLifecycle()
    var playing by rememberSaveable { mutableIntStateOf(NO_PLAYER) }
    if (playing >= 0) {
        GalleryScreen(
            onClose = { playing = NO_PLAYER },
            onMediaPageChanged = onMediaPageChanged,
            initialPageOverride = playing,
        )
        return
    }
    val ready = content as? GalleryContentState.Ready
    val files = ready?.toViewerFiles().orEmpty()
    val start = ready?.let { gallery.initialPageIn(it.media).takeIf { page -> page >= 0 } } ?: 0
    val holder = viewModel(key = "redesign-viewer") { ViewerHolder(files, start) }
    LaunchedEffect(files, start) { holder.controller.replaceFiles(files, start) }
    val state by holder.controller.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val links = LocalUriHandler.current
    val context = LocalContext.current
    val services = LocalAppServices.current.get()
    var pendingSave by remember { mutableStateOf<DisplayedSave?>(null) }
    LaunchedEffect(state.index, files.size) {
        if (files.isNotEmpty()) onMediaPageChanged(state.index)
    }
    OrbinTheme {
        Box(Modifier.fillMaxSize()) {
            MediaViewerScreen(
                files = files,
                state = state,
                onIntent = holder.controller::onIntent,
                busy = content is GalleryContentState.Loading,
                failedEmpty =
                    content is GalleryContentState.Error || content is GalleryContentState.SelectedUnavailable,
                animateOpen = true,
                actions =
                    ViewerActions(
                        allowBrowser = settings.allowsSystemNetworkFeatures,
                        onClose = onClose,
                        onSave = { file ->
                            val request = file.toDisplayedSave(settings, consented = false)
                            scope.launch {
                                when (val result = services.android.fileSaver.save(request)) {
                                    SaveResult.NeedsConsent -> pendingSave = request
                                    else -> context.reportLibrarySave(result)
                                }
                            }
                        },
                        onShare = { file, anchor ->
                            if (file.url.isNotBlank()) {
                                scope.launch { gallery.shareMedia(file.url, file.name, anchor?.toShareAnchor()) }
                            }
                        },
                        onCopyLink = { file ->
                            if (file.url.isNotBlank()) services.android.clipboard.copyText(file.url)
                        },
                        onOpenBrowser = { file ->
                            if (settings.allowsSystemNetworkFeatures && file.url.isNotBlank()) {
                                links.openUri(file.url)
                            }
                        },
                        onPlay = { current ->
                            playing = files.indexOfFirst { it.key == current.key }.coerceAtLeast(0)
                        },
                        onRetry = gallery::retry,
                    ),
            )
            pendingSave?.let { request ->
                PhotosSavePrompt(
                    onConfirm = {
                        pendingSave = null
                        scope.launch {
                            context.reportLibrarySave(
                                services.android.fileSaver.save(request.copy(consented = true)),
                            )
                        }
                    },
                    onDismiss = { pendingSave = null },
                )
            }
        }
    }
}

private class ViewerHolder(
    files: List<ViewerFile>,
    start: Int,
) : ViewModel() {
    val controller = MediaViewerController(files, start, revealedSession = RevealedMedia.shared)

    init {
        viewModelScope.launch {
            RevealedMedia.shared.keys.collect { controller.adoptRevealed(it) }
        }
    }
}

private fun GalleryContentState.Ready.toViewerFiles(): List<ViewerFile> {
    val keyed = sourceThread?.viewerFiles().orEmpty()
    return media.mapIndexed { page, attachment ->
        val key =
            keyed
                .firstOrNull { it.attachment.id == attachment.id && it.attachment.sourceUrl == attachment.sourceUrl }
                ?.key
                ?: pageKey(page)
        attachment.toViewerFile(key)
    }
}

private fun ViewerAnchor.toShareAnchor() =
    ShareAnchor(
        left = left.toDouble(),
        top = top.toDouble(),
        width = width.toDouble(),
        height = height.toDouble(),
    )

private const val NO_PLAYER = -1
