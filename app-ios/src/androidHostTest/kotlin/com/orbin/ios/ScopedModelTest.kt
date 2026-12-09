package com.orbin.ios

import androidx.lifecycle.ViewModel
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScopedModelTest {
    @Test
    fun clearDropsThatModelAndLeavesTheOther() {
        val first = scopedModel { Probe(1) }
        val second = scopedModel { Probe(2) }
        first.clear()
        assertTrue(first.model.cleared)
        assertFalse(second.model.cleared)
        assertTrue(first.model.id == 1)
        assertTrue(second.model.id == 2)
        second.clear()
        assertTrue(second.model.cleared)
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
}
