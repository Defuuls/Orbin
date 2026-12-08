package com.orbin.presentation.firstrun

import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.domain.repository.SettingsRepository
import com.orbin.presentation.FakeSite
import com.orbin.presentation.FakeSiteRegistry
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.runOnMain
import com.orbin.presentation.state.ScreenState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Persistence and ordering carried over from the current setup. */
@OptIn(ExperimentalCoroutinesApi::class)
class FirstRunPersistenceTest {
    private val fourchan = FakeSite(id = "fourchan", name = "4chan")
    private val other = FakeSite(id = "lainchan", name = "lainchan")

    @Test
    fun aPendingFollowMustReachStorageBeforeComplete() =
        runOnMain {
            val settings = MemorySettings()
            val preferences = MemoryPreferences()
            val persisted = CompletableDeferred<Unit>()
            preferences.beforeWrite = { persisted.await() }
            val model = viewModel(settings = settings, preferences = preferences)
            advanceUntilIdle()

            model.onIntent(FirstRunIntent.SetFollow("g", follow = true))
            model.onIntent(FirstRunIntent.Complete)
            runCurrent()

            assertTrue(content(model).saving)
            assertEquals(0, content(model).totalFollowing)
            assertFalse(settings.state.value.onboardingCompleted)

            persisted.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, content(model).totalFollowing)
            assertFalse(settings.state.value.onboardingCompleted)

            model.onIntent(FirstRunIntent.Complete)
            advanceUntilIdle()
            assertTrue(settings.state.value.onboardingCompleted)
        }

    @Test
    fun aFailedFollowStaysInSetupAndCanBeRetried() =
        runOnMain {
            val settings = MemorySettings()
            val preferences = MemoryPreferences()
            preferences.beforeWrite = { error("disk unavailable") }
            val model = viewModel(settings = settings, preferences = preferences)
            advanceUntilIdle()

            model.onIntent(FirstRunIntent.SetFollow("g", follow = true))
            advanceUntilIdle()

            assertFalse(content(model).saving)
            assertEquals(FirstRunProblem.SaveFollow, content(model).problem)
            assertEquals(0, content(model).totalFollowing)
            assertFalse(settings.state.value.onboardingCompleted)

            preferences.beforeWrite = {}
            model.onIntent(FirstRunIntent.SetFollow("g", follow = true))
            advanceUntilIdle()
            model.onIntent(FirstRunIntent.Complete)
            advanceUntilIdle()
            assertTrue(content(model).completed)
        }

    @Test
    fun completeWaitsForTheSettingsWrite() =
        runOnMain {
            val settings = MemorySettings()
            val persisted = CompletableDeferred<Unit>()
            val delayed =
                object : SettingsRepository by settings {
                    override suspend fun setOnboardingCompleted(completed: Boolean) {
                        persisted.await()
                        settings.setOnboardingCompleted(completed)
                    }
                }
            val model = viewModel(settings = delayed)
            advanceUntilIdle()
            model.onIntent(FirstRunIntent.SetFollow("g", follow = true))
            advanceUntilIdle()

            model.onIntent(FirstRunIntent.Complete)
            runCurrent()
            assertTrue(content(model).saving)
            assertFalse(content(model).completed)
            assertFalse(settings.state.value.onboardingCompleted)

            persisted.complete(Unit)
            advanceUntilIdle()
            assertTrue(content(model).completed)
        }

    @Test
    fun aFailedSettingsWriteCanBeRetried() =
        runOnMain {
            val settings = MemorySettings()
            var fail = true
            val failing =
                object : SettingsRepository by settings {
                    override suspend fun setOnboardingCompleted(completed: Boolean) {
                        if (fail) error("disk unavailable")
                        settings.setOnboardingCompleted(completed)
                    }
                }
            val model = viewModel(settings = failing)
            advanceUntilIdle()
            model.onIntent(FirstRunIntent.SetFollow("g", follow = true))
            advanceUntilIdle()

            model.onIntent(FirstRunIntent.Complete)
            advanceUntilIdle()
            assertFalse(content(model).completed)
            assertEquals(FirstRunProblem.Finish, content(model).problem)
            assertFalse(settings.state.value.onboardingCompleted)

            fail = false
            model.onIntent(FirstRunIntent.Complete)
            advanceUntilIdle()
            assertTrue(content(model).completed)
        }

    @Test
    fun switchingSitesKeepsAPendingFollowOnTheOriginalSite() =
        runOnMain {
            val settings = MemorySettings()
            val preferences = MemoryPreferences()
            val persisted = CompletableDeferred<Unit>()
            preferences.beforeWrite = { persisted.await() }
            val model = viewModel(settings = settings, preferences = preferences, sites = listOf(fourchan, other))
            advanceUntilIdle()

            model.onIntent(FirstRunIntent.SetFollow("g", follow = true))
            model.onIntent(FirstRunIntent.SelectSite("lainchan"))
            runCurrent()
            persisted.complete(Unit)
            advanceUntilIdle()

            assertEquals(setOf(BoardId("g")), preferences.subscribed.value[ProviderId("fourchan")])
            assertEquals(null, preferences.subscribed.value[ProviderId("lainchan")])
            assertTrue(content(model).following.isEmpty())
            assertEquals(1, content(model).totalFollowing)

            model.onIntent(FirstRunIntent.Complete)
            advanceUntilIdle()
            assertTrue(settings.state.value.onboardingCompleted)
            assertEquals("fourchan", settings.state.value.activeProviderId)
        }

    @Test
    fun theSameBoardCodeOnTwoSitesIsCountedSeparately() =
        runOnMain {
            val settings = MemorySettings()
            val model = viewModel(settings = settings, sites = listOf(fourchan, other))
            advanceUntilIdle()
            model.onIntent(FirstRunIntent.SetFollow("g", follow = true))
            advanceUntilIdle()
            model.onIntent(FirstRunIntent.SelectSite("lainchan"))
            advanceUntilIdle()
            model.onIntent(FirstRunIntent.SetFollow("g", follow = true))
            advanceUntilIdle()

            assertEquals(2, content(model).totalFollowing)
            model.onIntent(FirstRunIntent.Complete)
            advanceUntilIdle()
            assertEquals("lainchan", settings.state.value.activeProviderId)
        }

    @Test
    fun aFavoriteDoesNotFinishSetup() =
        runOnMain {
            val settings = MemorySettings()
            val preferences = MemoryPreferences()
            preferences.favorites.value = mapOf(ProviderId("fourchan") to setOf(BoardId("g")))
            val model = viewModel(settings = settings, preferences = preferences)
            advanceUntilIdle()

            assertTrue(content(model).following.isEmpty())
            assertEquals(0, content(model).totalFollowing)
            model.onIntent(FirstRunIntent.Complete)
            advanceUntilIdle()
            assertFalse(content(model).completed)
            assertFalse(settings.state.value.onboardingCompleted)
            assertTrue(preferences.subscribed.value.isEmpty())

            model.onIntent(FirstRunIntent.SetFollow("g", follow = true))
            advanceUntilIdle()
            model.onIntent(FirstRunIntent.Complete)
            advanceUntilIdle()
            assertTrue(content(model).completed)
        }

    @Test
    fun queuedFollowChangesKeepOrder() =
        runOnMain {
            val settings = MemorySettings()
            val model = viewModel(settings = settings)
            advanceUntilIdle()
            model.onIntent(FirstRunIntent.SetFollow("g", follow = true))
            model.onIntent(FirstRunIntent.SetFollow("g", follow = false))
            advanceUntilIdle()

            assertEquals(0, content(model).totalFollowing)
            model.onIntent(FirstRunIntent.Complete)
            advanceUntilIdle()
            assertFalse(settings.state.value.onboardingCompleted)
        }

    @Test
    fun unfollowingKeepsAnIndependentFavorite() =
        runOnMain {
            val settings = MemorySettings()
            val preferences = MemoryPreferences()
            preferences.favorites.value = mapOf(ProviderId("fourchan") to setOf(BoardId("g")))
            preferences.subscribed.value = mapOf(ProviderId("fourchan") to setOf(BoardId("g")))
            val model = viewModel(settings = settings, preferences = preferences)
            advanceUntilIdle()
            assertEquals(1, content(model).totalFollowing)

            model.onIntent(FirstRunIntent.SetFollow("g", follow = false))
            advanceUntilIdle()
            model.onIntent(FirstRunIntent.Complete)
            advanceUntilIdle()

            assertEquals(setOf(BoardId("g")), preferences.favorites.value[ProviderId("fourchan")])
            assertEquals(emptySet(), preferences.subscribed.value[ProviderId("fourchan")])
            assertEquals(0, content(model).totalFollowing)
            assertFalse(settings.state.value.onboardingCompleted)
        }

    @Test
    fun adultBoardsAreOfferedAndARestoredFollowUnlocksSetup() =
        runOnMain {
            val settings = MemorySettings()
            val preferences = MemoryPreferences()
            preferences.subscribed.value = mapOf(ProviderId("fourchan") to setOf(BoardId("adult")))
            val model =
                viewModel(
                    settings = settings,
                    preferences = preferences,
                    boards =
                        MemoryBoards(
                            listOf(
                                Board(BoardId("g"), "Technology"),
                                Board(BoardId("adult"), "Adult", isNsfw = true),
                            ),
                        ),
                )
            advanceUntilIdle()

            val loaded = assertIs<FirstRunBoards.Ready>(content(model).boards)
            assertEquals(listOf("g", "adult"), loaded.boards.map { it.id })
            assertTrue(loaded.boards.single { it.id == "adult" }.adult)
            assertEquals(1, content(model).totalFollowing)
            model.onIntent(FirstRunIntent.Complete)
            advanceUntilIdle()
            assertTrue(settings.state.value.onboardingCompleted)
        }

    @Test
    fun aPermanentlyFilteredBoardIsHiddenAndCannotUnlockSetup() =
        runOnMain {
            val settings = MemorySettings()
            val preferences = MemoryPreferences()
            preferences.subscribed.value = mapOf(ProviderId("fourchan") to setOf(BoardId("cp")))
            val model =
                viewModel(
                    settings = settings,
                    preferences = preferences,
                    boards = MemoryBoards(listOf(Board(BoardId("g"), "Technology"), Board(BoardId("cp"), "cp"))),
                )
            advanceUntilIdle()

            val loaded = assertIs<FirstRunBoards.Ready>(content(model).boards)
            assertEquals(listOf("g"), loaded.boards.map { it.id })
            assertEquals(0, content(model).totalFollowing)
            model.onIntent(FirstRunIntent.Complete)
            advanceUntilIdle()
            assertFalse(settings.state.value.onboardingCompleted)
        }

    @Test
    fun browseLeavesWithoutFinishingSetup() =
        runOnMain {
            val settings = MemorySettings()
            val model = viewModel(settings = settings)
            advanceUntilIdle()

            model.onIntent(FirstRunIntent.Browse)
            advanceUntilIdle()

            assertTrue(content(model).browsing)
            assertFalse(content(model).completed)
            assertFalse(settings.state.value.onboardingCompleted)
        }

    @Test
    fun noSitesIsAnEmptyScreen() =
        runOnMain {
            val model =
                FirstRunViewModel(
                    FakeSiteRegistry(emptyList()),
                    MemoryBoards(),
                    MemoryPreferences(),
                    MemorySettings(),
                )
            advanceUntilIdle()
            val empty = assertIs<ScreenState.Empty>(model.state.value)
            assertEquals(MessageKey.EMPTY_NO_SITES, empty.reason)
        }

    private fun viewModel(
        settings: SettingsRepository = MemorySettings(),
        preferences: MemoryPreferences = MemoryPreferences(),
        boards: com.orbin.domain.repository.BoardRepository = MemoryBoards(),
        sites: List<com.orbin.provider.api.ImageBoardProvider> = listOf(fourchan),
    ) = firstRunModel(settings, preferences, boards, sites)
}
