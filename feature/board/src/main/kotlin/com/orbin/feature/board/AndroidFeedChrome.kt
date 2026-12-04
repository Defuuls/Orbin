package com.orbin.feature.board

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import com.orbin.core.model.AppSettings
import com.orbin.uisync.components.SyncFeedChrome
import com.orbin.uisync.components.SyncFeedItem

@Composable
internal fun AppSettings.currentFeedChrome(): SyncFeedChrome {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val layout = androidReader.layoutFor(syncViewMode)
    return SyncFeedChrome(
        imageAboveTitle = layout.imageAboveTitle,
        fullWidth = layout.fullWidth,
        singleLineTitles = layout.singleLineTitles,
        thumbnailAlignRight = layout.thumbnailAlignRight,
        typeIndicators = layout.typeIndicators,
        showSaveButton = layout.showSaveButton,
        showHideButton = layout.showHideButton,
        showShareButton = layout.showShareButton,
        hideAllButtons = layout.hideAllButtons,
        thickDivider = layout.thickDivider,
        textPreviewBorder = layout.textPreviewBorder,
        showAuthor = androidReader.showPostAuthor,
        showScrollbar = androidReader.showFeedScrollbar,
        showNewReplyCount = androidReader.showNewReplyCount,
        showPageDividers = androidReader.showPageDividers,
        dimViewedImages = androidReader.dimViewedImages,
        longPressSelectsText = androidReader.longPressSelectsText,
        animateHidePosts = androidReader.animateHidePosts,
        animateImageTransitions = androidReader.animateImageTransitions,
        columns = layout.columnsFor(landscape),
        snapToCards = snapToCards,
        flingSkipsCards = flingSkipsCards,
        reduceMotion = reduceMotionOverride == true,
    )
}

internal fun List<SyncFeedItem>.filterAllowed(settings: AppSettings): List<SyncFeedItem> =
    filter { settings.androidReader.allowsPost(it.hasMedia, it.fileCount, it.mediaLabel) }
