package com.orbin.ios

import com.orbin.ui.keyboard.ShortcutCommandHost
import com.orbin.ui.keyboard.shortcutCommandHost

/**
 * Swift installs the Command overlay through this. The host type has to appear in this
 * framework's public API, or the Xcode build cannot see it.
 */
fun installShortcutCommandHost(host: ShortcutCommandHost) {
    shortcutCommandHost = host
}
