package com.orbin.ios

import com.orbin.presentation.flags.ScreenFlags
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadFlagTest {
    @Test
    fun iosKeepsTheOldThreadWhileAndroidUsesTheSharedOne() {
        assertTrue("Android follows ScreenFlags.THREAD", ScreenFlags.THREAD)
        assertFalse("iOS waits for the clean-room inline player", redesignThreadEnabled())
    }
}
