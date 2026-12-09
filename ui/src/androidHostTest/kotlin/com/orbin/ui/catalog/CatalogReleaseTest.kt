package com.orbin.ui.catalog

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orbin.presentation.nav.OpenThreadStore
import kotlinx.coroutines.isActive
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The iOS catalog controller drops the open thread when its composition leaves. A cover that
 * keeps that composition, such as the media viewer, does not.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CatalogReleaseTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun releasingTheHostClearsTheStoreAndCoveringItDoesNot() {
        val store = OpenThreadStore()
        val thread = store.modelFor(1) { ScopeProbe() }
        var hostUp by mutableStateOf(true)
        var covered by mutableStateOf(false)
        composeRule.setContent {
            if (hostUp) {
                CloseOpenThreadWhenReleased(store)
                if (covered) Box(Modifier.size(8.dp))
            }
        }
        composeRule.waitForIdle()
        covered = true
        composeRule.waitForIdle()
        assertFalse(thread.cleared)
        assertTrue(thread.viewModelScope.isActive)
        hostUp = false
        composeRule.waitForIdle()
        assertTrue(thread.cleared)
        assertFalse(thread.viewModelScope.isActive)
    }

    private class ScopeProbe : ViewModel() {
        var cleared: Boolean = false
            private set

        override fun onCleared() {
            cleared = true
        }
    }
}
