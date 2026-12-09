package com.orbin.data.deletedarchive

/**
 * The fixed iOS client name. Archive requests never use the Android default and never the
 * reader-editable user agent from settings.
 */
internal actual fun archiveUserAgent(): String = "Orbin/1.0 (iOS; +https://github.com/defuuls/orbin)"
