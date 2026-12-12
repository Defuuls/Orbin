package com.orbin.ios

import androidx.compose.ui.unit.dp
import com.orbin.ui.chrome.WindowDirectory
import platform.UIKit.UIApplication
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIWindowScene

/**
 * One record per iOS scene. The scene delegate attaches and resizes. The catalog controller
 * reads the foreground scene. A second scene does not share the first scene's tab or open item.
 */
internal object IosWindows {
    val directory = WindowDirectory()
}

/** The scene connected. A later call updates the size and keeps the tab and the open item. */
fun attachIosWindow(
    id: String,
    widthDp: Double,
    heightDp: Double,
) {
    IosWindows.directory.attach(id, widthDp.dp, heightDp.dp)
}

/** A resize across 700 dp. The open item stays. A scene that was not attached is attached. */
fun resizeIosWindow(
    id: String,
    widthDp: Double,
    heightDp: Double,
) {
    val directory = IosWindows.directory
    if (directory.session(id) == null) {
        directory.attach(id, widthDp.dp, heightDp.dp)
    } else {
        directory.resize(id, widthDp.dp, heightDp.dp)
    }
}

/** The scene closed. The next window still attached becomes the primary. */
fun detachIosWindow(id: String) {
    IosWindows.directory.detach(id)
}

/** The scene in front, so a catalog opened there writes that window's open item. */
internal fun foregroundIosWindowId(): String? {
    val scenes = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
    val active =
        scenes.firstOrNull { it.activationState == UISceneActivationStateForegroundActive }
            ?: scenes.firstOrNull()
    return active?.session?.persistentIdentifier
}
