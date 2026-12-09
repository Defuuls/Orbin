package com.orbin.app.navigation

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.orbin.app.LocalOrbinSnackbarHostState
import com.orbin.app.R
import com.orbin.app.di.LibraryBindings
import com.orbin.app.di.ScreenGraphPoint
import com.orbin.app.redesign.BoardListRoute
import com.orbin.app.redesign.CatalogRoute
import com.orbin.app.search.LocalSearchBindings
import com.orbin.app.search.SearchRoute
import com.orbin.core.model.ThreadPresentation
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.SavedThreadRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.feature.board.NextBoardScreen
import com.orbin.feature.downloads.DownloadsScreen
import com.orbin.feature.gallery.GalleryScreen
import com.orbin.feature.gallery.NextAllMediaScreen
import com.orbin.feature.home.BoardGalleryScreen
import com.orbin.feature.home.FeedDownloadBadgeViewModel
import com.orbin.feature.home.NextFeedWithSiteSwitcherScreen
import com.orbin.feature.home.WatchedBadgeViewModel
import com.orbin.feature.onboarding.OnboardingScreen
import com.orbin.feature.search.NextSearchScreen
import com.orbin.feature.settings.NextSettingsScreen
import com.orbin.feature.settings.sites.SitesScreen
import com.orbin.feature.thread.NextThreadScreen
import com.orbin.graph.SharedGraph
import com.orbin.presentation.feed.FeedReader
import com.orbin.presentation.feed.RepositoryFeedReader
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.library.LibraryTab
import com.orbin.presentation.library.LibraryViewModel
import com.orbin.provider.api.ProviderRegistry
import com.orbin.ui.onboarding.FirstRunBound
import com.orbin.uinext.components.LibrarySection
import com.orbin.uinext.components.LocalOrbinNavigationAtSide
import com.orbin.uinext.components.NextDestination
import com.orbin.uinext.components.readerKeyboardShortcuts
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

internal const val THREAD_MEDIA_SCROLL_INDEX_KEY = "threadMediaScrollIndex"
internal const val NO_THREAD_MEDIA_SCROLL_INDEX = -1
internal const val INITIAL_THREAD_POST_ID_KEY = "initialThreadPostId"
internal const val INITIAL_THREAD_POST_OWNER_KEY = "initialThreadPostOwner"

@Composable
fun OrbinNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    startDestination: Route = Route.NextFeed,
    chromeHidesOnScroll: Boolean = true,
    twoPaneBoardDetail: Boolean = false,
    threadPresentation: ThreadPresentation = ThreadPresentation.PAGE,
    onChromeVisibleChange: (Boolean) -> Unit = {},
    onOnboardingCompleted: () -> Unit = {},
) {
    val openTabs =
        androidx.compose.runtime.saveable.rememberSaveable(
            saver =
                androidx.compose.runtime.saveable.listSaver(
                    save = { state ->
                        val active =
                            state.activeKey.value
                                ?.let { "${it.provider.value}\t${it.board.value}\t${it.thread.value}" }
                                .orEmpty()
                        listOf(active) +
                            state.tabs.value.map { tab ->
                                "${tab.key.provider.value}\t${tab.key.board.value}\t${tab.key.thread.value}\t${tab.unreadCount}\t${tab.title}"
                            }
                    },
                    restore = { saved ->
                        com.orbin.core.reader.OpenThreadTabs().apply {
                            val activeRaw = saved.firstOrNull().orEmpty()
                            saved.drop(1).forEach { entry ->
                                val parts = entry.split('\t', limit = 5)
                                if (parts.size == 5) {
                                    val threadId = parts[2].toLongOrNull() ?: return@forEach
                                    val unread = parts[3].toIntOrNull() ?: 0
                                    open(
                                        key =
                                            com.orbin.core.model.ThreadKey(
                                                provider =
                                                    com.orbin.core.model
                                                        .ProviderId(parts[0]),
                                                board =
                                                    com.orbin.core.model
                                                        .BoardId(parts[1]),
                                                thread =
                                                    com.orbin.core.model
                                                        .ThreadId(threadId),
                                            ),
                                        title = parts[4],
                                        unreadCount = unread,
                                    )
                                }
                            }
                            if (activeRaw.isNotEmpty()) {
                                val parts = activeRaw.split('\t', limit = 3)
                                val threadId = parts.getOrNull(2)?.toLongOrNull()
                                if (parts.size == 3 && threadId != null) {
                                    select(
                                        com.orbin.core.model.ThreadKey(
                                            provider =
                                                com.orbin.core.model
                                                    .ProviderId(parts[0]),
                                            board =
                                                com.orbin.core.model
                                                    .BoardId(parts[1]),
                                            thread =
                                                com.orbin.core.model
                                                    .ThreadId(threadId),
                                        ),
                                    )
                                }
                            }
                        }
                    },
                ),
        ) {
            com.orbin.core.reader
                .OpenThreadTabs()
        }
    val tabs by openTabs.tabs.collectAsStateWithLifecycle()
    val activeTab by openTabs.activeKey.collectAsStateWithLifecycle()
    val openThread: (String, String, Long, String) -> Unit = { provider, board, thread, title ->
        navController.navigate(Route.Thread(provider, board, thread, title))
    }

    val uriHandler = LocalUriHandler.current
    val library = LocalLibraryMemory.current
    val onDestination: (NextDestination) -> Unit = { destination ->
        navController.openDestination(destination, library)
    }
    val openPrimary: (NextDestination) -> Unit = { destination ->
        navController.openPrimaryDestination(destination, library)
    }
    val pickBoard: (String, String, String) -> Unit = { provider, board, title ->
        navController.selectCatalogBoard(Route.Board(provider, board, title))
    }
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier.readerKeyboardShortcuts(onDestination = openPrimary),
        enterTransition = { nextEnter(threadPresentation) },
        exitTransition = { nextExit(threadPresentation) },
        popEnterTransition = { nextPopEnter(threadPresentation) },
        popExitTransition = { nextPopExit(threadPresentation) },
    ) {
        // Home is a thread source like Watched or Saved: on a tablet the feed stays on the left
        // and the thread it opens takes the right, instead of the thread covering the feed.
        composable<Route.NextFeed> { backStackEntry ->
            SourceReaderRouteDestination(
                navController = navController,
                backStackEntry = backStackEntry,
                twoPane = twoPaneBoardDetail,
                title = stringResource(R.string.nav_home),
                destination = NextDestination.FEED,
                onDestination = onDestination,
            ) { sourceOpenThread ->
                if (ScreenFlags.FEED) {
                    val wiring = rememberFeedWiring()
                    FeedDestination(
                        target = homeFeedTarget(),
                        sites = wiring.sites,
                        reader = wiring.reader,
                        onOpenThread = sourceOpenThread,
                        onPlay = { provider, board, thread, attachment ->
                            navController.navigate(selectedMediaRoute(provider, board, thread, attachment))
                        },
                        onChooseBoards = { navController.navigateToTab(Route.BoardGallery) },
                    )
                    return@SourceReaderRouteDestination
                }
                NextFeedWithSiteSwitcherScreen(
                    onOpenThread = sourceOpenThread,
                    onOpenThreadVideos = { provider, board, thread, _ ->
                        navController.navigate(Route.ThreadVideos(provider, board, thread, videosOnly = true))
                    },
                    onOpenMedia = { provider, board, thread, attachment ->
                        navController.navigate(selectedMediaRoute(provider, board, thread, attachment))
                    },
                    onOpenBoard = { provider, board, title ->
                        navController.navigate(Route.Board(provider, board, title))
                    },
                    onOpenSettings = { openPrimary(NextDestination.SETTINGS) },
                    onChromeVisibleChange = onChromeVisibleChange,
                    onOpenBoards = { navController.navigateToTab(Route.BoardGallery) },
                    onOpenDownloads = { openPrimary(NextDestination.DOWNLOADS) },
                    onOpenSearch = { navController.navigateToTab(Route.Search) },
                    onOpenSaved = { onDestination(NextDestination.SAVED) },
                    onOpenWatched = { onDestination(NextDestination.WATCHED) },
                    onOpenLibrary = { onDestination(NextDestination.LIBRARY) },
                    watchedBadge = primaryWatchedBadge(),
                )
            }
        }

        composable<Route.BoardGallery> {
            if (ScreenFlags.BOARDS) {
                val browse = LocalUriHandler.current
                BoardListRoute(
                    graph = rememberScreenGraph(),
                    onOpenBoard = { provider, board, title ->
                        navController.navigate(Route.Board(provider, board, title))
                    },
                    onBrowse = browse::openUri,
                )
            } else {
                BoardGalleryScreen(
                    onOpenThread = openThread,
                    downloadBadge = primaryDownloadBadge(),
                    onOpenBoard = { provider, board, title ->
                        navController.navigate(Route.Board(provider, board, title))
                    },
                    onOpenFeed = { navController.navigateToTab(Route.NextFeed) },
                    onOpenDownloads = { openPrimary(NextDestination.DOWNLOADS) },
                    onOpenSaved = { onDestination(NextDestination.SAVED) },
                    onOpenWatched = { onDestination(NextDestination.WATCHED) },
                    onOpenLibrary = { onDestination(NextDestination.LIBRARY) },
                    watchedBadge = primaryWatchedBadge(),
                    onOpenSettings = { openPrimary(NextDestination.SETTINGS) },
                    onOpenSearch = { navController.navigateToTab(Route.Search) },
                    hideRailOnScroll = chromeHidesOnScroll,
                    onChromeVisibleChange = onChromeVisibleChange,
                )
            }
        }

        composable<Route.Search> { backStackEntry ->
            SourceReaderRouteDestination(
                navController = navController,
                backStackEntry = backStackEntry,
                twoPane = twoPaneBoardDetail,
                title = stringResource(R.string.nav_search),
                destination = NextDestination.SEARCH,
                onDestination = onDestination,
            ) { sourceOpenThread ->
                com.orbin.uisync.components.SyncScaffold(
                    title = stringResource(R.string.nav_search),
                    selectedDestination = com.orbin.uisync.components.SyncDestination.SEARCH,
                    savedBadgeCount = primaryWatchedBadge() + primaryDownloadBadge(),
                    onSelectDestination = { dest -> onDestination(dest.toNextDestination()) },
                    onBack = { navController.navigateUp() },
                ) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        if (ScreenFlags.SEARCH) {
                            SearchRoute(
                                bindings = LocalSearchBindings.current,
                                onOpenThread = sourceOpenThread,
                                onOpenPost = { provider, board, thread, post, title ->
                                    backStackEntry.savedStateHandle[INITIAL_THREAD_POST_OWNER_KEY] =
                                        "$provider/$board/$thread"
                                    backStackEntry.savedStateHandle[INITIAL_THREAD_POST_ID_KEY] = post
                                    sourceOpenThread(provider, board, thread, title)
                                },
                            )
                        } else {
                            NextSearchScreen(
                                onOpenThread = sourceOpenThread,
                                onBack = null,
                                onOpenPost = { provider, board, thread, post, title ->
                                    backStackEntry.savedStateHandle[INITIAL_THREAD_POST_OWNER_KEY] =
                                        "$provider/$board/$thread"
                                    backStackEntry.savedStateHandle[INITIAL_THREAD_POST_ID_KEY] = post
                                    sourceOpenThread(provider, board, thread, title)
                                },
                            )
                        }
                    }
                }
            }
        }

        composable<Route.BoardMedia> { backStackEntry ->
            com.orbin.uisync.components.SyncScaffold(
                title = "/${backStackEntry.toRoute<Route.BoardMedia>().board}/",
                onBack = { navController.navigateUp() },
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    NextAllMediaScreen(
                        title = "/${backStackEntry.toRoute<Route.BoardMedia>().board}/",
                        onOpenMedia = { provider, board, thread, attachment ->
                            navController.navigate(selectedMediaRoute(provider, board, thread, attachment))
                        },
                        onOpenSaved = null,
                    )
                }
            }
        }

        composable<Route.Board> { backStackEntry ->
            val boardRoute = backStackEntry.toRoute<Route.Board>()
            val screen = boardScreen(ScreenFlags.CATALOG, ScreenFlags.FEED, twoPaneBoardDetail)
            if (screen == BoardScreen.RedesignCatalog) {
                val browse = LocalUriHandler.current
                CatalogRoute(
                    graph = rememberScreenGraph(),
                    providerId = boardRoute.provider,
                    boardId = boardRoute.board,
                    title = boardRoute.title,
                    onOpenThread = openThread,
                    onBrowse = browse::openUri,
                    onBack = { navController.navigateUp() },
                    onOpenMedia = { thread, index ->
                        navController.navigate(Route.Gallery(boardRoute.provider, boardRoute.board, thread, index))
                    },
                    savedState = backStackEntry.savedStateHandle,
                )
                return@composable
            }
            if (screen == BoardScreen.Feed) {
                val wiring = rememberFeedWiring()
                FeedDestination(
                    target = boardFeedTarget(boardRoute.provider, boardRoute.board),
                    sites = wiring.sites,
                    reader = wiring.reader,
                    onOpenThread = openThread,
                    onPlay = { provider, board, thread, attachment ->
                        navController.navigate(selectedMediaRoute(provider, board, thread, attachment))
                    },
                    onChooseBoards = { navController.navigateToTab(Route.BoardGallery) },
                )
                return@composable
            }
            val mediaScrollIndex by
                backStackEntry.savedStateHandle
                    .getStateFlow(THREAD_MEDIA_SCROLL_INDEX_KEY, NO_THREAD_MEDIA_SCROLL_INDEX)
                    .collectAsStateWithLifecycle()
            var paneThread by
                rememberSaveable(stateSaver = threadRouteSaver) { mutableStateOf<Route.Thread?>(null) }

            LaunchedEffect(twoPaneBoardDetail) {
                if (!twoPaneBoardDetail && navController.currentBackStackEntry == backStackEntry) {
                    paneThread?.let { thread ->
                        paneThread = null
                        navController.navigate(thread)
                    }
                }
            }

            if (twoPaneBoardDetail) {
                BoardDetailTwoPane(
                    selectedThread = paneThread,
                    onThreadSelected = { paneThread = it },
                    onOpenGallery = { provider, board, thread, index ->
                        navController.navigate(Route.Gallery(provider, board, thread, index))
                    },
                    mediaScrollIndex = mediaScrollIndex.takeIf { it != NO_THREAD_MEDIA_SCROLL_INDEX },
                    onMediaScrollConsumed = {
                        backStackEntry.savedStateHandle[THREAD_MEDIA_SCROLL_INDEX_KEY] =
                            NO_THREAD_MEDIA_SCROLL_INDEX
                    },
                    onBack = navController::navigateUp,
                    onDestination = onDestination,
                    onOpenBoard = pickBoard,
                    onOpenBoardMedia = { board ->
                        navController.navigate(Route.BoardMedia(board = board, provider = boardRoute.provider))
                    },
                )
            } else {
                NextBoardScreen(
                    onOpenThread = openThread,
                    onDestination = onDestination,
                    onOpenBoard = pickBoard,
                    onBack = { navController.navigateUp() },
                    onOpenMedia = { board ->
                        navController.navigate(Route.BoardMedia(board = board, provider = boardRoute.provider))
                    },
                    onOpenThreadMedia = { provider, board, thread, attachment ->
                        navController.navigate(selectedMediaRoute(provider, board, thread, attachment))
                    },
                )
            }
        }

        composable<Route.Thread> { backStackEntry ->
            val route = backStackEntry.toRoute<Route.Thread>()
            val mediaScrollIndex by
                backStackEntry.savedStateHandle
                    .getStateFlow(THREAD_MEDIA_SCROLL_INDEX_KEY, NO_THREAD_MEDIA_SCROLL_INDEX)
                    .collectAsStateWithLifecycle()
            val initialPostId by backStackEntry.savedStateHandle
                .getStateFlow(INITIAL_THREAD_POST_ID_KEY, -1L)
                .collectAsStateWithLifecycle()
            val routeKey =
                com.orbin.core.model.ThreadKey(
                    com.orbin.core.model
                        .ProviderId(route.provider),
                    com.orbin.core.model
                        .BoardId(route.board),
                    com.orbin.core.model
                        .ThreadId(route.thread),
                )
            LaunchedEffect(routeKey, route.title) {
                openTabs.open(routeKey, route.title)
            }
            val tabsBar: (@Composable () -> Unit)? =
                if (tabs.size > 1) {
                    {
                        com.orbin.uinext.components.ThreadTabsBar(
                            tabs =
                                tabs.map {
                                    com.orbin.uinext.components
                                        .ThreadTabChip(it.tabId, it.title, it.unreadCount)
                                },
                            activeId = activeTab?.let { "${it.provider.value}:${it.board.value}:${it.thread.value}" },
                            onSelect = { tabId ->
                                tabs.firstOrNull { it.tabId == tabId }?.let { target ->
                                    navController.navigate(
                                        Route.Thread(
                                            target.key.provider.value,
                                            target.key.board.value,
                                            target.key.thread.value,
                                            target.title,
                                        ),
                                    ) {
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onClose = { tabId ->
                                tabs.firstOrNull { it.tabId == tabId }?.let { target ->
                                    val wasActive = target.key == routeKey
                                    val next = openTabs.close(target.key)
                                    if (wasActive) {
                                        if (next != null) {
                                            navController.navigate(
                                                Route.Thread(
                                                    next.provider.value,
                                                    next.board.value,
                                                    next.thread.value,
                                                    tabs.firstOrNull { it.key == next }?.title.orEmpty(),
                                                ),
                                            ) {
                                                popUpTo<Route.Thread> { inclusive = true }
                                                launchSingleTop = true
                                            }
                                        } else {
                                            navController.navigateUp()
                                        }
                                    }
                                }
                            },
                        )
                    }
                } else {
                    null
                }
            OrbinThreadPage(
                provider = route.provider,
                board = route.board,
                thread = route.thread,
                title = route.title,
                onBack = { navController.navigateUp() },
                onOpenMedia = { index ->
                    navController.navigate(Route.Gallery(route.provider, route.board, route.thread, index))
                },
                legacy = {
                    NextThreadScreen(
                        onBack = { navController.navigateUp() },
                        onOpenMedia = { index ->
                            navController.navigate(Route.Gallery(route.provider, route.board, route.thread, index))
                        },
                        onOpenMediaFiltered = { index, filter ->
                            navController.navigate(
                                Route.FilteredMedia(route.provider, route.board, route.thread, index, filter.name),
                            )
                        },
                        mediaScrollIndex = mediaScrollIndex.takeIf { it != NO_THREAD_MEDIA_SCROLL_INDEX },
                        onMediaScrollConsumed = {
                            backStackEntry.savedStateHandle[THREAD_MEDIA_SCROLL_INDEX_KEY] =
                                NO_THREAD_MEDIA_SCROLL_INDEX
                        },
                        initialPostId = initialPostId.takeIf { it > 0 },
                        onInitialPostConsumed = { backStackEntry.savedStateHandle[INITIAL_THREAD_POST_ID_KEY] = -1L },
                        threadTabsBar = tabsBar,
                    )
                },
            )
        }

        composable<Route.Gallery> {
            GalleryScreen(
                onClose = navController::navigateUp,
                onMediaPageChanged = { page ->
                    navController.previousBackStackEntry
                        ?.savedStateHandle
                        ?.set(THREAD_MEDIA_SCROLL_INDEX_KEY, page)
                },
            )
        }

        composable<Route.ThreadVideos> {
            GalleryScreen(onClose = navController::navigateUp)
        }

        composable<Route.FilteredMedia> {
            GalleryScreen(
                onClose = navController::navigateUp,
                onMediaPageChanged = { page ->
                    navController.previousBackStackEntry?.savedStateHandle?.set(THREAD_MEDIA_SCROLL_INDEX_KEY, page)
                },
            )
        }

        composable<Route.SelectedMedia> {
            GalleryScreen(onClose = navController::navigateUp)
        }

        composable<Route.SeededMedia> {
            GalleryScreen(onClose = navController::navigateUp)
        }

        composable<Route.Saved> { backStackEntry ->
            SourceReaderRouteDestination(
                navController = navController,
                backStackEntry = backStackEntry,
                twoPane = twoPaneBoardDetail,
                title = stringResource(R.string.nav_saved),
                destination = NextDestination.SAVED,
                onDestination = onDestination,
            ) { sourceOpenThread ->
                if (ScreenFlags.LIBRARY) {
                    LibraryRoute(
                        tab = LibraryTab.SAVED,
                        onOpenThread = sourceOpenThread,
                        bottomBar = { libraryBottomBar(NextDestination.LIBRARY, openPrimary) },
                    )
                } else {
                    ThreadCollectionsDestination(
                        kind = CollectionKind.SAVED,
                        title = stringResource(R.string.nav_saved),
                        onOpenThread = sourceOpenThread,
                        onSettings = { navController.navigate(Route.Settings) },
                        onDestination = onDestination,
                    )
                }
            }
        }
        composable<Route.History> { backStackEntry ->
            SourceReaderRouteDestination(
                navController = navController,
                backStackEntry = backStackEntry,
                twoPane = twoPaneBoardDetail,
                title = stringResource(R.string.nav_history),
                destination = null,
            ) { sourceOpenThread ->
                if (ScreenFlags.LIBRARY) {
                    LibraryRoute(
                        tab = LibraryTab.HISTORY,
                        onOpenThread = sourceOpenThread,
                        onBack = { navController.navigateUp() },
                    )
                } else {
                    ThreadCollectionsDestination(
                        kind = CollectionKind.HISTORY,
                        title = stringResource(R.string.nav_history),
                        onOpenThread = sourceOpenThread,
                        onBack = { navController.navigateUp() },
                    )
                }
            }
        }
        composable<Route.Watched> { backStackEntry ->
            SourceReaderRouteDestination(
                navController = navController,
                backStackEntry = backStackEntry,
                twoPane = twoPaneBoardDetail,
                title = stringResource(R.string.nav_watched),
                destination = NextDestination.WATCHED,
                onDestination = onDestination,
            ) { sourceOpenThread ->
                if (ScreenFlags.LIBRARY) {
                    LibraryRoute(
                        tab = LibraryTab.WATCHED,
                        onOpenThread = sourceOpenThread,
                        bottomBar = { libraryBottomBar(NextDestination.LIBRARY, openPrimary) },
                    )
                } else {
                    ThreadCollectionsDestination(
                        kind = CollectionKind.WATCHED,
                        title = stringResource(R.string.nav_watched),
                        onOpenThread = sourceOpenThread,
                        onSettings = { navController.navigate(Route.Settings) },
                        onDestination = onDestination,
                    )
                }
            }
        }
        composable<Route.Downloads> {
            if (ScreenFlags.LIBRARY) {
                LibraryRoute(
                    tab = LibraryTab.DOWNLOADS,
                    onOpenThread = { provider, board, thread, title ->
                        navController.navigate(Route.Thread(provider, board, thread, title))
                    },
                    bottomBar = { libraryBottomBar(NextDestination.LIBRARY, openPrimary) },
                )
            } else {
                DownloadsScreen(
                    onBack = null,
                    bottomBar = null,
                )
            }
        }

        composable<Route.Settings> {
            if (com.orbin.presentation.flags.ScreenFlags.SETTINGS) {
                val graph = settingsGraph()
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f)) {
                        com.orbin.app.settings
                            .SettingsRoute(graph)
                    }
                    if (!LocalOrbinNavigationAtSide.current) {
                        PrimaryBottomBar(NextDestination.SETTINGS, openPrimary)
                    }
                }
            } else {
                NextSettingsScreen(
                    bottomBar =
                        if (LocalOrbinNavigationAtSide.current) {
                            null
                        } else {
                            { PrimaryBottomBar(NextDestination.SETTINGS, openPrimary) }
                        },
                    snackbarHostState = LocalOrbinSnackbarHostState.current,
                    onBack = { navController.navigateUp() },
                    onNavigate = { link -> navController.openSettingsLink(link, library, uriHandler::openUri) },
                )
            }
        }

        composable<Route.Sites> {
            SitesScreen(onBack = { navController.navigateUp() })
        }

        composable<Route.Onboarding> {
            val leave: () -> Unit = {
                onOnboardingCompleted()
                navController.navigate(Route.NextFeed) {
                    popUpTo(navController.graph.id) {
                        inclusive = true
                        saveState = false
                    }
                }
            }
            if (ScreenFlags.ONBOARDING) {
                val deps = firstRunDependencies()
                // The step lives on this ViewModel, so a configuration change keeps the picker.
                val model =
                    viewModel<com.orbin.presentation.firstrun.FirstRunViewModel>(
                        factory =
                            object : ViewModelProvider.Factory {
                                override fun <T : ViewModel> create(
                                    modelClass: Class<T>,
                                    extras: CreationExtras,
                                ): T {
                                    @Suppress("UNCHECKED_CAST")
                                    return com.orbin.presentation.firstrun.FirstRunViewModel(
                                        deps.registry,
                                        deps.boards,
                                        deps.preferences,
                                        deps.settings,
                                    ) as T
                                }
                            },
                    )
                FirstRunBound(model = model, onLeave = leave)
            } else {
                OnboardingScreen(onFinish = leave)
            }
        }
    }
}

@Composable
private fun firstRunDependencies(): FirstRunDependencies {
    val application = LocalContext.current.applicationContext
    return androidx.compose.runtime.remember(application) {
        val point =
            EntryPointAccessors.fromApplication(
                application,
                FirstRunDependenciesPoint::class.java,
            )
        FirstRunDependencies(
            point.providerRegistry(),
            point.boardRepository(),
            point.boardPreferencesRepository(),
            point.settingsRepository(),
        )
    }
}

private data class FirstRunDependencies(
    val registry: ProviderRegistry,
    val boards: BoardRepository,
    val preferences: BoardPreferencesRepository,
    val settings: SettingsRepository,
)

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface FirstRunDependenciesPoint {
    fun providerRegistry(): ProviderRegistry

    fun boardRepository(): BoardRepository

    fun boardPreferencesRepository(): BoardPreferencesRepository

    fun settingsRepository(): SettingsRepository
}

/** The view model belongs to the current navigation entry; progress bytes never change this state. */
@Composable
private fun primaryDownloadBadge(): Int {
    val model: FeedDownloadBadgeViewModel = hiltViewModel()
    val count by model.activeCount.collectAsStateWithLifecycle()
    return count
}

@Composable
private fun LibraryRoute(
    tab: LibraryTab,
    onOpenThread: OpenSourceThread,
    onBack: (() -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
) {
    val bindings = hiltViewModel<LibraryBindings>()
    val owner = checkNotNull(LocalViewModelStoreOwner.current)
    val viewModel =
        remember(owner, tab) {
            ViewModelProvider.create(owner, libraryViewModelFactory(bindings, tab))[LibraryViewModel::class]
        }
    LibraryDestination(
        viewModel = viewModel,
        onOpenThread = onOpenThread,
        onBack = onBack,
        bottomBar = bottomBar,
    )
}

@Composable
private fun libraryBottomBar(
    selected: NextDestination,
    onSelect: (NextDestination) -> Unit,
) {
    if (!LocalOrbinNavigationAtSide.current) {
        PrimaryBottomBar(selected, onSelect)
    }
}

@Composable
private fun PrimaryBottomBar(
    selected: NextDestination,
    onSelect: (NextDestination) -> Unit,
) {
    com.orbin.uisync.components.SyncBottomBar(
        selected = selected.toSyncDestination(),
        savedBadgeCount = primaryWatchedBadge() + primaryDownloadBadge(),
        onSelect = { onSelect(it.toNextDestination()) },
    )
}

private fun NextDestination.toSyncDestination(): com.orbin.uisync.components.SyncDestination =
    when (this) {
        NextDestination.FEED -> com.orbin.uisync.components.SyncDestination.POSTS
        NextDestination.BOARDS -> com.orbin.uisync.components.SyncDestination.BOARDS
        NextDestination.SEARCH -> com.orbin.uisync.components.SyncDestination.SEARCH
        NextDestination.SAVED,
        NextDestination.WATCHED,
        NextDestination.DOWNLOADS,
        NextDestination.LIBRARY,
        -> com.orbin.uisync.components.SyncDestination.SAVED
        NextDestination.SETTINGS -> com.orbin.uisync.components.SyncDestination.SETTINGS
    }

private fun com.orbin.uisync.components.SyncDestination.toNextDestination(): NextDestination =
    when (this) {
        com.orbin.uisync.components.SyncDestination.POSTS -> NextDestination.FEED
        com.orbin.uisync.components.SyncDestination.BOARDS -> NextDestination.BOARDS
        com.orbin.uisync.components.SyncDestination.SEARCH -> NextDestination.SEARCH
        com.orbin.uisync.components.SyncDestination.SAVED -> NextDestination.SAVED
        com.orbin.uisync.components.SyncDestination.SETTINGS -> NextDestination.SETTINGS
    }

/** New replies on watched threads, for the Library tab. */
@Composable
internal fun primaryWatchedBadge(): Int {
    val model: WatchedBadgeViewModel = hiltViewModel()
    val count by model.newReplies.collectAsStateWithLifecycle()
    return count
}

internal val threadRouteSaver =
    listSaver<Route.Thread?, Any>(
        save = { thread ->
            thread?.let { listOf(it.provider, it.board, it.thread, it.title) } ?: emptyList()
        },
        restore = { fields ->
            if (fields.isEmpty()) {
                null
            } else {
                Route.Thread(
                    provider = fields[0] as String,
                    board = fields[1] as String,
                    thread = fields[2] as Long,
                    title = fields[3] as String,
                )
            }
        },
    )

/**
 * Switches between Home, Boards, Watched, Search and Saved without piling up previous tab destinations.
 * Home remains the root, so Android Back from another tab returns there.
 */
internal fun NavHostController.navigateToTab(route: Route) {
    // Save only the owning tab. Restoring a covered Settings or detail page would open it when
    // the reader explicitly selected the tab underneath it.
    while (currentDestination?.isPrimaryTab() == false) {
        if (!popBackStack()) break
    }
    navigate(route) {
        popUpTo(Route.NextFeed) {
            inclusive = false
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

/** Resolves primary tabs and Library sections; Search and Settings open over the current page. */
internal fun NavHostController.openDestination(
    destination: NextDestination,
    memory: LibraryMemory? = null,
) {
    when (destination) {
        NextDestination.FEED -> navigateToTab(Route.NextFeed)
        NextDestination.SEARCH -> navigateToTab(Route.Search)
        NextDestination.BOARDS -> navigateToTab(Route.BoardGallery)
        NextDestination.LIBRARY -> openLibrary(memory?.section ?: LibrarySection.DEFAULT, memory)
        NextDestination.SAVED -> openLibrary(LibrarySection.SAVED, memory)
        NextDestination.WATCHED -> openLibrary(LibrarySection.WATCHED, memory)
        NextDestination.DOWNLOADS -> openLibrary(LibrarySection.DOWNLOADS, memory)
        NextDestination.SETTINGS -> navigate(Route.Settings)
    }
}

/** Settings returns to a retained Settings page; every other destination is a tab. */
internal fun NavHostController.openPrimaryDestination(
    destination: NextDestination,
    memory: LibraryMemory? = null,
) {
    if (destination != NextDestination.SETTINGS) return openDestination(destination, memory)
    if (currentDestination?.hasRoute(Route.Settings::class) == true) return
    navigate(Route.Settings) { launchSingleTop = true }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface FeedHostGraph {
    fun providerRegistry(): ProviderRegistry

    fun boardPreferencesRepository(): BoardPreferencesRepository

    fun bookmarkRepository(): BookmarkRepository

    fun savedThreadRepository(): SavedThreadRepository

    fun settingsRepository(): SettingsRepository

    fun historyRepository(): HistoryRepository
}

internal class FeedWiring(
    val sites: ProviderRegistry,
    val reader: FeedReader,
)

/** Repositories stay in this allowlisted file. [FeedDestination] never touches Hilt. */
@Composable
internal fun rememberFeedWiring(): FeedWiring {
    val app = LocalContext.current.applicationContext
    val graph = remember(app) { feedHostGraph(app) }
    val reader =
        remember(graph) {
            RepositoryFeedReader(
                preferences = graph.boardPreferencesRepository(),
                bookmarkRepository = graph.bookmarkRepository(),
                savedThreads = graph.savedThreadRepository(),
                settingsRepository = graph.settingsRepository(),
                historyRepository = graph.historyRepository(),
            )
        }
    return remember(graph, reader) { FeedWiring(graph.providerRegistry(), reader) }
}

private fun feedHostGraph(app: Context): FeedHostGraph =
    EntryPointAccessors.fromApplication(app, FeedHostGraph::class.java)

@Composable
internal fun rememberScreenGraph(): SharedGraph {
    val context = LocalContext.current.applicationContext
    return androidx.compose.runtime.remember(context) {
        EntryPointAccessors.fromApplication(context, ScreenGraphPoint::class.java).sharedGraph()
    }
}

/** Choosing the board already in view retains its paging generation, sort and scroll state. */
internal fun NavHostController.selectCatalogBoard(board: Route.Board) {
    val current = currentBackStackEntry?.takeIf { it.destination.hasRoute(Route.Board::class) }?.toRoute<Route.Board>()
    if (current?.provider == board.provider && current.board == board.board) return
    navigate(board) {
        popUpTo<Route.Board> { inclusive = true }
        launchSingleTop = true
    }
}

@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
internal interface SettingsRedesignEntryPoint {
    fun registry(): com.orbin.provider.api.ProviderRegistry

    fun settings(): com.orbin.domain.repository.SettingsRepository

    fun history(): com.orbin.domain.repository.HistoryRepository

    fun search(): com.orbin.domain.repository.SearchRepository

    fun downloads(): com.orbin.domain.repository.DownloadRepository

    fun memory(): com.orbin.domain.repository.ThreadMemoryRepository

    fun bookmarks(): com.orbin.domain.repository.BookmarkRepository

    fun userSites(): com.orbin.domain.repository.UserSiteRepository

    fun addSite(): com.orbin.domain.sites.AddSiteUseCase

    fun updates(): com.orbin.domain.repository.UpdateRepository

    fun images(): com.orbin.domain.repository.ImageCacheRepository

    fun videos(): com.orbin.domain.repository.VideoCacheRepository

    fun webSearch(): com.orbin.domain.repository.WebSearchDataRepository

    fun dns(): com.orbin.core.common.network.DnsPrivacyMonitor

    fun updater(): com.orbin.domain.repository.AppUpdater

    fun backup(): com.orbin.feature.settings.BackupService
}

@androidx.compose.runtime.Composable
private fun settingsGraph(): com.orbin.app.settings.SettingsGraph {
    val context = androidx.compose.ui.platform.LocalContext.current
    val entry =
        dagger.hilt.android.EntryPointAccessors.fromApplication(
            context.applicationContext,
            SettingsRedesignEntryPoint::class.java,
        )
    return com.orbin.app.settings.SettingsGraph(
        entry.registry(),
        com.orbin.presentation.settings.SettingsStores(
            entry.settings(),
            entry.history(),
            entry.search(),
            entry.downloads(),
            entry.memory(),
            entry.bookmarks(),
            entry.userSites(),
            entry.addSite(),
            entry.updates(),
        ),
        com.orbin.app.settings.AndroidSettingsServices(
            entry.images(),
            entry.videos(),
            entry.webSearch(),
            entry.dns(),
            entry.updater(),
            entry.backup(),
            context.applicationContext,
        ),
    )
}

/** Which board screen a window gets. The redesign catalog owns the board whenever its flag is on. */
internal enum class BoardScreen {
    RedesignCatalog,
    Feed,
    LegacyTwoPane,
    LegacyBoard,
}

internal fun boardScreen(
    catalogEnabled: Boolean,
    feedEnabled: Boolean,
    twoPane: Boolean,
): BoardScreen =
    when {
        catalogEnabled -> BoardScreen.RedesignCatalog
        feedEnabled -> BoardScreen.Feed
        twoPane -> BoardScreen.LegacyTwoPane
        else -> BoardScreen.LegacyBoard
    }
