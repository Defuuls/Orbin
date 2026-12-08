package com.orbin.presentation.state

import com.orbin.core.model.ProviderId
import com.orbin.presentation.copy.MessageKey

/**
 * One failure a screen can show. [title], [detail] and [hint] are resource keys. Numbers such as
 * an HTTP status stay as data so the sentence itself is never built in code.
 */
data class UiError(
    val title: MessageKey,
    val detail: MessageKey,
    /** Set for a network failure: why encrypted DNS may be the cause. */
    val hint: MessageKey? = null,
    val statusCode: Int? = null,
    val retryAfterSeconds: Long? = null,
    val siteId: ProviderId? = null,
)
