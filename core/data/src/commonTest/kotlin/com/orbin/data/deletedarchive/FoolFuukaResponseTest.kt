package com.orbin.data.deletedarchive

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.PostId
import com.orbin.core.model.Thread
import com.orbin.domain.archive.ArchiveChallenge
import com.orbin.domain.archive.offersDeletedThreadArchive
import com.orbin.domain.filter.ContentPolicy
import com.orbin.provider.api.ProviderException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FoolFuukaResponseTest {
    private val archive = fourplebs()

    @Test
    fun aNormalThreadKeepsSafeMediaAndDropsTheRest() {
        val thread = success(interpret(FoolFuukaResponses.HTTP_OK, FoolFuukaFixtures.normal, null))

        assertEquals("archive:4plebs", thread.key.provider.value)
        assertEquals("adv", thread.key.board.value)
        assertEquals(100L, thread.key.thread.value)
        assertEquals("Daily check", thread.subject)
        assertTrue(thread.stats.isClosed)
        assertFalse(thread.stats.isSticky)
        assertNull(thread.originalPost.poster.capcode)
        assertEquals(1_700_000_000_000L, thread.originalPost.createdAtMillis)
        val opening = thread.originalPost.attachments.single()
        assertEquals("https://i.4pcdn.org/adv/100.jpg", opening.sourceUrl)
        assertEquals("https://i.4pcdn.org/adv/100s.jpg", opening.thumbnailUrl)
        assertEquals(listOf(101L, 102L, 103L), thread.replies.map { it.id.value })
        assertTrue(thread.replies[0].attachments.isEmpty())
        assertEquals(listOf(PostId(100L)), thread.replies[0].repliesTo)
        assertTrue(thread.replies[1].attachments.isEmpty())
        val relative = thread.replies[2].attachments.single()
        assertEquals("https://archive.4plebs.org/adv/ok.jpg", relative.sourceUrl)
        assertEquals("https://archive.4plebs.org/adv/ok.jpg", relative.thumbnailUrl)
    }

    @Test
    fun deletedPostsStayAndGhostPostsAreOmitted() {
        val thread = success(interpret(FoolFuukaResponses.HTTP_OK, FoolFuukaFixtures.deleted, null))

        assertEquals(listOf(200L, 201L, 202L), thread.allPosts.map { it.id.value })
        val deletedText =
            thread.replies
                .first()
                .comment
                .plainText()
        assertTrue("deleted on the board" in deletedText)
        assertEquals("", thread.replies[1].comment.plainText())
    }

    @Test
    fun anErrorObjectWithHttp200IsNotFound() {
        val error = interpret(FoolFuukaResponses.HTTP_OK, FoolFuukaFixtures.ERROR, null).errorOrNull()

        assertIs<DataError.NotFound>(error)
        assertNull(error.cause)
    }

    @Test
    fun http429IsRateLimitedEvenWhenTheBodyIsAnErrorObject() {
        val error =
            interpret(
                FoolFuukaResponses.HTTP_TOO_MANY_REQUESTS,
                FoolFuukaFixtures.RATE_LIMITED,
                5L,
            ).errorOrNull()

        assertIs<DataError.RateLimited>(error)
        assertEquals(5L, error.retryAfterSeconds)
    }

    @Test
    fun aChallengePageIsNotFoundAndIsNeverOffered() {
        assertTrue(FoolFuukaResponses.isArchiveChallenge(FoolFuukaFixtures.challenge, null))
        val fromBody = interpret(FoolFuukaResponses.HTTP_OK, FoolFuukaFixtures.challenge, null)
        val fromForbidden = interpret(FoolFuukaResponses.HTTP_FORBIDDEN, FoolFuukaFixtures.challenge, null)
        val bodyError = fromBody.errorOrNull()
        val forbiddenError = fromForbidden.errorOrNull()

        assertIs<DataError.NotFound>(bodyError)
        assertIs<ArchiveChallenge>(bodyError.cause)
        assertFalse(bodyError.offersDeletedThreadArchive())
        assertIs<DataError.NotFound>(forbiddenError)
        assertIs<ArchiveChallenge>(forbiddenError.cause)
        assertFalse(FoolFuukaResponses.isArchiveChallenge(FoolFuukaFixtures.ERROR, null))
    }

    @Test
    fun aCfMitigatedHeaderIsAChallengeEvenWhenTheBodyIsJson() {
        val error =
            FoolFuukaResponses
                .interpret(
                    archive,
                    "adv",
                    FoolFuukaResponses.HTTP_FORBIDDEN,
                    FoolFuukaFixtures.ERROR,
                    null,
                    cfMitigated = "challenge",
                ).errorOrNull()

        assertIs<DataError.NotFound>(error)
        assertIs<ArchiveChallenge>(error.cause)
        assertFalse(error.offersDeletedThreadArchive())
    }

    @Test
    fun contentPolicyDropsAFilteredReplyAndWithholdsAFilteredThread() {
        val visible = success(interpret(FoolFuukaResponses.HTTP_OK, FoolFuukaFixtures.filteredReply, null))
        assertEquals(listOf(302L), visible.replies.map { it.id.value })
        assertEquals("hello", visible.originalPost.comment.plainText())

        val error = interpret(FoolFuukaResponses.HTTP_OK, FoolFuukaFixtures.filteredThread, null).errorOrNull()
        assertIs<DataError.NotFound>(error)
        assertEquals(ContentPolicy.BLOCKED_THREAD_MESSAGE, error.message)
        assertIs<ProviderException.Blocked>(error.cause)
    }

    private fun interpret(
        status: Int,
        body: String,
        retryAfterSeconds: Long?,
    ) = FoolFuukaResponses.interpret(archive, "adv", status, body, retryAfterSeconds, cfMitigated = null)

    private fun success(result: OrbinResult<Thread>) = (result as OrbinResult.Success).data

    private fun OrbinResult<*>.errorOrNull(): DataError? = (this as? OrbinResult.Failure)?.error
}
