package com.orbin.presentation.thread

import com.orbin.domain.media.viewerFiles

/** Every file the viewer can show, in the same order, including covered spoilers. */
internal fun fileTiles(hold: ThreadHold): List<ThreadFileTile> =
    hold.thread?.viewerFiles().orEmpty().map { entry ->
        val file = entry.attachment
        ThreadFileTile(
            postId = entry.postId.value,
            viewerIndex = entry.index,
            width = file.width,
            height = file.height,
            kind = file.threadKind(),
            spoiler = file.isSpoiler,
            revealed = entry.key in hold.revealedMedia,
            description = file.originalFileName.ifBlank { file.extension },
            url = file.sourceUrl,
        )
    }

/** Board playback when this thread has one, otherwise the app default. */
internal fun playbackOf(hold: ThreadHold): ThreadPlayback {
    val thread = hold.thread ?: return ThreadPlayback()
    val resolved = hold.settings.playbackPreferences.resolve(thread.key.provider, thread.key.board)
    return ThreadPlayback(
        autoplay = resolved.autoplay,
        startMuted = resolved.startMuted,
        loop = resolved.loopVideos,
    )
}
