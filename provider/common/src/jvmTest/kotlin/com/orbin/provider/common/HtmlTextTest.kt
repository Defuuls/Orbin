package com.orbin.provider.common

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HtmlTextTest {
    @Test
    fun `named and numeric entities decode`() {
        assertThat(
            HtmlText.decodeEntities("Tom &amp; Jerry &gt;&gt; &#039;q&#039; &#39;r&#39; &quot;s&quot; &apos;t&apos;"),
        ).isEqualTo("Tom & Jerry >> 'q' 'r' \"s\" 't'")
        assertThat(HtmlText.decodeEntities("a&nbsp;b &#x1F600; &#65;")).isEqualTo("a b 😀 A")
    }

    @Test
    fun `control characters and surrogates decode to nothing but tab and line breaks survive`() {
        assertThat(HtmlText.decodeEntities("x&#0;&#x1F;&#xD800;y")).isEqualTo("xy")
        assertThat(HtmlText.decodeEntities("a&#9;b&#10;c&#13;d")).isEqualTo("a\tb\nc\rd")
    }

    @Test
    fun `unrecognised and unterminated entities stay literal`() {
        assertThat(
            HtmlText.decodeEntities("&amp &unknown; &#xZZ;"),
        ).isEqualTo("&amp &unknown; &#xZZ;")
        // A number beyond Unicode is not a character: it decodes to nothing, like a control character.
        assertThat(HtmlText.decodeEntities("a&#99999999;b")).isEqualTo("ab")
        assertThat(HtmlText.decodeEntities("&".repeat(1_000) + "&amp;")).isEqualTo("&".repeat(1_001))
    }

    @Test
    fun `absolute http links site paths and same-page anchors are safe`() {
        for (href in listOf(
            "https://example.org/x?y=1",
            "http://example.org",
            "/g/thread/1#p2",
            "/tech/",
            "#p123",
            "#bottom",
        )) {
            assertThat(HtmlText.safeLinkHref(href)).isEqualTo(href)
        }
        assertThat(HtmlText.safeLinkHref("  https://example.org  ")).isEqualTo("https://example.org")
    }

    @Test
    fun `relative paths whose target depends on the page are refused`() {
        for (href in listOf("./res/1.html", "?page=2", "res/1.html", "../x", "//evil.example/x")) {
            assertThat(HtmlText.safeLinkHref(href)).isNull()
        }
    }

    @Test
    fun `other schemes and malformed links are refused`() {
        val refused =
            listOf(
                null,
                "",
                "   ",
                "javascript:alert(1)",
                " JaVaScRiPt:alert(1)",
                "data:text/html,x",
                "vbscript:x",
                "file:///etc/passwd",
                "about:blank",
                "blob:https://x/y",
                "jar:x",
                "intent://x",
                "mailto:a@b.example",
                "ftp://files.example/x",
                "https://exa mple.org",
                "https://example.org/\u0000",
            )
        for (href in refused) assertThat(HtmlText.safeLinkHref(href)).isNull()
    }
}
