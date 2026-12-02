package com.orbin.uinext

import androidx.compose.runtime.Composable

/**
 * Ensures Compose Multiplatform's Android resource context is initialized when running in a
 * secondary process (such as `:browser`) where the library's `ContentProvider` is not started by
 * the system.
 */
@Composable
expect fun EnsureComposeResourcesContext()
