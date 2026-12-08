package com.orbin.presentation.feed

import java.io.File

internal actual fun feedViewControllerProbe(): ControllerProbe {
    var dir: File? = File("").absoluteFile
    val relative = "ui/src/iosMain/kotlin/com/orbin/ui/feed/FeedViewController.kt"
    while (dir != null) {
        val candidate = File(dir, relative)
        if (candidate.isFile) return probe(candidate.readText())
        dir = dir.parentFile
    }
    return ControllerProbe.Missing
}

private fun probe(source: String): ControllerProbe {
    val call = "model.collectIosNavigation(onOpen, onPlay, onChooseBoards)"
    return if (call in source && "effects.collect" !in source) {
        ControllerProbe.Collects
    } else {
        ControllerProbe.Missing
    }
}
