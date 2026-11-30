package com.orbin.ios

/**
 * Swift-friendly haptics exposed through `OrbinKit` for the native SwiftUI reader.
 * Swipe and menu decisions live in `NativeGestures.kt`.
 */
object NativeReaderBridge {
    fun triggerShortSwipeHaptic() {
        Haptics.light()
    }

    fun triggerLongSwipeHaptic() {
        Haptics.medium()
    }

    fun triggerActionCommittedHaptic() {
        Haptics.success()
    }
}
