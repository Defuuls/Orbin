package com.orbin.playback.android.cache

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

class CacheNamesTest {
    @Test
    fun theSameUrlIsTheSameKeyAndADifferentQueryIsADifferentOne() {
        val a = CacheNames.key("https://cdn.example/v/clip.webm?sig=1")
        assertThat(CacheNames.key("https://cdn.example/v/clip.webm?sig=1")).isEqualTo(a)
        assertThat(CacheNames.key("https://cdn.example/v/clip.webm?sig=2")).isNotEqualTo(a)
        assertThat(a).hasLength(64)
        assertThat(a).matches("[0-9a-f]{64}")
    }

    @Test
    fun aRecognisedExtensionIsKeptIgnoringTheQueryAndCase() {
        assertThat(CacheNames.extension("https://x/v/clip.WEBM?a=b.mp4")).isEqualTo("webm")
        for (ext in listOf("webm", "mp4", "m4v", "mov", "ogg", "mkv")) {
            assertThat(CacheNames.extension("https://x/a.$ext")).isEqualTo(ext)
        }
        assertThat(CacheNames.extension("https://x/a.mp4#t=5")).isEqualTo("mp4")
    }

    @Test
    fun anythingElseIsStoredUnderAnExtensionThatIsNotAVideoOne() {
        for (url in listOf(
            "https://x/a.php?f=b.mp4",
            "https://x/a",
            "https://x/",
            "https://x",
            "https://x/a.mp4/b",
            "https://x/a.exe",
        )) {
            assertThat(CacheNames.extension(url)).isEqualTo("bin")
        }
    }

    @Test
    fun filesSitBesideEachOther() {
        val folder = File("/cache")
        val finished = CacheNames.finished(folder, "https://x/a.mp4")
        assertThat(finished.name).isEqualTo(CacheNames.key("https://x/a.mp4") + ".mp4")
        assertThat(CacheNames.part(finished).name).isEqualTo(finished.name + ".part")
        assertThat(CacheNames.meta(finished).name).isEqualTo(finished.name + ".meta")
    }

    @Test
    fun onlyFinishedNamesThisCacheWritesAreRecognised() {
        val key = CacheNames.key("https://x/a.mp4")
        assertThat(CacheNames.keyOfFinished("$key.mp4")).isEqualTo(key)
        assertThat(CacheNames.keyOfFinished("$key.bin")).isEqualTo(key)
        assertThat(CacheNames.keyOfFinished("$key.mp4.part")).isNull()
        assertThat(CacheNames.keyOfFinished("$key.mp4.meta")).isNull()
        assertThat(CacheNames.keyOfFinished("$key.txt")).isNull()
        assertThat(CacheNames.keyOfFinished("short.mp4")).isNull()
        assertThat(CacheNames.keyOfFinished(key.uppercase() + ".mp4")).isNull()
    }
}
