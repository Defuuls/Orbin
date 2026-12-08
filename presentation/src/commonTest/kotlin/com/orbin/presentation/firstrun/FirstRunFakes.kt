package com.orbin.presentation.firstrun

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.DohProvider
import com.orbin.core.model.FeedThreadLimit
import com.orbin.core.model.FormFactor
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.PlaybackSettings
import com.orbin.core.model.PostFilterRule
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SharpPreviewsMode
import com.orbin.core.model.ThreadLayout
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

internal class MemorySettings(
    initial: AppSettings = AppSettings(),
) : SettingsRepository {
    val state = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> = state
    var themeWrite: suspend () -> Unit = {}
    var amoledWrite: suspend () -> Unit = {}
    var historyWrite: suspend () -> Unit = {}
    var onboardingWrite: suspend () -> Unit = {}

    override suspend fun setThemeMode(mode: AppThemeMode) {
        themeWrite()
        edit { copy(themeMode = mode) }
    }

    override suspend fun setAmoled(enabled: Boolean) {
        amoledWrite()
        edit { copy(amoled = enabled) }
    }

    override suspend fun setSaveBrowsingHistory(enabled: Boolean) {
        historyWrite()
        edit { copy(saveBrowsingHistory = enabled) }
    }

    override suspend fun setStrictDohEnabled(enabled: Boolean) = edit { copy(strictDohEnabled = enabled) }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        onboardingWrite()
        edit { copy(onboardingCompleted = completed) }
    }

    override suspend fun setFirstRunChoicesSeen(seen: Boolean) = edit { copy(firstRunChoicesSeen = seen) }

    override suspend fun setActiveProviderId(id: ProviderId) = edit { copy(activeProviderId = id.value) }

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

    override suspend fun setBiometricLockEnabled(enabled: Boolean) = Unit

    override suspend fun setScreenPrivacyEnabled(enabled: Boolean) = Unit

    override suspend fun setDohProvider(provider: DohProvider) = Unit

    override suspend fun setSaveSearchHistory(enabled: Boolean) = Unit

    override suspend fun setFeedColumns(
        formFactor: FormFactor,
        columns: Int,
    ) = Unit

    override suspend fun setCatalogMode(mode: CatalogMode) = Unit

    override suspend fun setSharpPreviews(mode: SharpPreviewsMode) = Unit

    override suspend fun setVideoCacheMegabytes(megabytes: Int) = Unit

    private fun edit(block: AppSettings.() -> AppSettings) {
        state.update { it.block() }
    }
}

internal class MemoryBoards(
    private val boards: List<Board> = listOf(Board(BoardId("g"), "Technology")),
) : BoardRepository {
    override fun observeBoards(provider: ProviderId): Flow<List<Board>> = flowOf(boards)

    override suspend fun refreshBoards(provider: ProviderId): OrbinResult<List<Board>> = OrbinResult.Success(boards)
}

internal class FailingThenReadyBoards : BoardRepository {
    private var calls = 0

    override fun observeBoards(provider: ProviderId): Flow<List<Board>> = flowOf(emptyList())

    override suspend fun refreshBoards(provider: ProviderId): OrbinResult<List<Board>> =
        if (calls++ == 0) {
            OrbinResult.Failure(DataError.Offline())
        } else {
            OrbinResult.Success(listOf(Board(BoardId("g"), "Technology")))
        }
}

internal class MemoryPreferences : BoardPreferencesRepository {
    val subscribed = MutableStateFlow<Map<ProviderId, Set<BoardId>>>(emptyMap())
    val favorites = MutableStateFlow<Map<ProviderId, Set<BoardId>>>(emptyMap())
    var beforeWrite: suspend () -> Unit = {}

    override fun observeFavoriteBoards(provider: ProviderId): Flow<Set<BoardId>> =
        favorites.map { it[provider].orEmpty() }

    override fun observeSubscribedBoards(provider: ProviderId): Flow<Set<BoardId>> =
        subscribed.map { it[provider].orEmpty() }

    override suspend fun setFavoriteBoard(
        provider: ProviderId,
        board: BoardId,
        favorite: Boolean,
    ) = write(favorites, provider, board, favorite)

    override suspend fun setSubscribedBoard(
        provider: ProviderId,
        board: BoardId,
        subscribed: Boolean,
    ) = write(this.subscribed, provider, board, subscribed)

    override fun observeFeedThreadLimit(
        provider: ProviderId,
        board: BoardId,
    ): Flow<FeedThreadLimit?> = flowOf(null)

    override suspend fun setFeedThreadLimit(
        provider: ProviderId,
        board: BoardId,
        limit: FeedThreadLimit?,
    ) = Unit

    private suspend fun write(
        target: MutableStateFlow<Map<ProviderId, Set<BoardId>>>,
        provider: ProviderId,
        board: BoardId,
        include: Boolean,
    ) {
        beforeWrite()
        target.update { all ->
            val current = all[provider].orEmpty()
            all + (provider to if (include) current + board else current - board)
        }
    }
}
