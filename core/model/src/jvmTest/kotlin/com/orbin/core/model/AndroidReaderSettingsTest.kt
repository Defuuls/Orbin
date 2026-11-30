package com.orbin.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AndroidReaderSettingsTest {
    @Test
    fun defaultsMatchAFreshInstall() {
        val settings = AndroidReaderSettings()
        assertThat(settings.fontSize).isEqualTo(ReaderFontSize.NORMAL)
        assertThat(settings.expandedToolbar).isFalse()
        assertThat(settings.toolbarQuickReturn).isTrue()
        assertThat(settings.transparentStatusBar).isFalse()
        assertThat(settings.showBottomNavLabels).isTrue()
        assertThat(settings.confirmExit).isFalse()
        assertThat(settings.swipeToReturn).isFalse()
        assertThat(settings.defaultCatalogSort).isEqualTo(CatalogSort.BUMP_ORDER)
        assertThat(settings.showPostAuthor).isTrue()
        assertThat(settings.showNewReplyCount).isTrue()
        assertThat(settings.showImagePosts).isTrue()
        assertThat(settings.animateImageTransitions).isTrue()
        assertThat(settings.downloadOrganization).isEqualTo(DownloadOrganization.BY_BOARD_THEN_THREAD)
        assertThat(settings.dataSavingMode).isFalse()
        assertThat(settings.dimViewedImages).isFalse()
    }

    @Test
    fun layoutForEachViewModeReadsAndWritesItsOwnOptions() {
        var settings = AndroidReaderSettings()
        settings = settings.withLayout(SyncViewMode.COMPACT, settings.compact.copy(singleLineTitles = false))
        settings = settings.withLayout(SyncViewMode.SLIDES, settings.slides.copy(fullWidth = false))
        assertThat(settings.layoutFor(SyncViewMode.COMPACT).singleLineTitles).isFalse()
        assertThat(settings.layoutFor(SyncViewMode.SLIDES).fullWidth).isFalse()
        assertThat(settings.layoutFor(SyncViewMode.CARDS).showSaveButton).isTrue()
    }

    @Test
    fun typeFiltersHideTheMatchingKindsAndAlbumsNeedBothToggles() {
        val settings = AndroidReaderSettings(showGifPosts = false, showTextPosts = false, showAlbumPosts = false)
        assertThat(settings.allowsPost(hasMedia = true, fileCount = 1, mediaLabel = "gif")).isFalse()
        assertThat(settings.allowsPost(hasMedia = false, fileCount = 0, mediaLabel = "")).isFalse()
        assertThat(settings.allowsPost(hasMedia = true, fileCount = 3, mediaLabel = "jpg")).isFalse()
        assertThat(settings.allowsPost(hasMedia = true, fileCount = 1, mediaLabel = "jpg")).isTrue()
        assertThat(settings.allowsPost(hasMedia = true, fileCount = 1, mediaLabel = "webm")).isTrue()
    }

    @Test
    fun classifyPostMapsExtensionsAndEmptyFiles() {
        assertThat(classifyPost(hasMedia = false, fileCount = 0, mediaLabel = "")).isEqualTo(FeedPostKind.TEXT)
        assertThat(classifyPost(hasMedia = true, fileCount = 1, mediaLabel = "GIF")).isEqualTo(FeedPostKind.GIF)
        assertThat(classifyPost(hasMedia = true, fileCount = 2, mediaLabel = "webm")).isEqualTo(FeedPostKind.VIDEO)
        assertThat(classifyPost(hasMedia = true, fileCount = 4, mediaLabel = "jpg")).isEqualTo(FeedPostKind.ALBUM)
        assertThat(classifyPost(hasMedia = true, fileCount = 1, mediaLabel = "png")).isEqualTo(FeedPostKind.IMAGE)
    }

    @Test
    fun dataSavingOverridesSharpPreviewsWithoutChangingTheStoredChoice() {
        val settings =
            AppSettings(
                sharpPreviews = SharpPreviewsMode.ALWAYS,
                androidReader = AndroidReaderSettings(dataSavingMode = true),
            )
        assertThat(settings.effectiveSharpPreviews).isEqualTo(SharpPreviewsMode.NEVER)
        assertThat(settings.sharpPreviews).isEqualTo(SharpPreviewsMode.ALWAYS)
    }

    @Test
    fun nsfwRecentsHidingAppliesOnlyWhenNsfwBoardsCanShow() {
        val hiding = AppSettings(androidReader = AndroidReaderSettings(hideNsfwInRecents = true))
        assertThat(hiding.copy(hideNsfwBoards = false).secureRecentsForNsfw).isTrue()
        assertThat(hiding.copy(hideNsfwBoards = true).secureRecentsForNsfw).isFalse()
        assertThat(AppSettings().secureRecentsForNsfw).isFalse()
    }
}
