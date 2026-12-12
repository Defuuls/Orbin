package com.orbin.playback.android

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.SocketTimeoutException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoPlayerRetriesTest {
    private fun info(error: IOException) =
        LoadErrorHandlingPolicy.LoadErrorInfo(
            LoadEventInfo.Builder(0, DataSpec(Uri.parse("http://127.0.0.1:1/t/a")), 0).build(),
            MediaLoadData(C.DATA_TYPE_MEDIA),
            error,
            1,
        )

    @Test
    fun noLoadErrorIsRetriedByThePlayer() {
        val spec = DataSpec(Uri.parse("http://127.0.0.1:1/t/a"))
        for (error in listOf(
            InvalidResponseCodeException(429, "", null, emptyMap(), spec, ByteArray(0)),
            InvalidResponseCodeException(502, "", null, emptyMap(), spec, ByteArray(0)),
            SocketTimeoutException(),
            IOException("reset"),
        )) {
            assertThat(NoPlayerRetries.getRetryDelayMsFor(info(error))).isEqualTo(C.TIME_UNSET)
        }
    }
}
