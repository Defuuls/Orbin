package com.orbin.presentation.firstrun

import androidx.lifecycle.viewModelScope
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.matchesFilterTokens
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.presentation.ScreenViewModel
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.toUiError
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * First run for both apps. Theme and privacy are offered once and do not block reading.
 * Start waits for a persisted follow. A favorite is not a follow. Boards the permanent
 * filter hides are not offered and cannot finish setup.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("TooGenericExceptionCaught")
class FirstRunViewModel(
    sites: ProviderRegistry,
    private val boardRepository: BoardRepository,
    private val preferences: BoardPreferencesRepository,
    private val settingsRepository: SettingsRepository,
) : ScreenViewModel<FirstRun, FirstRunIntent>(sites) {
    private val registry = sites
    private val selected =
        MutableStateFlow(
            sites
                .all()
                .firstOrNull()
                ?.metadata
                ?.id,
        )
    private val boardList = MutableStateFlow<FirstRunBoards>(FirstRunBoards.Loading)
    private val eligible = MutableStateFlow<Map<ProviderId, Set<BoardId>>>(emptyMap())
    private val saving = MutableStateFlow(false)
    private val problem = MutableStateFlow<FirstRunProblem?>(null)
    private val completed = MutableStateFlow(false)
    private val browsing = MutableStateFlow(false)
    private val step = MutableStateFlow(FirstRunStep.Home)
    private val sheet = MutableStateFlow(FirstRunSheet.None)
    private val saveError = MutableStateFlow<FirstRunSaveError?>(null)
    private var saveNoticeDismissed = false
    private var failedTheme: FirstRunTheme? = null
    private var failedHistory: Boolean? = null
    private var failedDns: Boolean? = null
    private var cardDismissed = false
    private var latest = AppSettings()
    private var settingsReady = false
    private val writes = Mutex()
    private var pendingWrites = 0
    private var completing = false
    private var loadJob: Job? = null

    private val followed: StateFlow<Map<ProviderId, Set<BoardId>>> =
        registry.providers
            .transformLatest { list ->
                if (list.isEmpty()) {
                    emit(emptyMap())
                } else {
                    emitAll(subscribedBoards(list))
                }
            }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _state = MutableStateFlow<ScreenState<FirstRun>>(ScreenState.Loading)
    override val state: StateFlow<ScreenState<FirstRun>> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                latest = settings
                settingsReady = true
                publish()
            }
        }
        viewModelScope.launch { followed.collect { publish() } }
        selected.onEach { loadBoards() }.launchIn(viewModelScope)
        viewModelScope.launch {
            registry.providers.collect {
                val current = selected.value
                if (current == null || registry.get(current) == null) {
                    selected.value =
                        registry
                            .all()
                            .firstOrNull()
                            ?.metadata
                            ?.id
                }
                publish()
            }
        }
    }

    override fun onIntent(intent: FirstRunIntent) {
        when (intent) {
            FirstRunIntent.RetryBoards -> loadBoards()
            is FirstRunIntent.SelectSite -> selectSite(intent.id)
            is FirstRunIntent.SetFollow -> setFollow(intent.boardId, intent.follow)
            is FirstRunIntent.SetTheme -> setTheme(intent.theme)
            is FirstRunIntent.SetSaveHistory -> savePrivacy(history = intent.enabled, dns = null)
            is FirstRunIntent.SetStrictDns -> savePrivacy(history = null, dns = intent.enabled)
            FirstRunIntent.DismissChoices -> dismissChoices()
            FirstRunIntent.OpenTheme -> openSheet(FirstRunSheet.Theme)
            FirstRunIntent.OpenPrivacy -> openSheet(FirstRunSheet.Privacy)
            FirstRunIntent.CloseSheet -> openSheet(FirstRunSheet.None)
            FirstRunIntent.OpenBoards -> chooseStep(FirstRunStep.Boards)
            FirstRunIntent.CloseBoards -> chooseStep(FirstRunStep.Home)
            FirstRunIntent.Complete -> complete()
            FirstRunIntent.Browse -> {
                browsing.value = true
                publish()
            }
            FirstRunIntent.RetrySave -> retrySave()
            FirstRunIntent.DismissSaveNotice -> {
                saveNoticeDismissed = true
                publish()
            }
        }
    }

    private fun subscribedBoards(list: List<ImageBoardProvider>) =
        combine(
            list.map { provider ->
                preferences.observeSubscribedBoards(provider.metadata.id).map { provider.metadata.id to it }
            },
        ) { pairs -> pairs.toMap() }

    private fun selectSite(id: String) {
        if (completing || completed.value) return
        val providerId = ProviderId(id)
        if (registry.get(providerId) == null || selected.value == providerId) return
        boardList.value = FirstRunBoards.Loading
        selected.value = providerId
    }

    private fun chooseStep(next: FirstRunStep) {
        step.value = next
        sheet.value = FirstRunSheet.None
        publish()
    }

    private fun openSheet(next: FirstRunSheet) {
        sheet.value = next
        publish()
    }

    private fun dismissChoices() {
        cardDismissed = true
        sheet.value = FirstRunSheet.None
        publish()
        viewModelScope.launch {
            try {
                settingsRepository.setFirstRunChoicesSeen(true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                problem.value = FirstRunProblem.Finish
                publish()
            }
        }
    }

    private fun setTheme(theme: FirstRunTheme) {
        val savedMode = latest.themeMode
        val savedAmoled = latest.amoled
        viewModelScope.launch {
            try {
                val mode = if (theme == FirstRunTheme.Light) AppThemeMode.LIGHT else AppThemeMode.DARK
                val resolved = if (theme == FirstRunTheme.System) AppThemeMode.SYSTEM else mode
                settingsRepository.setThemeMode(resolved)
                settingsRepository.setAmoled(theme == FirstRunTheme.Amoled)
                failedTheme = null
                if (saveError.value == FirstRunSaveError.Theme) saveError.value = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                restoreTheme(savedMode, savedAmoled)
                failedTheme = theme
                saveError.value = FirstRunSaveError.Theme
                saveNoticeDismissed = false
                publish()
            }
        }
    }

    private suspend fun restoreTheme(
        mode: AppThemeMode,
        amoled: Boolean,
    ) {
        try {
            settingsRepository.setThemeMode(mode)
            settingsRepository.setAmoled(amoled)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The notice still tells the reader the save failed.
        }
    }

    private fun savePrivacy(
        history: Boolean?,
        dns: Boolean?,
    ) {
        viewModelScope.launch {
            try {
                if (history != null) settingsRepository.setSaveBrowsingHistory(history)
                if (dns != null) settingsRepository.setStrictDohEnabled(dns)
                if (history != null) failedHistory = null
                if (dns != null) failedDns = null
                if (saveError.value == FirstRunSaveError.Privacy && failedHistory == null && failedDns == null) {
                    saveError.value = null
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (history != null) failedHistory = history
                if (dns != null) failedDns = dns
                saveError.value = FirstRunSaveError.Privacy
                saveNoticeDismissed = false
                publish()
            }
        }
    }

    private fun retrySave() {
        when (saveError.value) {
            FirstRunSaveError.Theme -> failedTheme?.let(::setTheme)
            FirstRunSaveError.Privacy -> savePrivacy(failedHistory, failedDns)
            null -> Unit
        }
    }

    private fun loadBoards() {
        loadJob?.cancel()
        val target = selected.value ?: return publish()
        boardList.value = FirstRunBoards.Loading
        publish()
        loadJob =
            viewModelScope.launch {
                try {
                    val result = boardRepository.refreshBoards(target)
                    coroutineContext.ensureActive()
                    if (selected.value != target) return@launch
                    applyBoards(target, result)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    if (selected.value == target) {
                        boardList.value = FirstRunBoards.Failed(error.toUiError())
                        publish()
                    }
                }
            }
    }

    private fun applyBoards(
        target: ProviderId,
        result: OrbinResult<List<Board>>,
    ) {
        boardList.value =
            when (result) {
                is OrbinResult.Success -> {
                    val visible = result.data.filterNot { board -> board.matchesFilterTokens(emptySet()) }
                    eligible.update { it + (target to visible.mapTo(mutableSetOf()) { board -> board.id }) }
                    FirstRunBoards.Ready(visible.map { it.toChoice() })
                }
                is OrbinResult.Failure -> FirstRunBoards.Failed(result.error.toUiError())
            }
        publish()
    }

    private fun setFollow(
        boardId: String,
        follow: Boolean,
    ) {
        if (completing || completed.value) return
        val visible = (boardList.value as? FirstRunBoards.Ready)?.boards ?: return
        if (visible.none { it.id == boardId }) return
        val provider = selected.value ?: return
        pendingWrites++
        saving.value = true
        problem.value = null
        publish()
        viewModelScope.launch {
            try {
                writes.withLock {
                    preferences.setSubscribedBoard(provider, BoardId(boardId), follow)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                problem.value = FirstRunProblem.SaveFollow
            } finally {
                pendingWrites--
                saving.value = pendingWrites > 0
                publish()
            }
        }
    }

    private fun complete() {
        if (pendingWrites > 0 || completing || completed.value) return
        completing = true
        saving.value = true
        problem.value = null
        publish()
        val selectedId = selected.value
        viewModelScope.launch {
            try {
                finish(selectedId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                problem.value = FirstRunProblem.Finish
            } finally {
                completing = false
                saving.value = false
                publish()
            }
        }
    }

    private suspend fun finish(selectedId: ProviderId?) {
        writes.withLock {
            val persisted = persistedFollows()
            val active = activeProvider(selectedId, persisted)
            if (active == null) {
                problem.value = FirstRunProblem.NeedFollow
                return@withLock
            }
            withContext(NonCancellable) {
                settingsRepository.setActiveProviderId(active)
                settingsRepository.setOnboardingCompleted(true)
            }
            completed.value = true
        }
    }

    private suspend fun persistedFollows(): Map<ProviderId, Set<BoardId>> =
        registry.all().associate { provider ->
            val id = provider.metadata.id
            val stored = preferences.observeSubscribedBoards(id).first()
            id to stored.intersect(eligible.value[id].orEmpty())
        }

    private fun activeProvider(
        selectedId: ProviderId?,
        persisted: Map<ProviderId, Set<BoardId>>,
    ): ProviderId? =
        selectedId?.takeIf { persisted[it].orEmpty().isNotEmpty() }
            ?: registry
                .all()
                .firstOrNull { persisted[it.metadata.id].orEmpty().isNotEmpty() }
                ?.metadata
                ?.id

    private fun publish() {
        val providers = registry.all()
        if (!settingsReady) return
        if (providers.isEmpty() || selected.value == null) {
            _state.value = ScreenState.Empty(MessageKey.EMPTY_NO_SITES)
            return
        }
        _state.value = ScreenState.Content(snapshot(providers))
    }

    private fun snapshot(providers: List<ImageBoardProvider>): FirstRun =
        FirstRun(
            step = step.value,
            theme = latest.theme(),
            saveHistory = latest.saveBrowsingHistory,
            strictDns = latest.strictDohEnabled,
            sites = providers.map { FirstRunSite(it.metadata.id.value, it.metadata.displayName) },
            selectedSiteId = selected.value?.value.orEmpty(),
            boards = boardList.value,
            following =
                followed.value[selected.value]
                    .orEmpty()
                    .map { it.value }
                    .toSet(),
            totalFollowing =
                followed.value.entries.sumOf { (id, boards) ->
                    boards.count { it in eligible.value[id].orEmpty() }
                },
            saving = saving.value,
            problem = problem.value,
            completed = completed.value,
            browsing = browsing.value,
            sheet = sheet.value,
            choicesSeen = cardDismissed || latest.firstRunChoicesSeen,
            saveError = saveError.value,
            saveNoticeDismissed = saveNoticeDismissed,
        )
}

private fun Board.toChoice(): FirstRunBoard = FirstRunBoard(id.value, title, description, isNsfw)

private fun AppSettings.theme(): FirstRunTheme =
    when {
        themeMode == AppThemeMode.SYSTEM -> FirstRunTheme.System
        themeMode == AppThemeMode.LIGHT -> FirstRunTheme.Light
        amoled -> FirstRunTheme.Amoled
        else -> FirstRunTheme.Dark
    }
