package com.orbin.core.common.result

/**
 * Coarse cause of a reader failure. The provider's own detail stays on the exception; this only
 * picks which message to show. Shared so both the iOS reader and `:presentation` map the same
 * cases, and a new case fails compilation of those mappings.
 */
enum class BrowserFailureCause { NETWORK, NOT_FOUND, SERVER, UNKNOWN }
