package com.orbin.presentation.feed

/** True when the iOS controller still calls [FeedViewModel.collectIosNavigation]. */
internal expect fun feedViewControllerCollects(): Boolean
