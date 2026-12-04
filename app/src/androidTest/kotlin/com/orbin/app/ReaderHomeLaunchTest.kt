package com.orbin.app

import android.Manifest
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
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
            settings.setThemeMode(AppThemeMode.LIGHT)
            settings.setCatalogMode(CatalogMode.GRID)
        }

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeRule.waitUntil(HOME_READY_TIMEOUT_MS) {
                composeRule.onAllNodesWithContentDescription("Open drawer").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithContentDescription("Open drawer").assertIsDisplayed()
            listOf("Home", "Saved", "Settings").forEach { label ->
                val nodes = composeRule.onAllNodesWithText(label)
                val count = nodes.fetchSemanticsNodes().size
                assertTrue("Expected $label to be displayed", (0 until count).any { nodes[it].isDisplayed() })
            }

            scenario.onActivity { activity ->
                assertTrue(
                    "Light Sync Home needs dark navigation icons over its light ground",
                    WindowInsetsControllerCompat(activity.window, activity.window.decorView)
                        .isAppearanceLightNavigationBars,
                )
            }
        }
    }
}
