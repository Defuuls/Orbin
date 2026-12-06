package com.orbin.app.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.PermanentContentFilter
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadAvailability
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.isPermanentlyFiltered
import com.orbin.core.ui.date.formatPostDateTime
import com.orbin.domain.bookmarks.BookmarkStatusRefresher
import com.orbin.domain.bookmarks.collectionUnread
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.domain.repository.ThreadMemoryRepository
import com.orbin.provider.api.ProviderRegistry
import com.orbin.uinext.components.NextDestination
import com.orbin.uinext.screens.ThreadCollectionRow
import com.orbin.uinext.screens.ThreadCollectionStatus
import com.orbin.uisync.components.SyncDestination
import com.orbin.uisync.components.SyncScaffold
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

internal enum class CollectionKind { SAVED, HISTORY, WATCHED }

internal data class CollectionEntry(
    val key: ThreadKey,
    val row: ThreadCollectionRow,
)

@HiltViewModel
internal class ThreadCollectionsViewModel
    @Inject
    constructor(
        private val bookmarks: BookmarkRepository,
        private val history: HistoryRepository,
        private val settings: SettingsRepository,
        private val memory: ThreadMemoryRepository,
        private val statuses: BookmarkStatusRefresher,
        boards: BoardRepository,
        providers: ProviderRegistry,
    ) : ViewModel() {
        private val directory: Flow<Map<Pair<ProviderId, BoardId>, Board>> =
            providers
                .all()
                .map { provider ->
                    boards.observeBoards(provider.metadata.id).map { boards ->
                        boards.associateBy { provider.metadata.id to it.id }
                    }
                }.let { sources ->
                    if (sources.isEmpty()) {
                        flowOf(emptyMap())
                    } else {
                        combine(sources) {
                            it.fold(emptyMap()) { all, part ->
                                all +
                                    part
                            }
                        }
                    }
                }
        val refreshing = statuses.isRefreshing
        val newestFirst =
            settings.settings
                .map { it.collectionNewestFirst }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
        val collections =
            combine(
                bookmarks.observeBookmarks(),
                history.observeHistory(),
                settings.settings,
                memory.observeCurrent(),
                directory,
            ) { allSaved, allVisited, prefs, readState, directory ->
                fun allowed(
                    key: ThreadKey,
                    title: String,
                ): Boolean {
                    val board = directory[key.provider to key.board]
                    return !PermanentContentFilter.matchesAny(listOf(key.board.value, title)) &&
                        board?.isPermanentlyFiltered() != true
                }
                val saved = allSaved.filter { allowed(it.key, it.title) }
                val visited = allVisited.filter { allowed(it.key, it.title) }
                val memoryByKey = readState.associateBy { it.key }
                val bookmarkRows =
                    saved
                        .sortedBy { if (prefs.collectionNewestFirst) -it.createdAtMillis else it.createdAtMillis }
                        .map { bookmark ->
                            CollectionEntry(
                                bookmark.key,
                                bookmark.key.toCollectionRow(
                                    title = bookmark.title,
                                    time = formatPostDateTime(bookmark.createdAtMillis).orEmpty(),
                                    unread = bookmark.collectionUnread(memoryByKey[bookmark.key]),
                                    availability = ThreadCollectionStatus.valueOf(bookmark.availability.name),
                                ),
                            )
                        }
                val watched = saved.filter { it.isWatched }.mapTo(mutableSetOf()) { it.key }
                mapOf(
                    CollectionKind.SAVED to bookmarkRows,
                    CollectionKind.WATCHED to bookmarkRows.filter { it.key in watched },
                    CollectionKind.HISTORY to
                        visited
                            .sortedBy {
                                if (prefs.collectionNewestFirst) -it.lastVisitedMillis else it.lastVisitedMillis
                            }.map { entry ->
                                CollectionEntry(
                                    entry.key,
                                    entry.key.toCollectionRow(
                                        title = entry.title,
                                        time = formatPostDateTime(entry.lastVisitedMillis).orEmpty(),
                                        unread =
                                            saved.firstOrNull { it.key == entry.key }?.collectionUnread(
                                                memoryByKey[entry.key],
                                            )
                                                ?: memoryByKey[entry.key]?.collectionUnread()
                                                ?: 0,
                                    ),
                                )
                            },
                )
            }.flowOn(Dispatchers.Default)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

        fun refresh(force: Boolean = false) {
            viewModelScope.launch { statuses.refreshAll(force) }
        }

        fun toggleOrder() {
            viewModelScope.launch {
                settings.setCollectionNewestFirst(
                    !settings.settings.first().collectionNewestFirst,
                )
            }
        }

        fun remove(
            kind: CollectionKind,
            key: ThreadKey,
        ) {
            viewModelScope.launch {
                if (kind == CollectionKind.HISTORY) history.remove(key) else bookmarks.removeBookmark(key)
            }
        }

        fun clear(kind: CollectionKind) {
            viewModelScope.launch {
                if (kind ==
                    CollectionKind.HISTORY
                ) {
                    history.clear()
                } else {
                    selected(kind).forEach { bookmarks.removeBookmark(it.key) }
                }
            }
        }

        fun removeDeleted(kind: CollectionKind) {
            viewModelScope.launch {
                selected(
                    kind,
                ).filter { it.availability == ThreadAvailability.DELETED }.forEach { bookmarks.removeBookmark(it.key) }
            }
        }

        fun markRead(key: ThreadKey) {
            viewModelScope.launch { markReadNow(key) }
        }

        fun markAllRead(kind: CollectionKind) {
            viewModelScope.launch { selected(kind).forEach { markReadNow(it.key) } }
        }

        private suspend fun selected(kind: CollectionKind) =
            bookmarks
                .observeBookmarks()
                .first()
                .filter { kind != CollectionKind.WATCHED || it.isWatched }

        private suspend fun markReadNow(key: ThreadKey) {
            val latest = bookmarks.getBookmark(key)?.latestReplyCount ?: 0
            memory.update(
                key,
            ) { it.copy(seenPostIds = it.seenPostIds + it.knownPostIds, acknowledgedReplyCount = latest) }
            if (!settings.settings.first().historySessionOnly) bookmarks.markRead(key)
        }
    }

@Composable
internal fun ThreadCollectionsDestination(
    kind: CollectionKind,
    title: String,
    onOpenThread: (String, String, Long, String) -> Unit,
    onBack: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    onDestination: ((NextDestination) -> Unit)? = null,
    viewModel: ThreadCollectionsViewModel = hiltViewModel(),
) {
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val newestFirst by viewModel.newestFirst.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    LaunchedEffect(kind) { if (kind != CollectionKind.HISTORY) viewModel.refresh() }
    val entries = collections[kind].orEmpty()
    val bookmarkCollection = kind != CollectionKind.HISTORY
    SyncScaffold(
        title = title,
        selectedDestination = SyncDestination.SAVED.takeIf { onDestination != null },
        onSelectDestination =
            onDestination?.let { navigate ->
                { dest ->
                    val nextDest =
                        when (dest) {
                            SyncDestination.POSTS -> NextDestination.FEED
                            SyncDestination.BOARDS -> NextDestination.BOARDS
                            SyncDestination.SEARCH -> NextDestination.SEARCH
                            SyncDestination.SAVED -> NextDestination.SAVED
                            SyncDestination.SETTINGS -> NextDestination.SETTINGS
                        }
                    navigate(nextDest)
                }
            },
        onBack = onBack,
        actions = {
            if (bookmarkCollection) {
                IconButton(onClick = { viewModel.refresh(true) }, enabled = !refreshing) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                }
                IconButton(onClick = { viewModel.markAllRead(kind) }) {
                    Icon(Icons.Outlined.DoneAll, contentDescription = "Mark all read")
                }
            }
            IconButton(onClick = viewModel::toggleOrder) {
                Icon(
                    Icons.AutoMirrored.Outlined.Sort,
                    contentDescription = if (newestFirst) "Newest first" else "Oldest first",
                )
            }
            if (entries.isNotEmpty()) {
                IconButton(onClick = { viewModel.clear(kind) }) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Clear")
                }
            }
            if (onSettings != null) {
                IconButton(onClick = onSettings) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                }
            }
        },
    ) { innerPadding ->
        if (entries.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No threads in $title yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(entries, key = { it.row.id }, contentType = { "collection_entry" }) { item ->
                    ElevatedCard(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onOpenThread(
                                        item.key.provider.value,
                                        item.key.board.value,
                                        item.key.thread.value,
                                        item.row.title,
                                    )
                                },
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "${item.row.source} · ${item.row.time}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = item.row.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (item.row.unread > 0) {
                                Badge { Text(item.row.unread.toString()) }
                            }
                            IconButton(onClick = { viewModel.remove(kind, item.key) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun ThreadKey.collectionSource(): String {
    val site =
        when (provider.value) {
            "fourchan" -> "4chan"
            "bbwchan" -> "BBWChan"
            else -> provider.value
        }
    return "$site · /${board.value}/"
}

internal fun ThreadKey.toCollectionRow(
    title: String,
    time: String = "",
    unread: Int = 0,
    availability: ThreadCollectionStatus = ThreadCollectionStatus.UNKNOWN,
): ThreadCollectionRow =
    ThreadCollectionRow(
        id = toString(),
        title = title,
        source = collectionSource(),
        time = time,
        threadNumber = thread.value.toString(),
        unread = unread,
        availability = availability,
    )
