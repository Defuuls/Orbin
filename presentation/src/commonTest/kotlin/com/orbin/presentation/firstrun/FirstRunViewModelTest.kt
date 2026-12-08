package com.orbin.presentation.firstrun

import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.presentation.FakeSite
import com.orbin.presentation.FakeSiteRegistry
import com.orbin.presentation.RedesignFlags
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.runOnMain
import com.orbin.presentation.state.ScreenState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FirstRunViewModelTest {
    private val fourchan = FakeSite(id = "fourchan", name = "4chan")
    private val other = FakeSite(id = "lainchan", name = "lainchan")

    @Test
    fun theOnboardingFlagStaysOff() {
        assertFalse(RedesignFlags.ONBOARDING)
    }

    @Test
    fun theDefaultSitesBoardsLoadForThePicker() =
        runOnMain {
            val data = ready(viewModel())
            val boards = assertIs<FirstRunBoards.Ready>(data.boards)
            assertEquals(listOf("g"), boards.boards.map { it.id })
            assertEquals(FirstRunStep.Choices, data.step)
        }

    @Test
    fun retryBoardsAfterTheSiteCannotBeReached() =
        runOnMain {
            val model = viewModel(boards = FailingThenReadyBoards())
            advanceUntilIdle()
            val failed = assertIs<FirstRunBoards.Failed>(content(model).boards)
            assertEquals(MessageKey.ERROR_OFFLINE_DETAIL, failed.error.detail)

            model.onIntent(FirstRunIntent.RetryBoards)
            advanceUntilIdle()
            assertIs<FirstRunBoards.Ready>(content(model).boards)
        }

    @Test
    fun selectSiteShowsThatSitesFollows() =
        runOnMain {
            val preferences = MemoryPreferences()
            val model = viewModel(preferences = preferences, sites = listOf(fourchan, other))
            advanceUntilIdle()
            model.onIntent(FirstRunIntent.SetFollow("g", follow = true))
            advanceUntilIdle()

            model.onIntent(FirstRunIntent.SelectSite("lainchan"))
            advanceUntilIdle()

            val data = content(model)
            assertEquals("lainchan", data.selectedSiteId)
            assertTrue(data.following.isEmpty())
            assertEquals(1, data.totalFollowing)
            assertEquals(setOf(BoardId("g")), preferences.subscribed.value[ProviderId("fourchan")])
        }

    @Test
    fun setFollowWritesTheBoardAndShowsIt() =
        runOnMain {
            val preferences = MemoryPreferences()
            val model = viewModel(preferences = preferences)
            advanceUntilIdle()

            model.onIntent(FirstRunIntent.SetFollow("g", follow = true))
            advanceUntilIdle()

            assertEquals(setOf(BoardId("g")), preferences.subscribed.value[ProviderId("fourchan")])
            assertEquals(setOf("g"), content(model).following)
        }

    @Test
    fun setThemePersistsAmoled() =
        runOnMain {
            val settings = MemorySettings()
            val model = viewModel(settings = settings)
            advanceUntilIdle()

            model.onIntent(FirstRunIntent.SetTheme(FirstRunTheme.Amoled))
            advanceUntilIdle()

            assertEquals(AppThemeMode.DARK, settings.state.value.themeMode)
            assertTrue(settings.state.value.amoled)
            assertEquals(FirstRunTheme.Amoled, content(model).theme)
        }

    @Test
    fun setSaveHistoryPersistsTheSwitch() =
        runOnMain {
            val settings = MemorySettings()
            val model = viewModel(settings = settings)
            advanceUntilIdle()

            model.onIntent(FirstRunIntent.SetSaveHistory(enabled = false))
            advanceUntilIdle()

            assertFalse(settings.state.value.saveBrowsingHistory)
            assertFalse(content(model).saveHistory)
        }

    @Test
    fun setStrictDnsPersistsTheSwitch() =
        runOnMain {
            val settings = MemorySettings()
            val model = viewModel(settings = settings)
            advanceUntilIdle()

            model.onIntent(FirstRunIntent.SetStrictDns(enabled = true))
            advanceUntilIdle()

            assertTrue(settings.state.value.strictDohEnabled)
            assertTrue(content(model).strictDns)
        }

    @Test
    fun dismissChoicesIsOfferedOnceAndDoesNotFinishSetup() =
        runOnMain {
            val settings = MemorySettings()
            val model = viewModel(settings = settings)
            advanceUntilIdle()

            model.onIntent(FirstRunIntent.DismissChoices)
            advanceUntilIdle()

            assertEquals(FirstRunStep.Home, content(model).step)
            assertTrue(settings.state.value.firstRunChoicesSeen)
            assertFalse(settings.state.value.onboardingCompleted)
            assertFalse(content(model).completed)

            val again = viewModel(settings = settings)
            advanceUntilIdle()
            assertEquals(FirstRunStep.Home, content(again).step)
        }

    @Test
    fun openBoardsAndCloseBoardsMoveBetweenHomeAndThePicker() =
        runOnMain {
            val model = viewModel()
            advanceUntilIdle()
            model.onIntent(FirstRunIntent.OpenBoards)
            assertEquals(FirstRunStep.Boards, content(model).step)
            model.onIntent(FirstRunIntent.CloseBoards)
            assertEquals(FirstRunStep.Home, content(model).step)
            assertFalse(content(model).completed)
        }

    @Test
    fun completeFinishesOnTheChosenSite() =
        runOnMain {
            val settings = MemorySettings()
            val model = viewModel(settings = settings)
            advanceUntilIdle()
            model.onIntent(FirstRunIntent.SetFollow("g", follow = true))
            advanceUntilIdle()

            model.onIntent(FirstRunIntent.Complete)
            advanceUntilIdle()

            assertTrue(settings.state.value.onboardingCompleted)
            assertEquals("fourchan", settings.state.value.activeProviderId)
            assertTrue(content(model).completed)
        }

    @Test
    fun completeWithoutAPersistedFollowDoesNotFinish() =
        runOnMain {
            val settings = MemorySettings()
            val model = viewModel(settings = settings)
            advanceUntilIdle()

            model.onIntent(FirstRunIntent.Complete)
            advanceUntilIdle()

            assertFalse(settings.state.value.onboardingCompleted)
            assertFalse(content(model).completed)
            assertEquals(FirstRunProblem.NeedFollow, content(model).problem)
        }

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
        boards: BoardRepository = MemoryBoards(),
        sites: List<com.orbin.provider.api.ImageBoardProvider> = listOf(fourchan),
    ) = firstRunModel(settings, preferences, boards, sites)
}

private fun firstRunModel(
    settings: SettingsRepository,
    preferences: MemoryPreferences,
    boards: BoardRepository,
    sites: List<com.orbin.provider.api.ImageBoardProvider>,
) = FirstRunViewModel(FakeSiteRegistry(sites), boards, preferences, settings)

@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun TestScope.ready(model: FirstRunViewModel): FirstRun {
    advanceUntilIdle()
    return content(model)
}

private fun content(model: FirstRunViewModel): FirstRun {
    val state = model.state.value
    assertIs<ScreenState.Content<FirstRun>>(state)
    return state.data
}
