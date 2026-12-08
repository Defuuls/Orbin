@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.orbin.presentation.feed

import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfFile

/**
 * Same check as the JVM probe. Unit tests run on the JVM; this compiles for the iOS test target
 * and fails when the checkout is present and the controller call is gone.
 */
internal actual fun feedViewControllerCollects(): Boolean {
    var dir = NSFileManager.defaultManager.currentDirectoryPath
    repeat(WALK) {
        val text =
            NSString.stringWithContentsOfFile(
                "$dir/$RELATIVE",
                encoding = NSUTF8StringEncoding,
                error = null,
            )
        if (text != null) {
            return CALL in text && "effects.collect" !in text
        }
        val slash = dir.lastIndexOf('/')
        if (slash <= 0) return false
        dir = dir.substring(0, slash)
    }
    return false
}

private const val WALK = 8
private const val RELATIVE = "ui/src/iosMain/kotlin/com/orbin/ui/feed/FeedViewController.kt"
private const val CALL = "model.collectIosNavigation(onOpen, onPlay, onChooseBoards)"
