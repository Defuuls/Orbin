package com.orbin.presentation.state

import com.orbin.core.model.ProviderId
import com.orbin.presentation.copy.MessageKey

/**
 * What every screen is showing. [Content.partialFailures] is one entry per site that failed while
 * others succeeded, in the same order the sites were asked.
 */
sealed interface ScreenState<out T> {
    data object Loading : ScreenState<Nothing>

    data class Content<T>(
        val data: T,
        val refreshing: Boolean = false,
        val partialFailures: List<PartialFailure> = emptyList(),
    ) : ScreenState<T>

    data class Empty(
        val reason: MessageKey,
    ) : ScreenState<Nothing>

    data class Failed(
        val error: UiError,
    ) : ScreenState<Nothing>
}

/** One site's failure inside a [ScreenState.Content] that still has other sites' data. */
data class PartialFailure(
    val siteId: ProviderId,
    val siteName: String,
    val error: UiError,
)
