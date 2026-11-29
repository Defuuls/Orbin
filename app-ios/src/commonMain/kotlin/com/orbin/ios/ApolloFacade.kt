package com.orbin.ios

import com.orbin.core.model.ApolloSwipeAction
import com.orbin.core.model.ApolloSwipeConfig
import com.orbin.core.model.AppSettings

/**
 * Swift-friendly bridge exposed through `OrbinKit` for the native SwiftUI/UIKit Apollo UI.
 * Keeps Swift decoupled from Compose Multiplatform while reusing Orbin's KMP core & haptics.
 */
object ApolloBridge {
    fun defaultSwipeConfig(): ApolloSwipeConfig = AppSettings.Default.apolloSwipeConfig

    fun triggerShortSwipeHaptic() {
        Haptics.light()
    }

    fun triggerLongSwipeHaptic() {
        Haptics.medium()
    }

    fun triggerActionCommittedHaptic() {
        Haptics.success()
    }

    fun swipeActionLabel(action: ApolloSwipeAction): String = action.label
}
