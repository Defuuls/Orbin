package com.orbin.core.model

import kotlinx.serialization.Serializable

/** In-app text size, applied on top of the system font scale. */
@Serializable
enum class ReaderFontSize(
    val label: String,
    val scale: Float,
) {
    SMALL("Small", FONT_SCALE_SMALL),
    NORMAL("Normal", FONT_SCALE_NORMAL),
    LARGE("Large", FONT_SCALE_LARGE),
    EXTRA_LARGE("Extra large", FONT_SCALE_EXTRA_LARGE),
}

/** How far a swipe-to-return gesture must travel before the screen closes. */
@Serializable
enum class SwipeToReturnSensitivity(
    val label: String,
    val thresholdFraction: Float,
) {
    LOW("Low", SWIPE_RETURN_LOW),
    MEDIUM("Medium", SWIPE_RETURN_MEDIUM),
    HIGH("High", SWIPE_RETURN_HIGH),
}

/**
 * Layout options for one Android feed view (cards, slides, compact, smaller cards or list).
 * Fonts are owned by the look-and-feel work and are not stored here.
 */
@Serializable
data class FeedLayoutOptions(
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
    val columnsPortrait: Int = DEFAULT_FEED_VIEW_COLUMNS_PORTRAIT,
    val columnsLandscape: Int = DEFAULT_FEED_VIEW_COLUMNS_LANDSCAPE,
) {
    val showActionButtons: Boolean
        get() = !hideAllButtons && (showSaveButton || showHideButton || showShareButton)

    fun columnsFor(landscape: Boolean): Int =
        (if (landscape) columnsLandscape else columnsPortrait).coerceIn(1, MAX_FEED_VIEW_COLUMNS)
}

/** Kind of post used by the show-image / GIF / album / video / text filters. */
enum class FeedPostKind {
    IMAGE,
    GIF,
    ALBUM,
    VIDEO,
    TEXT,
}

/**
 * Android reader preferences that match the remaining Sync for Reddit Pro settings screens,
 * stored as one snapshot under a stable DataStore key. Each flag is read by the Android UI
 * or download path so a row in Settings always changes something visible.
 */
@Serializable
data class AndroidReaderSettings(
    // General
    val expandedToolbar: Boolean = false,
    val toolbarQuickReturn: Boolean = true,
    val transparentStatusBar: Boolean = false,
    val showBottomNavLabels: Boolean = true,
    val fontSize: ReaderFontSize = ReaderFontSize.NORMAL,
    val confirmExit: Boolean = false,
    val swipeToReturn: Boolean = false,
    val swipeToReturnDim: Boolean = true,
    val swipeToReturnSensitivity: SwipeToReturnSensitivity = SwipeToReturnSensitivity.MEDIUM,
    // Feed layout, one set per view mode
    val cards: FeedLayoutOptions = FeedLayoutOptions(),
    val fullHeightCards: FeedLayoutOptions = FeedLayoutOptions(),
    val slides: FeedLayoutOptions = FeedLayoutOptions(fullWidth = true),
    val compact: FeedLayoutOptions =
        FeedLayoutOptions(singleLineTitles = true, typeIndicators = true),
    val smallerCards: FeedLayoutOptions = FeedLayoutOptions(typeIndicators = true),
    val list: FeedLayoutOptions =
        FeedLayoutOptions(singleLineTitles = true, typeIndicators = true),
    // Posts
    val defaultCatalogSort: CatalogSort = CatalogSort.BUMP_ORDER,
    val showPostAuthor: Boolean = true,
    val showFeedScrollbar: Boolean = false,
    val showNewReplyCount: Boolean = true,
    val showPageDividers: Boolean = false,
    val longPressSelectsText: Boolean = true,
    // Media / downloads (organisation already exists in the download path)
    val downloadOrganization: DownloadOrganization = DownloadOrganization.BY_BOARD_THEN_THREAD,
    // Data
    val dataSavingMode: Boolean = false,
    // History
    val dimViewedImages: Boolean = false,
    // Filters
    val showImagePosts: Boolean = true,
    val showGifPosts: Boolean = true,
    val showAlbumPosts: Boolean = true,
    val showVideoPosts: Boolean = true,
    val showTextPosts: Boolean = true,
    val hideNsfwInRecents: Boolean = false,
    val muteNsfwContent: Boolean = false,
    // Link handling
    val incognitoCustomTabs: Boolean = false,
    val inlineLinkSources: Boolean = false,
    val expandedLinks: Boolean = false,
    // Security
    val incognitoKeyboard: Boolean = false,
    // Animations
    val animateImageTransitions: Boolean = true,
    val animateCommentCollapse: Boolean = true,
    val animateHidePosts: Boolean = true,
) {
    fun layoutFor(mode: SyncViewMode): FeedLayoutOptions =
        when (mode) {
            SyncViewMode.CARDS -> cards
            SyncViewMode.FULL_HEIGHT_CARDS -> fullHeightCards
            SyncViewMode.SLIDES -> slides
            SyncViewMode.COMPACT -> compact
            SyncViewMode.SMALLER_CARDS -> smallerCards
            SyncViewMode.LIST -> list
        }

    fun withLayout(
        mode: SyncViewMode,
        layout: FeedLayoutOptions,
    ): AndroidReaderSettings =
        when (mode) {
            SyncViewMode.CARDS -> copy(cards = layout)
            SyncViewMode.FULL_HEIGHT_CARDS -> copy(fullHeightCards = layout)
            SyncViewMode.SLIDES -> copy(slides = layout)
            SyncViewMode.COMPACT -> copy(compact = layout)
            SyncViewMode.SMALLER_CARDS -> copy(smallerCards = layout)
            SyncViewMode.LIST -> copy(list = layout)
        }

    /**
     * Whether a catalog or feed row should stay visible under the type filters.
     * A multi-file post is an album as well as its first file's kind, so both toggles apply.
     */
    fun allowsPost(
        hasMedia: Boolean,
        fileCount: Int,
        mediaLabel: String,
    ): Boolean {
        val kind = classifyPost(hasMedia, fileCount, mediaLabel)
        val typeAllowed =
            when (kind) {
                FeedPostKind.TEXT -> showTextPosts
                FeedPostKind.GIF -> showGifPosts
                FeedPostKind.VIDEO -> showVideoPosts
                FeedPostKind.IMAGE, FeedPostKind.ALBUM -> showImagePosts
            }
        val albumAllowed = fileCount <= 1 || showAlbumPosts
        return typeAllowed && albumAllowed
    }

    companion object {
        val Default = AndroidReaderSettings()
    }
}

/** Default column counts for a single feed view's portrait and landscape layouts. */
const val DEFAULT_FEED_VIEW_COLUMNS_PORTRAIT = 1
const val DEFAULT_FEED_VIEW_COLUMNS_LANDSCAPE = 2
const val MAX_FEED_VIEW_COLUMNS = 4

/** Threads shown between "Page N" markers when page dividers are on, matching a typical catalog page. */
const val CATALOG_PAGE_DIVIDER_SIZE = 15

fun classifyPost(
    hasMedia: Boolean,
    fileCount: Int,
    mediaLabel: String,
): FeedPostKind {
    if (!hasMedia && fileCount <= 0) return FeedPostKind.TEXT
    val ext = mediaLabel.trim().lowercase().removePrefix(".")
    return when {
        ext in GIF_EXTENSIONS -> FeedPostKind.GIF
        ext in VIDEO_EXTENSIONS -> FeedPostKind.VIDEO
        fileCount > 1 -> FeedPostKind.ALBUM
        hasMedia || fileCount > 0 -> FeedPostKind.IMAGE
        else -> FeedPostKind.TEXT
    }
}

/**
 * When data-saving is on, card and grid views must not load full-size stills, regardless of the
 * separate Sharp previews choice, which is left as the user set it.
 */
val AppSettings.effectiveSharpPreviews: SharpPreviewsMode
    get() =
        if (androidReader.dataSavingMode) {
            SharpPreviewsMode.NEVER
        } else {
            sharpPreviews
        }

/** Hide the recents preview when NSFW boards can appear and the reader asked to hide them there. */
val AppSettings.secureRecentsForNsfw: Boolean
    get() = androidReader.hideNsfwInRecents && !nsfwContentHidden

private val GIF_EXTENSIONS = setOf("gif", "gifv", "apng")
private val VIDEO_EXTENSIONS = setOf("webm", "mp4", "mkv", "mov")

private const val FONT_SCALE_SMALL = 0.85f
private const val FONT_SCALE_NORMAL = 1f
private const val FONT_SCALE_LARGE = 1.15f
private const val FONT_SCALE_EXTRA_LARGE = 1.3f
private const val SWIPE_RETURN_LOW = 0.5f
private const val SWIPE_RETURN_MEDIUM = 0.33f
private const val SWIPE_RETURN_HIGH = 0.2f
