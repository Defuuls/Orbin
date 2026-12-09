package com.orbin.ios

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import com.orbin.presentation.nav.viewModelFactory

/**
 * A [ViewModel] in its own store. [clear] runs [ViewModel.onCleared], which the catalog pane
 * does when the open thread changes or the pane leaves the composition.
 */
internal class ScopedModel<T : ViewModel>(
    private val store: ViewModelStore,
    val model: T,
) {
    fun clear() {
        store.clear()
    }
}

internal inline fun <reified T : ViewModel> scopedModel(noinline create: () -> T): ScopedModel<T> {
    val store = ViewModelStore()
    val owner =
        object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = store
        }
    val model = ViewModelProvider.create(owner, viewModelFactory(create))[T::class]
    return ScopedModel(store, model)
}
