package com.orbin.presentation.nav

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/**
 * A [ViewModel] in its own store. [clear] runs [ViewModel.onCleared]. A catalog detail pane
 * does that when the open thread changes or the pane leaves the composition.
 */
class ScopedModel<T : ViewModel>(
    private val store: ViewModelStore,
    val model: T,
) {
    fun clear() {
        store.clear()
    }
}

inline fun <reified T : ViewModel> scopedModel(noinline create: () -> T): ScopedModel<T> {
    val store = ViewModelStore()
    val owner =
        object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = store
        }
    val model = ViewModelProvider.create(owner, viewModelFactory(create))[T::class]
    return ScopedModel(store, model)
}
