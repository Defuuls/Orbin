package com.orbin.data.deletedarchive

import com.google.common.truth.Truth.assertThat
import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.PostId
import com.orbin.core.model.Thread
import com.orbin.domain.filter.ContentPolicy
import com.orbin.provider.api.ProviderException
import org.junit.Test

class FoolFuukaResponseTest {
    private val archive = fourplebs()

    @Test
    fun aNormalThreadKeepsSafeMediaAndDropsTheRest() {
        val thread = success(interpret(HTTP_OK, fixture("normal.json"), null))

        assertThat(thread.key.provider.value).isEqualTo("archive:4plebs")
        assertThat(thread.key.board.value).isEqualTo("adv")
        assertThat(thread.key.thread.value).isEqualTo(100L)
        assertThat(thread.subject).isEqualTo("Daily check")
        assertThat(thread.stats.isClosed).isTrue()
        assertThat(thread.stats.isSticky).isFalse()
        assertThat(thread.originalPost.poster.capcode).isNull()
        assertThat(thread.originalPost.createdAtMillis).isEqualTo(1_700_000_000_000L)
        assertThat(
            thread.originalPost.attachments
                .single()
                .sourceUrl,
        ).isEqualTo("https://i.4pcdn.org/adv/100.jpg")
        assertThat(
            thread.originalPost.attachments
                .single()
                .thumbnailUrl,
        ).isEqualTo("https://i.4pcdn.org/adv/100s.jpg")
        assertThat(thread.replies.map { it.id.value }).containsExactly(101L, 102L, 103L).inOrder()
        assertThat(thread.replies[0].attachments).isEmpty()
        assertThat(thread.replies[0].repliesTo).containsExactly(PostId(100L))
        assertThat(thread.replies[1].attachments).isEmpty()
        val relative = thread.replies[2].attachments.single()
        assertThat(relative.sourceUrl).isEqualTo("https://archive.4plebs.org/adv/ok.jpg")
        assertThat(relative.thumbnailUrl).isEqualTo("https://archive.4plebs.org/adv/ok.jpg")
    }

    @Test
    fun deletedPostsStayAndGhostPostsAreOmitted() {
        val thread = success(interpret(HTTP_OK, fixture("deleted.json"), null))

        assertThat(thread.allPosts.map { it.id.value }).containsExactly(200L, 201L, 202L).inOrder()
        assertThat(
            thread.replies
                .first()
                .comment
                .plainText(),
        ).contains("deleted on the board")
        assertThat(thread.replies[1].comment.plainText()).isEmpty()
    }

    @Test
    fun anErrorObjectWithHttp200IsNotFound() {
        val result = interpret(HTTP_OK, fixture("error.json"), null)

        assertThat(result).isInstanceOf(OrbinResult.Failure::class.java)
        assertThat((result as OrbinResult.Failure).error).isInstanceOf(DataError.NotFound::class.java)
    }

    @Test
    fun http429IsRateLimitedEvenWhenTheBodyIsAnErrorObject() {
        val result = interpret(HTTP_TOO_MANY, fixture("rate-limited.json"), retryAfterSeconds = 5)

        val error = (result as OrbinResult.Failure).error
        assertThat(error).isInstanceOf(DataError.RateLimited::class.java)
        assertThat((error as DataError.RateLimited).retryAfterSeconds).isEqualTo(5L)
    }

    @Test
    fun aChallengePageIsNotFoundAndIsNotParsedAsAThread() {
        val body = fixture("challenge.html")

        assertThat(FoolFuukaResponses.isArchiveChallenge(body)).isTrue()
        assertThat(interpret(HTTP_OK, body, null).errorOrNull()).isInstanceOf(DataError.NotFound::class.java)
        assertThat(interpret(HTTP_FORBIDDEN, body, null).errorOrNull()).isInstanceOf(DataError.NotFound::class.java)
        assertThat(FoolFuukaResponses.isArchiveChallenge(fixture("error.json"))).isFalse()
    }

    @Test
    fun contentPolicyDropsAFilteredReplyAndWithholdsAFilteredThread() {
        val visible = success(interpret(HTTP_OK, fixture("filtered-reply.json"), null))
        assertThat(visible.replies.map { it.id.value }).containsExactly(302L)
        assertThat(visible.originalPost.comment.plainText()).isEqualTo("hello")

        val hidden = interpret(HTTP_OK, fixture("filtered-thread.json"), null)
        val error = hidden.errorOrNull()
        assertThat(error).isInstanceOf(DataError.NotFound::class.java)
        assertThat(error?.message).isEqualTo(ContentPolicy.BLOCKED_THREAD_MESSAGE)
        assertThat(error?.cause).isInstanceOf(ProviderException.Blocked::class.java)
    }

    private fun interpret(
        status: Int,
        body: String,
        retryAfterSeconds: Long?,
    ) = FoolFuukaResponses.interpret(archive, "adv", status, body, retryAfterSeconds)

    private fun success(result: OrbinResult<Thread>) = (result as OrbinResult.Success).data

    private fun OrbinResult<*>.errorOrNull(): DataError? = (this as? OrbinResult.Failure)?.error

    private companion object {
        const val HTTP_OK = 200
        const val HTTP_FORBIDDEN = 403
        const val HTTP_TOO_MANY = 429
    }
}
