package com.orbin.feature.board

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.core.model.shownOnCard
import com.orbin.core.model.showsVideoBadge
import org.junit.Test

class CatalogImageShareTest {
    @Test
    fun aMultiAttachmentPostSharesThePictureOnTheCard() {
        val video =
            attachment(
                id = "clip",
                type = MediaType.VIDEO,
                sourceUrl = "https://cdn.example/clip.webm",
            )
        val photo =
            attachment(
                id = "still",
                type = MediaType.IMAGE,
                sourceUrl = "https://cdn.example/still.jpg",
            )
        val shown = listOf(video, photo).shownOnCard()

        assertThat(shown?.id).isEqualTo("still")
        assertThat(shown.shareFallbackUrl()).isEqualTo("https://cdn.example/still.jpg")
        assertThat(shown.shareFallbackUrl()).isNotEqualTo(video.sourceUrl)
        assertThat(listOf(video, photo).showsVideoBadge()).isTrue()
    }

    @Test
    fun aVideoOnlyPostShowsThatVideoAndAStillDoesNotBadge() {
        val video =
            attachment(
                id = "clip",
                type = MediaType.VIDEO,
                sourceUrl = "https://cdn.example/clip.webm",
            )
        val photo =
            attachment(
                id = "still",
                type = MediaType.IMAGE,
                sourceUrl = "https://cdn.example/still.jpg",
            )

        assertThat(listOf(video).shownOnCard()?.id).isEqualTo("clip")
        assertThat(listOf(video).showsVideoBadge()).isTrue()
        assertThat(listOf(photo).shownOnCard()?.id).isEqualTo("still")
        assertThat(listOf(photo).showsVideoBadge()).isFalse()
    }

    private fun attachment(
        id: String,
        type: MediaType,
        sourceUrl: String,
    ) = MediaAttachment(
        id = id,
        originalFileName = "$id.file",
        extension = id.substringAfterLast('.'),
        type = type,
        sourceUrl = sourceUrl,
        thumbnailUrl = "$sourceUrl/thumb",
    )
}
