package com.orbin.core.model.stream

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.Clip
import org.junit.Test

class ClipExportTest {
    private fun clip(
        url: String,
        title: String = "",
    ) = Clip(url = url, title = title, createdAtMillis = 1L)

    @Test
    fun aSafeLinkBecomesAClipTitledByItsHostAndPath() {
        val clip = ClipExport.clipFor("https://example.com/a/b?x=1#top", " /g/ 42 ", 99L)

        assertThat(clip).isEqualTo(Clip("https://example.com/a/b?x=1#top", "example.com/a/b", "/g/ 42", 99L))
    }

    @Test
    fun anythingButAWellFormedHttpsLinkIsNotClipped() {
        assertThat(ClipExport.clipFor("http://example.com", "", 1L)).isNull()
        assertThat(ClipExport.clipFor("javascript:alert(1)", "", 1L)).isNull()
        assertThat(ClipExport.clipFor("https://exa mple.com", "", 1L)).isNull()
        assertThat(ClipExport.clipFor("", "", 1L)).isNull()
    }

    @Test
    fun aLongLinkGivesABoundedTitle() {
        val title = ClipExport.titleFor("https://example.com/" + "a".repeat(500))

        assertThat(title.length).isAtMost(120)
        assertThat(title.endsWith("…")).isTrue()
    }

    @Test
    fun plainTextIsTitleThenLinkPerClip() {
        val text = ClipExport.plainText(listOf(clip("https://a.com/x", "A"), clip("https://b.com", "")))

        assertThat(text).isEqualTo("A\nhttps://a.com/x\n\nhttps://b.com")
    }

    @Test
    fun aTitleThatIsTheLinkIsNotRepeated() {
        assertThat(ClipExport.plainText(listOf(clip("https://a.com", "https://a.com")))).isEqualTo("https://a.com")
    }

    @Test
    fun aMultilineTitleBecomesOneLine() {
        val text = ClipExport.plainText(listOf(clip("https://a.com", "one\r\n two\n")))

        assertThat(text).isEqualTo("one two\nhttps://a.com")
    }

    @Test
    fun markdownEscapesWhatCouldEndTheLinkOrTheTitle() {
        val md = ClipExport.markdown(listOf(clip("https://a.com/f(x) y", "a [b] \\ c")))

        assertThat(md).isEqualTo("- [a \\[b\\] \\\\ c](https://a.com/f%28x%29%20y)")
    }

    @Test
    fun markdownFallsBackToTheLinkForABlankTitle() {
        val md = ClipExport.markdown(listOf(clip("https://a.com", "  ")))

        assertThat(md).isEqualTo("- [https://a.com](https://a.com)")
    }

    @Test
    fun noClipsExportToNothing() {
        assertThat(ClipExport.plainText(emptyList())).isEmpty()
        assertThat(ClipExport.markdown(emptyList())).isEmpty()
    }

    @Test
    fun aClipIdRoundTripsOnlyForASafeLink() {
        val id = StreamIds.clip("https://a.com/x")

        assertThat(id).isEqualTo("c:https://a.com/x")
        assertThat(StreamIds.parseClip(id)).isEqualTo("https://a.com/x")
        assertThat(StreamIds.clip("javascript:alert(1)")).isNull()
        assertThat(StreamIds.parseClip("c:javascript:alert(1)")).isNull()
        assertThat(StreamIds.parseClip("t:a|b|1")).isNull()
        assertThat(StreamIds.parseClip(null)).isNull()
    }
}
