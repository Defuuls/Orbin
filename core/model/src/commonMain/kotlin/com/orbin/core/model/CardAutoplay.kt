package com.orbin.core.model

import kotlinx.serialization.Serializable

/**
 * Whether a card in the Android feed plays its video or GIF, muted, while it is the card in view.
 *
 * [WIFI_ONLY] needs an unmetered connection, and Android Data Saver makes it behave like
 * [NEVER]. Playback always goes through the app's own media pipeline.
 */
@Serializable
enum class CardAutoplayMode(
    val label: String,
) {
    ALWAYS("Always"),
    WIFI_ONLY("Wi-Fi only"),
    NEVER("Never"),
}

/** Whether [this] lets a card play on the current connection. Pass true for [isMetered] when unsure. */
fun CardAutoplayMode.allowsOnNetwork(
    isMetered: Boolean,
    isDataSaver: Boolean,
): Boolean =
    when (this) {
        CardAutoplayMode.ALWAYS -> true
        CardAutoplayMode.NEVER -> false
        CardAutoplayMode.WIFI_ONLY -> !isMetered && !isDataSaver
    }
