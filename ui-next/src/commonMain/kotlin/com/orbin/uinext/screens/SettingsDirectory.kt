package com.orbin.uinext.screens

import androidx.compose.runtime.Composable
import com.orbin.uinext.resources.Res
import com.orbin.uinext.resources.reader_settings_downloads
import com.orbin.uinext.resources.reader_settings_enabled_sites
import com.orbin.uinext.resources.reader_settings_favorite_boards
import com.orbin.uinext.resources.reader_settings_followed_summary
import com.orbin.uinext.resources.reader_settings_help
import com.orbin.uinext.resources.reader_settings_help_summary
import com.orbin.uinext.resources.reader_settings_history_summary
import com.orbin.uinext.resources.reader_settings_other
import com.orbin.uinext.resources.reader_settings_other_summary
import com.orbin.uinext.resources.reader_settings_sites_summary
import com.orbin.uinext.resources.reader_settings_storage_summary
import com.orbin.uinext.resources.reader_settings_view_history
import org.jetbrains.compose.resources.stringResource

internal val SETTINGS_SECTION_ORDER =
    listOf(
        "appearance",
        "feed",
        "threads",
        "gestures",
        "media",
        "data",
        "filters",
        "navigation",
        "watched",
        "privacy",
        "backup",
        "advanced",
    )

/** Presentation alone groups controls; their platform IDs, values and callbacks stay intact. */
internal fun settingsSections(groups: List<Pair<String, List<SettingItem>>>): Map<String, List<SettingItem>> {
    val sections = groups.flatMap { it.second }.groupBy { settingsSectionId(it.id) }
    return SETTINGS_SECTION_ORDER.mapNotNull { id -> sections[id]?.let { id to it } }.toMap()
}

/** Unknown platform controls remain visible rather than disappearing during a redesign. */
internal fun settingsSectionId(id: String): String =
    when (id) {
        "themeMode", "accentTheme", "syncDynamicColor", "amoled", "customColor",
        "tintedMediaBackground", "nightTimer", "nightStart", "nightEnd",
        "readerFontSize", "titleFont", "bodyFont", "replyFont",
        "saveTheme", "applySavedTheme", "removeSavedTheme", "shareTheme", "importTheme",
        "animateImageTransitions", "animateHidePosts",
        -> "appearance"
        "catalogMode", "defaultCatalogSort", "feedColumns",
        "showStickyThreads", "showPostAuthor", "showFeedScrollbar",
        "showNewReplyCount", "showPageDividers", "longPressSelectsText",
        "syncViewMode", "layout_columnsPortrait", "layout_columnsLandscape", "unfoldedFeedColumns",
        "tabletFeedColumns", "layout_imageAboveTitle", "layout_fullWidth",
        "layout_singleLineTitles", "layout_thumbnailAlignRight", "layout_typeIndicators",
        "layout_showSaveButton", "layout_showHideButton", "layout_showShareButton",
        "layout_hideAllButtons", "layout_thickDivider", "layout_textPreviewBorder",
        -> "feed"
        "openThreadComments", "threadLayout", "autoScrollToLastSeen",
        "highlightNewReplies", "newReplyBackground", "markOpReplies",
        "colorfulIndents", "quotePreviews", "volumeKeyNavigation", "liveRefresh",
        -> "threads"
        "swipeToReturn", "swipeToReturnDim", "swipeToReturnSensitivity",
        "postSwipeEnabled", "postSwipeAction1", "postSwipeAction2", "postSwipeAction3",
        "postSwipeVibrate", "swipeToHidePosts",
        "replySwipeEnabled", "replySwipeAction1", "replySwipeAction2", "replySwipeAction3",
        "replySwipeVibrate",
        -> "gestures"
        "playbackScope", "autoplay", "startMuted", "loopVideos",
        "preloadNextClip", "inheritPlayback", "resetPlayback", "fullscreenAutoAdvance",
        "cardAutoplay", "peekMediaOnLongPress", "sharpPreviews",
        -> "media"
        "preloadThumbnails", "preloadImages", "preloadClips", "dataSavingMode",
        "downloadOrganization", "clearActivity", "clearImageCache",
        "videoCacheLimit", "clearVideoCache", "clearMediaCache",
        -> "data"
        "coverViolent", "coverNsfwMedia",
        "hiddenThreadPatterns", "postFilterRules",
        "showImagePosts", "showGifPosts", "showAlbumPosts", "showVideoPosts", "showTextPosts",
        -> "filters"
        "syncNavigationStyle", "syncFabAction", "expandedToolbar", "hideBarsOnScroll",
        "toolbarQuickReturn", "transparentStatusBar", "showBottomNavLabels",
        "backOpensDrawer", "confirmExit", "showSavedMediaTab",
        -> "navigation"
        "saveSearchHistory", "saveBrowsingHistory", "historySessionOnly",
        "markReadOnScroll", "dimViewedImages",
        -> "watched"
        "biometric", "screenPrivacy", "hideNsfwInRecents", "incognitoKeyboard",
        "openLinksInApp", "incognitoCustomTabs", "dohProvider", "strictDns",
        "privateSavedFiles", "askBeforePhotos",
        -> "privacy"
        "exportBackup", "importBackup", "cloudSyncEnable", "cloudSyncNow", "cloudSyncDelete", "cloudSyncStatus",
        "cloudSyncAvailability",
        -> "backup"
        "checkUpdates", "updateOnLaunch", "version", "privacy", "contact" -> "advanced"
        else -> "advanced"
    }

internal fun settingsSectionDestinations(id: String): List<String> =
    when (id) {
        "feed" -> listOf("boards", "favorites")
        "watched" -> listOf("history")
        "data" -> listOf("downloads")
        "advanced" -> listOf("help")
        else -> emptyList()
    }

@Composable
internal fun settingsSectionLabels(): Map<String, String> =
    mapOf(
        "appearance" to "Appearance",
        "feed" to "Feed and cards",
        "threads" to "Threads and replies",
        "gestures" to "Gestures",
        "media" to "Media and playback",
        "data" to "Data and speed",
        "filters" to "Filters and content",
        "navigation" to "Home, Saved and navigation",
        "watched" to "Watched and notifications",
        "privacy" to "Privacy and security",
        "backup" to "Backup and sync",
        "advanced" to "Advanced",
    )

@Composable
internal fun settingsDestinationLabel(id: String): String =
    stringResource(
        when (id) {
            "boards" -> Res.string.reader_settings_enabled_sites
            "favorites" -> Res.string.reader_settings_favorite_boards
            "history" -> Res.string.reader_settings_view_history
            "downloads" -> Res.string.reader_settings_downloads
            "help" -> Res.string.reader_settings_help
            else -> Res.string.reader_settings_other
        },
    )

@Composable
internal fun settingsDirectorySummary(id: String): String =
    stringResource(
        when (id) {
            "boards" -> Res.string.reader_settings_sites_summary
            "favorites" -> Res.string.reader_settings_followed_summary
            "history" -> Res.string.reader_settings_history_summary
            "downloads" -> Res.string.reader_settings_storage_summary
            "help" -> Res.string.reader_settings_help_summary
            else -> Res.string.reader_settings_other_summary
        },
    )
