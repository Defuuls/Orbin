@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.orbin.presentation.feed

import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfFile

/**
 * Same check as the JVM probe when the checkout is on disk.
 * A simulator run with no checkout prints "source not found, skipped" and does not fail.
 */
internal actual fun feedViewControllerProbe(): ControllerProbe {
    var dir = NSFileManager.defaultManager.currentDirectoryPath
    repeat(WALK) {
        val text =
            NSString.stringWithContentsOfFile(
                "$dir/$RELATIVE",
                encoding = NSUTF8StringEncoding,
                error = null,
            )
        if (text != null) {
            return if (CALL in text && "effects.collect" !in text) {
                ControllerProbe.Collects
            } else {
                ControllerProbe.Missing
            }
        }
        val slash = dir.lastIndexOf('/')
        if (slash <= 0) {
            println("source not found, skipped")
            return ControllerProbe.SourceNotFound
        }
        dir = dir.substring(0, slash)
    }
    println("source not found, skipped")
    return ControllerProbe.SourceNotFound
}

private const val WALK = 8
private const val RELATIVE = "ui/src/iosMain/kotlin/com/orbin/ui/feed/FeedViewController.kt"
private const val CALL = "model.collectIosNavigation(onOpen, onPlay, onChooseBoards)"
