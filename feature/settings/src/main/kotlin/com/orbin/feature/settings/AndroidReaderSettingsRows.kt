package com.orbin.feature.settings

import com.orbin.core.model.AndroidReaderSettings
import com.orbin.core.model.AppSettings
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.DownloadOrganization
import com.orbin.core.model.FeedLayoutOptions
import com.orbin.core.model.FormFactor
import com.orbin.core.model.MAX_FEED_VIEW_COLUMNS
import com.orbin.core.model.ReaderFontSize
import com.orbin.core.model.SwipeToReturnSensitivity
import com.orbin.uinext.screens.SettingItem

/** Android reader settings, grouped with Orbin names. */
internal fun Rows.androidReaderGroups(
    settings: AppSettings,
    vm: SettingsViewModel,
): List<Pair<String, List<SettingItem>>> {
    val reader = settings.androidReader
    val update = vm::updateAndroidReader
    return listOf(
        "General" to (generalChromeRows(reader, update) + generalInputRows(reader, update)),
        "Feed layout" to feedLayoutRows(settings, reader, vm, update),
        "Posts" to postsRows(reader, update),
        "Filters" to filterRows(reader, update),
        "History" to historyRows(reader, update),
        "Link handling" to linkRows(reader, update),
        "Animations" to animationRows(reader, update),
    )
}

private fun Rows.generalChromeRows(
    reader: AndroidReaderSettings,
    update: (AndroidReaderSettings.() -> AndroidReaderSettings) -> Unit,
): List<SettingItem> =
    listOf(
        toggle(
            "expandedToolbar",
            "Expanded toolbar",
            reader.expandedToolbar,
            { on -> update { copy(expandedToolbar = on) } },
            "A two-line toolbar that can collapse as you scroll",
        ),
        toggle(
            "toolbarQuickReturn",
            "Toolbar quick return",
            reader.toolbarQuickReturn,
            { on -> update { copy(toolbarQuickReturn = on) } },
            "When bars hide on scroll, the toolbar comes back as soon as you scroll up",
        ),
        toggle(
            "transparentStatusBar",
            "Transparent status bar",
            reader.transparentStatusBar,
            { on -> update { copy(transparentStatusBar = on) } },
            "Let content draw behind the system status bar",
        ),
        toggle(
            "showBottomNavLabels",
            "Show bottom navigation labels",
            reader.showBottomNavLabels,
            { on -> update { copy(showBottomNavLabels = on) } },
            "When off, labels appear only on the selected tab",
        ),
    )

private fun Rows.generalInputRows(
    reader: AndroidReaderSettings,
    update: (AndroidReaderSettings.() -> AndroidReaderSettings) -> Unit,
): List<SettingItem> =
    listOf(
        choice(
            "readerFontSize",
            "Base font size",
            ReaderFontSize.entries,
            reader.fontSize,
            { it.label },
            { size -> update { copy(fontSize = size) } },
            hint = "Scales text in the Android reader, on top of the system size",
        ),
        toggle(
            "confirmExit",
            "Confirm exit",
            reader.confirmExit,
            { on -> update { copy(confirmExit = on) } },
            "Ask before leaving the app from Home",
        ),
        toggle(
            "swipeToReturn",
            "Swipe to return",
            reader.swipeToReturn,
            { on -> update { copy(swipeToReturn = on) } },
            "Swipe a thread aside to go back",
        ),
        toggle(
            "swipeToReturnDim",
            "Dim behind a swipe to return",
            reader.swipeToReturnDim,
            { on -> update { copy(swipeToReturnDim = on) } },
            "Darken the previous screen while swiping back",
        ),
        choice(
            "swipeToReturnSensitivity",
            "Swipe to return sensitivity",
            SwipeToReturnSensitivity.entries,
            reader.swipeToReturnSensitivity,
            { it.label },
            { value -> update { copy(swipeToReturnSensitivity = value) } },
            hint = "How far you need to swipe before going back",
        ),
        toggle(
            "incognitoKeyboard",
            "Incognito keyboard",
            reader.incognitoKeyboard,
            { on -> update { copy(incognitoKeyboard = on) } },
            "Ask the keyboard not to learn from search and other fields",
        ),
        toggle(
            "dataSavingMode",
            "Data saving mode",
            reader.dataSavingMode,
            { on -> update { copy(dataSavingMode = on) } },
            "Don't load full-size still images in the feed, even if Sharp previews is on",
        ),
        choice(
            "downloadOrganization",
            "Download folders",
            DownloadOrganization.entries,
            reader.downloadOrganization,
            { it.label },
            { value -> update { copy(downloadOrganization = value) } },
            hint = "How saved files are grouped under the downloads folder",
        ),
    )

private fun Rows.feedLayoutRows(
    settings: AppSettings,
    reader: AndroidReaderSettings,
    vm: SettingsViewModel,
    update: (AndroidReaderSettings.() -> AndroidReaderSettings) -> Unit,
): List<SettingItem> {
    val mode = settings.syncViewMode
    val layout = reader.layoutFor(mode)
    val hint = "Applies to the current feed layout (${mode.label})"

    fun save(next: FeedLayoutOptions) = update { withLayout(mode, next) }
    return feedLayoutToggleRows(layout, hint, ::save) +
        feedLayoutColumnRows(settings, vm, layout, hint, ::save)
}

private fun Rows.feedLayoutToggleRows(
    layout: FeedLayoutOptions,
    hint: String,
    save: (FeedLayoutOptions) -> Unit,
): List<SettingItem> =
    listOf(
        toggle(
            "layout_imageAboveTitle",
            "Image above title",
            layout.imageAboveTitle,
            { on -> save(layout.copy(imageAboveTitle = on)) },
            hint,
        ),
        toggle(
            "layout_fullWidth",
            "Full width",
            layout.fullWidth,
            { on -> save(layout.copy(fullWidth = on)) },
            hint,
        ),
        toggle(
            "layout_singleLineTitles",
            "Single-line titles",
            layout.singleLineTitles,
            { on -> save(layout.copy(singleLineTitles = on)) },
            hint,
        ),
        toggle(
            "layout_thumbnailAlignRight",
            "Align thumbnail right",
            layout.thumbnailAlignRight,
            { on -> save(layout.copy(thumbnailAlignRight = on)) },
            hint,
        ),
        toggle(
            "layout_typeIndicators",
            "Type indicators",
            layout.typeIndicators,
            { on -> save(layout.copy(typeIndicators = on)) },
            "Show a file-type badge on each post",
        ),
        toggle(
            "layout_showSaveButton",
            "Save button",
            layout.showSaveButton,
            { on -> save(layout.copy(showSaveButton = on)) },
            hint,
        ),
        toggle(
            "layout_showHideButton",
            "Hide button",
            layout.showHideButton,
            { on -> save(layout.copy(showHideButton = on)) },
            hint,
        ),
        toggle(
            "layout_showShareButton",
            "Share button",
            layout.showShareButton,
            { on -> save(layout.copy(showShareButton = on)) },
            hint,
        ),
        toggle(
            "layout_hideAllButtons",
            "Hide all buttons",
            layout.hideAllButtons,
            { on -> save(layout.copy(hideAllButtons = on)) },
            hint,
        ),
        toggle(
            "layout_thickDivider",
            "Thick divider",
            layout.thickDivider,
            { on -> save(layout.copy(thickDivider = on)) },
            hint,
        ),
        toggle(
            "layout_textPreviewBorder",
            "Border around text previews",
            layout.textPreviewBorder,
            { on -> save(layout.copy(textPreviewBorder = on)) },
            hint,
        ),
    )

private fun Rows.feedLayoutColumnRows(
    settings: AppSettings,
    vm: SettingsViewModel,
    layout: FeedLayoutOptions,
    hint: String,
    save: (FeedLayoutOptions) -> Unit,
): List<SettingItem> {
    val foldableColumns = (1..FormFactor.FOLDABLE.maxFeedColumns).toList()
    val tabletColumns = (1..FormFactor.TABLET.maxFeedColumns).toList()
    val viewColumns = (1..MAX_FEED_VIEW_COLUMNS).toList()
    return listOf(
        choice(
            "layout_columnsPortrait",
            "Columns (portrait)",
            viewColumns,
            layout.columnsPortrait.coerceIn(1, MAX_FEED_VIEW_COLUMNS),
            { it.toString() },
            { value -> save(layout.copy(columnsPortrait = value)) },
            hint = hint,
        ),
        choice(
            "layout_columnsLandscape",
            "Columns (landscape)",
            viewColumns,
            layout.columnsLandscape.coerceIn(1, MAX_FEED_VIEW_COLUMNS),
            { it.toString() },
            { value -> save(layout.copy(columnsLandscape = value)) },
            hint = hint,
        ),
        choice(
            "unfoldedFeedColumns",
            "Foldable columns",
            foldableColumns,
            settings.unfoldedFeedColumns.coerceIn(1, FormFactor.FOLDABLE.maxFeedColumns),
            { it.toString() },
            { value -> vm.setFeedColumns(FormFactor.FOLDABLE, value) },
            hint = "Columns on an unfolded foldable's inner screen",
        ),
        choice(
            "tabletFeedColumns",
            "Tablet columns",
            tabletColumns,
            settings.tabletFeedColumns.coerceIn(1, FormFactor.TABLET.maxFeedColumns),
            { it.toString() },
            { value -> vm.setFeedColumns(FormFactor.TABLET, value) },
            hint = "Columns on a tablet",
        ),
    )
}

private fun Rows.postsRows(
    reader: AndroidReaderSettings,
    update: (AndroidReaderSettings.() -> AndroidReaderSettings) -> Unit,
): List<SettingItem> =
    listOf(
        choice(
            "defaultCatalogSort",
            "Default catalog sort",
            CatalogSort.entries,
            reader.defaultCatalogSort,
            { it.label },
            { value -> update { copy(defaultCatalogSort = value) } },
            hint = "Used when you open a board, until you change sort yourself",
        ),
        toggle(
            "showPostAuthor",
            "Show post author",
            reader.showPostAuthor,
            { on -> update { copy(showPostAuthor = on) } },
            "Show poster name, ID, and tripcode on feed cards",
        ),
        toggle(
            "showFeedScrollbar",
            "Show scrollbar",
            reader.showFeedScrollbar,
            { on -> update { copy(showFeedScrollbar = on) } },
            "Show a fast-scroll bar along the edge of the feed",
        ),
        toggle(
            "showNewReplyCount",
            "Show new reply count",
            reader.showNewReplyCount,
            { on -> update { copy(showNewReplyCount = on) } },
            "Show unread reply count badges on visited threads",
        ),
        toggle(
            "showPageDividers",
            "Show page dividers",
            reader.showPageDividers,
            { on -> update { copy(showPageDividers = on) } },
            "Marks every 15 posts, like a typical catalog page",
        ),
        toggle(
            "longPressSelectsText",
            "Long-press text to select",
            reader.longPressSelectsText,
            { on -> update { copy(longPressSelectsText = on) } },
            "Select title and preview text with a long press, instead of the post menu",
        ),
    )

private fun Rows.filterRows(
    reader: AndroidReaderSettings,
    update: (AndroidReaderSettings.() -> AndroidReaderSettings) -> Unit,
): List<SettingItem> =
    listOf(
        toggle("showImagePosts", "Show image posts", reader.showImagePosts, { on ->
            update { copy(showImagePosts = on) }
        }, "Include image threads in feeds and catalogs"),
        toggle("showGifPosts", "Show GIF posts", reader.showGifPosts, { on ->
            update { copy(showGifPosts = on) }
        }, "Include GIF threads in feeds and catalogs"),
        toggle("showAlbumPosts", "Show album posts", reader.showAlbumPosts, { on ->
            update { copy(showAlbumPosts = on) }
        }, "Include multi-image threads in feeds and catalogs"),
        toggle("showVideoPosts", "Show video posts", reader.showVideoPosts, { on ->
            update { copy(showVideoPosts = on) }
        }, "Include video and WebM threads in feeds and catalogs"),
        toggle("showTextPosts", "Show text posts", reader.showTextPosts, { on ->
            update { copy(showTextPosts = on) }
        }, "Include text-only threads in feeds and catalogs"),
        toggle(
            "hideNsfwInRecents",
            "Hide NSFW in recents",
            reader.hideNsfwInRecents,
            { on -> update { copy(hideNsfwInRecents = on) } },
            "Hide the app switcher preview when NSFW boards can appear",
        ),
    )

private fun Rows.historyRows(
    reader: AndroidReaderSettings,
    update: (AndroidReaderSettings.() -> AndroidReaderSettings) -> Unit,
): List<SettingItem> =
    listOf(
        toggle(
            "dimViewedImages",
            "Dim viewed images",
            reader.dimViewedImages,
            { on -> update { copy(dimViewedImages = on) } },
            "Fade thumbnails of threads you have already opened",
        ),
    )

private fun Rows.linkRows(
    reader: AndroidReaderSettings,
    update: (AndroidReaderSettings.() -> AndroidReaderSettings) -> Unit,
): List<SettingItem> =
    listOf(
        toggle(
            "incognitoCustomTabs",
            "Incognito custom tabs",
            reader.incognitoCustomTabs,
            { on -> update { copy(incognitoCustomTabs = on) } },
            "Ask the system browser to open links in an incognito custom tab",
        ),
    )

private fun Rows.animationRows(
    reader: AndroidReaderSettings,
    update: (AndroidReaderSettings.() -> AndroidReaderSettings) -> Unit,
): List<SettingItem> =
    listOf(
        toggle(
            "animateImageTransitions",
            "Image transitions",
            reader.animateImageTransitions,
            { on -> update { copy(animateImageTransitions = on) } },
            "Animate opening and closing media previews",
        ),
        toggle(
            "animateHidePosts",
            "Post hide animation",
            reader.animateHidePosts,
            { on -> update { copy(animateHidePosts = on) } },
            "Animate cards sliding away when hidden",
        ),
    )
