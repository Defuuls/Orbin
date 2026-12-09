package com.orbin.data.deletedarchive

import com.orbin.network.NetworkConfig

/** The built-in Android client name. Settings can change the shared client's agent; archives do not. */
internal actual fun archiveUserAgent(): String = NetworkConfig.DEFAULT_USER_AGENT
