package com.orbin.ios

/** Clears cached frames, upcoming clips and WebKit data, without touching owned saved files. */
internal expect suspend fun clearNativeVideoCache()
