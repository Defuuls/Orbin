package com.orbin.playback.android.cache

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.Closeable
import java.io.IOException
import java.io.InputStream

/**
 * Where video bytes come from: the app's own HTTP stack (encrypted DNS, the app's request policy).
 * The loopback server's player reads never come through here.
 */
fun interface Origin {
    /**
     * Ask for [url] starting at byte [from] (0 is the whole object). Suspends until the headers
     * arrive. Throws [IOException] when the request fails before any headers.
     */
    suspend fun open(
        url: String,
        from: Long,
    ): OriginResponse
}

/** One origin answer. The caller closes it. */
class OriginResponse(
    val status: Int,
    /** The origin's `Content-Type`, if it sent one. */
    val contentType: String?,
    /** The whole object's length when the origin said it (Content-Length on 200, Content-Range on 206). */
    val totalLength: Long?,
    /** The first byte of [body] within the object: [open]'s `from` on a 206, 0 on a 200. */
    val bodyStart: Long,
    /** The server's raw `Retry-After`, if any. */
    val retryAfter: String?,
    val body: OriginBody,
) : Closeable {
    override fun close() = body.close()
}

/** A response body, read a chunk at a time. Reads suspend, so a stalled origin can be cancelled. */
interface OriginBody : Closeable {
    /** Up to [length] bytes into [buffer]; -1 at the end of the body. */
    suspend fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int
}

/** [Origin] on the app's OkHttp client. Blocking body reads run on [io] and stop when cancelled. */
class OkHttpOrigin(
    private val client: OkHttpClient,
    private val io: CoroutineDispatcher,
) : Origin {
    override suspend fun open(
        url: String,
        from: Long,
    ): OriginResponse {
        val request =
            Request
                .Builder()
                .url(url)
                .apply { if (from > 0) header("Range", "bytes=$from-") }
                .build()
        return client.newCall(request).await().toOriginResponse(from)
    }

    /** Headers arrive on OkHttp's thread; cancelling the coroutine cancels the call. */
    private suspend fun Call.await(): Response =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { cancel() }
            enqueue(
                object : Callback {
                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        continuation.resume(response) { _, value, _ -> value.close() }
                    }

                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        continuation.resumeWith(Result.failure(e))
                    }
                },
            )
        }

    private fun Response.toOriginResponse(from: Long): OriginResponse {
        val partial = code == HTTP_PARTIAL
        val stream = body.byteStream()
        return OriginResponse(
            status = code,
            contentType = header("Content-Type"),
            totalLength =
                if (partial) {
                    totalFromContentRange(header("Content-Range"))
                } else {
                    body.contentLength().takeIf {
                        it >=
                            0
                    }
                },
            bodyStart = if (partial) from else 0,
            retryAfter = header("Retry-After"),
            body = StreamBody(stream, io, this),
        )
    }

    private class StreamBody(
        private val stream: InputStream,
        private val io: CoroutineDispatcher,
        private val response: Response,
    ) : OriginBody {
        override suspend fun read(
            buffer: ByteArray,
            offset: Int,
            length: Int,
        ): Int = runInterruptible(io) { stream.read(buffer, offset, length) }

        override fun close() = response.close()
    }

    internal companion object {
        const val HTTP_PARTIAL = 206

        /** The total in `bytes 0-99/1234`; null for `*` or anything unreadable. */
        fun totalFromContentRange(value: String?): Long? =
            value
                ?.substringAfterLast('/', missingDelimiterValue = "")
                ?.trim()
                ?.toLongOrNull()
                ?.takeIf { it >= 0 }
    }
}
