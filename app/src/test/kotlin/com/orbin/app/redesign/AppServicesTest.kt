package com.orbin.app.redesign

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class AppServicesTest {
    /** A route rendered without the activity root must fail loudly, never build a second graph. */
    @Test
    fun aMissingProviderFailsWithItsReason() {
        val failure = assertThrows(IllegalStateException::class.java) { missingAppServices() }
        assertThat(failure).hasMessageThat().isEqualTo(MISSING_APP_SERVICES)
    }

    @Test
    fun theReasonNamesWhoProvidesIt() {
        assertThat(MISSING_APP_SERVICES).contains("MainActivity")
        assertThat(MISSING_APP_SERVICES).contains("LocalAppServices")
    }
}
