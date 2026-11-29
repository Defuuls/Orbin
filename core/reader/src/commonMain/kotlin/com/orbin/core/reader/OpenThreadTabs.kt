package com.orbin.core.reader

import com.orbin.core.model.ThreadKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Session-scoped open thread tabs shared across reader destinations. */
data class OpenThreadTab(
    val key: ThreadKey,
    val title: String,
    val unreadCount: Int = 0,
) {
    val tabId: String
        get() = "${key.provider.value}:${key.board.value}:${key.thread.value}"
}

class OpenThreadTabs {
    private val _tabs = MutableStateFlow<List<OpenThreadTab>>(emptyList())
    val tabs: StateFlow<List<OpenThreadTab>> = _tabs.asStateFlow()

    private val _activeKey = MutableStateFlow<ThreadKey?>(null)
    val activeKey: StateFlow<ThreadKey?> = _activeKey.asStateFlow()

    fun open(
        key: ThreadKey,
        title: String,
        unreadCount: Int = 0,
    ) {
        _tabs.update { current ->
            val resolvedTitle = title.ifBlank { "/${key.board.value}/ #${key.thread.value}" }
            val existing = current.indexOfFirst { it.key == key }
            if (existing >= 0) {
                current.mapIndexed { index, tab ->
                    if (index == existing) tab.copy(title = resolvedTitle, unreadCount = unreadCount) else tab
                }
            } else {
                current + OpenThreadTab(key = key, title = resolvedTitle, unreadCount = unreadCount)
            }
        }
        _activeKey.value = key
    }

    fun select(key: ThreadKey) {
        if (_tabs.value.any { it.key == key }) {
            _activeKey.value = key
        }
    }

    fun close(key: ThreadKey): ThreadKey? {
        val current = _tabs.value
        val index = current.indexOfFirst { it.key == key }
        if (index < 0) return _activeKey.value
        val updated = current.filterNot { it.key == key }
        _tabs.value = updated
        val nextActive =
            if (_activeKey.value == key) {
                updated.getOrNull(index.coerceAtMost(updated.lastIndex))?.key
            } else {
                _activeKey.value
            }
        _activeKey.value = nextActive
        return nextActive
    }
}
