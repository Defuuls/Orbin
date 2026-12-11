package com.orbin.presentation.media

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * File keys a reader has uncovered in this process.
 * [com.orbin.domain.media.ThreadFile.key] is the key. The thread and the media viewer share
 * [RevealedMedia.shared], so a spoiler uncovered in either place stays uncovered in the other.
 * A fresh [RevealedMediaSession] stays private to whoever constructed it.
 */
class RevealedMediaSession {
    private val keysFlow = MutableStateFlow<Set<String>>(emptySet())

    val keys: StateFlow<Set<String>> = keysFlow.asStateFlow()

    fun reveal(key: String) {
        if (key.isEmpty()) return
        keysFlow.update { current -> if (key in current) current else current + key }
    }

    fun adopt(incoming: Set<String>) {
        if (incoming.isEmpty()) return
        keysFlow.update { current ->
            val extra = incoming - current
            if (extra.isEmpty()) current else current + extra
        }
    }
}

object RevealedMedia {
    val shared: RevealedMediaSession = RevealedMediaSession()
}
