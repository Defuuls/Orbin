package com.orbin.presentation.settings

import com.orbin.core.model.SequentialSwipeSet
import com.orbin.core.model.SwipeTarget
import com.orbin.core.model.ThreadReadingSettings

internal fun sharedToggles(): List<ToggleSpec> =
    appearanceToggles() + privacyToggles() + historyToggles() + swipeToggles() + threadToggles()

private fun appearanceToggles(): List<ToggleSpec> =
    listOf(
        toggle(
            "amoled",
            SettingsSection.APPEARANCE,
            SettingsCopy.AMOLED,
            "amoled",
            read = { it.amoled },
            write = { setAmoled(it) },
        ),
        toggle(
            "dynamicColor",
            SettingsSection.APPEARANCE,
            SettingsCopy.DYNAMIC_COLOR,
            "syncDynamicColor",
            SettingPlatform.ANDROID,
            read = { it.syncDynamicColor },
            write = { setSyncDynamicColor(it) },
        ),
        toggle(
            "hideBarsOnScroll",
            SettingsSection.APPEARANCE,
            SettingsCopy.HIDE_BARS,
            "hideBarsOnScroll",
            SettingPlatform.ANDROID,
            read = { it.hideBarsOnScroll },
            write = { setHideBarsOnScroll(it) },
        ),
        toggle(
            "backOpensDrawer",
            SettingsSection.APPEARANCE,
            SettingsCopy.BACK_OPENS_DRAWER,
            "backOpensDrawer",
            SettingPlatform.ANDROID,
            read = { it.backOpensDrawer },
            write = { setBackOpensDrawer(it) },
        ),
        toggle(
            "peekMediaOnLongPress",
            SettingsSection.APPEARANCE,
            SettingsCopy.PEEK_MEDIA,
            "peekMediaOnLongPress",
            read = { it.peekMediaOnLongPress },
            write = { setPeekMediaOnLongPress(it) },
        ),
        toggle(
            "tintedMediaBackground",
            SettingsSection.APPEARANCE,
            SettingsCopy.TINTED_BACKGROUND,
            "tintedMediaBackground",
            read = { it.tintedMediaBackground },
            write = { setTintedMediaBackground(it) },
        ),
        toggleWith(
            "nightTimer",
            SettingsSection.APPEARANCE,
            SettingsCopy.NIGHT_TIMER,
            "nightSchedule",
            read = { it.nightSchedule.enabled },
            write = { settings, on -> setNightSchedule(settings.nightSchedule.copy(enabled = on)) },
        ),
        toggle(
            "dimScreen",
            SettingsSection.APPEARANCE,
            SettingsCopy.DIM_SCREEN,
            "dimScreen",
            SettingPlatform.ANDROID,
            read = { it.dimScreen },
            write = { setDimScreen(it) },
        ),
    )

private fun privacyToggles(): List<ToggleSpec> =
    listOf(
        toggle(
            "biometric",
            SettingsSection.PRIVACY,
            SettingsCopy.APP_LOCK,
            "biometricLockEnabled",
            read = { it.biometricLockEnabled },
            write = { setBiometricLockEnabled(it) },
        ),
        toggle(
            "screenPrivacy",
            SettingsSection.PRIVACY,
            SettingsCopy.PRIVACY_SCREEN,
            "screenPrivacyEnabled",
            read = { it.screenPrivacyEnabled },
            write = { setScreenPrivacyEnabled(it) },
        ),
        strictDnsToggle(),
        toggle(
            "privateSavedFiles",
            SettingsSection.PRIVACY,
            SettingsCopy.PRIVATE_FILES,
            "privateSavedFiles",
            read = { it.privateSavedFiles },
            write = { setPrivateSavedFiles(it) },
        ),
        toggle(
            "askBeforePhotos",
            SettingsSection.PRIVACY,
            SettingsCopy.ASK_PHOTOS,
            "askBeforePhotos",
            read = { it.askBeforePhotos },
            write = { setAskBeforePhotos(it) },
        ),
        toggleWith(
            "incognitoKeyboard",
            SettingsSection.PRIVACY,
            SettingsCopy.INCOGNITO_KEYBOARD,
            "androidReader",
            SettingPlatform.ANDROID,
            read = { it.androidReader.incognitoKeyboard },
            write = { settings, on ->
                setAndroidReaderSettings(settings.androidReader.copy(incognitoKeyboard = on))
            },
        ),
        toggle(
            "showSavedMediaTab",
            SettingsSection.PRIVACY,
            SettingsCopy.SHOW_SAVED_TAB,
            "showSavedMediaTab",
            read = { it.showSavedMediaTab },
            write = { setShowSavedMediaTab(it) },
        ),
        toggle(
            "deepMediaScan",
            SettingsSection.DATA,
            SettingsCopy.DEEP_SCAN,
            "deepMediaScan",
            read = { it.deepMediaScan },
            write = { setDeepMediaScan(it) },
        ),
    )

private fun strictDnsToggle(): ToggleSpec =
    toggle(
        "strictDns",
        SettingsSection.PRIVACY,
        SettingsCopy.STRICT_DNS,
        "strictDohEnabled",
        hint = { snap -> strictHint(snap) },
        read = { it.strictDohEnabled },
        write = { setStrictDohEnabled(it) },
    )

private fun strictHint(snap: SettingsSnapshot): SettingsCopy =
    when {
        snap.settings.strictDohEnabled -> SettingsCopy.DNS_STRICT
        snap.dnsFallback -> SettingsCopy.DNS_FALLBACK
        else -> SettingsCopy.DNS_HINT
    }

private fun historyToggles(): List<ToggleSpec> =
    listOf(
        toggle(
            "saveBrowsingHistory",
            SettingsSection.HISTORY,
            SettingsCopy.SAVE_HISTORY,
            "saveBrowsingHistory",
            read = { it.saveBrowsingHistory },
            write = { setSaveBrowsingHistory(it) },
        ),
        toggle(
            "saveSearchHistory",
            SettingsSection.HISTORY,
            SettingsCopy.SAVE_SEARCH_HISTORY,
            "saveSearchHistory",
            SettingPlatform.ANDROID,
            read = { it.saveSearchHistory },
            write = { setSaveSearchHistory(it) },
        ),
        toggle(
            "historySessionOnly",
            SettingsSection.HISTORY,
            SettingsCopy.SESSION_HISTORY,
            "historySessionOnly",
            read = { it.historySessionOnly },
            write = { setHistorySessionOnly(it) },
        ),
        toggle(
            "markReadOnScroll",
            SettingsSection.HISTORY,
            SettingsCopy.MARK_READ,
            "markReadOnScroll",
            hint = { snap ->
                if (snap.settings.saveBrowsingHistory) null else SettingsCopy.MARK_READ_NEEDS_HISTORY
            },
            enabled = { it.settings.saveBrowsingHistory },
            read = { it.markReadOnScroll },
            write = { setMarkReadOnScroll(it) },
        ),
        toggle(
            "fullscreenAutoAdvance",
            SettingsSection.PLAYBACK,
            SettingsCopy.FULLSCREEN_ADVANCE,
            "fullscreenAutoAdvance",
            read = { it.fullscreenAutoAdvance },
            write = { setFullscreenAutoAdvance(it) },
        ),
    )

private fun swipeToggles(): List<ToggleSpec> =
    listOf(
        swipeFlag("postSwipeEnabled", SettingsCopy.POST_SWIPES, SwipeTarget.POST, vibrate = false),
        swipeFlag("postSwipeVibrate", SettingsCopy.POST_SWIPE_VIBRATE, SwipeTarget.POST, vibrate = true),
        toggleWith(
            "swipeToHidePosts",
            SettingsSection.READING,
            SettingsCopy.SWIPE_TO_HIDE,
            "swipeSettings",
            read = { it.swipeSettings.swipeToHidePosts },
            write = { settings, on -> patchSwipe(settings) { it.copy(swipeToHidePosts = on) } },
        ),
        swipeFlag("replySwipeEnabled", SettingsCopy.REPLY_SWIPES, SwipeTarget.REPLY, vibrate = false),
        swipeFlag("replySwipeVibrate", SettingsCopy.REPLY_SWIPE_VIBRATE, SwipeTarget.REPLY, vibrate = true),
    )

private fun swipeFlag(
    id: String,
    label: SettingsCopy,
    target: SwipeTarget,
    vibrate: Boolean,
): ToggleSpec =
    toggleWith(
        id,
        SettingsSection.READING,
        label,
        "swipeSettings",
        read = { settings ->
            val sequential = settings.swipeSettings.surface(target).sequential
            if (vibrate) sequential.vibrate else sequential.enabled
        },
        write = { settings, on ->
            patchSwipe(settings) { swipe ->
                swipe.sequential(target) { set -> set.flag(vibrate, on) }
            }
        },
    )

private fun SequentialSwipeSet.flag(
    vibrate: Boolean,
    on: Boolean,
): SequentialSwipeSet = if (vibrate) copy(vibrate = on) else copy(enabled = on)

private fun threadToggles(): List<ToggleSpec> =
    listOf(
        toggle(
            "autoScrollToLastSeen",
            SettingsSection.READING,
            SettingsCopy.AUTO_SCROLL,
            "autoScrollToLastSeen",
            read = { it.autoScrollToLastSeen },
            write = { setAutoScrollToLastSeen(it) },
        ),
        toggle(
            "showStickyThreads",
            SettingsSection.READING,
            SettingsCopy.STICKY_THREADS,
            "showStickyThreads",
            read = { it.showStickyThreads },
            write = { setShowStickyThreads(it) },
        ),
        toggle(
            "openThreadComments",
            SettingsSection.READING,
            SettingsCopy.OPEN_COMMENTS,
            "openThreadComments",
            read = { it.openThreadComments },
            write = { setOpenThreadComments(it) },
        ),
        toggle(
            "collectionNewestFirst",
            SettingsSection.READING,
            SettingsCopy.NEWEST_FIRST,
            "collectionNewestFirst",
            read = { it.collectionNewestFirst },
            write = { setCollectionNewestFirst(it) },
        ),
        threadFlag("highlightNewReplies", SettingsCopy.HIGHLIGHT_NEW) { copy(highlightNewReplies = it) },
        threadFlag("newReplyBackground", SettingsCopy.NEW_BACKGROUND) { copy(newReplyBackground = it) },
        threadFlag("markOpReplies", SettingsCopy.MARK_OP) { copy(markOpReplies = it) },
        threadFlag("colorfulIndents", SettingsCopy.COLORFUL_INDENTS) { copy(colorfulIndents = it) },
        threadFlag("quotePreviews", SettingsCopy.QUOTE_PREVIEWS) { copy(quotePreviews = it) },
        threadFlag(
            "volumeKeyNavigation",
            SettingsCopy.VOLUME_KEYS,
            SettingPlatform.ANDROID,
        ) { copy(volumeKeyNavigation = it) },
    )

private fun threadFlag(
    id: String,
    label: SettingsCopy,
    platform: SettingPlatform = SettingPlatform.ALL,
    block: ThreadReadingSettings.(Boolean) -> ThreadReadingSettings,
): ToggleSpec =
    toggleWith(
        id,
        SettingsSection.READING,
        label,
        "threadReading",
        platform,
        read = { settings -> settings.threadReading.readFlag(id) },
        write = { settings, on -> setThreadReadingSettings(settings.threadReading.block(on)) },
    )

private fun ThreadReadingSettings.readFlag(id: String): Boolean =
    when (id) {
        "highlightNewReplies" -> highlightNewReplies
        "newReplyBackground" -> newReplyBackground
        "markOpReplies" -> markOpReplies
        "colorfulIndents" -> colorfulIndents
        "quotePreviews" -> quotePreviews
        else -> volumeKeyNavigation
    }
