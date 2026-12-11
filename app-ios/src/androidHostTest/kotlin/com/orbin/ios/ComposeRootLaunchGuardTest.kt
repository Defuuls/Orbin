package com.orbin.ios

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComposeRootLaunchGuardTest {
    private class MemoryStore : ComposeRootLaunchStore {
        override var startedAtMillis: Long? = null
        override var consecutiveMisses: Int = 0
        override var countedBuild: String? = null
    }

    private var now = 0L
    private val store = MemoryStore()
    private val guard = guard()

    private fun guard(build: String = "1"): ComposeRootLaunchGuard =
        ComposeRootLaunchGuard(store, nowMillis = { now }, build = build)

    @Test
    fun aLaunchThatDrewOpensTheComposeRootNextTime() {
        now = 10_000
        assertTrue(guard.allowsComposeRoot())
        guard.rootWillBuild()
        now = 10_000 + ComposeRootLaunchGuard.DRAW_LIMIT_MILLIS - 1
        assertFalse(guard.drawTimedOut())
        assertTrue(guard.rootDrew())

        assertTrue(guard.allowsComposeRoot())
    }

    @Test
    fun aLaunchThatNeverDrewOpensTheExistingRootOnce() {
        guard.rootWillBuild()
        now = 1_000

        assertFalse(guard.allowsComposeRoot())
        assertTrue(guard.allowsComposeRoot())
    }

    @Test
    fun aLaterSuccessfulDrawClearsTheMiss() {
        guard.rootWillBuild()
        assertFalse(guard.allowsComposeRoot())

        assertTrue(guard.allowsComposeRoot())
        guard.rootWillBuild()
        now = 5_000
        assertTrue(guard.rootDrew())

        assertTrue(guard.allowsComposeRoot())
    }

    @Test
    fun aDrawOnTheTimeLimitOpensTheExistingRootOnce() {
        now = 4_000
        guard.rootWillBuild()
        now = 4_000 + ComposeRootLaunchGuard.DRAW_LIMIT_MILLIS
        assertTrue(guard.drawTimedOut())
        assertFalse(guard.rootDrew())

        assertFalse(guard.allowsComposeRoot())
        assertTrue(guard.allowsComposeRoot())
    }

    @Test
    fun givingUpDuringThisLaunchDoesNotMakeTheNextLaunchGiveUpToo() {
        guard.rootWillBuild()

        assertTrue(guard.consumeMissedDraw())
        assertTrue(guard.allowsComposeRoot())
    }

    @Test
    fun theRecordSurvivesACrashIntoTheNextGuard() {
        val first = guard()
        assertTrue(first.allowsComposeRoot())
        first.rootWillBuild()

        val relaunched = guard()
        assertFalse(relaunched.allowsComposeRoot())
    }

    @Test
    fun aLateFrameAfterTheTimeoutDoesNotCountAndTheNextLaunchTriesCompose() {
        now = 1_000
        assertTrue(guard.allowsComposeRoot())
        guard.rootWillBuild()
        now = 1_000 + ComposeRootLaunchGuard.DRAW_LIMIT_MILLIS
        assertTrue(guard.consumeMissedDraw())
        now += 5_000

        assertFalse(guard.rootDrew())
        assertEquals(1, store.consecutiveMisses)

        assertTrue(guard().allowsComposeRoot())
    }

    @Test
    fun twoConsecutiveMissesStickOnTheExistingRoot() {
        assertTrue(guard().allowsComposeRoot())
        guard().rootWillBuild()
        assertFalse(guard().allowsComposeRoot())

        assertTrue(guard().allowsComposeRoot())
        guard().rootWillBuild()
        assertFalse(guard().allowsComposeRoot())
        assertFalse(guard().allowsComposeRoot())
        assertEquals(ComposeRootLaunchGuard.CONSECUTIVE_MISS_LIMIT, store.consecutiveMisses)
    }

    @Test
    fun aNewBuildResetsTheCountAndTriesCompose() {
        assertTrue(guard().allowsComposeRoot())
        guard().rootWillBuild()
        assertFalse(guard().allowsComposeRoot())
        assertTrue(guard().allowsComposeRoot())
        guard().rootWillBuild()
        assertFalse(guard().allowsComposeRoot())
        assertFalse(guard().allowsComposeRoot())

        val updated = guard(build = "2")
        assertTrue(updated.allowsComposeRoot())
        assertEquals(0, store.consecutiveMisses)
        assertEquals("2", store.countedBuild)
    }

    @Test
    fun aGoodDrawResetsTheCount() {
        assertTrue(guard.allowsComposeRoot())
        guard.rootWillBuild()
        assertFalse(guard.allowsComposeRoot())
        assertEquals(1, store.consecutiveMisses)

        assertTrue(guard.allowsComposeRoot())
        guard.rootWillBuild()
        now = 2_000
        assertTrue(guard.rootDrew())
        assertEquals(0, store.consecutiveMisses)

        guard.rootWillBuild()
        assertFalse(guard().allowsComposeRoot())
        assertTrue(guard().allowsComposeRoot())
    }
}
