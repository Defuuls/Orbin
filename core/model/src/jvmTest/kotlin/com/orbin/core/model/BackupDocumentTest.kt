package com.orbin.core.model

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import org.junit.Test

/**
 * A backup is only worth writing if it restores faithfully, and it has to survive the app version
 * moving underneath it — the whole point is importing into a *different* install than exported it.
 */
class BackupDocumentTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    private val populated =
        BackupDocument(
            exportedAt = "2026-08-04T12:00:00Z",
            exportedByAppVersion = "59-Betelgeuse",
            settings =
                AppSettings(
                    themeMode = AppThemeMode.DARK,
                    activeProviderId = "vichan",
                    openThreadComments = true,
                ),
            subscribedBoards = listOf(BackupBoardRef("vichan", "g"), BackupBoardRef("lynxchan", "tech")),
            favoriteBoards = listOf(BackupBoardRef("vichan", "a")),
            bookmarks =
                listOf(
                    BackupBookmark(
                        providerId = "vichan",
                        boardId = "g",
                        threadId = 123_456L,
                        title = "Daily programming thread",
                        thumbnailUrl = "https://example.invalid/thumb.jpg",
                        createdAtMillis = 1_770_000_000_000L,
                        isWatched = true,
                        lastSeenReplyCount = 42,
                    ),
                    BackupBookmark(providerId = "lynxchan", boardId = "tech", threadId = 99L),
                ),
        )

    @Test
    fun roundTripsWithoutLosingAnything() {
        val restored = json.decodeFromString(BackupDocument.serializer(), encode(populated))

        assertThat(restored).isEqualTo(populated)
    }

    @Test
    fun everySettingSurvivesTheRoundTrip() {
        val restored = json.decodeFromString(BackupDocument.serializer(), encode(populated))

        // Guards against a field being added to AppSettings but dropped from the backup format.
        assertThat(restored.settings).isEqualTo(populated.settings)
    }

    /** A backup from a newer build must still import, minus whatever this build cannot model. */
    @Test
    fun unknownFieldsFromANewerBuildAreIgnored() {
        val withExtras =
            """
            {
              "formatVersion": 1,
              "exportedAt": "2026-08-04T12:00:00Z",
              "settings": { "amoled": true, "somethingAddedLater": "surprise" },
              "subscribedBoards": [ { "providerId": "vichan", "boardId": "g" } ],
              "aWholeNewSection": [ 1, 2, 3 ]
            }
            """.trimIndent()

        val restored = json.decodeFromString(BackupDocument.serializer(), withExtras)

        assertThat(restored.settings.amoled).isTrue()
        assertThat(restored.subscribedBoards).containsExactly(BackupBoardRef("vichan", "g"))
    }

    /** personalizedHomeFeed was retired; backups exported while it existed must still import. */
    @Test
    fun aBackupCarryingTheRetiredPersonalizedFeedSettingStillImports() {
        val older =
            """
            {
              "exportedAt": "2026-08-04T12:00:00Z",
              "settings": { "personalizedHomeFeed": false, "hideNsfwBoards": true }
            }
            """.trimIndent()

        val restored = json.decodeFromString(BackupDocument.serializer(), older)

        // The removed NSFW hide switch in an older backup is ignored.
        assertThat(restored.settings).isEqualTo(AppSettings.Default)
    }

    /** Preferences removed as dead weight must not stop an older backup from restoring. */
    @Test
    fun aBackupCarryingRetiredMediaAndThemeSettingsStillImports() {
        val older =
            """
            {
              "exportedAt": "2026-09-01T12:00:00Z",
              "settings": {
                "platformTheme": "IOS",
                "dynamicColor": false,
                "autoplayVideos": true,
                "autoplayVideosInFeed": true,
                "preloadImages": false,
                "preloadOption": "ALL",
                "preloadThrottleMode": "UNLIMITED",
                "feedRefreshInterval": "FIVE_MINUTES",
                "disableOcspChecking": true,
                "amoled": true
              }
            }
            """.trimIndent()

        val restored = json.decodeFromString(BackupDocument.serializer(), older)

        assertThat(restored.settings).isEqualTo(AppSettings.Default.copy(amoled = true))
    }

    /** A backup from an older build must import too, defaulting anything it predates. */
    @Test
    fun missingFieldsFallBackToDefaults() {
        val minimal = """{ "exportedAt": "2026-08-04T12:00:00Z" }"""

        val restored = json.decodeFromString(BackupDocument.serializer(), minimal)

        assertThat(restored.settings).isEqualTo(AppSettings.Default)
        assertThat(restored.subscribedBoards).isEmpty()
        assertThat(restored.formatVersion).isEqualTo(BackupDocument.CURRENT_FORMAT_VERSION)
    }

    @Test
    fun backupsBeforeTheChatButtonPreferenceDefaultToVideos() {
        val older = """{ "settings": { "themeMode": "DARK" } }"""

        val restored = json.decodeFromString(BackupDocument.serializer(), older).settings

        assertThat(restored.openThreadComments).isFalse()
        assertThat(restored.themeMode).isEqualTo(AppThemeMode.DARK)
    }

    /** Archive choices and anything an archive returned are not a backup, even if a file names them. */
    @Test
    fun deletedThreadArchiveDataIsLeftOutOfABackup() {
        val withArchives =
            """
            {
              "exportedAt": "2026-12-09T00:00:00Z",
              "deletedThreadArchives": ["desuarchive.org", "archived.moe", "archive.4plebs.org"],
              "archiveLookup": { "host": "desuarchive.org", "board": "g", "thread": 1 },
              "settings": {
                "amoled": true,
                "deletedThreadArchiveEnabled": ["4plebs"],
                "deletedThreadArchives": { "desuarchive.org": true }
              }
            }
            """.trimIndent()

        val restored = json.decodeBackupDocument(withArchives)

        assertThat(restored).isEqualTo(
            BackupDocument(
                exportedAt = "2026-12-09T00:00:00Z",
                settings = AppSettings(amoled = true),
            ),
        )
        val encoded = encode(restored)
        assertThat(encoded).doesNotContain("desuarchive.org")
        assertThat(encoded).doesNotContain("archived.moe")
        assertThat(encoded).doesNotContain("archive.4plebs.org")
        assertThat(encoded).doesNotContain("deletedThreadArchive")
        assertThat(encoded).doesNotContain("archiveLookup")
        assertThat(BACKUP_EXCLUDED_KEYS).containsAtLeast(
            "deletedThreadArchives",
            "deletedThreadArchiveEnabled",
            "archiveLookup",
        )
    }

    @Test
    fun boardRefsKeepProviderScopeSoIdenticalBoardIdsDoNotCollide() {
        val restored = json.decodeFromString(BackupDocument.serializer(), encode(populated))

        assertThat(restored.subscribedBoards.map { it.providerId }).containsExactly("vichan", "lynxchan")
    }

    @Test
    fun bookmarksSurviveWithWatchStateAndUnreadAnchor() {
        val restored = json.decodeFromString(BackupDocument.serializer(), encode(populated))
        val watched = restored.bookmarks.single { it.isWatched }

        assertThat(restored.bookmarks).hasSize(2)
        assertThat(watched.threadId).isEqualTo(123_456L)
        assertThat(watched.lastSeenReplyCount).isEqualTo(42)
        assertThat(watched.title).isEqualTo("Daily programming thread")
    }

    /** A bookmark maps onto ThreadKey's three parts, so none of them may be dropped in transit. */
    @Test
    fun bookmarksKeepEveryPartOfTheThreadKey() {
        val restored = json.decodeFromString(BackupDocument.serializer(), encode(populated))

        assertThat(restored.bookmarks.map { Triple(it.providerId, it.boardId, it.threadId) })
            .containsExactly(
                Triple("vichan", "g", 123_456L),
                Triple("lynxchan", "tech", 99L),
            )
    }

    /** Bookmarks arrived after the first format version, so older files simply have none. */
    @Test
    fun aBackupWithoutBookmarksStillImports() {
        val noBookmarks = """{ "exportedAt": "2026-08-04T12:00:00Z", "formatVersion": 1 }"""

        val restored = json.decodeFromString(BackupDocument.serializer(), noBookmarks)

        assertThat(restored.bookmarks).isEmpty()
    }

    private fun encode(document: BackupDocument): String = json.encodeToString(BackupDocument.serializer(), document)
}
