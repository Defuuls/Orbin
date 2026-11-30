package com.orbin.uinext.screens

import androidx.compose.ui.graphics.Color
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ThreadReadingTest {
    private val op = Post(number = "No.1", time = "", body = "op", id = "1", posterId = "abc", posterTripcode = "!op")
    private val opReply = Post(number = "No.3", time = "", body = "me again", id = "3", depth = 1, posterId = "abc")
    private val other =
        Post(number = "No.2", time = "", body = "hi", id = "2", depth = 1, posterId = "xyz", unseen = true)
    private val nested = Post(number = "No.4", time = "", body = "deep", id = "4", depth = 2, posterId = "xyz")

    @Test
    fun originalPosterMatchesByIdThenTripcode() {
        assertThat(postedByOriginalPoster(op, opReply)).isTrue()
        assertThat(postedByOriginalPoster(op, other)).isFalse()
        assertThat(postedByOriginalPoster(op, op)).isFalse()
        val tripOp = op.copy(posterId = null)
        assertThat(postedByOriginalPoster(tripOp, other.copy(posterId = null, posterTripcode = "!op"))).isTrue()
        assertThat(postedByOriginalPoster(tripOp, other.copy(posterId = null))).isFalse()
        assertThat(postedByOriginalPoster(null, other)).isFalse()
    }

    @Test
    fun filtersKeepTheOpeningPostAndFlattenReplies() {
        val posts = listOf(op, other, opReply, nested)
        assertThat(posts.filteredForReading(ThreadPostFilter.ALL, op)).isSameInstanceAs(posts)
        val opOnly = posts.filteredForReading(ThreadPostFilter.OP_ONLY, op)
        assertThat(opOnly.map { it.id }).containsExactly("1", "3").inOrder()
        assertThat(opOnly.map { it.depth }).containsExactly(0, 0)
        assertThat(posts.filteredForReading(ThreadPostFilter.NEW_ONLY, op).map { it.id })
            .containsExactly("1", "2")
            .inOrder()
    }

    @Test
    fun stepsBetweenTopLevelPostsOrEveryPostWhenFiltered() {
        val posts = listOf(op, other, nested, op.copy(id = "5", posterId = null), opReply)
        assertThat(readingStepTarget(posts, current = 0, direction = 1, topLevelOnly = true)).isEqualTo(3)
        assertThat(readingStepTarget(posts, current = 3, direction = 1, topLevelOnly = true)).isNull()
        assertThat(readingStepTarget(posts, current = 3, direction = -1, topLevelOnly = true)).isEqualTo(0)
        assertThat(readingStepTarget(posts, current = 0, direction = 1, topLevelOnly = false)).isEqualTo(1)
        assertThat(readingStepTarget(posts, current = 0, direction = -1, topLevelOnly = false)).isNull()
    }

    @Test
    fun indentColorsCycleByDepthAndDefaultToTheFallback() {
        val fallback = Color.Gray
        assertThat(ThreadReadingStyle().indentColor(2, fallback)).isEqualTo(fallback)
        val colorful = ThreadReadingStyle(indentColors = ThreadReadingStyle.ColorfulIndents)
        val size = ThreadReadingStyle.ColorfulIndents.size
        assertThat(colorful.indentColor(1, fallback)).isEqualTo(ThreadReadingStyle.ColorfulIndents[0])
        assertThat(colorful.indentColor(size + 1, fallback)).isEqualTo(ThreadReadingStyle.ColorfulIndents[0])
        assertThat(colorful.indentColor(0, fallback)).isEqualTo(fallback)
    }

    @Test
    fun previewsStackAndUnwind() {
        val controller = ThreadReadingController()
        controller.preview("2")
        controller.preview("3")
        assertThat(controller.previewStack).containsExactly("2", "3").inOrder()
        controller.closePreview()
        assertThat(controller.previewStack).containsExactly("2")
        controller.clearPreviews()
        assertThat(controller.previewStack).isEmpty()
        assertThat(controller.step(1)).isFalse()
    }
}
