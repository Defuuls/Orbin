package com.orbin.uisync.components

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Presentation-only feed chrome for the Android reader. Hosts map their saved settings
 * into this so this module stays decoupled from the settings model.
 */
@Immutable
data class SyncFeedChrome(
    val imageAboveTitle: Boolean = false,
    val fullWidth: Boolean = false,
    val singleLineTitles: Boolean = false,
    val thumbnailAlignRight: Boolean = false,
    val typeIndicators: Boolean = false,
    val showSaveButton: Boolean = true,
    val showHideButton: Boolean = true,
    val showShareButton: Boolean = true,
    val hideAllButtons: Boolean = false,
    val thickDivider: Boolean = false,
    val textPreviewBorder: Boolean = false,
    val showAuthor: Boolean = true,
    val showScrollbar: Boolean = false,
    val showNewReplyCount: Boolean = true,
    val showPageDividers: Boolean = false,
    val dimViewedImages: Boolean = false,
    val longPressSelectsText: Boolean = true,
    val animateHidePosts: Boolean = true,
    val animateImageTransitions: Boolean = true,
    val columns: Int = 1,
    val snapToCards: Boolean = true,
    val flingSkipsCards: Boolean = true,
    val reduceMotion: Boolean = false,
) {
    val showActionRow: Boolean
        get() = !hideAllButtons && (showSaveButton || showHideButton || showShareButton)

    companion object {
        val Default = SyncFeedChrome()
    }
}

internal val LocalSyncFeedChrome = staticCompositionLocalOf { SyncFeedChrome.Default }
