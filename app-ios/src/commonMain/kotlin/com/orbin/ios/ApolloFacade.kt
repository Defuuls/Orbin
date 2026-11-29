package com.orbin.ios

import com.orbin.core.model.ApolloSwipeAction
import com.orbin.core.model.ApolloSwipeConfig
import com.orbin.core.model.AppSettings

/**
 * Swift-friendly bridge exposed through `OrbinKit` for the native SwiftUI/UIKit Apollo UI.
 * Keeps Swift decoupled from Compose Multiplatform while reusing Orbin's KMP core & haptics.
 */
object ApolloBridge {
    private var currentSwipeConfig: ApolloSwipeConfig = AppSettings.Default.apolloSwipeConfig

    fun defaultSwipeConfig(): ApolloSwipeConfig = currentSwipeConfig

    fun updateSwipeConfig(
        shortRight: ApolloSwipeAction,
        longRight: ApolloSwipeAction,
        shortLeft: ApolloSwipeAction,
        longLeft: ApolloSwipeAction,
    ): ApolloSwipeConfig {
        currentSwipeConfig =
            ApolloSwipeConfig(
                shortRight = shortRight,
                longRight = longRight,
                shortLeft = shortLeft,
                longLeft = longLeft,
            )
        return currentSwipeConfig
    }

    fun allSwipeActions(): List<ApolloSwipeAction> = ApolloSwipeAction.entries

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
