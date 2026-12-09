package com.orbin.presentation.feed

/** What the host test learned about the iOS controller's collector call. */
internal enum class ControllerProbe {
    Collects,
    Missing,
    SourceNotFound,
}

/** [ControllerProbe.SourceNotFound] means the checkout is not next to the test process. */
internal expect fun feedViewControllerProbe(): ControllerProbe
