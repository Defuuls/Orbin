package com.orbin.app.search

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.orbin.feature.search.RetainedSearchBrowser
import com.orbin.presentation.nav.viewModelFactory
import com.orbin.presentation.search.SearchScopeChoice
import com.orbin.presentation.search.SearchViewModel
import com.orbin.presentation.search.SearchWebBrowser
import com.orbin.presentation.state.ScreenState
import com.orbin.provider.api.FourchanSearchSession
import com.orbin.ui.search.SearchScreen
import com.orbin.ui.theme.OrbinTheme
import kotlinx.coroutines.CoroutineScope

@Composable
fun SearchRoute(
    bindings: SearchBindings,
    onOpenThread: (provider: String, board: String, thread: Long, title: String) -> Unit,
    onOpenPost: ((provider: String, board: String, thread: Long, post: Long, title: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val owner = checkNotNull(LocalViewModelStoreOwner.current)
    val model =
        remember(owner, bindings) {
            ViewModelProvider.create(
                owner,
                viewModelFactory {
                    SearchViewModel(
                        searchRepository = bindings.search,
                        boardRepository = bindings.boards,
                        preferences = bindings.preferences,
                        settingsRepository = bindings.settings,
                        sites = bindings.sites,
                    )
                },
            )[SearchViewModel::class]
        }
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(model) {
        model.opened.collect { hit ->
            if (onOpenPost != null && hit.post != hit.thread) {
                onOpenPost(hit.providerId, hit.board, hit.thread, hit.post, hit.title)
            } else {
                onOpenThread(hit.providerId, hit.board, hit.thread, hit.title)
            }
        }
    }
    OrbinTheme {
        SearchScreen(
            state = state,
            onIntent = model::onIntent,
            modifier = modifier,
            webContent = {
                val content = (state as? ScreenState.Content)?.data
                val session = model.webSession
                if (content?.scope == SearchScopeChoice.WEB && content.webBlocked.not() && session != null) {
                    val browser =
                        remember(session) {
                            model.attachWebBrowser {
                                AndroidSearchBrowser(context, session, model.viewModelScope)
                            } as? AndroidSearchBrowser
                        }
                    if (browser != null) {
                        AndroidView(factory = { browser.view }, modifier = Modifier.fillMaxSize())
                    }
                }
            },
        )
    }
}

private class AndroidSearchBrowser(
    context: Context,
    session: FourchanSearchSession,
    scope: CoroutineScope,
) : SearchWebBrowser {
    private val retained = RetainedSearchBrowser(context, session, scope)
    val view = retained.view

    override fun close() = retained.close()
}
