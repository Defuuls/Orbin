package com.orbin.domain.privacy

import com.orbin.domain.repository.HistorySession
import org.junit.Assert.assertEquals
import org.junit.Test

class PrivacySessionTest {
    @Test
    fun forgettingTheSessionStartsANewHistorySession() {
        val before = HistorySession.state.value.generation
        PrivacySession.forgetSession()
        assertEquals(before + 1, HistorySession.state.value.generation)
        assertEquals(emptyList<Any>(), HistorySession.state.value.entries)
    }
}
