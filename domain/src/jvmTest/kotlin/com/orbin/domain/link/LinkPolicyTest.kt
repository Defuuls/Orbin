package com.orbin.domain.link

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

class LinkPolicyTest {
    @Test
    fun `well formed https links are kept, trimmed`() {
        assertThat(LinkPolicy.sanitize("https://example.org/a")).isEqualTo("https://example.org/a")
        assertThat(LinkPolicy.sanitize(" https://example.com/path ")).isEqualTo("https://example.com/path")
        assertThat(LinkPolicy.sanitize("HTTPS://example.com")).isEqualTo("HTTPS://example.com")
        assertThat(LinkPolicy.sanitize("https://example.com/a?b=c#d")).isEqualTo("https://example.com/a?b=c#d")
    }

    @Test
    fun `everything that is not well formed https is rejected`() {
        listOf(
            "http://example.com",
            "https://",
            "https:///path",
            "https://example.com/a b",
            "https://example.com\\@evil.test",
            "javascript:alert(1)",
            "JavaScript:alert(1)",
            "data:text/html,hi",
            "vbscript:msgbox",
            "file:///tmp/file",
            "about:blank",
            "blob:https://example.com/id",
            "intent://scan/#Intent;end",
            "market://details?id=x",
            "mailto:someone@example.com",
            "www.example.com",
            "",
            "   ",
        ).forEach { assertWithMessage(it).that(LinkPolicy.sanitize(it)).isNull() }
    }
}
