package com.orbin.presentation.immersive

import com.orbin.core.model.CardAutoplayMode
import com.orbin.core.model.allowsOnNetwork
import com.orbin.core.model.showsTwoPanes
import com.orbin.presentation.feed.FeedMedia
import com.orbin.presentation.feed.FeedMediaKind
import com.orbin.presentation.feed.FeedPost
import com.orbin.presentation.feed.immersiveFiles

/** Phone column. Matches the design system's mockup phone width. It is not a shared token yet. */
const val IMMERSIVE_PHONE_COLUMN_DP = 390

const val IMMERSIVE_MIN_SCALE = 1f

/** Same step the media viewer proposes for a double tap. Pinch stops here. */
const val IMMERSIVE_MAX_SCALE = 2f

const val IMMERSIVE_RATE = 1f

const val IMMERSIVE_FAST_RATE = 2f

/**
 * How long an image or GIF stays before the next file. The spec does not name this dwell.
 * Videos do not use it.
 */
const val IMMERSIVE_STORY_DWELL_MS = 5_000L

internal data class ImmersiveSession(
    val posts: List<FeedPost> = emptyList(),
    val index: Int = 0,
    val fileIndex: Int = 0,
    val overlayVisible: Boolean = true,
    val paused: Boolean = false,
    val muted: Boolean = true,
    val fast: Boolean = false,
    val revealed: Set<String> = emptySet(),
    val autoplay: CardAutoplayMode = CardAutoplayMode.NEVER,
    val metered: Boolean = true,
    val dataSaver: Boolean = true,
    val reduceMotion: Boolean = false,
    val autoAdvance: Boolean = false,
    val menuOpen: Boolean = false,
    val repliesOpen: Boolean = false,
    val scale: Float = IMMERSIVE_MIN_SCALE,
)

internal fun ImmersiveSession.current(): FeedPost? = posts.getOrNull(index)

internal fun ImmersiveSession.currentFiles(): List<FeedMedia> = current()?.immersiveFiles().orEmpty()

internal fun ImmersiveSession.currentFile(): FeedMedia? = currentFiles().getOrNull(fileIndex)

internal fun ImmersiveSession.isSpoilerCovered(file: FeedMedia?): Boolean =
    file != null && file.spoiler && file.id !in revealed

internal fun ImmersiveSession.canZoom(): Boolean {
    val file = currentFile() ?: return false
    if (file.kind == FeedMediaKind.Video || isSpoilerCovered(file)) return false
    return true
}

internal fun ImmersiveSession.playback(): ImmersivePlayback {
    val file = currentFile()
    val allowed = autoplay.allowsOnNetwork(isMetered = metered, isDataSaver = dataSaver)
    val active = file != null && file.kind == FeedMediaKind.Video && !isSpoilerCovered(file) && allowed && !paused
    return ImmersivePlayback(
        active = active,
        fileId = file?.id,
        sourceUrl = if (active) file.sourceUrl else null,
        muted = muted,
        rate = if (fast && active) IMMERSIVE_FAST_RATE else IMMERSIVE_RATE,
        looping = true,
    )
}

internal fun ImmersiveSession.storyDwell(): Long? {
    val file = currentFile() ?: return null
    if (!canAdvance(file)) return null
    return IMMERSIVE_STORY_DWELL_MS
}

private fun ImmersiveSession.canAdvance(file: FeedMedia): Boolean {
    if (!autoAdvance || reduceMotion || paused) return false
    if (file.kind == FeedMediaKind.Video || isSpoilerCovered(file)) return false
    return true
}

internal fun ImmersiveSession.decodePlan(): List<ImmersiveDecode> {
    if (posts.isEmpty()) return emptyList()
    val slots = if (metered || dataSaver) listOf(index to fileIndex) else neighborSlots()
    return slots.mapNotNull { (postAt, fileAt) -> decodeAt(postAt, fileAt) }.distinctBy { it.postId to it.fileId }
}

private fun ImmersiveSession.neighborSlots(): List<Pair<Int, Int>> {
    val slots = ArrayList<Pair<Int, Int>>()
    val files = currentFiles()
    for (delta in -1..1) {
        val at = fileIndex + delta
        if (at in files.indices) slots += index to at
    }
    for (delta in intArrayOf(-1, 1)) {
        val postAt = index + delta
        if (postAt in posts.indices && posts[postAt].immersiveFiles().isNotEmpty()) slots += postAt to 0
    }
    return slots
}

private fun ImmersiveSession.decodeAt(
    postAt: Int,
    fileAt: Int,
): ImmersiveDecode? {
    val post = posts.getOrNull(postAt)
    val file = post?.immersiveFiles()?.getOrNull(fileAt)
    if (post == null || file == null) return null
    val url = if (file.kind == FeedMediaKind.Video) file.thumbnailUrl else file.sourceUrl
    if (isSpoilerCovered(file) || url.isBlank()) return null
    return ImmersiveDecode(post.id, file.id, url)
}

fun immersiveFrame(
    widthDp: Int,
    heightDp: Int,
): ImmersiveFrame {
    if (!showsTwoPanes(widthDp, heightDp) || widthDp <= IMMERSIVE_PHONE_COLUMN_DP) {
        return ImmersiveFrame(0, widthDp.coerceAtLeast(0), 0, 0)
    }
    val side = (widthDp - IMMERSIVE_PHONE_COLUMN_DP) / 2
    return ImmersiveFrame(
        columnStartDp = side,
        columnWidthDp = IMMERSIVE_PHONE_COLUMN_DP,
        panelStartDp = side + IMMERSIVE_PHONE_COLUMN_DP,
        panelWidthDp = widthDp - side - IMMERSIVE_PHONE_COLUMN_DP,
    )
}

fun clampImmersiveScale(
    current: Float,
    zoom: Float,
): Float {
    if (zoom == IMMERSIVE_MIN_SCALE) return current
    return (current * zoom).coerceIn(IMMERSIVE_MIN_SCALE, IMMERSIVE_MAX_SCALE)
}

/**
 * Right moves toward the next file in left-to-right layout. In right-to-left layout the
 * visual keys swap, matching the media viewer: Left moves toward the higher index.
 */
fun horizontalKeyMovesForward(
    keyRight: Boolean,
    rtl: Boolean,
): Boolean = if (rtl) !keyRight else keyRight
