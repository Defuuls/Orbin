package com.orbin.provider.lynxchan

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.orbin.core.model.BoardId
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.core.model.ProviderId
import com.orbin.provider.lynxchan.api.LynxChanFile
import com.orbin.provider.lynxchan.api.LynxChanThreadResponse
import org.junit.Test

/**
 * Pins how LynxChan turns a file entry into media: which paths and URLs are accepted, the URLs
 * the app requests, the media type and the shown file name. These rules are shared with other
 * engines, so any change to them must show up here as a failing case, not as a surprise.
 */
class LynxChanMediaPinningTest {
    private val board = BoardId("b")
    private val mapper =
        LynxChanMapper(
            LynxChanSite(
                providerId = ProviderId("site:example.org"),
                displayName = "example.org",
                siteUrl = "https://example.org",
                allowedMediaHosts = setOf("cdn.example.net"),
            ),
        )

    private fun media(file: LynxChanFile): MediaAttachment? =
        mapper
            .mapThread(board, LynxChanThreadResponse(threadId = 1, files = listOf(file)))
            .originalPost.attachments
            .singleOrNull()

    private fun source(
        path: String?,
        mime: String = "image/jpeg",
    ): String? = media(LynxChanFile(path = path, mime = mime))?.sourceUrl

    @Test
    fun pathsAndUrlsThatAreAccepted() {
        mapOf(
            "/.media/a.jpg" to "https://example.org/.media/a.jpg",
            "  /.media/a.jpg  " to "https://example.org/.media/a.jpg",
            "/a/%41.jpg" to "https://example.org/a/%41.jpg",
            "/a/..b.jpg" to "https://example.org/a/..b.jpg",
            "https://example.org/x.jpg" to "https://example.org/x.jpg",
            "https://EXAMPLE.ORG/x.jpg" to "https://EXAMPLE.ORG/x.jpg",
            "HTTPS://example.org/x.jpg" to "HTTPS://example.org/x.jpg",
            "https://cdn.example.net/x.jpg" to "https://cdn.example.net/x.jpg",
        ).forEach { (path, url) ->
            assertWithMessage(path).that(source(path)).isEqualTo(url)
        }
    }

    @Test
    fun pathsAndUrlsThatAreRejected() {
        listOf(
            null,
            "",
            "   ",
            "//evil.org/a.jpg",
            "/a.jpg?x=1",
            "/a.jpg#f",
            "/a%2fb.jpg",
            "/a%2Fb.jpg",
            "/a%5cb.jpg",
            "/a/%2e%2e/b.jpg",
            "/a/./b.jpg",
            "/a/../b.jpg",
            "/..",
            "/a/%zz.jpg",
            "/a/%4.jpg",
            "/a b.jpg",
            "/a\\b.jpg",
            "/a\u0000.jpg",
            "/a\tb.jpg",
            "https://other.org/x.jpg",
            "https://example.org.evil.com/x.jpg",
            "http://example.org/x.jpg",
            "https://example.org/a/%2e%2e/x.jpg",
            "https://example.org/a/../x.jpg",
            "javascript:alert(1)",
            "data:image/png;base64,AA",
            "ftp://example.org/x.jpg",
        ).forEach { path ->
            assertWithMessage(path.toString()).that(source(path)).isNull()
        }
    }

    @Test
    fun thumbnailFallsBackToTheFileWhenMissingOrUnsafe() {
        val good = media(LynxChanFile(path = "/.media/a.jpg", thumb = "/.media/t_a", mime = "image/jpeg"))!!
        assertThat(good.thumbnailUrl).isEqualTo("https://example.org/.media/t_a")

        listOf(null, "/../t", "https://other.org/t.jpg", "/t?x").forEach { thumb ->
            val file = media(LynxChanFile(path = "/.media/a.jpg", thumb = thumb, mime = "image/jpeg"))!!
            assertWithMessage(thumb.toString()).that(file.thumbnailUrl).isEqualTo("https://example.org/.media/a.jpg")
        }
    }

    @Test
    fun mediaTypeComesFromTheMimeTypeAsGiven() {
        mapOf(
            "image/jpeg" to MediaType.IMAGE,
            "image/png" to MediaType.IMAGE,
            "image/gif" to MediaType.ANIMATED_IMAGE,
            "video/webm" to MediaType.VIDEO,
            "video/mp4" to MediaType.VIDEO,
            "audio/ogg" to MediaType.AUDIO,
            "audio/mpeg" to MediaType.AUDIO,
            "application/pdf" to MediaType.UNKNOWN,
            "" to MediaType.UNKNOWN,
            // The check is case-sensitive today.
            "IMAGE/PNG" to MediaType.UNKNOWN,
        ).forEach { (mime, type) ->
            assertWithMessage(mime).that(media(LynxChanFile(path = "/.media/a", mime = mime))?.type).isEqualTo(type)
        }
    }

    @Test
    fun extensionComesFromThePathThenTheMimeType() {
        mapOf(
            ("/.media/a.webm" to "image/png") to "webm",
            ("/.media/a" to "image/jpeg") to "jpg",
            ("/.media/a" to "image/png") to "png",
            ("/.media/a" to "image/gif") to "gif",
            ("/.media/a" to "image/webp") to "webp",
            ("/.media/a" to "video/webm") to "webm",
            ("/.media/a" to "video/mp4") to "mp4",
            ("/.media/a" to "audio/mpeg") to "mp3",
            ("/.media/a" to "audio/ogg") to "ogg",
            ("/.media/a" to "application/x-foo") to "x-foo",
            ("/.media/a" to "weird") to "bin",
            ("/.media/a" to "") to "bin",
        ).forEach { (input, extension) ->
            val (path, mime) = input
            assertWithMessage(
                "$path $mime",
            ).that(media(LynxChanFile(path = path, mime = mime))?.extension).isEqualTo(extension)
        }
    }

    @Test
    fun shownFileNamesAreCleanedWithTheServerNameAsFallback() {
        mapOf(
            "cat.jpg" to "cat.jpg",
            "../../etc/passwd" to "passwd",
            "C:\\dir\\x.png" to "x.png",
            "..hidden" to "hidden",
            "a\u0001b.jpg" to "ab.jpg",
            "  .dot  " to "dot",
            "a..b" to "ab",
            "" to "abc.jpg",
            "dir/" to "abc.jpg",
            null to "abc.jpg",
        ).forEach { (raw, shown) ->
            val file = media(LynxChanFile(originalName = raw, path = "/.media/abc.jpg", mime = "image/jpeg"))
            assertWithMessage(raw.toString()).that(file?.originalFileName).isEqualTo(shown)
        }
        assertThat(media(LynxChanFile(path = "/.media/", mime = "image/jpeg"))?.originalFileName).isEqualTo("file")
    }
}
