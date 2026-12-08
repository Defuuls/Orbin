package com.orbin.presentation.firstrun

import com.orbin.core.model.AppSettings
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.presentation.FakeSite
import com.orbin.presentation.FakeSiteRegistry
import com.orbin.presentation.runOnMain
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FirstRunGateTest {
    private val fourchan = FakeSite(id = "fourchan", name = "4chan")

    @Test
    fun aReaderWithNoFollowsNeedsFirstRun() =
        runOnMain {
            val settings = MemorySettings(AppSettings(onboardingCompleted = false))
            val show =
                readerNeedsFirstRun(
                    settings,
                    FakeSiteRegistry(listOf(fourchan)),
                    MemoryPreferences(),
                )
            assertTrue(show)
            assertFalse(settings.state.value.onboardingCompleted)
        }

    @Test
    fun followsMeanSetupIsAlreadyFinished() =
        runOnMain {
            val settings = MemorySettings(AppSettings(onboardingCompleted = false))
            val preferences = MemoryPreferences()
            preferences.subscribed.value = mapOf(ProviderId("fourchan") to setOf(BoardId("g")))
            val show = readerNeedsFirstRun(settings, FakeSiteRegistry(listOf(fourchan)), preferences)
            advanceUntilIdle()
            assertFalse(show)
            assertTrue(settings.state.value.onboardingCompleted)
        }

    @Test
    fun aCompletedSetupWithNoFollowsOpensFirstRunAgain() =
        runOnMain {
            val settings = MemorySettings(AppSettings(onboardingCompleted = true))
            val show = readerNeedsFirstRun(settings, FakeSiteRegistry(listOf(fourchan)), MemoryPreferences())
            advanceUntilIdle()
            assertTrue(show)
            assertFalse(settings.state.value.onboardingCompleted)
        }

    @Test
    fun anExistingReaderWithFollowsSkipsFirstRun() =
        runOnMain {
            val settings = MemorySettings(AppSettings(onboardingCompleted = true))
            val preferences = MemoryPreferences()
            preferences.subscribed.value = mapOf(ProviderId("fourchan") to setOf(BoardId("g")))
            val show = readerNeedsFirstRun(settings, FakeSiteRegistry(listOf(fourchan)), preferences)
            assertFalse(show)
            assertTrue(settings.state.value.onboardingCompleted)
        }

    @Test
    fun aFailedWriteStillFollowsTheBoards() =
        runOnMain {
            val settings = MemorySettings(AppSettings(onboardingCompleted = false))
            settings.onboardingWrite = { throw IllegalStateException("disk") }
            val preferences = MemoryPreferences()
            preferences.subscribed.value = mapOf(ProviderId("fourchan") to setOf(BoardId("g")))
            val show = readerNeedsFirstRun(settings, FakeSiteRegistry(listOf(fourchan)), preferences)
            assertFalse(show)
            assertFalse(settings.state.value.onboardingCompleted)
        }

    @Test
    fun noSitesIsFirstRun() =
        runOnMain {
            val settings = MemorySettings(AppSettings(onboardingCompleted = true))
            val show = readerNeedsFirstRun(settings, FakeSiteRegistry(emptyList()), MemoryPreferences())
            advanceUntilIdle()
            assertTrue(show)
            assertFalse(settings.state.value.onboardingCompleted)
        }
}
