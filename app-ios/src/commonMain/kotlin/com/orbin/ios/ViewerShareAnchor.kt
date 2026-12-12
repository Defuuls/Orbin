package com.orbin.ios

import com.orbin.platform.ShareAnchor
import com.orbin.presentation.media.ViewerAnchor

/** The share button's bounds, in the coordinates the iPad popover anchors to. */
internal fun ViewerAnchor.asShareAnchor(): ShareAnchor =
    ShareAnchor(
        left = left.toDouble(),
        top = top.toDouble(),
        width = width.toDouble(),
        height = height.toDouble(),
    )
