package com.orbin.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orbin.core.model.Board
import com.orbin.core.model.isWideWindow
import com.orbin.core.model.matchesFilterTokens
import com.orbin.provider.api.parseThreadLink
import com.orbin.uinext.components.OpenThreadLinkDialog
import com.orbin.uisync.components.SyncDestination
import com.orbin.uisync.components.SyncScaffold
import com.orbin.uisync.theme.ReaderTheme

/**
 * Sync for Reddit Material 3 Expressive Boards directory on Android.
 */
@Composable
fun BoardGalleryScreen(
    onOpenBoard: (provider: String, board: String, title: String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenFeed: (() -> Unit)? = null,
    onOpenDownloads: (() -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
    onOpenSearch: (() -> Unit)? = null,
    hideRailOnScroll: Boolean = false,
    onChromeVisibleChange: (Boolean) -> Unit = {},
    downloadBadge: Int = 0,
    viewModel: HomeViewModel = hiltViewModel(),
    onOpenSaved: (() -> Unit)? = null,
    onOpenWatched: (() -> Unit)? = null,
    onOpenLibrary: (() -> Unit)? = onOpenWatched,
    watchedBadge: Int = 0,
    onOpenThread: ((provider: String, board: String, thread: Long, title: String) -> Unit)? = null,
) {
    @Suppress("UNUSED_VARIABLE")
    val unusedParams = Triple(hideRailOnScroll, onChromeVisibleChange, onOpenDownloads)
    var linkDialog by rememberSaveable { mutableStateOf(false) }
    var filterQuery by rememberSaveable { mutableStateOf("") }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val providerId by viewModel.providerId.collectAsStateWithLifecycle()
    val followed by viewModel.followedBoards.collectAsStateWithLifecycle()
    val favorites by viewModel.favoriteBoards.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val sites by viewModel.sites.collectAsStateWithLifecycle()
    val loadedSource = (uiState as? HomeUiState.Success)?.providerId
    val openBoard: (Board) -> Unit = { board ->
        loadedSource?.let { source -> onOpenBoard(source, board.id.value, board.title) }
    }

    val visibleBoards =
        remember(uiState, providerId, filterQuery) {
            val base =
                (uiState as? HomeUiState.Success)
                    ?.takeIf { it.providerId == providerId }
                    ?.boards
                    ?.filterNot { board -> board.matchesFilterTokens(emptySet()) }
                    .orEmpty()
            val query = filterQuery.trim()
            if (query.isEmpty()) {
                base
            } else {
                base.filter {
                    it.id.value.contains(query, ignoreCase = true) ||
                        it.title.contains(query, ignoreCase = true)
                }
            }
        }

    val density = LocalDensity.current
    val windowSize = LocalWindowInfo.current.containerSize
    val wideWindow =
        with(density) {
            isWideWindow(
                windowSize.width
                    .toDp()
                    .value
                    .toInt(),
                windowSize.height
                    .toDp()
                    .value
                    .toInt(),
            )
        }

    ReaderTheme {
        SyncScaffold(
            title = "Boards",
            modifier = modifier,
            selectedDestination = SyncDestination.BOARDS,
            savedBadgeCount = watchedBadge + downloadBadge,
            wideWindow = wideWindow,
            onSelectDestination = { destination ->
                when (destination) {
                    SyncDestination.POSTS -> onOpenFeed?.invoke()
                    SyncDestination.BOARDS -> Unit
                    SyncDestination.SEARCH -> onOpenSearch?.invoke()
                    SyncDestination.SAVED -> (onOpenSaved ?: onOpenLibrary)?.invoke()
                    SyncDestination.SETTINGS -> onOpenSettings?.invoke()
                }
            },
            actions = {
                if (visibleBoards.isNotEmpty()) {
                    IconButton(onClick = { visibleBoards.randomOrNull()?.let(openBoard) }) {
                        Icon(Icons.Outlined.Casino, contentDescription = "Random board")
                    }
                }
                if (onOpenThread != null) {
                    IconButton(onClick = { linkDialog = true }) {
                        Icon(Icons.Outlined.Link, contentDescription = "Open thread link")
                    }
                }
                if (onOpenSettings != null) {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                }
            },
        ) { innerPadding ->
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 12.dp),
            ) {
                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    placeholder = { Text("Filter boards…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (filterQuery.isNotEmpty()) {
                            IconButton(onClick = { filterQuery = "" }) {
                                Icon(Icons.Outlined.Clear, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                )

                if (sites.size > 1) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(sites, key = { it.id }, contentType = { "site-chip" }) { site ->
                            FilterChip(
                                selected = site.id == providerId,
                                onClick = { viewModel.selectSite(site.id) },
                                label = { Text(site.label) },
                                colors =
                                    FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    ),
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(8.dp))
                }

                val boardListState = rememberLazyListState()
                if (visibleBoards.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val emptyText =
                                when (val state = uiState) {
                                    HomeUiState.Loading -> stringResource(R.string.board_gallery_loading)
                                    is HomeUiState.Error -> state.message
                                    is HomeUiState.Success ->
                                        if (state.boards.isEmpty()) {
                                            stringResource(R.string.board_gallery_empty)
                                        } else {
                                            stringResource(R.string.board_gallery_filtered)
                                        }
                                }
                            Text(
                                text = emptyText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (uiState is HomeUiState.Error) {
                                Button(
                                    onClick = viewModel::load,
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                ) {
                                    Text("Retry")
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = boardListState,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .then(
                                    if (wideWindow) {
                                        Modifier.widthIn(max = 720.dp)
                                    } else {
                                        Modifier
                                    },
                                ),
                        contentPadding = PaddingValues(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(
                            visibleBoards,
                            key = { "$providerId:${it.id.value}" },
                            contentType = { "board-card" },
                        ) { board ->
                            val isFollowed = followed.contains(providerId, board.id.value)
                            val isFavorite = favorites.contains(providerId, board.id.value)
                            androidx.compose.material3.Card(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { openBoard(board) },
                                shape = RoundedCornerShape(16.dp),
                                colors =
                                    androidx.compose.material3.CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    ),
                            ) {
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "/${board.id.value}/",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = board.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.setFavorite(board.id.value, !isFavorite, providerId) },
                                    ) {
                                        Icon(
                                            imageVector =
                                                if (isFavorite) Icons.Outlined.Star else Icons.Outlined.StarOutline,
                                            contentDescription = "Favorite",
                                            tint =
                                                if (isFavorite) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                        )
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Switch(
                                        checked = isFollowed,
                                        onCheckedChange = { checked ->
                                            viewModel.setFollowed(board.id.value, checked, providerId)
                                        },
                                        colors =
                                            SwitchDefaults.colors(
                                                checkedTrackColor = MaterialTheme.colorScheme.primaryContainer,
                                                checkedThumbColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                checkedIconColor = MaterialTheme.colorScheme.primaryContainer,
                                            ),
                                        modifier =
                                            Modifier.semantics {
                                                contentDescription = "Follow /${board.id.value}/"
                                            },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (linkDialog) {
            OpenThreadLinkDialog(
                onDismiss = { linkDialog = false },
                onOpen = { text ->
                    val link = parseThreadLink(text, viewModel.threadLinkProviders)
                    if (link != null && onOpenThread != null) {
                        onOpenThread(link.key.provider.value, link.key.board.value, link.key.thread.value, "")
                        true
                    } else {
                        false
                    }
                },
            )
        }
    }
}
