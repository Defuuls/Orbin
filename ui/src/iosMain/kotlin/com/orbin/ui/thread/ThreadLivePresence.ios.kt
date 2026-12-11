package com.orbin.ui.thread

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import platform.Foundation.NSNotificationCenter
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationWillResignActiveNotification

/**
 * True while this process is the active scene. Resigning active, including backgrounding,
 * pauses live refresh until the scene is active again.
 */
@Composable
internal actual fun rememberThreadForeground(): Boolean {
    val foreground = remember { mutableStateOf(true) }
    DisposableEffect(Unit) {
        val center = NSNotificationCenter.defaultCenter
        val resign =
            center.addObserverForName(UIApplicationWillResignActiveNotification, null, null) { _ ->
                foreground.value = false
            }
        val active =
            center.addObserverForName(UIApplicationDidBecomeActiveNotification, null, null) { _ ->
                foreground.value = true
            }
        onDispose {
            center.removeObserver(resign)
            center.removeObserver(active)
        }
    }
    return foreground.value
}
