package com.orbin.presentation.settings

import com.orbin.core.model.AndroidReaderSettings
import com.orbin.core.model.FeedLayoutOptions

internal fun readerToggles(): List<ToggleSpec> = generalFlags() + layoutFlags() + postFlags() + motionFlags()

private fun generalFlags(): List<ToggleSpec> =
    listOf(
        reader("expandedToolbar", SettingsCopy.EXPANDED_TOOLBAR, SettingsSection.READING) { expandedToolbar },
        reader("toolbarQuickReturn", SettingsCopy.TOOLBAR_QUICK_RETURN, SettingsSection.READING) { toolbarQuickReturn },
        reader(
            "transparentStatusBar",
            SettingsCopy.TRANSPARENT_STATUS,
            SettingsSection.READING,
        ) { transparentStatusBar },
        reader("showBottomNavLabels", SettingsCopy.BOTTOM_LABELS, SettingsSection.READING) { showBottomNavLabels },
        reader("confirmExit", SettingsCopy.CONFIRM_EXIT, SettingsSection.READING) { confirmExit },
        reader("swipeToReturn", SettingsCopy.SWIPE_TO_RETURN, SettingsSection.READING) { swipeToReturn },
        reader("swipeToReturnDim", SettingsCopy.SWIPE_TO_RETURN_DIM, SettingsSection.READING) { swipeToReturnDim },
        reader("dataSavingMode", SettingsCopy.DATA_SAVING, SettingsSection.DATA) { dataSavingMode },
        reader("showPostAuthor", SettingsCopy.SHOW_AUTHOR, SettingsSection.READING) { showPostAuthor },
        reader("showFeedScrollbar", SettingsCopy.FEED_SCROLLBAR, SettingsSection.READING) { showFeedScrollbar },
        reader("showNewReplyCount", SettingsCopy.NEW_REPLY_COUNT, SettingsSection.READING) { showNewReplyCount },
        reader("showPageDividers", SettingsCopy.PAGE_DIVIDERS, SettingsSection.READING) { showPageDividers },
        reader("longPressSelectsText", SettingsCopy.LONG_PRESS_TEXT, SettingsSection.READING) { longPressSelectsText },
    )

private fun postFlags(): List<ToggleSpec> =
    listOf(
        reader("showImagePosts", SettingsCopy.SHOW_IMAGES, SettingsSection.READING) { showImagePosts },
        reader("showGifPosts", SettingsCopy.SHOW_GIFS, SettingsSection.READING) { showGifPosts },
        reader("showAlbumPosts", SettingsCopy.SHOW_ALBUMS, SettingsSection.READING) { showAlbumPosts },
        reader("showVideoPosts", SettingsCopy.SHOW_VIDEOS, SettingsSection.READING) { showVideoPosts },
        reader("showTextPosts", SettingsCopy.SHOW_TEXT, SettingsSection.READING) { showTextPosts },
        reader("hideNsfwInRecents", SettingsCopy.HIDE_NSFW, SettingsSection.PRIVACY) { hideNsfwInRecents },
        reader("muteNsfwContent", SettingsCopy.MUTE_NSFW, SettingsSection.PRIVACY) { muteNsfwContent },
        reader("dimViewedImages", SettingsCopy.DIM_VIEWED, SettingsSection.HISTORY) { dimViewedImages },
        reader("incognitoCustomTabs", SettingsCopy.INCOGNITO_TABS, SettingsSection.PRIVACY) { incognitoCustomTabs },
        reader("inlineLinkSources", SettingsCopy.INLINE_LINKS, SettingsSection.READING) { inlineLinkSources },
        reader("expandedLinks", SettingsCopy.EXPANDED_LINKS, SettingsSection.READING) { expandedLinks },
    )

private fun motionFlags(): List<ToggleSpec> =
    listOf(
        reader("animateImageTransitions", SettingsCopy.ANIMATE_TRANSITIONS, SettingsSection.APPEARANCE) {
            animateImageTransitions
        },
        reader("animateHidePosts", SettingsCopy.ANIMATE_HIDE, SettingsSection.APPEARANCE) { animateHidePosts },
        reader("animateCommentCollapse", SettingsCopy.ANIMATE_COLLAPSE, SettingsSection.APPEARANCE) {
            animateCommentCollapse
        },
    )

private fun layoutFlags(): List<ToggleSpec> =
    listOf(
        layout("layout_imageAboveTitle", SettingsCopy.IMAGE_ABOVE_TITLE) { imageAboveTitle },
        layout("layout_fullWidth", SettingsCopy.FULL_WIDTH) { fullWidth },
        layout("layout_singleLineTitles", SettingsCopy.SINGLE_LINE_TITLES) { singleLineTitles },
        layout("layout_thumbnailAlignRight", SettingsCopy.THUMB_ALIGN_END) { thumbnailAlignRight },
        layout("layout_typeIndicators", SettingsCopy.TYPE_INDICATORS) { typeIndicators },
        layout("layout_showSaveButton", SettingsCopy.SHOW_SAVE) { showSaveButton },
        layout("layout_showHideButton", SettingsCopy.SHOW_HIDE) { showHideButton },
        layout("layout_showShareButton", SettingsCopy.SHOW_SHARE) { showShareButton },
        layout("layout_hideAllButtons", SettingsCopy.HIDE_BUTTONS) { hideAllButtons },
        layout("layout_thickDivider", SettingsCopy.THICK_DIVIDER) { thickDivider },
        layout("layout_textPreviewBorder", SettingsCopy.TEXT_PREVIEW_BORDER) { textPreviewBorder },
    )

private fun reader(
    id: String,
    label: SettingsCopy,
    section: SettingsSection,
    read: AndroidReaderSettings.() -> Boolean,
): ToggleSpec =
    toggleWith(
        id,
        section,
        label,
        "androidReader",
        SettingPlatform.ANDROID,
        read = { it.androidReader.read() },
        write = { settings, on ->
            setAndroidReaderSettings(settings.androidReader.writeFlag(id, on))
        },
    )

private fun layout(
    id: String,
    label: SettingsCopy,
    read: FeedLayoutOptions.() -> Boolean,
): ToggleSpec =
    toggleWith(
        id,
        SettingsSection.READING,
        label,
        "androidReader",
        SettingPlatform.ANDROID,
        hint = { SettingsCopy.LAYOUT_HINT },
        hintArg = { it.layoutName },
        read = { it.layoutNow().read() },
        write = { settings, on ->
            val mode = settings.syncViewMode
            val next = settings.layoutNow().writeLayout(id, on)
            setAndroidReaderSettings(settings.androidReader.withLayout(mode, next))
        },
    )

private fun AndroidReaderSettings.writeFlag(
    id: String,
    on: Boolean,
): AndroidReaderSettings = writeChrome(id, on) ?: writeFilters(id, on)

private fun AndroidReaderSettings.writeChrome(
    id: String,
    on: Boolean,
): AndroidReaderSettings? =
    when (id) {
        "expandedToolbar" -> copy(expandedToolbar = on)
        "toolbarQuickReturn" -> copy(toolbarQuickReturn = on)
        "transparentStatusBar" -> copy(transparentStatusBar = on)
        "showBottomNavLabels" -> copy(showBottomNavLabels = on)
        "confirmExit" -> copy(confirmExit = on)
        "swipeToReturn" -> copy(swipeToReturn = on)
        "swipeToReturnDim" -> copy(swipeToReturnDim = on)
        "dataSavingMode" -> copy(dataSavingMode = on)
        "showPostAuthor" -> copy(showPostAuthor = on)
        "showFeedScrollbar" -> copy(showFeedScrollbar = on)
        "showNewReplyCount" -> copy(showNewReplyCount = on)
        "showPageDividers" -> copy(showPageDividers = on)
        "longPressSelectsText" -> copy(longPressSelectsText = on)
        else -> null
    }

private fun AndroidReaderSettings.writeFilters(
    id: String,
    on: Boolean,
): AndroidReaderSettings =
    when (id) {
        "showImagePosts" -> copy(showImagePosts = on)
        "showGifPosts" -> copy(showGifPosts = on)
        "showAlbumPosts" -> copy(showAlbumPosts = on)
        "showVideoPosts" -> copy(showVideoPosts = on)
        "showTextPosts" -> copy(showTextPosts = on)
        "hideNsfwInRecents" -> copy(hideNsfwInRecents = on)
        "muteNsfwContent" -> copy(muteNsfwContent = on)
        "dimViewedImages" -> copy(dimViewedImages = on)
        "incognitoCustomTabs" -> copy(incognitoCustomTabs = on)
        "inlineLinkSources" -> copy(inlineLinkSources = on)
        "expandedLinks" -> copy(expandedLinks = on)
        "animateImageTransitions" -> copy(animateImageTransitions = on)
        "animateHidePosts" -> copy(animateHidePosts = on)
        else -> copy(animateCommentCollapse = on)
    }

private fun FeedLayoutOptions.writeLayout(
    id: String,
    on: Boolean,
): FeedLayoutOptions =
    when (id) {
        "layout_imageAboveTitle" -> copy(imageAboveTitle = on)
        "layout_fullWidth" -> copy(fullWidth = on)
        "layout_singleLineTitles" -> copy(singleLineTitles = on)
        "layout_thumbnailAlignRight" -> copy(thumbnailAlignRight = on)
        "layout_typeIndicators" -> copy(typeIndicators = on)
        "layout_showSaveButton" -> copy(showSaveButton = on)
        "layout_showHideButton" -> copy(showHideButton = on)
        "layout_showShareButton" -> copy(showShareButton = on)
        "layout_hideAllButtons" -> copy(hideAllButtons = on)
        "layout_thickDivider" -> copy(thickDivider = on)
        else -> copy(textPreviewBorder = on)
    }
