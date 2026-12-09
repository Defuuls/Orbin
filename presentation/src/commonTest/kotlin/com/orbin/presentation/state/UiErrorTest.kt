package com.orbin.presentation.state

import com.orbin.core.common.result.BrowserFailureCause
import com.orbin.core.common.result.DataError
import com.orbin.core.model.ProviderId
import com.orbin.presentation.copy.MessageKey
import com.orbin.provider.api.ProviderException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UiErrorTest {
    @Test
    fun everyDataErrorMapsToAResource() {
        val errors =
            listOf(
                DataError.Offline(),
                DataError.Timeout(),
                DataError.NotFound(),
                DataError.RateLimited(retryAfterSeconds = 3),
                DataError.Server(code = 503),
                DataError.Parse(),
                DataError.Unknown(),
                DataError.Disabled(),
            )
        errors.forEach { error ->
            val ui = coverDataError(error)
            assertTrue(ui.title.text().isNotBlank())
            assertTrue(ui.detail.text().isNotBlank())
        }
    }

    @Test
    fun networkDataErrorsCarryTheEncryptedDnsHint() {
        val offline = DataError.Offline().toUiError()
        val timedOut = DataError.Timeout().toUiError()
        assertEquals(MessageKey.ERROR_NETWORK_DNS_HINT, offline.hint)
        assertEquals(MessageKey.ERROR_NETWORK_DNS_HINT, timedOut.hint)
        assertTrue("encrypted DNS" in offline.hint!!.text())
        assertNull(DataError.NotFound().toUiError().hint)
        assertNull(DataError.Server(code = 503).toUiError().hint)
        assertEquals(3, DataError.RateLimited(retryAfterSeconds = 3).toUiError().retryAfterSeconds)
        assertEquals(503, DataError.Server(code = 503).toUiError().statusCode)
    }

    @Test
    fun everyBrowserFailureCauseMapsToAResource() {
        BrowserFailureCause.entries.forEach { cause ->
            val ui = coverBrowserFailure(cause)
            assertTrue(ui.detail.text().isNotBlank())
        }
        assertEquals(MessageKey.ERROR_NETWORK_DNS_HINT, BrowserFailureCause.NETWORK.toUiError().hint)
        assertNull(BrowserFailureCause.NOT_FOUND.toUiError().hint)
        assertNull(BrowserFailureCause.SERVER.toUiError().hint)
        assertNull(BrowserFailureCause.UNKNOWN.toUiError().hint)
    }

    @Test
    fun everyProviderExceptionMapsIncludingRemovedSiteAndFilter() {
        val removed = ProviderId("site:gone.example")
        val errors =
            listOf(
                ProviderException.Network("offline"),
                ProviderException.Http(code = 404, message = "missing"),
                ProviderException.Http(code = 502, message = "bad gateway"),
                ProviderException.NotFound("gone"),
                ProviderException.Parse("bad json"),
                ProviderException.Blocked(),
                ProviderException.UnknownSite(removed),
                ProviderException.Unsupported("search"),
                ProviderException.RateLimited(retryAfterSeconds = 9),
            )
        errors.forEach { error ->
            val ui = coverProvider(error)
            assertTrue(ui.title.text().isNotBlank())
        }
        val blocked = ProviderException.Blocked().toUiError()
        assertEquals(MessageKey.ERROR_BLOCKED_DETAIL, blocked.detail)
        assertNull(blocked.hint)
        val unknownSite = ProviderException.UnknownSite(removed).toUiError()
        assertEquals(MessageKey.ERROR_UNKNOWN_SITE_DETAIL, unknownSite.detail)
        assertEquals(removed, unknownSite.siteId)
        assertTrue("Add it again" in unknownSite.detail.text())
        assertEquals(MessageKey.ERROR_NETWORK_DNS_HINT, ProviderException.Network("offline").toUiError().hint)
        assertEquals(404, ProviderException.Http(404, "missing").toUiError().statusCode)
        assertEquals(MessageKey.ERROR_NOT_FOUND_TITLE, ProviderException.Http(404, "missing").toUiError().title)
    }

    @Test
    fun timeoutExceptionUsesTheDnsHintAndCancellationIsNotAnError() =
        runTest {
            val timedOut =
                try {
                    withTimeout(1) { delay(10) }
                    error("expected a timeout")
                } catch (error: TimeoutCancellationException) {
                    error
                }
            val ui = timedOut.toUiError()
            assertEquals(MessageKey.ERROR_TIMEOUT_TITLE, ui.title)
            assertEquals(MessageKey.ERROR_NETWORK_DNS_HINT, ui.hint)
            assertEquals(MessageKey.ERROR_UNKNOWN_TITLE, IllegalStateException("nope").toUiError().title)
            assertFailsWith<CancellationException> { CancellationException("stop").toUiError() }
        }
}

/** Exhaustive on purpose: a new [DataError] subclass fails compilation here and in [toUiError]. */
private fun coverDataError(error: DataError): UiError =
    when (error) {
        is DataError.Offline -> error.toUiError()
        is DataError.Timeout -> error.toUiError()
        is DataError.NotFound -> error.toUiError()
        is DataError.RateLimited -> error.toUiError()
        is DataError.Server -> error.toUiError()
        is DataError.Parse -> error.toUiError()
        is DataError.Unknown -> error.toUiError()
        is DataError.Disabled -> error.toUiError()
    }

/** Exhaustive on purpose: a new [BrowserFailureCause] fails compilation here and in [toUiError]. */
private fun coverBrowserFailure(cause: BrowserFailureCause): UiError =
    when (cause) {
        BrowserFailureCause.NETWORK -> cause.toUiError()
        BrowserFailureCause.NOT_FOUND -> cause.toUiError()
        BrowserFailureCause.SERVER -> cause.toUiError()
        BrowserFailureCause.UNKNOWN -> cause.toUiError()
    }

/** Exhaustive on purpose: a new [ProviderException] fails compilation here and in [toUiError]. */
private fun coverProvider(error: ProviderException): UiError =
    when (error) {
        is ProviderException.Network -> error.toUiError()
        is ProviderException.Http -> error.toUiError()
        is ProviderException.NotFound -> error.toUiError()
        is ProviderException.Parse -> error.toUiError()
        is ProviderException.Blocked -> error.toUiError()
        is ProviderException.UnknownSite -> error.toUiError()
        is ProviderException.Unsupported -> error.toUiError()
        is ProviderException.RateLimited -> error.toUiError()
    }
