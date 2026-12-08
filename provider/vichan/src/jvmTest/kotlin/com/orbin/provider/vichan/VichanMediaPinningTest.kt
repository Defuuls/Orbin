package com.orbin.provider.vichan

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.orbin.core.model.BoardId
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.core.model.ProviderId
import com.orbin.provider.vichan.api.VichanFile
import com.orbin.provider.vichan.api.VichanPost
import com.orbin.provider.vichan.api.VichanThreadResponse
import org.junit.Test

/**
 * Pins how vichan turns a post's file fields into media: which server names are accepted, the
 * URLs built from them, the media type and the shown file name. These rules are shared with
 * other engines, so any change to them must show up here as a failing case, not as a surprise.
 */
class VichanMediaPinningTest {
    private val board = BoardId("b")
    private val fourchan = VichanMapper(VichanSite.Example)
    private val vichan =
        VichanMapper(
            VichanSite(
                providerId = ProviderId("site:example.org"),
                displayName = "example.org",
                siteUrl = "https://example.org",
                apiBaseUrl = "https://example.org/",
                mediaBaseUrl = "https://example.org",
                thumbBaseUrl = "https://example.org",
                mediaUrlStyle = MediaUrlStyle.VICHAN,
                threadPath = ThreadPath.RES,
            ),
        )

    private fun VichanMapper.media(
        tim: String,
        ext: String?,
        filename: String? = "name",
    ): MediaAttachment? =
        mapThread(
            board,
            VichanThreadResponse(listOf(VichanPost(no = 1, time = 1, tim = tim, filename = filename, ext = ext))),
        ).originalPost.attachments
            .singleOrNull()

    @Test
    fun serverNamesThatAreAccepted() {
        listOf("1", "abc_-XYZ09", "a".repeat(64)).forEach { tim ->
            assertWithMessage(tim).that(vichan.media(tim, ".jpg")).isNotNull()
        }
    }

    @Test
    fun serverNamesThatAreRejected() {
        listOf("", "a".repeat(65), "a.b", "a/b", "../x", "a b", "a%2fb", "a?x", "a#x", "ü").forEach { tim ->
            assertWithMessage(tim).that(vichan.media(tim, ".jpg")).isNull()
        }
    }

    @Test
    fun extensionsThatAreAcceptedOrRejected() {
        mapOf(
            ".jpg" to true,
            ".JPEG" to true,
            ".abcdefgh" to true,
            null to true,
            "" to true,
            ".abcdefghi" to false,
            "jpg" to false,
            ".j-g" to false,
            ".jpg?x" to false,
            "." to false,
            "./" to false,
        ).forEach { (ext, accepted) ->
            assertWithMessage(ext.toString()).that(vichan.media("123", ext) != null).isEqualTo(accepted)
        }
    }

    @Test
    fun mediaTypeComesFromTheExtensionIgnoringCase() {
        mapOf(
            ".jpg" to MediaType.IMAGE,
            ".JPG" to MediaType.IMAGE,
            ".jpeg" to MediaType.IMAGE,
            ".png" to MediaType.IMAGE,
            ".webp" to MediaType.IMAGE,
            ".bmp" to MediaType.IMAGE,
            ".gif" to MediaType.ANIMATED_IMAGE,
            ".apng" to MediaType.ANIMATED_IMAGE,
            ".webm" to MediaType.VIDEO,
            ".mp4" to MediaType.VIDEO,
            ".mov" to MediaType.VIDEO,
            ".mkv" to MediaType.VIDEO,
            ".mp3" to MediaType.AUDIO,
            ".ogg" to MediaType.AUDIO,
            ".opus" to MediaType.AUDIO,
            ".flac" to MediaType.AUDIO,
            ".wav" to MediaType.AUDIO,
            ".m4a" to MediaType.AUDIO,
            ".pdf" to MediaType.UNKNOWN,
            ".swf" to MediaType.UNKNOWN,
            null to MediaType.UNKNOWN,
        ).forEach { (ext, type) ->
            assertWithMessage(ext.toString()).that(vichan.media("123", ext)?.type).isEqualTo(type)
        }
    }

    @Test
    fun urlsForEachStyle() {
        val image = vichan.media("123", ".png")!!
        assertThat(image.sourceUrl).isEqualTo("https://example.org/b/src/123.png")
        assertThat(image.thumbnailUrl).isEqualTo("https://example.org/b/thumb/123.png")
        assertThat(image.extension).isEqualTo("png")

        val video = vichan.media("123", ".webm")!!
        assertThat(video.thumbnailUrl).isEqualTo("https://example.org/b/thumb/123.jpg")
        val audio = vichan.media("123", ".mp3")!!
        assertThat(audio.thumbnailUrl).isEqualTo("https://example.org/b/thumb/123.jpg")

        val noExtension = vichan.media("123", null)!!
        assertThat(noExtension.sourceUrl).isEqualTo("https://example.org/b/src/123")
        assertThat(noExtension.extension).isEmpty()

        val fourchanVideo = fourchan.media("123", ".webm")!!
        assertThat(fourchanVideo.sourceUrl).isEqualTo("https://i.4cdn.org/b/123.webm")
        assertThat(fourchanVideo.thumbnailUrl).isEqualTo("https://i.4cdn.org/b/123s.jpg")
    }

    @Test
    fun shownFileNamesAreCleaned() {
        mapOf(
            "cat" to "cat.jpg",
            "../../etc/passwd" to "passwd.jpg",
            "C:\\dir\\x" to "x.jpg",
            "..hidden" to "hidden.jpg",
            "a\u0001b" to "ab.jpg",
            "  .dot  " to "dot.jpg",
            "a..b" to "ab.jpg",
            "" to "123.jpg",
            "   " to "123.jpg",
            "dir/" to "123.jpg",
            null to "123.jpg",
        ).forEach { (raw, shown) ->
            assertWithMessage(raw.toString()).that(vichan.media("123", ".jpg", raw)?.originalFileName).isEqualTo(shown)
        }
    }

    @Test
    fun extraFilesFollowTheSameRules() {
        val post =
            VichanPost(
                no = 1,
                time = 1,
                tim = "1",
                ext = ".jpg",
                extraFiles =
                    listOf(
                        VichanFile(tim = "2", filename = "../two", ext = ".gif"),
                        VichanFile(tim = "../3", ext = ".png"),
                        VichanFile(tim = "4", ext = ".png?"),
                    ),
            )
        val media = vichan.mapThread(board, VichanThreadResponse(listOf(post))).originalPost.attachments

        assertThat(media.map { it.id }).containsExactly("1", "2").inOrder()
        assertThat(media[1].originalFileName).isEqualTo("two.gif")
        assertThat(media[1].type).isEqualTo(MediaType.ANIMATED_IMAGE)
    }
}
