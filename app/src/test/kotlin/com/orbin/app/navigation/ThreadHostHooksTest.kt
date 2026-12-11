package com.orbin.app.navigation

import com.orbin.presentation.thread.ThreadFileKindFilter
import com.orbin.presentation.thread.ThreadPost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThreadHostHooksTest {
    @Test
    fun volumeKeysStepUntilTheEnds() {
        val posts = listOf(post(1), post(2), post(3))
        assertEquals(1L, threadVolumeStep(posts, highlight = null, forward = true))
        assertEquals(2L, threadVolumeStep(posts, highlight = 1L, forward = true))
        assertNull(threadVolumeStep(posts, highlight = 3L, forward = true))
        assertEquals(2L, threadVolumeStep(posts, highlight = 3L, forward = false))
        assertNull(threadVolumeStep(emptyList(), highlight = null, forward = true))
    }

    @Test
    fun galleryFiltersMatchTheExistingViewer() {
        assertNull(galleryFilterName(ThreadFileKindFilter.All))
        assertEquals("IMAGES", galleryFilterName(ThreadFileKindFilter.Still))
        assertEquals("IMAGES", galleryFilterName(ThreadFileKindFilter.Gif))
        assertEquals("VIDEOS", galleryFilterName(ThreadFileKindFilter.Video))
    }

    private fun post(id: Long) =
        ThreadPost(
            id = id,
            opening = id == 1L,
            author = "a",
            time = "",
            depth = 0,
            originalPoster = id == 1L,
            fresh = false,
            collapsed = false,
            hiddenChildren = 0,
            body = emptyList(),
            plain = "",
            media = emptyList(),
            actions = emptyList(),
        )
}
