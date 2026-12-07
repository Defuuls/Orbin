package com.orbin.ios

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * What iOS removes from the device when the reader leaves the app with App lock on.
 *
 * Saved files and the database stay; they are what the lock guards. The system's web cache is
 * the only place recently loaded media waits on disk without the app choosing to keep it, so it is
 * emptied on the way out, as Android empties its video cache. A video that is open keeps playing
 * after unlocking: players hold their own data, not the cache.
 */
internal class LockedExitCleanup(
    private val scope: CoroutineScope,
    private val emptyWebCache: suspend () -> Unit,
) {
    fun onLeavingApp(lockEnabled: Boolean) {
        if (!lockEnabled) return
        scope.launch {
            try {
                emptyWebCache()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (
                @Suppress("TooGenericExceptionCaught", "SwallowedException") _: Exception,
            ) {
                // Leaving must never crash the app; the next exit, or the next launch, tries again.
            }
        }
    }
}
