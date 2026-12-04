package com.orbin.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.orbin.core.model.BackupBoardOverride
import com.orbin.core.model.BoardId
import com.orbin.core.model.BoardOverrideSettings
import com.orbin.core.model.FeedThreadLimit
import com.orbin.core.model.ProviderId
import com.orbin.domain.repository.BoardPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Favourite and followed boards, per-board feed thread limits, and per-board overrides, kept in
 * a Preferences [DataStore]. Shared with iOS: Android's settings repository delegates here over its
 * encrypted settings store, iOS passes a DataStore of its own. The key names are the ones Android
 * has always written, so moving this code moved no stored data.
 */
class BoardPreferencesStore(
    private val dataStore: DataStore<Preferences>,
) : BoardPreferencesRepository {
    override fun observeFavoriteBoards(provider: ProviderId): Flow<Set<BoardId>> =
        dataStore.data.map { preferences -> preferences.boards(favoriteBoards(provider)) }

    override fun observeSubscribedBoards(provider: ProviderId): Flow<Set<BoardId>> =
        dataStore.data.map { preferences -> preferences.boards(subscribedBoards(provider)) }

    override suspend fun setFavoriteBoard(
        provider: ProviderId,
        board: BoardId,
        favorite: Boolean,
    ) = setBoardFlag(favoriteBoards(provider), board, favorite)

    override suspend fun setSubscribedBoard(
        provider: ProviderId,
        board: BoardId,
        subscribed: Boolean,
    ) = setBoardFlag(subscribedBoards(provider), board, subscribed)

    override suspend fun replaceFavoriteBoards(
        provider: ProviderId,
        boards: Set<BoardId>,
    ) {
        dataStore.edit { preferences ->
            preferences[favoriteBoards(provider)] = boards.map { it.value }.toSet()
        }
    }

    override suspend fun replaceSubscribedBoards(
        provider: ProviderId,
        boards: Set<BoardId>,
    ) {
        dataStore.edit { preferences ->
            preferences[subscribedBoards(provider)] = boards.map { it.value }.toSet()
        }
    }

    override fun observeFeedThreadLimit(
        provider: ProviderId,
        board: BoardId,
    ): Flow<FeedThreadLimit?> = dataStore.data.map { preferences -> preferences.limit(provider, board) }

    override fun observeFeedThreadLimits(
        provider: ProviderId,
        boards: Set<BoardId>,
    ): Flow<Map<BoardId, FeedThreadLimit>> =
        dataStore.data.map { preferences ->
            boards.mapNotNull { board -> preferences.limit(provider, board)?.let { board to it } }.toMap()
        }

    override suspend fun setFeedThreadLimit(
        provider: ProviderId,
        board: BoardId,
        limit: FeedThreadLimit?,
    ) {
        dataStore.edit { preferences ->
            val key = boardFeedThreadLimit(provider, board)
            if (limit != null) preferences[key] = limit.name else preferences.remove(key)
        }
    }

    override fun observeBoardOverride(
        provider: ProviderId,
        board: BoardId,
    ): Flow<BoardOverrideSettings?> =
        dataStore.data.map { preferences ->
            preferences.boardOverride(provider, board)
        }

    override fun observeAllBoardOverrides(): Flow<Map<Pair<ProviderId, BoardId>, BoardOverrideSettings>> =
        dataStore.data.map { preferences ->
            buildMap {
                for ((key, value) in preferences.asMap()) {
                    if (!key.name.startsWith(BOARD_OVERRIDE_PREFIX)) continue
                    val raw = value as? String ?: continue
                    val decoded = runCatching { overrideJson.decodeFromString<BackupBoardOverride>(raw) }.getOrNull()
                    if (decoded != null) {
                        put(ProviderId(decoded.providerId) to BoardId(decoded.boardId), decoded.settings)
                    }
                }
            }
        }

    override suspend fun setBoardOverride(
        provider: ProviderId,
        board: BoardId,
        settings: BoardOverrideSettings?,
    ) {
        dataStore.edit { preferences ->
            val key = boardOverrideKey(provider, board)
            if (settings == null) {
                preferences.remove(key)
            } else {
                preferences[key] =
                    overrideJson.encodeToString(
                        BackupBoardOverride(provider.value, board.value, settings),
                    )
            }
        }
    }

    private suspend fun setBoardFlag(
        key: Preferences.Key<Set<String>>,
        board: BoardId,
        enabled: Boolean,
    ) {
        dataStore.edit { preferences ->
            val current = preferences[key].orEmpty()
            preferences[key] = if (enabled) current + board.value else current - board.value
        }
    }

    private fun Preferences.boards(key: Preferences.Key<Set<String>>): Set<BoardId> =
        this[key].orEmpty().map(::BoardId).toSet()

    // A stored name that no longer matches an enum value reads as "no override" rather than failing.
    private fun Preferences.limit(
        provider: ProviderId,
        board: BoardId,
    ): FeedThreadLimit? =
        this[boardFeedThreadLimit(provider, board)]?.let { stored ->
            FeedThreadLimit.entries.firstOrNull { it.name == stored }
        }

    private fun Preferences.boardOverride(
        provider: ProviderId,
        board: BoardId,
    ): BoardOverrideSettings? =
        this[boardOverrideKey(provider, board)]?.let { raw ->
            runCatching { overrideJson.decodeFromString<BackupBoardOverride>(raw).settings }
                .getOrElse {
                    runCatching { overrideJson.decodeFromString<BoardOverrideSettings>(raw) }.getOrNull()
                }
        }

    private companion object {
        const val BOARD_OVERRIDE_PREFIX = "board_override_"
        val overrideJson = Json { ignoreUnknownKeys = true }

        fun favoriteBoards(provider: ProviderId): Preferences.Key<Set<String>> =
            stringSetPreferencesKey("favorite_boards_${provider.value}")

        fun subscribedBoards(provider: ProviderId): Preferences.Key<Set<String>> =
            stringSetPreferencesKey("subscribed_boards_${provider.value}")

        fun boardFeedThreadLimit(
            provider: ProviderId,
            board: BoardId,
        ): Preferences.Key<String> = stringPreferencesKey("feed_thread_limit_${provider.value}_${board.value}")

        fun boardOverrideKey(
            provider: ProviderId,
            board: BoardId,
        ): Preferences.Key<String> = stringPreferencesKey("$BOARD_OVERRIDE_PREFIX${provider.value}_${board.value}")
    }
}
