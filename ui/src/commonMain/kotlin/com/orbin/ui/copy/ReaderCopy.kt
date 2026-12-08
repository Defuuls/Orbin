package com.orbin.ui.copy

import androidx.compose.runtime.Composable
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.state.UiError
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.empty_no_boards
import com.orbin.ui.resources.empty_no_sites
import com.orbin.ui.resources.empty_no_threads
import com.orbin.ui.resources.error_blocked_detail
import com.orbin.ui.resources.error_blocked_title
import com.orbin.ui.resources.error_network_dns_hint
import com.orbin.ui.resources.error_not_found_detail
import com.orbin.ui.resources.error_not_found_title
import com.orbin.ui.resources.error_offline_detail
import com.orbin.ui.resources.error_offline_title
import com.orbin.ui.resources.error_parse_detail
import com.orbin.ui.resources.error_parse_title
import com.orbin.ui.resources.error_rate_limited_detail
import com.orbin.ui.resources.error_rate_limited_title
import com.orbin.ui.resources.error_server_detail
import com.orbin.ui.resources.error_server_title
import com.orbin.ui.resources.error_timeout_detail
import com.orbin.ui.resources.error_timeout_title
import com.orbin.ui.resources.error_unknown_detail
import com.orbin.ui.resources.error_unknown_site_detail
import com.orbin.ui.resources.error_unknown_site_title
import com.orbin.ui.resources.error_unknown_title
import com.orbin.ui.resources.error_unrecognized_link_detail
import com.orbin.ui.resources.error_unrecognized_link_title
import com.orbin.ui.resources.error_unsupported_detail
import com.orbin.ui.resources.error_unsupported_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun MessageKey.asString(): String = stringResource(toResource())

@Composable
fun UiError.asString(): String {
    val body = "${title.asString()} ${detail.asString()}"
    val hint = hint?.asString()
    return if (hint == null) body else "$body $hint"
}

private fun MessageKey.toResource(): StringResource = copyByKey.getValue(this)

private val copyByKey: Map<MessageKey, StringResource> =
    mapOf(
        MessageKey.ERROR_OFFLINE_TITLE to Res.string.error_offline_title,
        MessageKey.ERROR_OFFLINE_DETAIL to Res.string.error_offline_detail,
        MessageKey.ERROR_NETWORK_DNS_HINT to Res.string.error_network_dns_hint,
        MessageKey.ERROR_TIMEOUT_TITLE to Res.string.error_timeout_title,
        MessageKey.ERROR_TIMEOUT_DETAIL to Res.string.error_timeout_detail,
        MessageKey.ERROR_NOT_FOUND_TITLE to Res.string.error_not_found_title,
        MessageKey.ERROR_NOT_FOUND_DETAIL to Res.string.error_not_found_detail,
        MessageKey.ERROR_RATE_LIMITED_TITLE to Res.string.error_rate_limited_title,
        MessageKey.ERROR_RATE_LIMITED_DETAIL to Res.string.error_rate_limited_detail,
        MessageKey.ERROR_SERVER_TITLE to Res.string.error_server_title,
        MessageKey.ERROR_SERVER_DETAIL to Res.string.error_server_detail,
        MessageKey.ERROR_PARSE_TITLE to Res.string.error_parse_title,
        MessageKey.ERROR_PARSE_DETAIL to Res.string.error_parse_detail,
        MessageKey.ERROR_UNKNOWN_TITLE to Res.string.error_unknown_title,
        MessageKey.ERROR_UNKNOWN_DETAIL to Res.string.error_unknown_detail,
        MessageKey.ERROR_BLOCKED_TITLE to Res.string.error_blocked_title,
        MessageKey.ERROR_BLOCKED_DETAIL to Res.string.error_blocked_detail,
        MessageKey.ERROR_UNKNOWN_SITE_TITLE to Res.string.error_unknown_site_title,
        MessageKey.ERROR_UNKNOWN_SITE_DETAIL to Res.string.error_unknown_site_detail,
        MessageKey.ERROR_UNSUPPORTED_TITLE to Res.string.error_unsupported_title,
        MessageKey.ERROR_UNSUPPORTED_DETAIL to Res.string.error_unsupported_detail,
        MessageKey.ERROR_UNRECOGNIZED_LINK_TITLE to Res.string.error_unrecognized_link_title,
        MessageKey.ERROR_UNRECOGNIZED_LINK_DETAIL to Res.string.error_unrecognized_link_detail,
        MessageKey.EMPTY_NO_SITES to Res.string.empty_no_sites,
        MessageKey.EMPTY_NO_BOARDS to Res.string.empty_no_boards,
        MessageKey.EMPTY_NO_THREADS to Res.string.empty_no_threads,
    )
