package com.orbin.core.model

import kotlinx.serialization.Serializable

/** Theme preference independent of any UI framework type (mapped to the design-system enum in app). */
@Serializable
enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

private const val FEED_LIMIT_SIX = 6
private const val FEED_LIMIT_TWELVE = 12
private const val FEED_LIMIT_EIGHTEEN = 18
private const val THUMBNAIL_SIZE_COMPACT_DP = 80
private const val THUMBNAIL_SIZE_MEDIUM_DP = 96
private const val THUMBNAIL_SIZE_LARGE_DP = 120
private const val THUMBNAIL_SIZE_FILL_DP = 240

@Serializable
enum class FeedThreadLimit(
    val count: Int?,
    val label: String,
) {
    SIX(FEED_LIMIT_SIX, "6"),
    TWELVE(FEED_LIMIT_TWELVE, "12"),
    EIGHTEEN(FEED_LIMIT_EIGHTEEN, "18"),
    ALL(null, "All"),
}

@Serializable
enum class DohProvider(
    val label: String,
) {
    CLOUDFLARE("Cloudflare"),
    OPENDNS("OpenDNS"),
    NEXTDNS("NextDNS"),
    GOOGLE("Google"),
}

/** How a tapped thread is presented. */
@Serializable
enum class ThreadPresentation(
    val label: String,
) {
    /** Pushes as a page: the feed slides away with it, the usual Android forward navigation. */
    PAGE("Page"),

    /** Slides in over the feed, which stays in place underneath and is revealed on the way back. */
    OVERLAY("Slide over"),
}

/**
 * How downloaded media files are organized on disk, layered under the Orbin downloads folder
 * (or the user's chosen SAF folder). Filenames themselves are unaffected — this only controls
 * what subfolders, if any, a download lands in.
 */
@Serializable
enum class DownloadOrganization(
    val label: String,
) {
    FLAT("Flat (single folder)"),
    BY_BOARD("By board"),
    BY_BOARD_THEN_THREAD("By board, then thread"),
    BY_THREAD("By thread"),
}

@Serializable
enum class ThumbnailSize(
    val label: String,
    val sizeDp: Int,
) {
    COMPACT("Compact", THUMBNAIL_SIZE_COMPACT_DP),
    MEDIUM("Medium", THUMBNAIL_SIZE_MEDIUM_DP),
    LARGE("Large", THUMBNAIL_SIZE_LARGE_DP),

    /**
     * As large as the layout allows - a single column of full-width thumbnails in the thread
     * grid view. [sizeDp] is only a sane fallback for layouts (like the subscribed feed) that
     * size thumbnails as a fixed square rather than filling the available width.
     */
    FILL("Fill", THUMBNAIL_SIZE_FILL_DP),
}

/** Device-wide catalog presentation; cards fill the pane width and grids derive their columns from it. */
@Serializable
enum class CatalogMode(
    val label: String,
) {
    LIST("List"),
    GRID("Grid"),
    CARD("Card"),
}

/** Sync for Reddit v22 view modes for Android feeds and board catalogs. */
@Serializable
enum class SyncViewMode(
    val label: String,
) {
    CARDS("Cards"),
    FULL_HEIGHT_CARDS("Full-height cards"),
    SLIDES("Slides"),
    COMPACT("Compact"),
    SMALLER_CARDS("Smaller cards"),
    LIST("List"),
}

/** Sync for Reddit v22 navigation chrome style on Android. */
@Serializable
enum class SyncNavigationStyle(
    val label: String,
) {
    BOTTOM_BAR("Bottom navigation"),
    DRAWER_ONLY("Sliding drawer only"),
}

/** Sync for Reddit v22 primary FAB action on Android. */
@Serializable
enum class SyncFabAction(
    val label: String,
) {
    MORE_ACTIONS("More actions"),
    REFRESH("Refresh"),
    CHANGE_VIEW("Change view"),
    SCROLL_TO_TOP("Scroll to top"),
    WATCH("Watch"),
    SEARCH("Search"),
}

/**
 * A typeface for one part of the Android reader. Every face is open-licence: the default and
 * condensed faces are the Roboto files Orbin already bundles (Apache 2.0), and serif and monospace are
 * the platform's own Noto Serif and Droid Sans Mono (OFL and Apache 2.0). Nothing is downloaded.
 */
@Serializable
enum class ReaderFont(
    val label: String,
) {
    DEFAULT("Default"),
    CONDENSED("Condensed"),
    SERIF("Serif"),
    MONOSPACE("Monospace"),
}

/** Separate fonts for post titles, body text and replies. */
@Serializable
data class ReaderFonts(
    val titles: ReaderFont = ReaderFont.DEFAULT,
    val body: ReaderFont = ReaderFont.DEFAULT,
    val replies: ReaderFont = ReaderFont.DEFAULT,
)

private const val MINUTES_PER_HOUR = 60
private const val MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR
private const val DEFAULT_NIGHT_START_MINUTE = 22 * MINUTES_PER_HOUR
private const val DEFAULT_NIGHT_END_MINUTE = 7 * MINUTES_PER_HOUR

/**
 * Night mode on a timer: while [enabled], the reader is dark from [startMinute] to [endMinute]
 * (minutes after local midnight) and light otherwise, whatever the theme setting says. A window
 * may cross midnight; equal times mean no night at all.
 */
@Serializable
data class NightSchedule(
    val enabled: Boolean = false,
    val startMinute: Int = DEFAULT_NIGHT_START_MINUTE,
    val endMinute: Int = DEFAULT_NIGHT_END_MINUTE,
) {
    /** Whether [minuteOfDay] (0 until 1440) falls inside the night window. */
    fun isNight(minuteOfDay: Int): Boolean {
        val minute = minuteOfDay.mod(MINUTES_PER_DAY)
        val start = startMinute.mod(MINUTES_PER_DAY)
        val end = endMinute.mod(MINUTES_PER_DAY)
        return when {
            start == end -> false
            start < end -> minute in start until end
            else -> minute >= start || minute < end
        }
    }

    companion object {
        /** The times a start or end can be set to: every half hour. */
        val CHOICES: List<Int> = (0 until MINUTES_PER_DAY step MINUTES_PER_HOUR / 2).toList()

        /** 1320 -> "22:00". */
        fun label(minute: Int): String {
            val m = minute.mod(MINUTES_PER_DAY)
            val hours = (m / MINUTES_PER_HOUR).toString().padStart(2, '0')
            val minutes = (m % MINUTES_PER_HOUR).toString().padStart(2, '0')
            return "$hours:$minutes"
        }
    }
}

/** Apollo for Reddit customizable swipe actions mapped to read-only Orbin operations on iOS. */
@Serializable
enum class ApolloSwipeAction(
    val label: String,
) {
    WATCH("Watch"),
    SAVE("Save"),
    HIDE("Hide"),
    COLLAPSE("Collapse"),
    SHARE("Share"),
    OPEN_BOARD("Open board"),
    NONE("None"),
}

/** Apollo for Reddit 4-slot swipe gesture configuration for feed cards and thread posts. */
@Serializable
data class ApolloSwipeConfig(
    val shortRight: ApolloSwipeAction = ApolloSwipeAction.WATCH,
    val longRight: ApolloSwipeAction = ApolloSwipeAction.SAVE,
    val shortLeft: ApolloSwipeAction = ApolloSwipeAction.COLLAPSE,
    val longLeft: ApolloSwipeAction = ApolloSwipeAction.SHARE,
)

/** Strength of the accent color used across surfaces and highlights. */
@Serializable
enum class AccentStrength(
    val label: String,
) {
    STANDARD("Standard"),
    STRONG("Strong"),
}

/** How sticky (pinned) threads are displayed in board catalogs and feeds. */
@Serializable
enum class StickyThreadsMode(
    val label: String,
) {
    SHOW("Show"),
    COLLAPSE("Collapse"),
    HIDE("Hide"),
}

/** How NSFW media is handled in feeds and threads. */
@Serializable
enum class NsfwMode(
    val label: String,
) {
    SHOW("Show"),
    BLUR("Blur"),
    HIDE("Hide"),
}

/**
 * User-configurable application settings, persisted via DataStore. Grouped by the settings screen
 * sections (appearance / media / network) and exposed as one immutable snapshot so the UI observes
 * a single stable object.
 */
@Serializable
data class AppSettings(
    val accentTheme: AccentTheme = AccentTheme.ORBIN,
    val threadLayout: ThreadLayout = ThreadLayout.NESTED,
    val autoScrollToLastSeen: Boolean = true,
    val showStickyThreads: Boolean = true,
    val collectionNewestFirst: Boolean = true,
    val coverNsfwMedia: Boolean = false,
    val historySessionOnly: Boolean = false,
    val privateSavedFiles: Boolean = false,
    val askBeforePhotos: Boolean = false,
    val showSavedMediaTab: Boolean = true,
    val fullscreenAutoAdvance: Boolean = false,
    val hiddenThreadPatterns: List<String> = emptyList(),
    val postFilterRules: List<PostFilterRule> = emptyList(),
    /** Spoiler-covers the media of posts labelled as violent; see [ViolentMediaCover]. On by default. */
    val coverViolentMedia: Boolean = true,
    /**
     * Whether the all-media wall follows its catalog sweep with a slow pass through every thread
     * it found, pulling in the media attached to replies.
     *
     * Off by default, and deliberately so: the sweep itself is one request per board, while this
     * is one request per *thread* — thousands per sweep. It is trickled out at roughly one request
     * a second to stay inside what providers ask for, which means it fills over hours rather than
     * minutes, and it only runs while the wall is open.
     */
    val deepMediaScan: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val amoled: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val screenPrivacyEnabled: Boolean = false,
    /** Open links in Orbin's own browser rather than the system browser. */
    val openLinksInApp: Boolean = true,
    val dohProvider: DohProvider = DohProvider.CLOUDFLARE,
    val strictDohEnabled: Boolean = false,
    val saveSearchHistory: Boolean = false,
    val saveBrowsingHistory: Boolean = true,
    val activeProviderId: String = "",
    val onboardingCompleted: Boolean = false,
    /** Feed columns on an unfolded foldable's inner screen, 1–3. The front screen is always one. */
    val unfoldedFeedColumns: Int = DEFAULT_WIDE_FEED_COLUMNS,
    /** Feed columns on a tablet, 1–4. */
    val tabletFeedColumns: Int = DEFAULT_WIDE_FEED_COLUMNS,
    /** Catalog presentation is shared by every board and saved on this device. */
    val catalogMode: CatalogMode = CatalogMode.GRID,
    /** Whether card and grid views may load full-size still images. Default is Wi-Fi only. */
    val sharpPreviews: SharpPreviewsMode = SharpPreviewsMode.WIFI_ONLY,
    val playbackPreferences: PlaybackPreferences = PlaybackPreferences(),
    /** Open comments from Home's chat button instead of the thread's videos. */
    val openThreadComments: Boolean = false,
    /** On-disk streaming video cache limit in megabytes. */
    val videoCacheMegabytes: Int = DEFAULT_VIDEO_CACHE_MEGABYTES,
    /** Android Sync for Reddit v22 view mode. */
    val syncViewMode: SyncViewMode = SyncViewMode.CARDS,
    /** Android Sync for Reddit v22 navigation style. */
    val syncNavigationStyle: SyncNavigationStyle = SyncNavigationStyle.BOTTOM_BAR,
    /** Android Sync for Reddit v22 primary FAB action. */
    val syncFabAction: SyncFabAction = SyncFabAction.MORE_ACTIONS,
    /** Android Material You dynamic color toggle. */
    val syncDynamicColor: Boolean = true,
    /** Android: the toolbar and bottom bar hide while the feed scrolls down, and return on scroll up. */
    val hideBarsOnScroll: Boolean = false,
    /** Android: Back on Home opens the board drawer instead of leaving the app. */
    val backOpensDrawer: Boolean = false,
    /** Android: threads you scroll past in the feed are marked read (only while history is saved). */
    val markReadOnScroll: Boolean = false,
    /** Android: holding a post's picture shows it large until you let go. */
    val peekMediaOnLongPress: Boolean = true,
    /** Android: when the card in view plays its video or GIF, muted. */
    val cardAutoplay: CardAutoplayMode = CardAutoplayMode.NEVER,
    /** Android: a dark layer over the whole reader, for reading in the dark (More Actions → Dim screen). */
    val dimScreen: Boolean = false,
    /** Android thread and reply reading options; see [ThreadReadingSettings]. */
    val threadReading: ThreadReadingSettings = ThreadReadingSettings.Default,
    /** Android: the media viewer tints its background with the colors of the picture on screen. */
    val tintedMediaBackground: Boolean = true,
    /** Android: what the media viewer fetches ahead, separately for thumbnails, images and clips. */
    val mediaPreload: MediaPreload = MediaPreload(),
    /** Android: night mode on a timer, which overrides [themeMode] while it is on. */
    val nightSchedule: NightSchedule = NightSchedule(),
    /**
     * Android: a color the reader picked (0xAARRGGBB) that replaces the accent and wallpaper colors,
     * or null to use [accentTheme].
     */
    val customColorArgb: Long? = null,
    /** Android: separate fonts for post titles, body text and replies. */
    val readerFonts: ReaderFonts = ReaderFonts(),
    /** Android: themes the reader saved or imported, each as its shareable JSON text. */
    val savedThemes: List<String> = emptyList(),
    /** iOS Apollo for Reddit 4-slot swipe gesture configuration. */
    val apolloSwipeConfig: ApolloSwipeConfig = ApolloSwipeConfig(),
    /**
     * Shared swipe and long-press configuration for both platform UIs: separate sets for posts and
     * replies. Saved installs that only have [apolloSwipeConfig] are migrated by
     * [migrateSwipeSettings]; see `SwipeActions.kt`.
     */
    val swipeSettings: SwipeSettings = SwipeSettings.Default,
    /**
     * Android reader preferences from the remaining settings screens (general, feed layout,
     * posts, filters, history, links, data-saving and animations). Persisted as one snapshot.
     */
    val androidReader: AndroidReaderSettings = AndroidReaderSettings(),
    /**
     * iOS native reader: the feed it opens on launch. Empty for Home, `all` for All, or
     * `providerId/boardCode` for one board.
     */
    val nativeLaunchBoard: String = "",
    /** iOS native reader: a rightward swipe anywhere in a thread goes back, instead of the leading reply swipes. */
    val swipeAnywhereToGoBack: Boolean = false,
    /** iOS native reader: compact feed rows. */
    val iosCompactPosts: Boolean = false,
    /** iOS native reader: full-width large media cards. */
    val iosLargeCards: Boolean = false,
    /** iOS native reader: thread indent color theme id. */
    val iosCommentTheme: String = "rainbow",
    /** iOS native reader: dynamic type size label (`Small`, `Normal`, `Large`, `Extra Large`). */
    val iosTextSize: String = "Normal",
    /** Snap feed scrolling cleanly to card boundaries. */
    val snapToCards: Boolean = true,
    /** Allow a fast fling to advance past multiple cards when snapping is enabled. */
    val flingSkipsCards: Boolean = true,
    /** Multiplier for card-snap animation speed (1.0 = normal). */
    val snapAnimationSpeed: Float = 1.0f,
    /** Switch between light and dark themes automatically at sunrise and sunset. */
    val sunsetSunriseTheme: Boolean = false,
    /** Accent color intensity across surfaces and highlights. */
    val accentStrength: AccentStrength = AccentStrength.STANDARD,
    /** Share of card height allocated to media previews, clamped to 30..80%. */
    val cardImageSharePercent: Int = DEFAULT_CARD_IMAGE_SHARE_PERCENT,
    /** Whether cards and media previews use rounded corners. */
    val roundedCorners: Boolean = true,
    /** Override system reduced-motion setting; null follows the system preference. */
    val reduceMotionOverride: Boolean? = null,
    /** Reader dim overlay opacity in 0f..0.6f. */
    val dimOverlayLevel: Float = 0f,
    /** How sticky threads are shown in board catalogs. */
    val stickyThreadsMode: StickyThreadsMode = StickyThreadsMode.SHOW,
    /** How NSFW media is displayed. */
    val nsfwMode: NsfwMode = NsfwMode.BLUR,
    /** Reply nesting depth at which branches collapse automatically (0 = disabled). */
    val autoCollapseDepth: Int = 0,
    /** Days to keep watched threads archived locally. */
    val watchedArchiveDays: Int = DEFAULT_WATCHED_ARCHIVE_DAYS,
    /** Days to retain browsing history entries. */
    val historyRetentionDays: Int = DEFAULT_HISTORY_RETENTION_DAYS,
    /** Show the developer diagnostics overlay. */
    val developerOverlay: Boolean = false,
) {
    companion object {
        val Default = AppSettings()
    }
}

const val MIN_CARD_IMAGE_SHARE_PERCENT = 30
const val MAX_CARD_IMAGE_SHARE_PERCENT = 80
const val DEFAULT_CARD_IMAGE_SHARE_PERCENT = 55
const val MAX_DIM_OVERLAY_LEVEL = 0.6f
const val DEFAULT_WATCHED_ARCHIVE_DAYS = 7
const val DEFAULT_HISTORY_RETENTION_DAYS = 30

/** Default on-disk video cache limit (300 MB), matching NekoSurf. */
const val DEFAULT_VIDEO_CACHE_MEGABYTES = 300

/** Selectable on-disk video cache limits in megabytes. */
val VIDEO_CACHE_MEGABYTE_OPTIONS = listOf(100, 300, 500, 1024)

/** Two columns until the reader picks otherwise: a wide screen's first step up from a phone. */
const val DEFAULT_WIDE_FEED_COLUMNS = 2

/**
 * How fast media preloading is allowed to hit the CDN. The throttled modes trade speed for
 * safety against server-side rate limits; [UNLIMITED] removes all client-side pacing (no
 * delays, no per-minute cap) and preloads many files in parallel for uninterrupted browsing.
 */
@Serializable
enum class PreloadThrottleMode(
    val label: String,
) {
    CONSERVATIVE("Conservative"),
    MODERATE("Moderate"),
    AGGRESSIVE("Aggressive"),
    UNLIMITED("Unlimited"),
}

/**
 * Whether features that load through the operating system's own network stack may run.
 *
 * The app's HTTP client resolves names over encrypted DNS. A system web view (the "All of 4chan"
 * search on both platforms) and, on iOS, the system media players and background transfers do
 * their own lookups with the device's resolver, outside anything the app controls. Under strict
 * encrypted DNS the reader has asked for a failure rather than a leaked hostname, so those
 * features are turned off instead of quietly using the network's DNS.
 */
val AppSettings.allowsSystemNetworkFeatures: Boolean
    get() = !strictDohEnabled
