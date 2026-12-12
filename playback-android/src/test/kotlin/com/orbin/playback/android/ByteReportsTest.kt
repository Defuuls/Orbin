package com.orbin.playback.android

import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSpec
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ByteReportsTest {
    private val scheduler = FakeScheduler()
    private var reported = 0
    private val bytes = ByteReports(scheduler) { reported++ }
    private val source = ByteArrayDataSource(ByteArray(4))
    private val spec = DataSpec.Builder().setUri("https://example.invalid/a.mp4").build()

    private fun chunk(size: Int = 1024) = bytes.onBytesTransferred(source, spec, true, size)

    @Test
    fun theFirstChunkIsReportedAtOnceOnTheMainThreadNotInline() {
        chunk()
        assertThat(reported).isEqualTo(0)

        scheduler.runDue()
        assertThat(reported).isEqualTo(1)
    }

    @Test
    fun aBurstIsCoalescedToOneReportPerHundredMilliseconds() {
        assertThat(ByteReports.INTERVAL_MS).isEqualTo(100)
        chunk()
        scheduler.runDue()

        repeat(50) { chunk() }
        scheduler.advance(99)
        assertThat(reported).isEqualTo(1)
        scheduler.advance(1)
        assertThat(reported).isEqualTo(2)

        scheduler.advance(1_000)
        assertThat(reported).isEqualTo(2)
    }

    @Test
    fun aSteadyTrickleIsReportedAboutEveryHundredMilliseconds() {
        repeat(100) {
            chunk(1)
            scheduler.advance(10)
        }
        // 1 s of bytes: the first at once, then one per 100 ms.
        assertThat(reported).isIn(10..11)
    }

    @Test
    fun aChunkAfterAQuietSpellIsReportedAtOnce() {
        chunk()
        scheduler.runDue()
        scheduler.advance(5_000)

        chunk()
        scheduler.runDue()
        assertThat(reported).isEqualTo(2)
    }

    @Test
    fun emptyReadsAreNotBytes() {
        chunk(0)
        chunk(-1)
        scheduler.advance(1_000)
        assertThat(reported).isEqualTo(0)
    }

    @Test
    fun closeDropsAPostedReportAndEveryLaterOne() {
        chunk()
        bytes.close()
        scheduler.advance(1_000)
        assertThat(reported).isEqualTo(0)
        assertThat(scheduler.pending).isEqualTo(0)

        chunk()
        scheduler.advance(1_000)
        assertThat(reported).isEqualTo(0)
    }

    @Test
    fun theOtherTransferCallbacksReportNothing() {
        bytes.onTransferInitializing(source, spec, true)
        bytes.onTransferStart(source, spec, true)
        bytes.onTransferEnd(source, spec, true)
        scheduler.advance(1_000)
        assertThat(reported).isEqualTo(0)
    }
}
