package com.orbin.domain.privacy

import com.orbin.domain.repository.HistorySession

/** What the app forgets when it is left or locked. */
object PrivacySession {
    /** Called when the app is left or locked. */
    fun forgetSession() {
        HistorySession.forgetSession()
    }
}
