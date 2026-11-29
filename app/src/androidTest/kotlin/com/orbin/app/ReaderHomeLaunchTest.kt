package com.orbin.app

import android.Manifest
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.core.view.WindowInsetsControllerCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.ProviderId
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.uinext.components.NextDestination
import com.orbin.uinext.components.OrbinNavigationTags
import com.orbin.uinext.components.ReaderAppBarTags
import com.orbin.uinext.screens.FeedPagerTags
import com.orbin.uinext.screens.ReaderFeedTags
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import javax.inject.Inject

private const val HOME_READY_TIMEOUT_MS = 20_000L

/** Starts the actual activity with persisted follows, rather than stopping at first-run setup. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ReaderHomeLaunchTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val graphResources = GraphResourcesRule()

    @get:Rule(order = 2)
    val notificationPermission: TestRule =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            TestRule { base, _ -> base }
        }

    @get:Rule(order = 3)
    val composeRule = createEmptyComposeRule()

    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var boards: BoardPreferencesRepository

    @Test
    fun initializedLaunchShowsTheReaderHomeInsteadOfAnImmersiveVideoPager() {
        hiltRule.inject()
        runBlocking {
            boards.setSubscribedBoard(ProviderId("fourchan"), BoardId("g"), true)
            settings.setOnboardingCompleted(true)
            settings.setUsePlatformNativeUi(false)
            settings.setThemeMode(AppThemeMode.LIGHT)
            settings.setCatalogMode(CatalogMode.GRID)
        }

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            // Reader Home exists while providers load or fail as well. The test must not
            // depend on a live site's catalog or wait for videos to become available.
            composeRule.waitUntil(HOME_READY_TIMEOUT_MS) {
                composeRule.onAllNodesWithTag(ReaderFeedTags.GRID).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag(ReaderFeedTags.ROOT).assertIsDisplayed()
            composeRule.onNodeWithTag(ReaderFeedTags.GRID).assertIsDisplayed()
            composeRule.onNodeWithTag(ReaderFeedTags.FOLLOWING).assertDoesNotExist()
            composeRule.onNodeWithTag(ReaderFeedTags.FOR_YOU).assertDoesNotExist()
            composeRule.onNodeWithTag(ReaderAppBarTags.BAR).assertIsDisplayed()
            // One bottom bar is the primary navigation; there is no drawer Menu.
            composeRule.onNodeWithContentDescription("Menu").assertDoesNotExist()
            listOf(NextDestination.BOARDS, NextDestination.FEED, NextDestination.LIBRARY, NextDestination.SETTINGS)
                .forEach { destination ->
                    composeRule.onNodeWithTag(OrbinNavigationTags.ENTRY + destination.name).assertIsDisplayed()
                }
            composeRule.onNodeWithTag(OrbinNavigationTags.ENTRY + NextDestination.FEED.name).assertIsSelected()
            composeRule.onNodeWithTag(FeedPagerTags.PAGER).assertDoesNotExist()
            composeRule.onNodeWithTag(FeedPagerTags.ACTIONS).assertDoesNotExist()

            scenario.onActivity { activity ->
                assertTrue(
                    "Light reader Home needs dark navigation icons over its light ground",
                    WindowInsetsControllerCompat(activity.window, activity.window.decorView)
                        .isAppearanceLightNavigationBars,
                )
            }
        }
    }
}
