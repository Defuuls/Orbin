package com.orbin.presentation.immersive

import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.feed.FeedMediaKind
import com.orbin.presentation.feed.FeedPost
import com.orbin.presentation.feed.immersiveFiles
import com.orbin.presentation.state.ScreenState
import kotlinx.collections.immutable.toPersistentList

internal data class ImmersiveStep(
    val session: ImmersiveSession,
    val effects: List<ImmersiveEffect> = emptyList(),
)

internal fun ImmersiveSession.apply(intent: ImmersiveIntent): ImmersiveStep =
    applyMove(intent) ?: applyPlayback(intent) ?: applyCommand(intent)

internal fun ImmersiveSession.publish(): ScreenState<ImmersiveContent> =
    if (posts.isEmpty()) {
        ScreenState.Empty(MessageKey.FEED_EMPTY_NO_THREADS)
    } else {
        ScreenState.Content(toContent())
    }

private fun ImmersiveSession.toContent(): ImmersiveContent =
    ImmersiveContent(
        posts = posts.toPersistentList(),
        index = index,
        fileIndex = fileIndex,
        overlayVisible = overlayVisible,
        paused = paused,
        muted = muted,
        fast = fast,
        revealed = revealed,
        autoAdvance = autoAdvance,
        reduceMotion = reduceMotion,
        menuOpen = menuOpen,
        repliesOpen = repliesOpen,
        scale = scale,
        playback = playback(),
        decode = decodePlan(),
        storyDwellMs = storyDwell(),
    )

internal fun ImmersiveSession.alone(): ImmersiveStep = ImmersiveStep(this)

internal fun ImmersiveSession.with(effect: ImmersiveEffect): ImmersiveStep = ImmersiveStep(this, listOf(effect))

private fun ImmersiveSession.settled(): ImmersiveSession =
    copy(fileIndex = 0, scale = IMMERSIVE_MIN_SCALE, fast = false, paused = false, menuOpen = false)

private fun ImmersiveSession.applyMove(intent: ImmersiveIntent): ImmersiveStep? =
    when (intent) {
        ImmersiveIntent.NextThread -> moveThread(forward = true)
        ImmersiveIntent.PreviousThread -> moveThread(forward = false)
        ImmersiveIntent.NextFile -> moveFile(forward = true)
        ImmersiveIntent.PreviousFile -> moveFile(forward = false)
        is ImmersiveIntent.ShowThread -> showThread(intent.index)
        is ImmersiveIntent.ShowFile -> showFile(intent.index)
        ImmersiveIntent.AdvanceStory -> advanceStory()
        is ImmersiveIntent.ReplacePosts -> replace(intent.posts)
        else -> null
    }

private fun ImmersiveSession.moveThread(forward: Boolean): ImmersiveStep {
    val next = index + if (forward) 1 else -1
    if (next !in posts.indices) return alone()
    return copy(index = next).settled().alone()
}

private fun ImmersiveSession.moveFile(forward: Boolean): ImmersiveStep {
    val next = fileIndex + if (forward) 1 else -1
    if (next !in currentFiles().indices) return alone()
    return copy(fileIndex = next, scale = IMMERSIVE_MIN_SCALE, fast = false, paused = false).alone()
}

private fun ImmersiveSession.showThread(at: Int): ImmersiveStep {
    if (at == index || at !in posts.indices) return alone()
    return copy(index = at).settled().alone()
}

private fun ImmersiveSession.showFile(at: Int): ImmersiveStep {
    if (at == fileIndex || at !in currentFiles().indices) return alone()
    return copy(fileIndex = at, scale = IMMERSIVE_MIN_SCALE, fast = false, paused = false).alone()
}

private fun ImmersiveSession.advanceStory(): ImmersiveStep {
    if (storyDwell() == null) return alone()
    val file = moveFile(forward = true)
    if (file.session.fileIndex != fileIndex) return file
    return moveThread(forward = true)
}

private fun ImmersiveSession.replace(incoming: List<FeedPost>): ImmersiveStep {
    val kept = current()?.id
    val found = incoming.indexOfFirst { it.id == kept }
    val nextIndex = (if (found >= 0) found else index).coerceIn(0, (incoming.size - 1).coerceAtLeast(0))
    val files = incoming.getOrNull(nextIndex)?.immersiveFiles().orEmpty()
    return copy(
        posts = incoming,
        index = if (incoming.isEmpty()) 0 else nextIndex,
        fileIndex = fileIndex.coerceAtMost((files.size - 1).coerceAtLeast(0)),
    ).alone()
}

private fun ImmersiveSession.applyPlayback(intent: ImmersiveIntent): ImmersiveStep? =
    when (intent) {
        ImmersiveIntent.TogglePause -> copy(paused = !paused).alone()
        ImmersiveIntent.HoldFast -> hold()
        ImmersiveIntent.ReleaseFast -> copy(fast = false).alone()
        ImmersiveIntent.ToggleMute -> copy(muted = !muted).alone()
        is ImmersiveIntent.Reveal -> copy(revealed = revealed + intent.fileId).alone()
        is ImmersiveIntent.SetScale -> zoomBy(intent.zoom)
        ImmersiveIntent.ZoomIn -> zoomTo(IMMERSIVE_MAX_SCALE)
        ImmersiveIntent.ZoomOut -> zoomTo(IMMERSIVE_MIN_SCALE)
        is ImmersiveIntent.SetAutoplay -> copy(autoplay = intent.mode).alone()
        is ImmersiveIntent.SetNetwork -> copy(metered = intent.metered, dataSaver = intent.dataSaver).alone()
        is ImmersiveIntent.SetReduceMotion -> reduce(intent.enabled)
        ImmersiveIntent.ToggleAutoAdvance -> copy(autoAdvance = !autoAdvance).alone()
        ImmersiveIntent.OpenPlayer -> openPlayer()
        else -> null
    }

private fun ImmersiveSession.reduce(enabled: Boolean): ImmersiveStep =
    copy(reduceMotion = enabled, fast = if (enabled) false else fast).alone()

private fun ImmersiveSession.hold(): ImmersiveStep {
    val file = currentFile() ?: return alone()
    if (file.kind != FeedMediaKind.Video || isSpoilerCovered(file)) return alone()
    return copy(fast = true).alone()
}

private fun ImmersiveSession.zoomBy(zoom: Float): ImmersiveStep {
    if (!canZoom()) return alone()
    return copy(scale = clampImmersiveScale(scale, zoom)).alone()
}

private fun ImmersiveSession.zoomTo(target: Float): ImmersiveStep {
    if (!canZoom()) return alone()
    return copy(scale = target).alone()
}

private fun ImmersiveSession.openPlayer(): ImmersiveStep {
    val post = current() ?: return alone()
    val file = currentFile() ?: return alone()
    if (isSpoilerCovered(file)) return alone()
    return copy(menuOpen = false).with(ImmersiveEffect.Play(post, file))
}

private fun ImmersiveSession.applyCommand(intent: ImmersiveIntent): ImmersiveStep =
    when (intent) {
        ImmersiveIntent.ToggleOverlay -> copy(overlayVisible = !overlayVisible, menuOpen = false).alone()
        ImmersiveIntent.OpenThread -> openThread()
        is ImmersiveIntent.SetWatched -> mark(saved = null, watched = intent.watched)
        is ImmersiveIntent.SetSaved -> mark(saved = intent.saved, watched = null)
        ImmersiveIntent.Share -> share()
        ImmersiveIntent.Hide -> hideCurrent()
        ImmersiveIntent.SaveFile -> saveFile()
        ImmersiveIntent.Close -> with(ImmersiveEffect.Close)
        ImmersiveIntent.OpenMenu -> copy(menuOpen = true, overlayVisible = true).alone()
        ImmersiveIntent.DismissMenu -> copy(menuOpen = false).alone()
        is ImmersiveIntent.SetReplies -> copy(repliesOpen = intent.open).alone()
        else -> alone()
    }
