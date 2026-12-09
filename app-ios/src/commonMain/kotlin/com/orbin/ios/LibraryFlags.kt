package com.orbin.ios

import com.orbin.presentation.flags.ScreenFlags

/**
 * Whether the shared Library screen is on. [ScreenFlags] lives in `:presentation`, which is not
 * part of the OrbinKit framework Swift compiles against, so the iOS app calls this. A non-null
 * Boolean return is Swift `Bool`.
 */
fun libraryScreenEnabled(): Boolean = ScreenFlags.LIBRARY
