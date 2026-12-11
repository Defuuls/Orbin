package com.orbin.ios

import com.orbin.presentation.settings.SettingsLinks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HelpBrowserTest {
    @Test
    fun helpOpensOnlyASanitizedHttpsLinkAndNotUnderStrictDns() {
        assertEquals(SettingsLinks.HELP, helpBrowserTarget(SettingsLinks.HELP, allowsSystemNetworkFeatures = true))
        assertNull(helpBrowserTarget(SettingsLinks.HELP, allowsSystemNetworkFeatures = false))
        assertNull(helpBrowserTarget("http://github.com/Defuuls/Orbin/wiki", allowsSystemNetworkFeatures = true))
        assertNull(helpBrowserTarget("javascript:alert(1)", allowsSystemNetworkFeatures = true))
        assertNull(helpBrowserTarget("file:///tmp/help", allowsSystemNetworkFeatures = true))
    }
}
