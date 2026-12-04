package com.orbin.media.share

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MediaFileShareTest {
    @Test
    fun `the attachment's own file name is kept`() {
        assertThat(shareFileName("1234.webm", "https://example.test/src/9876.webm")).isEqualTo("1234.webm")
    }

    @Test
    fun `a name without an extension falls back to the url's file name`() {
        assertThat(shareFileName("clip", "https://example.test/src/9876.mp4?x=1")).isEqualTo("9876.mp4")
    }

    @Test
    fun `path separators are dropped from the shared file name`() {
        assertThat(shareFileName("../../etc/passwd.png", "https://example.test/a.png")).isEqualTo("etcpasswd.png")
    }

    @Test
    fun `an empty name becomes a neutral default`() {
        assertThat(shareFileName("", "https://example.test/")).isEqualTo("media")
    }

    @Test
    fun `mime types follow the shared file's extension`() {
        assertThat(shareMimeType("a.webm")).isEqualTo("video/webm")
        assertThat(shareMimeType("a.GIF")).isEqualTo("image/gif")
        assertThat(shareMimeType("a.mp4")).isEqualTo("video/mp4")
        assertThat(shareMimeType("a")).isEqualTo("*/*")
    }
}
