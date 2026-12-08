package com.orbin.presentation.feed

import java.io.File

internal actual fun feedViewControllerCollects(): Boolean {
    var dir: File? = File("").absoluteFile
    val relative = "ui/src/iosMain/kotlin/com/orbin/ui/feed/FeedViewController.kt"
    while (dir != null) {
        val candidate = File(dir, relative)
        if (candidate.isFile) {
            val source = candidate.readText()
            val call = "model.collectIosNavigation(onOpen, onPlay, onChooseBoards)"
            return call in source && "effects.collect" !in source
        }
        dir = dir.parentFile
    }
    return false
}
