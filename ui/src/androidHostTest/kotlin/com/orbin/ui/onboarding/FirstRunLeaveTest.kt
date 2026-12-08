package com.orbin.ui.onboarding

import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AndroidReaderSettings
import com.orbin.core.model.ApolloSwipeConfig
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.DohProvider
import com.orbin.core.model.FeedThreadLimit
import com.orbin.core.model.FormFactor
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.PlaybackSettings
import com.orbin.core.model.PostFilterRule
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SharpPreviewsMode
import com.orbin.core.model.SwipeSettings
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadLayout
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.presentation.firstrun.FirstRunIntent
import com.orbin.presentation.firstrun.FirstRunViewModel
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderCapabilities
import com.orbin.provider.api.ProviderException
import com.orbin.provider.api.ProviderMetadata
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** Leaving first run, with or without a saved follow, tells the host. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FirstRunLeaveTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun browseCallsOnLeave() {
        val model = model()
        var left = 0
        composeRule.setContent { FirstRunBound(model, onLeave = { left++ }) }
        composeRule.waitForIdle()
        model.onIntent(FirstRunIntent.Browse)
        composeRule.waitForIdle()
        assertEquals(1, left)
    }

    @Test
    fun completionCallsOnLeave() {
        val preferences = LeavePreferences()
        val model = model(preferences)
        var left = 0
        composeRule.setContent { FirstRunBound(model, onLeave = { left++ }) }
        composeRule.waitForIdle()
        model.onIntent(FirstRunIntent.SetFollow("g", follow = true))
        composeRule.waitForIdle()
        model.onIntent(FirstRunIntent.Complete)
        composeRule.waitForIdle()
        assertEquals(1, left)
    }
}

private fun model(preferences: LeavePreferences = LeavePreferences()) =
    FirstRunViewModel(
        LeaveRegistry(),
        LeaveBoards(),
        preferences,
        LeaveSettings(),
    )

private class LeaveRegistry : ProviderRegistry {
    private val site = LeaveSite()
    override val providers: StateFlow<List<ImageBoardProvider>> = MutableStateFlow(listOf(site)).asStateFlow()

    override fun all(): List<ImageBoardProvider> = listOf(site)

    override fun get(id: ProviderId): ImageBoardProvider? = site.takeIf { it.metadata.id == id }

    override fun default(): ImageBoardProvider = site
}

private class LeaveSite : ImageBoardProvider {
    override val metadata =
        ProviderMetadata(ProviderId("fourchan"), "4chan", "https://boards.4chan.org", engine = EngineKind.FOURCHAN)
    override val capabilities = ProviderCapabilities()

    override suspend fun getBoards(): List<Board> = emptyList()

    override suspend fun getCatalog(request: CatalogRequest): List<CatalogThread> = emptyList()

    override suspend fun getThread(
        board: BoardId,
        thread: ThreadId,
    ): Thread = throw ProviderException.Unsupported("thread")
}

private class LeaveBoards : BoardRepository {
    private val boards = listOf(Board(BoardId("g"), "Technology"))

    override fun observeBoards(provider: ProviderId): Flow<List<Board>> = flowOf(boards)

    override suspend fun refreshBoards(provider: ProviderId): OrbinResult<List<Board>> = OrbinResult.Success(boards)
}

private class LeavePreferences : BoardPreferencesRepository {
    private val subscribed = MutableStateFlow(emptySet<BoardId>())

    override fun observeFavoriteBoards(provider: ProviderId): Flow<Set<BoardId>> = flowOf(emptySet())

    override fun observeSubscribedBoards(provider: ProviderId): Flow<Set<BoardId>> = subscribed

    override suspend fun setFavoriteBoard(
        provider: ProviderId,
        board: BoardId,
        favorite: Boolean,
    ) = Unit

    override suspend fun setSubscribedBoard(
        provider: ProviderId,
        board: BoardId,
        subscribed: Boolean,
    ) {
        this.subscribed.value = if (subscribed) setOf(board) else emptySet()
    }

    override fun observeFeedThreadLimit(
        provider: ProviderId,
        board: BoardId,
    ): Flow<FeedThreadLimit?> = flowOf(null)

    override suspend fun setFeedThreadLimit(
        provider: ProviderId,
        board: BoardId,
        limit: FeedThreadLimit?,
    ) = Unit
}

private class LeaveSettings : SettingsRepository {
    override val settings: Flow<AppSettings> = MutableStateFlow(AppSettings())

    override suspend fun setAccentTheme(value: AccentTheme) = Unit

    override suspend fun setThreadLayout(value: ThreadLayout) = Unit

    override suspend fun setAutoScrollToLastSeen(value: Boolean) = Unit

    override suspend fun setCollectionNewestFirst(value: Boolean) = Unit

    override suspend fun setShowStickyThreads(value: Boolean) = Unit

    override suspend fun setHistorySessionOnly(value: Boolean) = Unit

    override suspend fun setPrivateSavedFiles(value: Boolean) = Unit

    override suspend fun setAskBeforePhotos(value: Boolean) = Unit

    override suspend fun setShowSavedMediaTab(value: Boolean) = Unit

    override suspend fun setFullscreenAutoAdvance(value: Boolean) = Unit

    override suspend fun setHiddenThreadPatterns(value: List<String>) = Unit

    override suspend fun setPostFilterRules(value: List<PostFilterRule>) = Unit

    override suspend fun setPlaybackSettings(
        scope: PlaybackScope,
        settings: PlaybackSettings?,
    ) = Unit

    override suspend fun setDeepMediaScan(enabled: Boolean) = Unit

    override suspend fun setOpenThreadComments(enabled: Boolean) = Unit

    override suspend fun setThemeMode(mode: AppThemeMode) = Unit

    override suspend fun setAmoled(enabled: Boolean) = Unit

    override suspend fun setBiometricLockEnabled(enabled: Boolean) = Unit

    override suspend fun setScreenPrivacyEnabled(enabled: Boolean) = Unit

    override suspend fun setDohProvider(provider: DohProvider) = Unit

    override suspend fun setStrictDohEnabled(enabled: Boolean) = Unit

    override suspend fun setSaveSearchHistory(enabled: Boolean) = Unit

    override suspend fun setSaveBrowsingHistory(enabled: Boolean) = Unit

    override suspend fun setOnboardingCompleted(completed: Boolean) = Unit

    override suspend fun setActiveProviderId(id: ProviderId) = Unit

    override suspend fun setFeedColumns(
        formFactor: FormFactor,
        columns: Int,
    ) = Unit

    override suspend fun setCatalogMode(mode: CatalogMode) = Unit

    override suspend fun setSharpPreviews(mode: SharpPreviewsMode) = Unit

    override suspend fun setVideoCacheMegabytes(megabytes: Int) = Unit

    override suspend fun setAndroidReaderSettings(settings: AndroidReaderSettings) = Unit

    override suspend fun setApolloSwipeConfig(config: ApolloSwipeConfig) = Unit

    override suspend fun setSwipeSettings(settings: SwipeSettings) = Unit
}
