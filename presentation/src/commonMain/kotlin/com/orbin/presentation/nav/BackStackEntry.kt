package com.orbin.presentation.nav

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.CreationExtras
import com.orbin.core.model.ProviderId
import kotlin.reflect.KClass

/**
 * One destination on the back stack. It owns the [ViewModel]s for that destination; [clearModels]
 * runs when the entry is popped or replaced, which drops those ViewModels.
 */
class BackStackEntry(
    val id: Long,
    destination: Destination,
    suspended: Destination? = null,
    override val viewModelStore: ViewModelStore = ViewModelStore(),
) : ViewModelStoreOwner {
    var destination: Destination = destination
        private set

    /** The screen replaced by [Destination.Unavailable], restored when that site returns. */
    var suspended: Destination? = suspended
        private set

    fun clearModels() {
        viewModelStore.clear()
    }

    /** Keeps [destination] aside and shows [Destination.Unavailable] for [id]. */
    fun suspendMissing(id: ProviderId) {
        if (destination is Destination.Unavailable) return
        suspended = destination
        destination = Destination.Unavailable(id)
        clearModels()
    }

    /** Puts the suspended screen back once its site is in the list again. */
    fun revive() {
        val previous = suspended ?: return
        if (destination !is Destination.Unavailable) return
        destination = previous
        suspended = null
    }
}

/** The [ViewModel] for this entry, created in [viewModelStore] and cleared with the entry. */
inline fun <reified T : ViewModel> BackStackEntry.viewModel(factory: ViewModelProvider.Factory): T =
    ViewModelProvider.create(this, factory).get(T::class)

/**
 * A [ViewModelProvider.Factory] that returns [create] only when that instance is the class
 * [ViewModelProvider] asked for.
 */
fun <T : ViewModel> viewModelFactory(create: () -> T): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        override fun <VM : ViewModel> create(
            modelClass: KClass<VM>,
            extras: CreationExtras,
        ): VM {
            val created = create()
            check(modelClass.isInstance(created)) {
                "This factory builds ${created::class.simpleName}, not ${modelClass.simpleName}"
            }
            @Suppress("UNCHECKED_CAST")
            return created as VM
        }
    }
