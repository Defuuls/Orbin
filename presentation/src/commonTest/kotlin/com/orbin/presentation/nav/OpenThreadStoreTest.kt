package com.orbin.presentation.nav

import androidx.lifecycle.ViewModel
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class OpenThreadStoreTest {
    @Test
    fun storeSurvivesPaneDisposalAndTheWidthCrossing() {
        val store = OpenThreadStore()
        val opened = store.modelFor(THREAD) { Probe(THREAD) }
        // The pane leaves the composition when the 700 dp split is swapped, then comes back.
        // The route still holds the store, so the same model is returned and nothing is cleared.
        val afterThePaneReturns = store.modelFor(THREAD) { Probe(OTHER) }
        assertSame(opened, afterThePaneReturns)
        assertFalse(opened.cleared)
        assertTrue(opened.id == THREAD)
    }

    @Test
    fun storeClearsOnCloseAndOnSelectionChange() {
        val store = OpenThreadStore()
        val first = store.modelFor(THREAD) { Probe(THREAD) }
        val second = store.modelFor(OTHER) { Probe(OTHER) }
        assertTrue(first.cleared)
        assertFalse(second.cleared)
        assertSame(second, store.modelFor(OTHER) { Probe(THREAD) })
        store.close()
        assertTrue(second.cleared)
        val reopened = store.modelFor(OTHER) { Probe(OTHER) }
        assertFalse(reopened.cleared)
        assertTrue(reopened !== second)
        store.close()
        assertTrue(reopened.cleared)
    }

    private class Probe(
        val id: Int,
    ) : ViewModel() {
        var cleared: Boolean = false
            private set

        override fun onCleared() {
            cleared = true
        }
    }

    private companion object {
        const val THREAD = 1
        const val OTHER = 2
    }
}
