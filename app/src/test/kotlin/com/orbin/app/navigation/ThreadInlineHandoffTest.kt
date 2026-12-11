package com.orbin.app.navigation

import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.thread.ThreadEffect
import com.orbin.presentation.thread.ThreadViewerFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ThreadInlineHandoffTest {
    @Test
    fun theThreadFlagStaysOffAndThePageUsesTheExistingPlayer() {
        assertFalse(ScreenFlags.THREAD)
        assertSame(InstalledInlinePlayer, threadInlinePlayer)
    }

    @Test
    fun onlyAnHttpsVideoHandsItsPlayheadToTheExistingViewer() {
        val video = file(url = "https://example.test/clip.webm", video = true)
        val still = file(url = "https://example.test/still.jpg", video = false)
        assertEquals(
            "https://example.test/clip.webm",
            inlinePlaybackHandoff(ThreadEffect.OpenViewer(0, 1, video.url, listOf(video))),
        )
        assertNull(inlinePlaybackHandoff(ThreadEffect.OpenViewer(0, 1, still.url, listOf(still))))
        val insecure = video.copy(url = "http://example.test/clip.webm")
        assertNull(inlinePlaybackHandoff(ThreadEffect.OpenViewer(0, 1, insecure.url, listOf(insecure))))
        assertNull(inlinePlaybackHandoff(ThreadEffect.Close))
    }

    private fun file(
        url: String,
        video: Boolean,
    ) = ThreadViewerFile(postId = 1, url = url, video = video, animated = false, spoiler = false)
}
