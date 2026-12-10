package com.orbin.media.share

import com.google.common.truth.Truth.assertThat
import com.orbin.platform.ShareSheet
import com.orbin.platform.SharedFile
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
    fun `a file the sheet rejects falls back to the link`() {
        val sheet = RecordingSheet(acceptsFile = false)
        val shared =
            sheet.shareFileOrLink(
                SharedFile("/outside/note.png", "image/png", "note.png"),
                "https://example.test/a.png",
            )

        assertThat(shared).isFalse()
        assertThat(sheet.files).isEqualTo(1)
        assertThat(sheet.links).containsExactly("https://example.test/a.png")
    }

    @Test
    fun `mime types follow the shared file's extension`() {
        assertThat(shareMimeType("a.webm")).isEqualTo("video/webm")
        assertThat(shareMimeType("a.GIF")).isEqualTo("image/gif")
        assertThat(shareMimeType("a.mp4")).isEqualTo("video/mp4")
        assertThat(shareMimeType("a")).isEqualTo("*/*")
    }
}

private class RecordingSheet(
    private val acceptsFile: Boolean,
) : ShareSheet {
    val links = mutableListOf<String>()
    var files = 0

    override fun shareText(
        text: String,
        url: String?,
    ): Boolean {
        links += text
        return text.isNotBlank()
    }

    override fun shareFile(file: SharedFile): Boolean {
        files += 1
        return acceptsFile
    }
}
