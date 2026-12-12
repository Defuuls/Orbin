package com.orbin.playback.android.cache

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class CacheMetaTest {
    @get:Rule val temp = TemporaryFolder()

    private fun finished() = File(temp.root, "a.mp4")

    @Test
    fun aMetaRoundTripsAndHoldsNoUrl() {
        CacheMeta(1_234, "video/webm").writeBeside(finished())

        assertThat(CacheMeta.readBeside(finished())).isEqualTo(CacheMeta(1_234, "video/webm"))
        assertThat(CacheNames.meta(finished()).readText()).isEqualTo("1234\nvideo/webm\n")
    }

    @Test
    fun aMissingTypeReadsAsNone() {
        CacheMeta(5, null).writeBeside(finished())
        assertThat(CacheMeta.readBeside(finished())).isEqualTo(CacheMeta(5, null))
    }

    @Test
    fun aMissingOrDamagedMetaReadsAsNothing() {
        assertThat(CacheMeta.readBeside(finished())).isNull()
        for (text in listOf("", "abc\nvideo/mp4\n", "-1\n")) {
            CacheNames.meta(finished()).writeText(text)
            assertThat(CacheMeta.readBeside(finished())).isNull()
        }
    }

    @Test
    fun aTypeWithControlCharactersIsDropped() {
        CacheNames.meta(finished()).writeText("5\nvideo/mp4\u0007\n")
        assertThat(CacheMeta.readBeside(finished())).isEqualTo(CacheMeta(5, null))
    }

    @Test
    fun aFolderThatIsGoneFailsTheWrite() {
        val gone = File(temp.root, "missing/a.mp4")
        assertThrows(IOException::class.java) { CacheMeta(5, null).writeBeside(gone) }
    }
}
