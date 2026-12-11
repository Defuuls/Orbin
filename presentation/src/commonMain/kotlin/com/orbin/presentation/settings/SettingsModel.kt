package com.orbin.presentation.settings

import com.orbin.core.model.AppSettings
import com.orbin.core.model.PlaybackScope
import com.orbin.domain.repository.SettingsRepository

/** Where a row is offered. [ALL] is both apps. Updates stay [ANDROID]. */
enum class SettingPlatform {
    ALL,
    ANDROID,
    IOS,
}

fun SettingPlatform.visibleOn(device: SettingPlatform): Boolean = this == SettingPlatform.ALL || this == device

enum class SettingsSection {
    APPEARANCE,
    READING,
    PLAYBACK,
    PRIVACY,
    HISTORY,
    SITES,
    DATA,
    BACKUP,
    UPDATES,
    ABOUT,
}

/** A compose-resource key. The screen resolves it; this module does not hold the sentence. */
enum class SettingsCopy {
    TITLE,
    BACK,
    SEARCH,
    APPEARANCE,
    READING,
    PLAYBACK,
    PRIVACY,
    HISTORY,
    SITES,
    DATA,
    BACKUP,
    UPDATES,
    ABOUT,
    THEME,
    AMOLED,
    AMOLED_SUMMARY,
    CATALOG,
    SHARP_PREVIEWS,
    FEED_LAYOUT,
    NAVIGATION_STYLE,
    FAB_ACTION,
    HIDE_BARS,
    BACK_OPENS_DRAWER,
    PEEK_MEDIA,
    DIM_SCREEN,
    CARD_AUTOPLAY,
    TINTED_BACKGROUND,
    NIGHT_TIMER,
    NIGHT_START,
    NIGHT_END,
    TITLE_FONT,
    BODY_FONT,
    REPLY_FONT,
    SAVE_THEME,
    SHARE_THEME,
    IMPORT_THEME,
    THEME_CODE,
    THEME_CODE_HINT,
    THEME_NAME,
    POST_SWIPES,
    POST_SWIPE_1,
    POST_SWIPE_2,
    POST_SWIPE_3,
    POST_SWIPE_VIBRATE,
    SWIPE_TO_HIDE,
    REPLY_SWIPES,
    REPLY_SWIPE_1,
    REPLY_SWIPE_2,
    REPLY_SWIPE_3,
    REPLY_SWIPE_VIBRATE,
    EXPANDED_TOOLBAR,
    TOOLBAR_QUICK_RETURN,
    TRANSPARENT_STATUS,
    BOTTOM_LABELS,
    FONT_SIZE,
    CONFIRM_EXIT,
    SWIPE_TO_RETURN,
    SWIPE_TO_RETURN_DIM,
    SWIPE_SENSITIVITY,
    DATA_SAVING,
    DOWNLOAD_ORGANIZATION,
    IMAGE_ABOVE_TITLE,
    FULL_WIDTH,
    SINGLE_LINE_TITLES,
    THUMB_ALIGN_END,
    TYPE_INDICATORS,
    SHOW_SAVE,
    SHOW_HIDE,
    SHOW_SHARE,
    HIDE_BUTTONS,
    THICK_DIVIDER,
    TEXT_PREVIEW_BORDER,
    COLUMNS_PORTRAIT,
    COLUMNS_LANDSCAPE,
    UNFOLDED_COLUMNS,
    TABLET_COLUMNS,
    CATALOG_SORT,
    SHOW_AUTHOR,
    FEED_SCROLLBAR,
    NEW_REPLY_COUNT,
    PAGE_DIVIDERS,
    LONG_PRESS_TEXT,
    SHOW_IMAGES,
    SHOW_GIFS,
    SHOW_ALBUMS,
    SHOW_VIDEOS,
    SHOW_TEXT,
    HIDE_NSFW,
    DIM_VIEWED,
    INCOGNITO_TABS,
    ANIMATE_TRANSITIONS,
    ANIMATE_HIDE,
    ANIMATE_COLLAPSE,
    THREAD_LAYOUT,
    AUTO_SCROLL,
    STICKY_THREADS,
    OPEN_COMMENTS,
    NEWEST_FIRST,
    HIGHLIGHT_NEW,
    NEW_BACKGROUND,
    MARK_OP,
    COLORFUL_INDENTS,
    QUOTE_PREVIEWS,
    VOLUME_KEYS,
    JUMP_BUTTON,
    DELETED_ARCHIVE,
    LIVE_REFRESH,
    HIDDEN_PATTERNS,
    FILTER_RULES,
    MUTE_NSFW,
    INLINE_LINKS,
    EXPANDED_LINKS,
    CURRENT_SITE,
    PLAYBACK_SCOPE,
    AUTOPLAY,
    START_MUTED,
    LOOP,
    PRELOAD_CLIP,
    FULLSCREEN_ADVANCE,
    OWN_PLAYBACK,
    RESET_PLAYBACK,
    PRELOAD_THUMBNAILS,
    PRELOAD_IMAGES,
    PRELOAD_CLIPS,
    VIDEO_CACHE_LIMIT,
    APP_LOCK,
    PRIVACY_SCREEN,
    DNS_PROVIDER,
    STRICT_DNS,
    DNS_HINT,
    DNS_FALLBACK,
    DNS_STRICT,
    LINK_DNS,
    PRIVATE_FILES,
    ASK_PHOTOS,
    INCOGNITO_KEYBOARD,
    SHOW_SAVED_TAB,
    SAVE_HISTORY,
    SAVE_SEARCH_HISTORY,
    SESSION_HISTORY,
    MARK_READ,
    MARK_READ_NEEDS_HISTORY,
    YOUR_SITES,
    SITE_ADDRESS,
    ADD_SITE,
    REMOVE_SITE,
    ADD_AGAIN,
    UNREADABLE,
    PICK_ENGINE,
    CANCEL,
    SITE_ADDED,
    SITE_BUILT_IN,
    SITE_ALREADY,
    SITE_SAVE_FAILED,
    SITE_EMPTY,
    SITE_NOT_HTTPS,
    SITE_CREDENTIALS,
    SITE_PORT,
    SITE_IP,
    SITE_LOCAL,
    SITE_ONION,
    SITE_INVALID,
    SITE_BLOCKED,
    SITE_REDIRECTED,
    SITE_NOT_BOARD,
    SITE_UNREACHABLE,
    SITE_UNKNOWN,
    ENGINE_VICHAN,
    ENGINE_LYNXCHAN,
    ENGINE_TINYIB,
    ENGINE_FOURCHAN,
    ENGINE_WAKABA,
    ENGINE_OTHER,
    DEEP_SCAN,
    CLEAR_ACTIVITY,
    CLEAR_DOWNLOADS,
    CLEAR_MEDIA,
    CLEAR_IMAGES,
    CLEAR_VIDEO,
    EXPORT,
    IMPORT,
    CLOUD_ENABLE,
    CLOUD_NOW,
    CLOUD_DELETE,
    BACKUP_EXPORTED,
    BACKUP_FAILED,
    BACKUP_IMPORTED,
    BACKUP_INVALID,
    UPDATE_ON_LAUNCH,
    CHECK_UPDATES,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    UPDATE_CHECKING,
    UPDATE_FAILED,
    VERSION,
    RELEASE_NOTES,
    RELEASE_BODY,
    LAUNCH_BOARD,
    HELP,
    GITHUB,
    SWIPE_ANYWHERE,
    COMPACT_ROWS,
    LARGE_CARDS,
    COMMENT_THEME,
    TEXT_SIZE,
    SHORT_SWIPE_RIGHT,
    LONG_SWIPE_RIGHT,
    SHORT_SWIPE_LEFT,
    LONG_SWIPE_LEFT,
    CLEARED,
    CLEAR_FAILED,
    CLEAR_INCOMPLETE,
    CLEAR_NAME_HISTORY,
    CLEAR_NAME_MEMORY,
    CLEAR_NAME_SEARCH,
    CLEAR_NAME_WEB,
    CLEAR_NAME_IMAGES,
    CLEAR_NAME_VIDEOS,
    CLEAR_NAME_DEVICE,
    THEME_SAVED,
    THEME_IMPORTED,
    THEME_INVALID,
    CONFIRM_AGAIN,
    LAYOUT_HINT,
}

/** How a row's trailing value is drawn. Machine values are sizes, times, versions and counts. */
enum class TrailingKind {
    MACHINE,
    WORD,
}

sealed interface SettingValue {
    data class Switch(
        val on: Boolean,
    ) : SettingValue

    data class Choice(
        val selected: Int,
        val options: List<String>,
        val appDefaultIndex: Int = -1,
        val trailing: TrailingKind = TrailingKind.WORD,
    ) : SettingValue

    data class Text(
        val text: String,
    ) : SettingValue

    data class Action(
        val detail: String,
        val trailing: TrailingKind = TrailingKind.WORD,
    ) : SettingValue

    data class Info(
        val detail: String,
        val trailing: TrailingKind = TrailingKind.WORD,
    ) : SettingValue

    /** [LinkDestination.IN_APP] draws a chevron. [LinkDestination.EXTERNAL] draws the open-link mark. */
    data class Link(
        val destination: LinkDestination,
    ) : SettingValue
}

/** Where a link row goes. The row's mark follows this, not the platform. */
enum class LinkDestination {
    IN_APP,
    EXTERNAL,
}

data class SettingRow(
    val id: String,
    val section: SettingsSection,
    val label: SettingsCopy,
    val hint: SettingsCopy? = null,
    val hintArg: String? = null,
    val enabled: Boolean = true,
    val value: SettingValue,
)

data class PlaybackScopeOption(
    val scope: PlaybackScope,
    val label: String,
)

data class ProviderOption(
    val id: String,
    val label: String,
)

/**
 * Everything the schema reads. [settings] is the stored snapshot. The rest is live status
 * the rows quote (cache size, DNS fallback, the playback scope on screen).
 */
data class SettingsSnapshot(
    val settings: AppSettings,
    val device: SettingPlatform,
    val dnsFallback: Boolean = false,
    val checkUpdatesOnLaunch: Boolean = true,
    val imageCacheLabel: String = "",
    val videoCacheLabel: String = "",
    val updateDetail: SettingsCopy = SettingsCopy.UP_TO_DATE,
    val updateName: String = "",
    val deviceSync: DeviceSyncState = DeviceSyncState(),
    val versionName: String = "",
    val playbackScope: PlaybackScope = PlaybackScope(),
    val playbackScopes: List<PlaybackScopeOption> = listOf(PlaybackScopeOption(PlaybackScope(), "App defaults")),
    val providers: List<ProviderOption> = emptyList(),
    val layoutName: String = "",
)

data class DeviceSyncState(
    val enabled: Boolean = false,
    val available: Boolean = false,
    val detail: String = "",
)

data class ToggleSpec(
    val id: String,
    val section: SettingsSection,
    val label: SettingsCopy,
    val field: String,
    val platform: SettingPlatform = SettingPlatform.ALL,
    val hint: (SettingsSnapshot) -> SettingsCopy? = { null },
    val hintArg: (SettingsSnapshot) -> String? = { null },
    val enabled: (SettingsSnapshot) -> Boolean = { true },
    val read: (SettingsSnapshot) -> Boolean,
    val write: suspend (SettingsRepository, SettingsSnapshot, Boolean) -> Unit,
)

data class ChoiceSpec(
    val id: String,
    val section: SettingsSection,
    val label: SettingsCopy,
    val field: String,
    val platform: SettingPlatform = SettingPlatform.ALL,
    val enabled: (SettingsSnapshot) -> Boolean = { true },
    val options: (SettingsSnapshot) -> List<String>,
    val selected: (SettingsSnapshot) -> Int,
    val trailing: TrailingKind = TrailingKind.WORD,
    val write: suspend (SettingsRepository, SettingsSnapshot, Int) -> Unit,
)

data class TextSpec(
    val id: String,
    val section: SettingsSection,
    val label: SettingsCopy,
    val field: String,
    val platform: SettingPlatform = SettingPlatform.ALL,
    val read: (SettingsSnapshot) -> String,
    val write: suspend (SettingsRepository, SettingsSnapshot, String) -> Unit,
)

data class LinkSpec(
    val id: String,
    val section: SettingsSection,
    val label: SettingsCopy,
    val platform: SettingPlatform = SettingPlatform.ALL,
    val destination: LinkDestination,
    /** Https address for [LinkDestination.EXTERNAL]. In-app rows leave this empty. */
    val url: String? = null,
    /** External rows with this set open in the in-app browser on that platform. */
    val inAppBrowser: SettingPlatform? = null,
)

data class ActionSpec(
    val id: String,
    val section: SettingsSection,
    val label: SettingsCopy,
    val platform: SettingPlatform = SettingPlatform.ALL,
    val field: String? = null,
    val detail: (SettingsSnapshot) -> String = { "" },
    val trailing: TrailingKind = TrailingKind.WORD,
)

/**
 * Fields the redesigned settings screen does not edit. The stored values stay, with no migration,
 * so the old screen is unchanged while the flag is off.
 * [onboardingCompleted] and [firstRunChoicesSeen] belong to first run.
 * [syncDynamicColor], [accentTheme], and the custom colour stay stored. The redesigned theme
 * ignores all three and paints Violet.
 */
val SETTINGS_EXCLUDED_FIELDS =
    setOf(
        "onboardingCompleted",
        "firstRunChoicesSeen",
        "syncDynamicColor",
        "accentTheme",
        "customColorArgb",
        "feedLayoutBySurface",
    )
