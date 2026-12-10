package com.orbin.ui.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/**
 * Runs [handle] once for each [request] a screen's state carries, then [consume]s it so it is not
 * run again. The one place hosts turn a screen's one-off requests (open, browse, share, close)
 * into platform actions.
 *
 * - A null [request] does nothing.
 * - Recomposing with the same [request] does not run it again.
 * - A request still pending when the host leaves composition is dropped, not run.
 * - The latest [handle] and [consume] are used, so a host may pass new lambdas each time.
 */
@Composable
fun <R : Any> HandleRequests(
    request: R?,
    consume: () -> Unit,
    handle: (R) -> Unit,
) {
    val currentHandle by rememberUpdatedState(handle)
    val currentConsume by rememberUpdatedState(consume)
    LaunchedEffect(request) {
        if (request == null) return@LaunchedEffect
        currentHandle(request)
        currentConsume()
    }
}
