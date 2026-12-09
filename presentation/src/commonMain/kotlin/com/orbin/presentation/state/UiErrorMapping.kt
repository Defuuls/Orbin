package com.orbin.presentation.state

import com.orbin.core.common.result.BrowserFailureCause
import com.orbin.core.common.result.DataError
import com.orbin.presentation.copy.MessageKey
import com.orbin.provider.api.ProviderException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException

private const val HTTP_NOT_FOUND = 404

/**
 * Maps [DataError]. The `when` is exhaustive, so a new case fails compilation.
 * Network failures carry the encrypted-DNS hint.
 */
fun DataError.toUiError(): UiError =
    when (this) {
        is DataError.Offline -> network(MessageKey.ERROR_OFFLINE_TITLE, MessageKey.ERROR_OFFLINE_DETAIL)
        is DataError.Timeout -> network(MessageKey.ERROR_TIMEOUT_TITLE, MessageKey.ERROR_TIMEOUT_DETAIL)
        is DataError.NotFound -> plain(MessageKey.ERROR_NOT_FOUND_TITLE, MessageKey.ERROR_NOT_FOUND_DETAIL)
        is DataError.RateLimited ->
            plain(MessageKey.ERROR_RATE_LIMITED_TITLE, MessageKey.ERROR_RATE_LIMITED_DETAIL)
                .copy(retryAfterSeconds = retryAfterSeconds)
        is DataError.Server ->
            plain(MessageKey.ERROR_SERVER_TITLE, MessageKey.ERROR_SERVER_DETAIL).copy(statusCode = code)
        is DataError.Parse -> plain(MessageKey.ERROR_PARSE_TITLE, MessageKey.ERROR_PARSE_DETAIL)
        is DataError.Unknown -> plain(MessageKey.ERROR_UNKNOWN_TITLE, MessageKey.ERROR_UNKNOWN_DETAIL)
        is DataError.Disabled -> plain(MessageKey.ERROR_DISABLED_TITLE, MessageKey.ERROR_DISABLED_DETAIL)
    }

/** Maps [BrowserFailureCause]. The `when` is exhaustive, so a new case fails compilation. */
fun BrowserFailureCause.toUiError(): UiError =
    when (this) {
        BrowserFailureCause.NETWORK ->
            network(MessageKey.ERROR_OFFLINE_TITLE, MessageKey.ERROR_OFFLINE_DETAIL)
        BrowserFailureCause.NOT_FOUND ->
            plain(MessageKey.ERROR_NOT_FOUND_TITLE, MessageKey.ERROR_NOT_FOUND_DETAIL)
        BrowserFailureCause.SERVER ->
            plain(MessageKey.ERROR_SERVER_TITLE, MessageKey.ERROR_SERVER_DETAIL)
        BrowserFailureCause.UNKNOWN ->
            plain(MessageKey.ERROR_UNKNOWN_TITLE, MessageKey.ERROR_UNKNOWN_DETAIL)
    }

/**
 * Maps a provider failure, including a site the reader removed and a thread the content filter
 * caught. The `when` is exhaustive.
 */
fun ProviderException.toUiError(): UiError =
    when (this) {
        is ProviderException.Network ->
            network(MessageKey.ERROR_OFFLINE_TITLE, MessageKey.ERROR_OFFLINE_DETAIL)
        is ProviderException.Http -> httpError(code)
        is ProviderException.NotFound ->
            plain(MessageKey.ERROR_NOT_FOUND_TITLE, MessageKey.ERROR_NOT_FOUND_DETAIL)
        is ProviderException.Parse -> plain(MessageKey.ERROR_PARSE_TITLE, MessageKey.ERROR_PARSE_DETAIL)
        is ProviderException.Blocked ->
            plain(MessageKey.ERROR_BLOCKED_TITLE, MessageKey.ERROR_BLOCKED_DETAIL)
        is ProviderException.UnknownSite ->
            plain(MessageKey.ERROR_UNKNOWN_SITE_TITLE, MessageKey.ERROR_UNKNOWN_SITE_DETAIL)
                .copy(siteId = id)
        is ProviderException.Unsupported ->
            plain(MessageKey.ERROR_UNSUPPORTED_TITLE, MessageKey.ERROR_UNSUPPORTED_DETAIL)
        is ProviderException.RateLimited ->
            plain(MessageKey.ERROR_RATE_LIMITED_TITLE, MessageKey.ERROR_RATE_LIMITED_DETAIL)
                .copy(retryAfterSeconds = retryAfterSeconds)
    }

/** Maps whatever a site call threw. Cancellation is not a screen error and is rethrown. */
fun Throwable.toUiError(): UiError =
    when (this) {
        is ProviderException -> toUiError()
        is TimeoutCancellationException ->
            network(MessageKey.ERROR_TIMEOUT_TITLE, MessageKey.ERROR_TIMEOUT_DETAIL)
        is CancellationException -> throw this
        else -> plain(MessageKey.ERROR_UNKNOWN_TITLE, MessageKey.ERROR_UNKNOWN_DETAIL)
    }

private fun httpError(code: Int): UiError =
    if (code == HTTP_NOT_FOUND) {
        plain(MessageKey.ERROR_NOT_FOUND_TITLE, MessageKey.ERROR_NOT_FOUND_DETAIL).copy(statusCode = code)
    } else {
        plain(MessageKey.ERROR_SERVER_TITLE, MessageKey.ERROR_SERVER_DETAIL).copy(statusCode = code)
    }

private fun network(
    title: MessageKey,
    detail: MessageKey,
): UiError = UiError(title, detail, hint = MessageKey.ERROR_NETWORK_DNS_HINT)

private fun plain(
    title: MessageKey,
    detail: MessageKey,
): UiError = UiError(title, detail)
