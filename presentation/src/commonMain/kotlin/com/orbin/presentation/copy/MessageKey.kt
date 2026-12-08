package com.orbin.presentation.copy

/** A sentence in `messages.xml`. Screens show [text]; they never embed the English themselves. */
enum class MessageKey(
    val id: String,
) {
    ERROR_OFFLINE_TITLE("error_offline_title"),
    ERROR_OFFLINE_DETAIL("error_offline_detail"),
    ERROR_NETWORK_DNS_HINT("error_network_dns_hint"),
    ERROR_TIMEOUT_TITLE("error_timeout_title"),
    ERROR_TIMEOUT_DETAIL("error_timeout_detail"),
    ERROR_NOT_FOUND_TITLE("error_not_found_title"),
    ERROR_NOT_FOUND_DETAIL("error_not_found_detail"),
    ERROR_RATE_LIMITED_TITLE("error_rate_limited_title"),
    ERROR_RATE_LIMITED_DETAIL("error_rate_limited_detail"),
    ERROR_SERVER_TITLE("error_server_title"),
    ERROR_SERVER_DETAIL("error_server_detail"),
    ERROR_PARSE_TITLE("error_parse_title"),
    ERROR_PARSE_DETAIL("error_parse_detail"),
    ERROR_UNKNOWN_TITLE("error_unknown_title"),
    ERROR_UNKNOWN_DETAIL("error_unknown_detail"),
    ERROR_BLOCKED_TITLE("error_blocked_title"),
    ERROR_BLOCKED_DETAIL("error_blocked_detail"),
    ERROR_UNKNOWN_SITE_TITLE("error_unknown_site_title"),
    ERROR_UNKNOWN_SITE_DETAIL("error_unknown_site_detail"),
    ERROR_UNSUPPORTED_TITLE("error_unsupported_title"),
    ERROR_UNSUPPORTED_DETAIL("error_unsupported_detail"),
    ERROR_UNRECOGNIZED_LINK_TITLE("error_unrecognized_link_title"),
    ERROR_UNRECOGNIZED_LINK_DETAIL("error_unrecognized_link_detail"),
    EMPTY_NO_SITES("empty_no_sites"),
    SEARCH_IDLE_TITLE("search_idle_title"),
    SEARCH_IDLE_BODY("search_idle_body"),
    SEARCH_FOLLOW_TITLE("search_follow_title"),
    SEARCH_FOLLOW_BODY("search_follow_body"),
    SEARCH_NO_MATCHES_TITLE("search_no_matches_title"),
    SEARCH_NO_MATCHES_BODY("search_no_matches_body"),
    SEARCH_WEB_BLOCKED_TITLE("search_web_blocked_title"),
    SEARCH_WEB_BLOCKED_BODY("search_web_blocked_body"),
    EMPTY_NO_BOARDS("empty_no_boards"),
    EMPTY_NO_THREADS("empty_no_threads"),
    THREAD_ANONYMOUS("thread_anonymous"),
    EMPTY_THREAD("thread_empty"),
    THREAD_REPLY_MISSING("thread_reply_missing"),
    THREAD_REPLY_HIDDEN("thread_reply_hidden"),
    THREAD_REPLY_FILTERED("thread_reply_filtered"),
    ;

    fun text(): String = MessageCatalog.text(id)
}
