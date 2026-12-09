package com.orbin.presentation.nav

import androidx.lifecycle.ViewModel

/**
 * The catalog detail thread's [ViewModelStore], held by the route's [ViewModel].
 *
 * Asking for the same selection again returns the same model. That is what happens when the pane
 * composable leaves the tree: rotation, or the window crossing 700 dp and swapping the split.
 * [close] drops it when the pane is closed. A different selection drops the previous one.
 * Neither of those waits on the composable being disposed.
 */
class OpenThreadStore {
    @PublishedApi
    internal var selection: Any? = null

    @PublishedApi
    internal var scoped: ScopedModel<out ViewModel>? = null

    /**
     * The model for [selection], created on the first call. Call this on the main thread only:
     * the store is not safe for concurrent use.
     */
    inline fun <reified T : ViewModel> modelFor(
        selection: Any,
        noinline create: () -> T,
    ): T {
        val held = scoped
        if (held != null && this.selection == selection) {
            @Suppress("UNCHECKED_CAST")
            return held.model as T
        }
        held?.clear()
        val created = scopedModel(create)
        this.selection = selection
        scoped = created
        return created.model
    }

    fun close() {
        scoped?.clear()
        scoped = null
        selection = null
    }
}
