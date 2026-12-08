package com.orbin.presentation.firstrun

import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.presentation.FakeSite
import com.orbin.presentation.FakeSiteRegistry
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.runOnMain
import com.orbin.presentation.state.ScreenState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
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
        assertFalse(ScreenFlags.ONBOARDING)
    }

    @Test
    fun theDefaultSitesBoardsLoadForThePicker() =
        runOnMain {
            val data = ready(viewModel())
            val boards = assertIs<FirstRunBoards.Ready>(data.boards)
            assertEquals(listOf("g"), boards.boards.map { it.id })
            assertEquals(FirstRunStep.Home, data.step)
            assertFalse(data.choicesSeen)
        }

    @Test
    fun themeAndPrivacyPillsOpenSheets() =
        runOnMain {
            val model = viewModel()
            advanceUntilIdle()
            model.onIntent(FirstRunIntent.OpenTheme)
            assertEquals(FirstRunSheet.Theme, content(model).sheet)
            model.onIntent(FirstRunIntent.CloseSheet)
            assertEquals(FirstRunSheet.None, content(model).sheet)
            model.onIntent(FirstRunIntent.OpenPrivacy)
            assertEquals(FirstRunSheet.Privacy, content(model).sheet)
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
    fun setThemeSurfacesAFailedSave() =
        runOnMain {
            val settings = MemorySettings()
            settings.themeWrite = { throw IllegalStateException("disk") }
            val model = viewModel(settings = settings)
            advanceUntilIdle()

            model.onIntent(FirstRunIntent.SetTheme(FirstRunTheme.Light))
            advanceUntilIdle()

            assertEquals(FirstRunSaveError.Theme, content(model).saveError)
            assertEquals(null, content(model).problem)
            assertEquals(FirstRunTheme.System, content(model).theme)
        }

    @Test
    fun aFailedAmoledWriteRollsTheThemeModeBack() =
        runOnMain {
            val settings = MemorySettings()
            val before = settings.state.value
            settings.amoledWrite = { throw IllegalStateException("disk") }
            val model = viewModel(settings = settings)
            advanceUntilIdle()

            model.onIntent(FirstRunIntent.SetTheme(FirstRunTheme.Amoled))
            advanceUntilIdle()

            assertEquals(before.themeMode, settings.state.value.themeMode)
            assertEquals(before.amoled, settings.state.value.amoled)
            assertEquals(FirstRunSaveError.Theme, content(model).saveError)
        }

    @Test
    fun aFailedPrivacySaveCanBeRetried() =
        runOnMain {
            val settings = MemorySettings()
            settings.historyWrite = { throw IllegalStateException("disk") }
            val model = viewModel(settings = settings)
            advanceUntilIdle()
            val saved = settings.state.value.saveBrowsingHistory

            model.onIntent(FirstRunIntent.SetSaveHistory(enabled = !saved))
            advanceUntilIdle()

            assertEquals(FirstRunSaveError.Privacy, content(model).saveError)
            assertEquals(saved, settings.state.value.saveBrowsingHistory)
            settings.historyWrite = {}
            model.onIntent(FirstRunIntent.RetrySave)
            advanceUntilIdle()

            assertEquals(null, content(model).saveError)
            assertEquals(!saved, settings.state.value.saveBrowsingHistory)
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
            assertTrue(content(model).choicesSeen)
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

    private fun viewModel(
        settings: SettingsRepository = MemorySettings(),
        preferences: MemoryPreferences = MemoryPreferences(),
        boards: BoardRepository = MemoryBoards(),
        sites: List<com.orbin.provider.api.ImageBoardProvider> = listOf(fourchan),
    ) = firstRunModel(settings, preferences, boards, sites)
}

internal fun firstRunModel(
    settings: SettingsRepository,
    preferences: MemoryPreferences,
    boards: BoardRepository,
    sites: List<com.orbin.provider.api.ImageBoardProvider>,
) = FirstRunViewModel(FakeSiteRegistry(sites), boards, preferences, settings)

@OptIn(ExperimentalCoroutinesApi::class)
internal suspend fun TestScope.ready(model: FirstRunViewModel): FirstRun {
    advanceUntilIdle()
    return content(model)
}

internal fun content(model: FirstRunViewModel): FirstRun {
    val state = model.state.value
    assertIs<ScreenState.Content<FirstRun>>(state)
    return state.data
}
