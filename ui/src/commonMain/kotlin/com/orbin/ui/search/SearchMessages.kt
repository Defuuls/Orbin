package com.orbin.ui.search

import androidx.compose.runtime.Composable
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.state.UiError
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.search_empty_no_sites
import com.orbin.ui.resources.search_error_blocked_detail
import com.orbin.ui.resources.search_error_blocked_title
import com.orbin.ui.resources.search_error_dns_hint
import com.orbin.ui.resources.search_error_not_found_detail
import com.orbin.ui.resources.search_error_not_found_title
import com.orbin.ui.resources.search_error_offline_detail
import com.orbin.ui.resources.search_error_offline_title
import com.orbin.ui.resources.search_error_parse_detail
import com.orbin.ui.resources.search_error_parse_title
import com.orbin.ui.resources.search_error_rate_detail
import com.orbin.ui.resources.search_error_rate_title
import com.orbin.ui.resources.search_error_server_detail
import com.orbin.ui.resources.search_error_server_title
import com.orbin.ui.resources.search_error_timeout_detail
import com.orbin.ui.resources.search_error_timeout_title
import com.orbin.ui.resources.search_error_unknown_detail
import com.orbin.ui.resources.search_error_unknown_site_detail
import com.orbin.ui.resources.search_error_unknown_site_title
import com.orbin.ui.resources.search_error_unknown_title
import com.orbin.ui.resources.search_error_unrecognized_detail
import com.orbin.ui.resources.search_error_unrecognized_title
import com.orbin.ui.resources.search_error_unsupported_detail
import com.orbin.ui.resources.search_error_unsupported_title
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun searchErrorText(error: UiError?): String {
    if (error == null) return stringResource(Res.string.search_error_unknown_detail)
    return listOfNotNull(error.title.sentence(), error.detail.sentence(), error.hint?.sentence()).joinToString("\n")
}

@Composable
internal fun searchErrorTitle(error: UiError?): String {
    if (error == null) return stringResource(Res.string.search_error_unknown_title)
    return error.title.sentence()
}

@Composable
internal fun searchErrorBody(error: UiError?): String {
    if (error == null) return stringResource(Res.string.search_error_unknown_detail)
    return listOfNotNull(error.detail.sentence(), error.hint?.sentence()).joinToString("\n")
}

@Composable
private fun MessageKey.sentence(): String =
    when (this) {
        MessageKey.ERROR_OFFLINE_TITLE -> stringResource(Res.string.search_error_offline_title)
        MessageKey.ERROR_OFFLINE_DETAIL -> stringResource(Res.string.search_error_offline_detail)
        MessageKey.ERROR_NETWORK_DNS_HINT -> stringResource(Res.string.search_error_dns_hint)
        MessageKey.ERROR_TIMEOUT_TITLE -> stringResource(Res.string.search_error_timeout_title)
        MessageKey.ERROR_TIMEOUT_DETAIL -> stringResource(Res.string.search_error_timeout_detail)
        MessageKey.ERROR_NOT_FOUND_TITLE -> stringResource(Res.string.search_error_not_found_title)
        MessageKey.ERROR_NOT_FOUND_DETAIL -> stringResource(Res.string.search_error_not_found_detail)
        MessageKey.ERROR_RATE_LIMITED_TITLE -> stringResource(Res.string.search_error_rate_title)
        MessageKey.ERROR_RATE_LIMITED_DETAIL -> stringResource(Res.string.search_error_rate_detail)
        MessageKey.ERROR_SERVER_TITLE -> stringResource(Res.string.search_error_server_title)
        MessageKey.ERROR_SERVER_DETAIL -> stringResource(Res.string.search_error_server_detail)
        MessageKey.ERROR_PARSE_TITLE -> stringResource(Res.string.search_error_parse_title)
        MessageKey.ERROR_PARSE_DETAIL -> stringResource(Res.string.search_error_parse_detail)
        MessageKey.ERROR_UNKNOWN_TITLE -> stringResource(Res.string.search_error_unknown_title)
        MessageKey.ERROR_UNKNOWN_DETAIL -> stringResource(Res.string.search_error_unknown_detail)
        MessageKey.ERROR_DISABLED_TITLE -> stringResource(Res.string.search_error_unknown_title)
        MessageKey.ERROR_DISABLED_DETAIL -> stringResource(Res.string.search_error_unknown_detail)
        MessageKey.ERROR_BLOCKED_TITLE -> stringResource(Res.string.search_error_blocked_title)
        MessageKey.ERROR_BLOCKED_DETAIL -> stringResource(Res.string.search_error_blocked_detail)
        MessageKey.ERROR_UNKNOWN_SITE_TITLE -> stringResource(Res.string.search_error_unknown_site_title)
        MessageKey.ERROR_UNKNOWN_SITE_DETAIL -> stringResource(Res.string.search_error_unknown_site_detail)
        MessageKey.ERROR_UNSUPPORTED_TITLE -> stringResource(Res.string.search_error_unsupported_title)
        MessageKey.ERROR_UNSUPPORTED_DETAIL -> stringResource(Res.string.search_error_unsupported_detail)
        MessageKey.ERROR_UNRECOGNIZED_LINK_TITLE -> stringResource(Res.string.search_error_unrecognized_title)
        MessageKey.ERROR_UNRECOGNIZED_LINK_DETAIL -> stringResource(Res.string.search_error_unrecognized_detail)
        MessageKey.EMPTY_NO_SITES -> stringResource(Res.string.search_empty_no_sites)
        MessageKey.SEARCH_IDLE_TITLE,
        MessageKey.SEARCH_IDLE_BODY,
        MessageKey.SEARCH_FOLLOW_TITLE,
        MessageKey.SEARCH_FOLLOW_BODY,
        MessageKey.SEARCH_NO_MATCHES_TITLE,
        MessageKey.SEARCH_NO_MATCHES_BODY,
        MessageKey.SEARCH_WEB_BLOCKED_TITLE,
        MessageKey.SEARCH_WEB_BLOCKED_BODY,
        MessageKey.EMPTY_CHOOSE_BOARDS,
        MessageKey.EMPTY_NO_BOARDS,
        MessageKey.FEED_EMPTY_NO_THREADS,
        MessageKey.CATALOG_EMPTY_NO_THREADS,
        MessageKey.EMPTY_NO_STARS,
        MessageKey.THREAD_ANONYMOUS,
        MessageKey.EMPTY_THREAD,
        MessageKey.THREAD_REPLY_MISSING,
        MessageKey.THREAD_REPLY_HIDDEN,
        MessageKey.THREAD_REPLY_FILTERED,
        MessageKey.THREAD_PAGE_SAVED,
        MessageKey.THREAD_PAGE_FAILED,
        -> stringResource(Res.string.search_error_unknown_detail)
    }
