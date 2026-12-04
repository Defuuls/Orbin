package com.orbin.feature.gallery

import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orbin.core.designsystem.theme.OrbinDesignTokens
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.media.image.MediaThumbnail
import com.orbin.media.image.ZoomableImage
import com.orbin.media.image.rememberMediaTint
import com.orbin.media.video.MediaViewerExoPlayerPool
import com.orbin.media.video.SessionAudio
import com.orbin.media.video.VideoPlayer
import com.orbin.media.video.VideoPlayers
import com.orbin.media.video.prepareVideoPlaybackHandoff
import com.orbin.uinext.components.MediaDetailsPanel
import com.orbin.uinext.components.MediaFileInfo
import com.orbin.uinext.components.MediaFileInfoDialog
import com.orbin.uinext.components.MediaFilterDialog
import com.orbin.uinext.components.NextConfirmDialog
import com.orbin.uinext.components.NextEmpty
import com.orbin.uinext.components.NextError
import com.orbin.uinext.components.NextLinearProgress
import com.orbin.uinext.components.NextLoading
import com.orbin.uinext.components.ReverseImageSearchDialog
import com.orbin.uinext.components.mediaKindOf
import com.orbin.uinext.components.mediaSearchTarget
import com.orbin.uinext.components.nextMediaPageAfterCompletion
import com.orbin.uinext.components.readerMediaSwipeToClose
import com.orbin.uinext.tokens.OrbinType
import com.orbin.uinext.tokens.ReaderSize
import com.orbin.uisync.components.SyncMediaAction
import com.orbin.uisync.components.SyncMediaRailAction
import com.orbin.uisync.components.SyncMediaRightRail
import com.orbin.uisync.components.SyncMediaTopBar
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Full-screen, vertically swipeable media gallery for a thread. Images support pinch-zoom; videos
 * play with Media3. Close, Copy and Download sit in the shared, flat media toolbar; the download
 * action is provided by the host and wired to the download manager.
 */
@Composable
fun GalleryScreen(
    onClose: () -> Unit,
    onMediaPageChanged: (Int) -> Unit = {},
    viewModel: GalleryViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) {
        VideoPlayers.pauseAllFeedPlayers()
    }
    val content by viewModel.content.collectAsStateWithLifecycle()
    val loaded = content as? GalleryContentState.Ready
    val media = loaded?.media.orEmpty()
    val mediaFilter by viewModel.mediaFilter.collectAsStateWithLifecycle()
    val downloadState by viewModel.downloadState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val preloadsNeighbourImages by viewModel.preloadsNeighbourImages.collectAsStateWithLifecycle()
    var detailsOpen by rememberSaveable { mutableStateOf(false) }
    var chromeVisible by rememberSaveable { mutableStateOf(true) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(feedbackMessage) {
        if (feedbackMessage != null) {
            kotlinx.coroutines.delay(1_400L)
            feedbackMessage = null
        }
    }
    val playback = remember(settings) { viewModel.playbackSettings() }
    var playbackSpeed by rememberSaveable { mutableFloatStateOf(1f) }
    var loopOverride by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var viewerMuted by remember(playback.startMuted) {
        mutableStateOf(playback.startMuted && SessionAudio.muted)
    }
    val density = LocalDensity.current
    var toolbarHeight by remember { mutableStateOf(ReaderSize.appBar) }
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var fileInfo by remember { mutableStateOf<MediaAttachment?>(null) }
    var imageSearch by remember { mutableStateOf<String?>(null) }
    var filterMenu by remember { mutableStateOf(false) }
    var pendingPublicSave by remember { mutableStateOf<(() -> Unit)?>(null) }
    val revealedSources = remember { mutableStateMapOf<String, Boolean>() }
    val mediaPageChanged by rememberUpdatedState(onMediaPageChanged)
    LaunchedEffect(downloadState.errorMessage) {
        downloadState.errorMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.consumeDownloadError()
        }
    }

    fun requestSave(action: () -> Unit) {
        if (settings.askBeforePhotos && !settings.privateSavedFiles) pendingPublicSave = action else action()
    }

    com.orbin.uisync.theme.ReaderTheme(darkTheme = true) {
        if (pendingPublicSave != null) {
            NextConfirmDialog(
                title = stringResource(R.string.gallery_public_save_title),
                message = stringResource(R.string.gallery_public_save_message),
                confirmLabel = stringResource(R.string.gallery_public_save_confirm),
                destructive = false,
                onDismiss = { pendingPublicSave = null },
                onConfirm = {
                    val action = pendingPublicSave
                    pendingPublicSave = null
                    action?.invoke()
                },
            )
        }
        if (filterMenu) {
            val allMedia = loaded?.threadMedia?.takeIf { it.isNotEmpty() } ?: media
            MediaFilterDialog(
                mediaFilter,
                images = allMedia.count { it.type == MediaType.IMAGE || it.type == MediaType.ANIMATED_IMAGE },
                videos = allMedia.count { it.type == MediaType.VIDEO },
                total = allMedia.size,
                onChange = {
                    viewModel.setMediaFilter(it)
                    filterMenu = false
                },
                onDismiss = { filterMenu = false },
            )
        }
        if (media.isEmpty()) {
            Box(Modifier.fillMaxSize().background(Color(OrbinDesignTokens.Dark.mediaBackdrop))) {
                when (val state = content) {
                    GalleryContentState.Loading -> NextLoading()
                    GalleryContentState.SelectedUnavailable ->
                        NextError(
                            stringResource(R.string.gallery_selected_media_unavailable),
                            onRetry = viewModel::retry,
                        )
                    is GalleryContentState.Error -> NextError(state.message, onRetry = viewModel::retry)
                    is GalleryContentState.Ready ->
                        NextEmpty(
                            stringResource(
                                if (viewModel.videosOnly) R.string.gallery_no_thread_videos else R.string.gallery_empty,
                            ),
                            Modifier.fillMaxSize(),
                        )
                }
                SyncMediaTopBar(
                    filename = stringResource(R.string.next_media_title),
                    position = "",
                    closeLabel = stringResource(R.string.gallery_close),
                    onClose = onClose,
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    if (loaded?.threadMedia?.isNotEmpty() == true) {
                        SyncMediaAction(
                            Icons.Filled.FilterList,
                            stringResource(R.string.gallery_media_filter),
                            { filterMenu = true },
                        )
                    }
                }
            }
            return@ReaderTheme
        }

        val ready = checkNotNull(loaded)
        val selection = rememberGalleryPagerSelection(ready, viewModel.initialPageIn(media))
        val latestSelection by rememberUpdatedState(selection)
        val latestReady by rememberUpdatedState(ready)
        val autoAdvance by rememberUpdatedState(settings.fullscreenAutoAdvance)
        val lifecycleOwner = LocalLifecycleOwner.current
        val currentIndex = selection.activeIndexIn(ready)
        val waitingForRestoredPage = selection.activePageKey !in ready.pageKeys
        LaunchedEffect(selection.activePageKey, ready.threadMediaIndices) {
            ready.threadMediaIndexAt(currentIndex)?.let(mediaPageChanged)
        }

        val closeLabel = stringResource(R.string.gallery_close)
        val downloadLabel = stringResource(R.string.gallery_download)
        val nextFileLabel = stringResource(R.string.gallery_next_file)
        val previousFileLabel = stringResource(R.string.gallery_previous_file)
        var actionsFor by remember { mutableStateOf<MediaAttachment?>(null) }

        val playerPool = remember(context) { MediaViewerExoPlayerPool(context = context, muted = true) }
        DisposableEffect(playerPool) {
            onDispose { playerPool.release() }
        }
        LaunchedEffect(currentIndex, media, selection.state.isScrollInProgress, waitingForRestoredPage) {
            if (!waitingForRestoredPage && media.isNotEmpty()) {
                val urls =
                    media.map {
                        if (it.type == MediaType.VIDEO || it.type == MediaType.AUDIO) it.sourceUrl else null
                    }
                playerPool.update(
                    current = currentIndex,
                    urls = urls,
                    settled = !selection.state.isScrollInProgress,
                )
            }
        }

        LaunchedEffect(selection.activePageKey, media, playback.preloadNextClip) {
            if (!waitingForRestoredPage) viewModel.prefetchAround(currentIndex, media)
        }
        val haptics = LocalHapticFeedback.current
        val close = {
            media.getOrNull(currentIndex)?.sourceUrl?.let(::prepareVideoPlaybackHandoff)
            haptics.performHapticFeedback(HapticFeedbackType.ToggleOn)
            ready.threadMediaIndexAt(currentIndex)?.let(mediaPageChanged)
            onClose()
        }
        val save: (MediaAttachment) -> Unit = { attachment ->
            haptics.performHapticFeedback(HapticFeedbackType.ToggleOn)
            requestSave { viewModel.download(attachment) }
        }
        val closeThresholdPx = with(density) { CLOSE_PULL_THRESHOLD.toPx() }
        val currentType = media.getOrNull(currentIndex)?.type?.takeUnless { waitingForRestoredPage }
        val hasTransport = currentType == MediaType.VIDEO || currentType == MediaType.AUDIO
        val latestClose by rememberUpdatedState(close)
        val pullToClose = remember(closeThresholdPx) { PullPastEndToClose(closeThresholdPx) { latestClose() } }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color(OrbinDesignTokens.Dark.mediaBackdrop))
                    // Vertical paging and pull-past-end coexist with deliberate sideways close.
                    .nestedScroll(pullToClose)
                    .readerMediaSwipeToClose(close, toolbarHeight, if (hasTransport) 160.dp else 0.dp)
                    .semantics {
                        val navActions =
                            buildList {
                                if (!waitingForRestoredPage && currentIndex < media.lastIndex) {
                                    add(
                                        CustomAccessibilityAction(nextFileLabel) {
                                            scope.launch { selection.state.animateScrollToPage(currentIndex + 1) }
                                            true
                                        },
                                    )
                                }
                                if (!waitingForRestoredPage && currentIndex > 0) {
                                    add(
                                        CustomAccessibilityAction(previousFileLabel) {
                                            scope.launch { selection.state.animateScrollToPage(currentIndex - 1) }
                                            true
                                        },
                                    )
                                }
                            }
                        if (navActions.isNotEmpty()) {
                            customActions = navActions
                        }
                    },
        ) {
            if (waitingForRestoredPage) NextLoading()
            if (!waitingForRestoredPage) {
                GalleryMediaPager(
                    content = ready,
                    selection = selection,
                    modifier = Modifier.fillMaxSize(),
                ) { item, isActive, isNear, pageKey ->
                    var revealed by remember(item.id, item.isSpoiler) { mutableStateOf(!item.isSpoiler) }
                    val picture = item.type == MediaType.IMAGE || item.type == MediaType.ANIMATED_IMAGE
                    // Only an uncovered picture lends its colors; a covered one stays on black.
                    val backdrop =
                        rememberMediaTint(item.thumbnailUrl, settings.tintedMediaBackground && picture && revealed)
                    Box(
                        modifier = Modifier.fillMaxSize().background(backdrop),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!revealed) {
                            Box(
                                modifier =
                                    Modifier.fillMaxSize().clickable {
                                        revealed = true
                                        revealedSources[item.sourceUrl] = true
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.gallery_spoiler_reveal),
                                    color = Color.White,
                                    style = OrbinType.labelMedium,
                                )
                            }
                        } else if (item.type == MediaType.VIDEO || item.type == MediaType.AUDIO) {
                            if (isActive) {
                                // Only CURRENT plays; neighbours prepare in playerPool once settled.
                                VideoPlayer(
                                    url = item.sourceUrl,
                                    modifier = Modifier.fillMaxSize(),
                                    autoPlay = playback.autoplay,
                                    muted = viewerMuted,
                                    loop = loopOverride ?: (playback.loopVideos && !settings.fullscreenAutoAdvance),
                                    active = true,
                                    playbackSpeed = playbackSpeed,
                                    onControlsToggle = { chromeVisible = it },
                                    onMuteIntentChange = {
                                        viewerMuted = it
                                        SessionAudio.muted = it
                                        feedbackMessage = if (it) "Muted" else "Unmuted"
                                    },
                                    zoomable = true,
                                    onPlaybackEnded = {
                                        val completedKey = pageKey
                                        scope.launch {
                                            val selected = latestSelection
                                            if (latestReady.media.isEmpty()) return@launch
                                            nextMediaPageAfterCompletion(
                                                completedKey,
                                                selected.activePageKey,
                                                selected.activeIndexIn(latestReady),
                                                latestReady.media.size,
                                                autoAdvance,
                                                lifecycleOwner.lifecycle.currentState.isAtLeast(
                                                    Lifecycle.State.RESUMED,
                                                ),
                                                selected.state.isScrollInProgress,
                                            )?.let { selected.state.animateScrollToPage(it) }
                                        }
                                    },
                                )
                            } else {
                                MediaThumbnail(
                                    attachment = item,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit,
                                )
                            }
                        } else {
                            ZoomableImage(
                                url = item.sourceUrl,
                                contentDescription = item.originalFileName,
                                modifier = Modifier.fillMaxSize(),
                                placeholderUrl = item.thumbnailUrl,
                                active = isActive || (preloadsNeighbourImages && isNear),
                                onTap = { chromeVisible = !chromeVisible },
                                onLongPress = { actionsFor = item },
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier =
                    Modifier.align(Alignment.TopCenter).fillMaxWidth().onSizeChanged {
                        toolbarHeight = with(density) { it.height.toDp() }
                    },
            ) {
                val currentItem = media[currentIndex]
                SyncMediaTopBar(
                    filename =
                        if (waitingForRestoredPage) {
                            stringResource(
                                R.string.next_media_title,
                            )
                        } else {
                            currentItem.originalFileName
                        },
                    position = if (waitingForRestoredPage) "" else "${currentIndex + 1}/${media.size}",
                    closeLabel = closeLabel,
                    onClose = close,
                ) {
                    if (!waitingForRestoredPage) {
                        SyncMediaAction(
                            imageVector = Icons.Filled.MoreVert,
                            label = stringResource(R.string.gallery_more_options),
                            onClick = { actionsFor = currentItem },
                        )
                    }
                }
            }

            if (!waitingForRestoredPage) {
                val currentItem = media[currentIndex]
                AnimatedVisibility(
                    visible = chromeVisible && !detailsOpen,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(bottom = if (hasTransport) DETAILS_ABOVE_TRANSPORT else 24.dp),
                ) {
                    SyncMediaRightRail {
                        SyncMediaRailAction(
                            imageVector = Icons.Outlined.BookmarkBorder,
                            label = stringResource(R.string.gallery_save),
                            onClick = { save(currentItem) },
                        )
                        SyncMediaRailAction(
                            imageVector = Icons.Outlined.Share,
                            label = stringResource(R.string.gallery_share),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.ToggleOn)
                                scope.launch {
                                    viewModel.shareMedia(currentItem.sourceUrl, currentItem.originalFileName)
                                }
                            },
                        )
                        SyncMediaRailAction(
                            imageVector = Icons.Outlined.Forum,
                            label = stringResource(R.string.gallery_thread),
                            onClick = close,
                        )
                        if (hasTransport) {
                            SyncMediaRailAction(
                                imageVector =
                                    if (viewerMuted) {
                                        Icons.AutoMirrored.Outlined.VolumeOff
                                    } else {
                                        Icons.AutoMirrored.Outlined.VolumeUp
                                    },
                                label =
                                    stringResource(
                                        if (viewerMuted) R.string.gallery_unmute else R.string.gallery_mute,
                                    ),
                                selected = viewerMuted,
                                onClick = {
                                    viewerMuted = !viewerMuted
                                    SessionAudio.muted = viewerMuted
                                    feedbackMessage = if (viewerMuted) "Muted" else "Unmuted"
                                },
                            )
                            SyncMediaRailAction(
                                imageVector = Icons.Outlined.Speed,
                                label = stringResource(R.string.gallery_speed),
                                selected = playbackSpeed != 1f,
                                badgeText = if (playbackSpeed == 1f) "1×" else "$playbackSpeed×",
                                onClick = {
                                    val speeds = listOf(1f, 1.25f, 1.5f, 2f, 0.5f)
                                    val nextSpeed = speeds[(speeds.indexOf(playbackSpeed) + 1) % speeds.size]
                                    playbackSpeed = nextSpeed
                                    feedbackMessage = if (nextSpeed == 1f) "1×" else "$nextSpeed×"
                                },
                            )
                        }
                        SyncMediaRailAction(
                            imageVector = Icons.Outlined.FileDownload,
                            label = downloadLabel,
                            onClick = { save(currentItem) },
                        )
                    }
                }
                MediaDetailsPanel(
                    info =
                        MediaFileInfo(
                            currentItem.originalFileName,
                            currentItem.extension,
                            currentItem.width,
                            currentItem.height,
                            currentItem.sizeBytes,
                            currentItem.durationMs,
                        ),
                    position = "${currentIndex + 1}/${media.size}",
                    open = detailsOpen,
                    onOpenChange = { detailsOpen = it },
                    // Clear of a clip's seek bar or the image action bar.
                    bottomInset = if (chromeVisible) DETAILS_ABOVE_TRANSPORT else 0.dp,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }

            actionsFor?.let { attachment ->
                MediaActionsMenu(
                    attachment = attachment,
                    onSave = save,
                    onDismiss = { actionsFor = null },
                    onSaveRemaining =
                        if (checkNotNull(loaded).threadMedia.size > 1) {
                            { requestSave { viewModel.downloadRestOfThread(currentIndex) } }
                        } else {
                            null
                        },
                    playbackSpeed =
                        playbackSpeed.takeIf {
                            attachment.type == MediaType.VIDEO ||
                                attachment.type == MediaType.AUDIO
                        },
                    onPlaybackSpeedChange = {
                        playbackSpeed = it
                        feedbackMessage = "${it}x"
                    },
                    loopEnabled =
                        (loopOverride ?: (playback.loopVideos && !settings.fullscreenAutoAdvance)).takeIf {
                            attachment.type == MediaType.VIDEO ||
                                attachment.type == MediaType.AUDIO
                        },
                    onLoopChange = {
                        loopOverride = it
                        feedbackMessage = if (it) "Loop on" else "Loop off"
                    },
                    onEnterPip =
                        if (attachment.type == MediaType.VIDEO || attachment.type == MediaType.AUDIO) {
                            {
                                runCatching {
                                    context.findComponentActivity()?.enterPictureInPictureMode(
                                        PictureInPictureParams.Builder().build(),
                                    )
                                }.getOrNull()
                            }
                        } else {
                            null
                        },
                    autoAdvance = settings.fullscreenAutoAdvance,
                    onAutoAdvanceChange = viewModel::setAutoAdvance,
                    onShowMediaFilter = { filterMenu = true },
                    onFileInfo = { fileInfo = it },
                    onImageSearch =
                        if (!settings.strictDohEnabled &&
                            (!attachment.isSpoiler || revealedSources[attachment.sourceUrl] == true)
                        ) {
                            mediaSearchTarget(
                                attachment.sourceUrl,
                                attachment.thumbnailUrl,
                                mediaKindOf(attachment.type.name),
                            )?.let { target ->
                                { _: MediaAttachment -> imageSearch = target }
                            }
                        } else {
                            null
                        },
                    onShare = { attachment ->
                        scope.launch { viewModel.shareMedia(attachment.sourceUrl, attachment.originalFileName) }
                    },
                    onCopyImage = { attachment ->
                        scope.launch {
                            viewModel.copyImage(attachment.sourceUrl)
                            haptics.performHapticFeedback(HapticFeedbackType.ToggleOn)
                        }
                    },
                )
            }

            fileInfo?.let { file ->
                MediaFileInfoDialog(
                    MediaFileInfo(
                        file.originalFileName,
                        file.extension,
                        file.width,
                        file.height,
                        file.sizeBytes,
                        file.durationMs,
                    ),
                    onDismiss = { fileInfo = null },
                )
            }
            imageSearch?.let { target ->
                ReverseImageSearchDialog(
                    imageUrl = target,
                    onOpenUrl = { url ->
                        imageSearch = null
                        uriHandler.openUri(url)
                    },
                    onDismiss = { imageSearch = null },
                )
            }

            AnimatedVisibility(
                visible = feedbackMessage != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center),
            ) {
                val pillShape = RoundedCornerShape(OrbinDesignTokens.PILL_CORNER.dp)
                Text(
                    text = feedbackMessage.orEmpty(),
                    color = Color(OrbinDesignTokens.Dark.text),
                    style = OrbinType.labelMedium,
                    modifier =
                        Modifier
                            .clip(pillShape)
                            .background(Color(OrbinDesignTokens.Dark.raised))
                            .border(
                                BorderStroke(OrbinDesignTokens.HAIRLINE.dp, Color(OrbinDesignTokens.Dark.divider)),
                                pillShape,
                            ).padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            if (downloadState.isBusy) {
                val progressShape = RoundedCornerShape(OrbinDesignTokens.CARD_CORNER.dp)
                Column(
                    modifier =
                        Modifier
                            .align(Alignment.TopCenter)
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                            ).padding(top = toolbarHeight + 8.dp)
                            .fillMaxWidth(0.92f)
                            .clip(progressShape)
                            .background(Color(OrbinDesignTokens.Dark.raised))
                            .border(
                                BorderStroke(OrbinDesignTokens.HAIRLINE.dp, Color(OrbinDesignTokens.Dark.divider)),
                                progressShape,
                            ).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = downloadState.label ?: stringResource(R.string.gallery_preparing_media),
                        color = Color(OrbinDesignTokens.Dark.text),
                        style = OrbinType.footnote,
                    )
                    NextLinearProgress(progress = downloadState.progressValue)
                }
            }
        }
    }
}

/**
 * Closes the viewer when a drag keeps going past the first or last item.
 *
 * The pager is vertical, so an ordinary swipe down goes back an item; only the part of a drag the
 * pager cannot use — past either end — counts towards closing, and only once it is long enough to
 * be deliberate.
 */
private class PullPastEndToClose(
    private val thresholdPx: Float,
    private val onClose: () -> Unit,
) : NestedScrollConnection {
    private var pulled = 0f

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (source == NestedScrollSource.UserInput) {
            if (available.y == 0f || (pulled != 0f && (pulled > 0f) != (available.y > 0f))) {
                pulled = available.y
            } else {
                pulled += available.y
            }
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (abs(pulled) >= thresholdPx) onClose()
        pulled = 0f
        return Velocity.Zero
    }

    override suspend fun onPostFling(
        consumed: Velocity,
        available: Velocity,
    ): Velocity {
        pulled = 0f
        return Velocity.Zero
    }
}

private tailrec fun Context.findComponentActivity(): ComponentActivity? =
    when (this) {
        is ComponentActivity -> this
        is ContextWrapper -> baseContext.findComponentActivity()
        else -> null
    }

private val CLOSE_PULL_THRESHOLD = 96.dp

/** How far the details handle sits above the bottom while a clip shows its transport controls. */
private val DETAILS_ABOVE_TRANSPORT = 96.dp
