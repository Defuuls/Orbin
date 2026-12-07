package com.orbin.uinext.screens

import androidx.compose.runtime.Composable
import com.orbin.uinext.resources.Res
import com.orbin.uinext.resources.reader_settings_about
import com.orbin.uinext.resources.reader_settings_downloads
import com.orbin.uinext.resources.reader_settings_enabled_sites
import com.orbin.uinext.resources.reader_settings_favorite_boards
import com.orbin.uinext.resources.reader_settings_followed_summary
import com.orbin.uinext.resources.reader_settings_help
import com.orbin.uinext.resources.reader_settings_help_summary
import com.orbin.uinext.resources.reader_settings_hidden
import com.orbin.uinext.resources.reader_settings_history
import com.orbin.uinext.resources.reader_settings_history_summary
import com.orbin.uinext.resources.reader_settings_other
import com.orbin.uinext.resources.reader_settings_other_summary
import com.orbin.uinext.resources.reader_settings_section_backup
import com.orbin.uinext.resources.reader_settings_section_boards
import com.orbin.uinext.resources.reader_settings_section_feed_layout
import com.orbin.uinext.resources.reader_settings_section_gestures
import com.orbin.uinext.resources.reader_settings_section_media
import com.orbin.uinext.resources.reader_settings_section_navigation
import com.orbin.uinext.resources.reader_settings_section_privacy
import com.orbin.uinext.resources.reader_settings_section_storage
import com.orbin.uinext.resources.reader_settings_section_theme
import com.orbin.uinext.resources.reader_settings_section_threads
import com.orbin.uinext.resources.reader_settings_sites_summary
import com.orbin.uinext.resources.reader_settings_storage_summary
import com.orbin.uinext.resources.reader_settings_view_history
import com.orbin.uinext.resources.reader_settings_your_sites
import com.orbin.uinext.resources.reader_settings_your_sites_summary
import org.jetbrains.compose.resources.stringResource

internal val SETTINGS_SECTION_ORDER =
    listOf(
        "theme",
        "navigation",
        "boards",
        "feedLayout",
        "threads",
        "gestures",
        "media",
        "hidden",
        "privacy",
        "history",
        "storage",
        "backup",
        "about",
        "other",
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
        -> "theme"
        "syncNavigationStyle", "syncFabAction", "expandedToolbar", "hideBarsOnScroll",
        "toolbarQuickReturn", "transparentStatusBar", "showBottomNavLabels",
        "backOpensDrawer", "confirmExit", "showSavedMediaTab",
        -> "navigation"
        "catalogMode", "defaultCatalogSort", "feedColumns",
        "showStickyThreads", "showPostAuthor", "showFeedScrollbar",
        "showNewReplyCount", "showPageDividers", "longPressSelectsText",
        -> "boards"
        "syncViewMode", "layout_columnsPortrait", "layout_columnsLandscape", "unfoldedFeedColumns",
        "tabletFeedColumns", "layout_imageAboveTitle", "layout_fullWidth",
        "layout_singleLineTitles", "layout_thumbnailAlignRight", "layout_typeIndicators",
        "layout_showSaveButton", "layout_showHideButton", "layout_showShareButton",
        "layout_hideAllButtons", "layout_thickDivider", "layout_textPreviewBorder",
        -> "feedLayout"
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
        "preloadThumbnails", "preloadImages", "preloadClips", "dataSavingMode",
        -> "media"
        "hiddenThreadPatterns", "postFilterRules",
        "showImagePosts", "showGifPosts", "showAlbumPosts", "showVideoPosts", "showTextPosts",
        -> "hidden"
        "biometric", "screenPrivacy", "hideNsfwInRecents", "incognitoKeyboard",
        "incognitoCustomTabs", "dohProvider", "strictDns",
        "privateSavedFiles", "askBeforePhotos",
        -> "privacy"
        "saveSearchHistory", "saveBrowsingHistory", "historySessionOnly",
        "markReadOnScroll", "dimViewedImages",
        -> "history"
        "downloadOrganization", "clearActivity", "clearImageCache",
        "videoCacheLimit", "clearVideoCache", "clearMediaCache",
        -> "storage"
        "exportBackup", "importBackup", "cloudSyncEnable", "cloudSyncNow", "cloudSyncDelete", "cloudSyncStatus",
        "cloudSyncAvailability",
        -> "backup"
        "checkUpdates", "updateOnLaunch", "version", "privacy", "contact" -> "about"
        else -> "other"
    }

internal fun settingsSectionDestinations(id: String): List<String> =
    when (id) {
        "boards" -> listOf("boards", "sites", "favorites")
        "history" -> listOf("history")
        "storage" -> listOf("downloads")
        "about" -> listOf("help")
        else -> emptyList()
    }

@Composable
internal fun settingsSectionLabels(): Map<String, String> =
    mapOf(
        "theme" to stringResource(Res.string.reader_settings_section_theme),
        "navigation" to stringResource(Res.string.reader_settings_section_navigation),
        "boards" to stringResource(Res.string.reader_settings_section_boards),
        "feedLayout" to stringResource(Res.string.reader_settings_section_feed_layout),
        "threads" to stringResource(Res.string.reader_settings_section_threads),
        "gestures" to stringResource(Res.string.reader_settings_section_gestures),
        "media" to stringResource(Res.string.reader_settings_section_media),
        "hidden" to stringResource(Res.string.reader_settings_hidden),
        "privacy" to stringResource(Res.string.reader_settings_section_privacy),
        "history" to stringResource(Res.string.reader_settings_history),
        "storage" to stringResource(Res.string.reader_settings_section_storage),
        "backup" to stringResource(Res.string.reader_settings_section_backup),
        "about" to stringResource(Res.string.reader_settings_about),
        "other" to stringResource(Res.string.reader_settings_other),
    )

@Composable
internal fun settingsDestinationLabel(id: String): String =
    stringResource(
        when (id) {
            "boards" -> Res.string.reader_settings_enabled_sites
            "favorites" -> Res.string.reader_settings_favorite_boards
            "sites" -> Res.string.reader_settings_your_sites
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
            "sites" -> Res.string.reader_settings_your_sites_summary
            "history" -> Res.string.reader_settings_history_summary
            "downloads" -> Res.string.reader_settings_storage_summary
            "help" -> Res.string.reader_settings_help_summary
            else -> Res.string.reader_settings_other_summary
        },
    )
