package com.orbin.ios

import com.orbin.core.model.AppSettings
import com.orbin.core.model.ApolloSwipeAction as CoreApolloSwipeAction
import com.orbin.core.model.ApolloSwipeConfig as CoreApolloSwipeConfig

/**
 * Swift-exported Apollo swipe action enum in `OrbinKit`.
 * Mirrors [com.orbin.core.model.ApolloSwipeAction] without requiring `:core:model` framework export.
 */
enum class ApolloSwipeAction(
    val label: String,
) {
    WATCH("Watch"),
    SAVE("Save"),
    HIDE("Hide"),
    COLLAPSE("Collapse"),
    SHARE("Share"),
    OPEN_BOARD("Open board"),
    NONE("None"),
    ;

    internal fun toCore(): CoreApolloSwipeAction =
        when (this) {
            WATCH -> CoreApolloSwipeAction.WATCH
            SAVE -> CoreApolloSwipeAction.SAVE
            HIDE -> CoreApolloSwipeAction.HIDE
            COLLAPSE -> CoreApolloSwipeAction.COLLAPSE
            SHARE -> CoreApolloSwipeAction.SHARE
            OPEN_BOARD -> CoreApolloSwipeAction.OPEN_BOARD
            NONE -> CoreApolloSwipeAction.NONE
        }

    companion object {
        internal fun fromCore(action: CoreApolloSwipeAction): ApolloSwipeAction =
            when (action) {
                CoreApolloSwipeAction.WATCH -> WATCH
                CoreApolloSwipeAction.SAVE -> SAVE
                CoreApolloSwipeAction.HIDE -> HIDE
                CoreApolloSwipeAction.COLLAPSE -> COLLAPSE
                CoreApolloSwipeAction.SHARE -> SHARE
                CoreApolloSwipeAction.OPEN_BOARD -> OPEN_BOARD
                CoreApolloSwipeAction.NONE -> NONE
            }
    }
}

/**
 * Swift-exported 4-slot swipe gesture configuration in `OrbinKit`.
 */
data class ApolloSwipeConfig(
    val shortRight: ApolloSwipeAction = ApolloSwipeAction.WATCH,
    val longRight: ApolloSwipeAction = ApolloSwipeAction.SAVE,
    val shortLeft: ApolloSwipeAction = ApolloSwipeAction.COLLAPSE,
    val longLeft: ApolloSwipeAction = ApolloSwipeAction.SHARE,
) {
    internal fun toCore(): CoreApolloSwipeConfig =
        CoreApolloSwipeConfig(
            shortRight = shortRight.toCore(),
            longRight = longRight.toCore(),
            shortLeft = shortLeft.toCore(),
            longLeft = longLeft.toCore(),
        )
}

/**
 * Swift-friendly bridge exposed through `OrbinKit` for the native SwiftUI/UIKit Apollo UI.
 * Keeps Swift decoupled from Compose Multiplatform while reusing Orbin's KMP core & haptics.
 */
object ApolloBridge {
    private var currentSwipeConfig: ApolloSwipeConfig =
        ApolloSwipeConfig(
            shortRight = ApolloSwipeAction.fromCore(AppSettings.Default.apolloSwipeConfig.shortRight),
            longRight = ApolloSwipeAction.fromCore(AppSettings.Default.apolloSwipeConfig.longRight),
            shortLeft = ApolloSwipeAction.fromCore(AppSettings.Default.apolloSwipeConfig.shortLeft),
            longLeft = ApolloSwipeAction.fromCore(AppSettings.Default.apolloSwipeConfig.longLeft),
        )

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
