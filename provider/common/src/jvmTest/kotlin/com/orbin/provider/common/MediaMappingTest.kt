package com.orbin.provider.common

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.MediaType
import org.junit.Test

/** The shared rules called directly. Each engine's pinning test covers them as that engine uses them. */
class MediaMappingTest {
    private val onlyExample: (String) -> Boolean = { it.equals("example.org", ignoreCase = true) }

    @Test
    fun serverNamesNeedASafeNameAndAnOptionalSafeExtension() {
        assertThat(MediaMapping.isSafeServerName("abc-1_2", ".png")).isTrue()
        assertThat(MediaMapping.isSafeServerName("abc", null)).isTrue()
        assertThat(MediaMapping.isSafeServerName("abc", "")).isTrue()
        assertThat(MediaMapping.isSafeServerName("a.b", ".png")).isFalse()
        assertThat(MediaMapping.isSafeServerName("abc", "png")).isFalse()
        assertThat(MediaMapping.isSafeServerName("abc", ".p/g")).isFalse()
    }

    @Test
    fun safeLocationAsksTheCallerAboutAbsoluteHostsOnly() {
        val asked = mutableListOf<String>()
        val record: (String) -> Boolean = {
            asked += it
            onlyExample(it)
        }
        assertThat(MediaMapping.safeLocation("/a.jpg", record)).isEqualTo("/a.jpg")
        assertThat(asked).isEmpty()
        assertThat(
            MediaMapping.safeLocation("https://example.org/a.jpg", record),
        ).isEqualTo("https://example.org/a.jpg")
        assertThat(MediaMapping.safeLocation("https://other.org/a.jpg", record)).isNull()
        assertThat(asked).containsExactly("example.org", "other.org").inOrder()
    }

    @Test
    fun resolveLocationKeepsAbsoluteUrlsAndJoinsPathsOnTheSite() {
        assertThat(MediaMapping.resolveLocation("https://example.org", "/a.jpg")).isEqualTo("https://example.org/a.jpg")
        assertThat(
            MediaMapping.resolveLocation("https://example.org/", "/a.jpg"),
        ).isEqualTo("https://example.org/a.jpg")
        assertThat(MediaMapping.resolveLocation("https://example.org", "https://cdn.example.org/a.jpg"))
            .isEqualTo("https://cdn.example.org/a.jpg")
    }

    @Test
    fun fileNameOfIsTheLastSegment() {
        assertThat(MediaMapping.fileNameOf("/media/a.jpg")).isEqualTo("a.jpg")
        assertThat(MediaMapping.fileNameOf("https://example.org/media/b.png")).isEqualTo("b.png")
        assertThat(MediaMapping.fileNameOf("/media/")).isEmpty()
    }

    @Test
    fun typesAndExtensions() {
        assertThat(MediaMapping.typeFromExtension("WEBM")).isEqualTo(MediaType.VIDEO)
        assertThat(MediaMapping.typeFromExtension(".gif")).isEqualTo(MediaType.ANIMATED_IMAGE)
        assertThat(MediaMapping.typeFromMime("image/gif")).isEqualTo(MediaType.ANIMATED_IMAGE)
        assertThat(MediaMapping.typeFromMime("text/html")).isEqualTo(MediaType.UNKNOWN)
        assertThat(MediaMapping.extensionFromMime("audio/mpeg")).isEqualTo("mp3")
        assertThat(MediaMapping.extensionFromMime("image/avif")).isEqualTo("avif")
        assertThat(MediaMapping.extensionFromMime("nonsense")).isEqualTo("bin")
    }

    @Test
    fun cleanFileNameFallsBackWhenNothingIsLeft() {
        assertThat(MediaMapping.cleanFileName("../a/b.txt", "x")).isEqualTo("b.txt")
        assertThat(MediaMapping.cleanFileName("...", "x")).isEqualTo("x")
        assertThat(MediaMapping.cleanFileName(null, "x")).isEqualTo("x")
    }
}
