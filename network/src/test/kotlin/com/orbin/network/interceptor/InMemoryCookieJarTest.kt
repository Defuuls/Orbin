package com.orbin.network.interceptor

import com.google.common.truth.Truth.assertThat
import com.orbin.network.archive.DeletedThreadArchiveHosts
import com.orbin.network.archive.forDeletedThreadArchives
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Test

class InMemoryCookieJarTest {
    @Test
    fun archiveHostsAreNeitherStoredNorSent() {
        val jar = InMemoryCookieJar()

        assertExcluded(jar, "https://archive.4plebs.org/adv/", "archive.4plebs.org")
        assertExcluded(jar, "https://www.archive.4plebs.org/adv/", "www.archive.4plebs.org")
        assertExcluded(jar, "https://i.4pcdn.org/adv/1.jpg", "i.4pcdn.org")
        assertExcluded(jar, "https://I.4PCDN.org/adv/1.jpg", "i.4pcdn.org")

        val ordinary = "https://example.com/".toHttpUrl()
        jar.saveFromResponse(ordinary, listOf(cookie("session", "example.com")))
        assertThat(jar.loadForRequest(ordinary).map { it.name }).containsExactly("session")

        val lookalike = "https://not.4pcdn.org/".toHttpUrl()
        jar.saveFromResponse(lookalike, listOf(cookie("keep", "not.4pcdn.org")))
        assertThat(jar.loadForRequest(lookalike)).isNotEmpty()
        assertThat(DeletedThreadArchiveHosts.excludes("not.4pcdn.org")).isFalse()
        assertThat(DeletedThreadArchiveHosts.excludes("evil.archive.4plebs.org")).isFalse()
    }

    @Test
    fun theArchiveClientDoesNotUseTheSharedCookieJar() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("ok"))
            val jar = InMemoryCookieJar()
            val base = OkHttpClient.Builder().cookieJar(jar).build()
            val url = server.url("/")
            jar.saveFromResponse(url, listOf(cookie("POW_TOKEN", url.host)))
            val archive = base.forDeletedThreadArchives()

            assertThat(archive.cookieJar).isSameInstanceAs(CookieJar.NO_COOKIES)
            archive.newCall(Request.Builder().url(url).build()).execute().close()

            assertThat(server.takeRequest().getHeader("Cookie")).isNull()
            assertThat(jar.loadForRequest(url).map { it.name }).containsExactly("POW_TOKEN")
        }
    }

    private fun assertExcluded(
        jar: InMemoryCookieJar,
        url: String,
        domain: String,
    ) {
        val httpUrl = url.toHttpUrl()
        jar.saveFromResponse(httpUrl, listOf(cookie("challenge", domain)))
        assertThat(jar.loadForRequest(httpUrl)).isEmpty()
    }

    private fun cookie(
        name: String,
        domain: String,
    ): Cookie =
        Cookie
            .Builder()
            .name(name)
            .value("secret")
            .hostOnlyDomain(domain)
            .path("/")
            .build()
}
