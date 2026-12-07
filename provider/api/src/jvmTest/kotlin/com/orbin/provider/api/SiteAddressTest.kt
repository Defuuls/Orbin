package com.orbin.provider.api

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.ProviderId
import com.orbin.provider.api.SiteAddress.Parsed
import com.orbin.provider.api.SiteAddress.Problem
import org.junit.Test

class SiteAddressTest {
    private fun valid(input: String): SiteAddress = (SiteAddress.parse(input) as Parsed.Valid).address

    private fun problem(input: String): Problem? = (SiteAddress.parse(input) as? Parsed.Invalid)?.problem

    @Test
    fun `any link on a site reduces to its https root`() {
        for (input in listOf(
            "example.org",
            "https://example.org",
            "https://example.org/",
            "HTTPS://Example.ORG",
            "  https://example.org/b/res/1.html#p2  ",
            "example.org/b/catalog.html?x=1",
            "https://example.org:443/",
            "https://example.org./",
        )) {
            assertThat(valid(input).url).isEqualTo("https://example.org")
        }
    }

    @Test
    fun `the id is site and the host`() {
        val address = valid("https://boards.example.org/x")
        assertThat(address.providerId).isEqualTo(ProviderId("site:boards.example.org"))
        assertThat(SiteAddress.fromProviderId(address.providerId)).isEqualTo(address)
        assertThat(SiteAddress.fromProviderId(ProviderId("fourchan"))).isNull()
        assertThat(SiteAddress.fromProviderId(ProviderId("site:localhost"))).isNull()
    }

    @Test
    fun `international names are stored in their ASCII form`() {
        assertThat(valid("https://bücher.example").host).isEqualTo("xn--bcher-kva.example")
        assertThat(valid("München.example").host).isEqualTo("xn--mnchen-3ya.example")
        assertThat(valid("日本語.jp").host).isEqualTo("xn--wgv71a119e.jp")
        assertThat(valid("пример.example").host).isEqualTo("xn--e1afmkfd.example")
        assertThat(valid("xn--bcher-kva.example")).isEqualTo(valid("bücher.example"))
    }

    @Test
    fun `only https is accepted`() {
        for (input in listOf(
            "http://example.org",
            "ftp://example.org",
            "javascript:alert(1)",
            "mailto:a@example.org",
            "data:x",
        )) {
            assertThat(problem(input)).isEqualTo(Problem.NOT_HTTPS)
        }
    }

    @Test
    fun `credentials and other ports are refused`() {
        assertThat(problem("https://user:pass@example.org")).isEqualTo(Problem.HAS_CREDENTIALS)
        assertThat(problem("https://user@example.org")).isEqualTo(Problem.HAS_CREDENTIALS)
        assertThat(problem("https://example.org:8443")).isEqualTo(Problem.HAS_PORT)
        assertThat(problem("example.org:80")).isEqualTo(Problem.HAS_PORT)
        assertThat(problem("https://example.org:")).isEqualTo(Problem.HAS_PORT)
    }

    @Test
    fun `ip addresses in any form are refused`() {
        for (input in listOf(
            "https://127.0.0.1",
            "192.168.1.10",
            "https://10.0.0.1/b/",
            "https://[::1]",
            "https://[fe80::1]:443",
            "https://2130706433",
            "https://0x7f.0.0.1",
            "https://0177.0.0.1",
        )) {
            assertThat(problem(input)).isEqualTo(Problem.IP_ADDRESS)
        }
    }

    @Test
    fun `local network names are refused`() {
        for (input in listOf(
            "localhost",
            "https://localhost:443",
            "https://printer",
            "nas.local",
            "app.localhost",
            "db.internal",
            "router.lan",
            "box.home.arpa",
            "pc.localdomain",
        )) {
            assertThat(problem(input)).isEqualTo(Problem.LOCAL_NAME)
        }
    }

    @Test
    fun `onion addresses are refused`() {
        assertThat(problem("https://abcdefghijklmnop.onion")).isEqualTo(Problem.ONION)
    }

    @Test
    fun `malformed names are refused`() {
        assertThat(problem("")).isEqualTo(Problem.EMPTY)
        assertThat(problem("   ")).isEqualTo(Problem.EMPTY)
        for (input in listOf(
            "exa mple.org",
            "https://exa_mple.org",
            "https://-example.org",
            "https://example-.org",
            "https://example..org",
            "https://.example.org",
            "https://" + "a".repeat(64) + ".org",
            "https://" + "a.".repeat(127) + "org",
            "https://exa\u0000mple.org",
            "https:///path",
        )) {
            assertThat(problem(input)).isEqualTo(Problem.INVALID_NAME)
        }
    }

    @Test
    fun `addresses compare by host`() {
        assertThat(valid("Example.org")).isEqualTo(valid("https://example.org/x"))
        assertThat(valid("example.org").hashCode()).isEqualTo(valid("EXAMPLE.ORG").hashCode())
        assertThat(valid("a.example.org")).isNotEqualTo(valid("b.example.org"))
    }
}
