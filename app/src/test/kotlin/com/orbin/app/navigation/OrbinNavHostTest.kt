package com.orbin.app.navigation

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.navigation.compose.rememberNavController
import com.google.common.truth.Truth.assertThat
import com.orbin.app.redesign.LocalAppServices
import com.orbin.app.redesign.MISSING_APP_SERVICES
import com.orbin.core.common.lock.AppLockController
import com.orbin.core.common.network.StaticNetworkMonitor
import com.orbin.core.model.ProviderId
import com.orbin.core.testing.repository.FakeBoardPreferencesRepository
import com.orbin.core.testing.repository.FakeBoardRepository
import com.orbin.core.testing.repository.FakeBookmarkRepository
import com.orbin.core.testing.repository.FakeDownloadRepository
import com.orbin.core.testing.repository.FakeHistoryRepository
import com.orbin.core.testing.repository.FakeImageBoardProvider
import com.orbin.core.testing.repository.FakeSettingsRepository
import com.orbin.domain.repository.ThreadRepository
import com.orbin.domain.usecase.ObserveActiveProviderUseCase
import com.orbin.feature.home.FeedDownloadBadgeViewModel
import com.orbin.feature.home.SubscribedFeedViewModel
import com.orbin.feature.home.WatchedBadgeViewModel
import com.orbin.media.ImagePreloader
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderRegistry
import dagger.hilt.android.internal.lifecycle.HiltViewModelFactory
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * With every screen flag off, [OrbinNavHost] composes the current screens and must not read
 * [LocalAppServices]. Those screens still ask Hilt for view models; the test answers with the
 * fakes a screen test would pass in by hand, and an empty site list so the feed stays empty.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class OrbinNavHostTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun answerHiltWithScreenFakes() {
        mockkStatic(HiltViewModelFactory::class)
        every { HiltViewModelFactory.createInternal(any(), any()) } returns HostViewModels
    }

    @After
    fun restoreHilt() {
        unmockkStatic(HiltViewModelFactory::class)
    }

    @Test
    fun composesWithEveryFlagOffAndNoProvider() {
        composeRule.setContent {
            OrbinNavHost(navController = rememberNavController())
        }
        composeRule.waitForIdle()
    }

    @Test
    fun readingServicesWithoutAProviderFailsWithItsReason() {
        var failure: Throwable? = null
        composeRule.setContent {
            val source = LocalAppServices.current
            failure = runCatching { source.get() }.exceptionOrNull()
        }
        assertThat(failure).isInstanceOf(IllegalStateException::class.java)
        assertThat(failure).hasMessageThat().isEqualTo(MISSING_APP_SERVICES)
    }
}

private object HostViewModels : ViewModelProvider.Factory {
    private val registry = EmptyFeedRegistry()
    private val settings = FakeSettingsRepository()
    private val bookmarks = FakeBookmarkRepository()
    private val downloads = FakeDownloadRepository()

    override fun <T : ViewModel> create(
        modelClass: Class<T>,
        extras: CreationExtras,
    ): T {
        val model =
            when (modelClass.name) {
                WatchedBadgeViewModel::class.java.name -> WatchedBadgeViewModel(bookmarks)
                FeedDownloadBadgeViewModel::class.java.name -> FeedDownloadBadgeViewModel(downloads)
                "com.orbin.feature.home.FeedActionsViewModel" ->
                    newInstance(modelClass, bookmarks, mockk<ThreadRepository>(relaxed = true))
                "com.orbin.feature.home.FeedSiteSwitcherViewModel" ->
                    newInstance(modelClass, registry, SavedStateHandle())
                SubscribedFeedViewModel::class.java.name ->
                    SubscribedFeedViewModel(
                        registry = registry,
                        observeActiveProvider = ObserveActiveProviderUseCase(registry, settings),
                        boardRepository = FakeBoardRepository(),
                        boardPreferencesRepository = FakeBoardPreferencesRepository(),
                        settingsRepository = settings,
                        historyRepository = FakeHistoryRepository(),
                        appLockController = AppLockController(),
                        imagePreloader = mockk<ImagePreloader>(relaxed = true),
                        videoPreloader = null,
                        workDispatcher = Dispatchers.Unconfined,
                        networkMonitor = StaticNetworkMonitor(),
                    )
                else -> error("Nav host asked for ${modelClass.name}")
            }
        @Suppress("UNCHECKED_CAST")
        return model as T
    }

    private fun newInstance(
        modelClass: Class<*>,
        vararg args: Any,
    ): Any {
        val ctor = modelClass.declaredConstructors.first { it.parameterCount == args.size }
        ctor.isAccessible = true
        return ctor.newInstance(*args)
    }
}

/** No sites in the live list, so the feed draws empty, while [default] still names one site. */
private class EmptyFeedRegistry : ProviderRegistry {
    private val fallback = FakeImageBoardProvider()
    override val providers: StateFlow<List<ImageBoardProvider>> = MutableStateFlow(emptyList())

    override fun all(): List<ImageBoardProvider> = emptyList()

    override fun get(id: ProviderId): ImageBoardProvider? = null

    override fun default(): ImageBoardProvider = fallback
}
