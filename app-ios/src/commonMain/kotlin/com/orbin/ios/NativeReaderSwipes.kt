package com.orbin.ios

import com.orbin.core.model.AppSettings
import com.orbin.core.model.ApolloSwipeAction as CoreSwipeAction
import com.orbin.core.model.ApolloSwipeConfig as CoreSwipeConfig

/**
 * Swift-exported native reader swipe action enum in `OrbinKit`.
 * Mirrors [com.orbin.core.model.ApolloSwipeAction] without requiring `:core:model` framework export.
 */
enum class NativeSwipeAction(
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

    internal fun toCore(): CoreSwipeAction =
        when (this) {
            WATCH -> CoreSwipeAction.WATCH
            SAVE -> CoreSwipeAction.SAVE
            HIDE -> CoreSwipeAction.HIDE
            COLLAPSE -> CoreSwipeAction.COLLAPSE
            SHARE -> CoreSwipeAction.SHARE
            OPEN_BOARD -> CoreSwipeAction.OPEN_BOARD
            NONE -> CoreSwipeAction.NONE
        }

    companion object {
        internal fun fromCore(action: CoreSwipeAction): NativeSwipeAction =
            when (action) {
                CoreSwipeAction.WATCH -> WATCH
                CoreSwipeAction.SAVE -> SAVE
                CoreSwipeAction.HIDE -> HIDE
                CoreSwipeAction.COLLAPSE -> COLLAPSE
                CoreSwipeAction.SHARE -> SHARE
                CoreSwipeAction.OPEN_BOARD -> OPEN_BOARD
                CoreSwipeAction.NONE -> NONE
            }
    }
}

/**
 * Swift-exported 4-slot swipe gesture configuration in `OrbinKit`.
 */
data class NativeSwipeConfig(
    val shortRight: NativeSwipeAction = NativeSwipeAction.WATCH,
    val longRight: NativeSwipeAction = NativeSwipeAction.SAVE,
    val shortLeft: NativeSwipeAction = NativeSwipeAction.COLLAPSE,
    val longLeft: NativeSwipeAction = NativeSwipeAction.SHARE,
) {
    internal fun toCore(): CoreSwipeConfig =
        CoreSwipeConfig(
            shortRight = shortRight.toCore(),
            longRight = longRight.toCore(),
            shortLeft = shortLeft.toCore(),
            longLeft = longLeft.toCore(),
        )
}

/** The stored four-slot swipe setting, as the Swift-exported config. */
fun nativeSwipeConfig(config: CoreSwipeConfig): NativeSwipeConfig =
    NativeSwipeConfig(
        shortRight = NativeSwipeAction.fromCore(config.shortRight),
        longRight = NativeSwipeAction.fromCore(config.longRight),
        shortLeft = NativeSwipeAction.fromCore(config.shortLeft),
        longLeft = NativeSwipeAction.fromCore(config.longLeft),
    )

/**
 * Swift-friendly bridge exposed through `OrbinKit` for the native SwiftUI/UIKit native reader.
 * Keeps Swift decoupled from Compose Multiplatform while reusing Orbin's KMP core & haptics.
 */
object NativeReaderBridge {
    private var currentSwipeConfig: NativeSwipeConfig = nativeSwipeConfig(AppSettings.Default.apolloSwipeConfig)

    fun defaultSwipeConfig(): NativeSwipeConfig = currentSwipeConfig

    fun updateSwipeConfig(
        shortRight: NativeSwipeAction,
        longRight: NativeSwipeAction,
        shortLeft: NativeSwipeAction,
        longLeft: NativeSwipeAction,
    ): NativeSwipeConfig {
        currentSwipeConfig =
            NativeSwipeConfig(
                shortRight = shortRight,
                longRight = longRight,
                shortLeft = shortLeft,
                longLeft = longLeft,
            )
        return currentSwipeConfig
    }

    fun allSwipeActions(): List<NativeSwipeAction> = NativeSwipeAction.entries

    fun triggerShortSwipeHaptic() {
        Haptics.light()
    }

    fun triggerLongSwipeHaptic() {
        Haptics.medium()
    }

    fun triggerActionCommittedHaptic() {
        Haptics.success()
    }

    fun swipeActionLabel(action: NativeSwipeAction): String = action.label
}
