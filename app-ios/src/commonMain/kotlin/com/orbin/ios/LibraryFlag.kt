package com.orbin.ios

import com.orbin.presentation.flags.ScreenFlags

/** True when the iOS host should embed the shared Library screen instead of the current one. */
fun libraryScreenEnabled(): Boolean = ScreenFlags.LIBRARY
