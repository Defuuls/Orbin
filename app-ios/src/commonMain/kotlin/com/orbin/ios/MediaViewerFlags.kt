package com.orbin.ios

import com.orbin.presentation.flags.ScreenFlags

/**
 * Whether the shared media viewer is on. [ScreenFlags] is not part of the framework Swift
 * compiles against, so the iOS app calls this. A non-null Boolean return is Swift Bool.
 * The flag stays off, so the current viewer remains on screen.
 */
fun mediaViewerEnabled(): Boolean = ScreenFlags.MEDIA_VIEWER
