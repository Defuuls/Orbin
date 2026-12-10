package com.orbin.feature.board

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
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
