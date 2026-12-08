package com.orbin.presentation.nav

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.CreationExtras
import kotlin.reflect.KClass

/**
 * One destination on the back stack. It owns the [ViewModel]s for that destination; [clearModels]
 * runs when the entry is popped or replaced, which drops those ViewModels.
 */
class BackStackEntry(
    val id: Long,
    val destination: Destination,
    override val viewModelStore: ViewModelStore = ViewModelStore(),
) : ViewModelStoreOwner {
    fun clearModels() {
        viewModelStore.clear()
    }
}

/** The [ViewModel] for this entry, created in [viewModelStore] and cleared with the entry. */
inline fun <reified T : ViewModel> BackStackEntry.viewModel(factory: ViewModelProvider.Factory): T =
    ViewModelProvider.create(this, factory).get(T::class)

/** A [ViewModelProvider.Factory] that ignores the requested class and returns [create]. */
fun <T : ViewModel> viewModelFactory(create: () -> T): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        override fun <VM : ViewModel> create(
            modelClass: KClass<VM>,
            extras: CreationExtras,
        ): VM {
            @Suppress("UNCHECKED_CAST")
            return create() as VM
        }
    }
