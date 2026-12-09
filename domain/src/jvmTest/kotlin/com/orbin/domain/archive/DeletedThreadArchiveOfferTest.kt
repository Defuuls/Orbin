package com.orbin.domain.archive

import com.google.common.truth.Truth.assertThat
import com.orbin.core.common.result.DataError
import com.orbin.core.model.ProviderId
import com.orbin.provider.api.ProviderException
import org.junit.Test

/** The offer is decided from [DataError.cause], because several different failures share NotFound. */
class DeletedThreadArchiveOfferTest {
    @Test
    fun aMissingThreadMayOfferAnArchive() {
        val missing = DataError.NotFound("Thread was pruned", ProviderException.NotFound("gone"))

        assertThat(missing.offersDeletedThreadArchive()).isTrue()
    }

    @Test
    fun aNotFoundWithoutACauseMayOfferAnArchive() {
        assertThat(DataError.NotFound().offersDeletedThreadArchive()).isTrue()
    }

    @Test
    fun aBlockedThreadIsNeverOffered() {
        val blocked = DataError.NotFound(ProviderException.Blocked.MESSAGE, ProviderException.Blocked())

        assertThat(blocked.offersDeletedThreadArchive()).isFalse()
        assertThat(blocked.cause).isInstanceOf(ProviderException.Blocked::class.java)
    }

    @Test
    fun aChallengeIsNeverOffered() {
        val challenge = DataError.NotFound(cause = ArchiveChallenge())

        assertThat(challenge.offersDeletedThreadArchive()).isFalse()
        assertThat(challenge.cause).isInstanceOf(ArchiveChallenge::class.java)
    }

    @Test
    fun anUnknownSiteIsNeverOffered() {
        val removed = ProviderId("site:gone.example")
        val unknown = DataError.NotFound("This site isn't in your list.", ProviderException.UnknownSite(removed))

        assertThat(unknown.offersDeletedThreadArchive()).isFalse()
        assertThat(unknown.cause).isInstanceOf(ProviderException.UnknownSite::class.java)
    }

    @Test
    fun otherFailuresAreNotOffered() {
        val errors =
            listOf(
                DataError.Offline(),
                DataError.Timeout(),
                DataError.RateLimited(retryAfterSeconds = 5),
                DataError.Server(code = 503),
                DataError.Parse(),
                DataError.Unknown(),
                DataError.Disabled(),
            )

        assertThat(errors).isNotEmpty()
        errors.forEach { error -> assertThat(error.offersDeletedThreadArchive()).isFalse() }
    }
}
