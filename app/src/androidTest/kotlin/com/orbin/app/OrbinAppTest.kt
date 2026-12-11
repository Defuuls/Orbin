package com.orbin.app

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.orbin.app.redesign.AppServices
import com.orbin.domain.bookmarks.BookmarkStatusRefresher
import com.orbin.domain.repository.DownloadRepository
import com.orbin.graph.SharedGraph
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import javax.inject.Inject

private const val READY_TIMEOUT_MS = 20_000L

/**
 * A launch smoke test for the whole app.
 *
 * This is the only test that exercises the real dependency graph — Hilt, the database, the provider
 * registry and the navigation host all have to construct for `MainActivity` to render anything.
 * Wiring mistakes that are invisible to unit tests and to compilation show up here as a blank
 * screen or a crash on launch.
 *
 * It asserts on the first-run screen, which is what a fresh settings store produces and which needs
 * no network to draw.
 *
 * **This test was disabled twice, for two different reasons, and both are now gone.**
 *
 * The first was the launcher-alias writes. `MainActivity` applied the selected app icon on every
 * start; a fresh install always wrote, because it reports `COMPONENT_ENABLED_STATE_DEFAULT` rather
 * than `ENABLED`; PackageManager broadcast the change; and the activity went down with it, behind
 * a `PackageUpdatedTask` in the log. Selectable app icons have since been removed, and a CI run
 * confirmed the broadcast is gone with them.
 *
 * The test still failed, on API 35 only, which is what identified the second: the runtime
 * notification-permission request. `MainActivity` asks for `POST_NOTIFICATIONS` as soon as it is
 * ready, the system dialog opens over it, and the activity is paused about 50ms after its first
 * frame — after which there is no Compose hierarchy for the test to query, which is why it failed
 * in under a second rather than at its 20-second timeout. `POST_NOTIFICATIONS` did not exist
 * before API 33, so the API 31 run passed on the same commit; that split is what named the cause.
 *
 * Granting the permission before the activity launches is the fix. It changes no production
 * behaviour — a real first launch still asks — and it is why the rules below are ordered: the
 * grant has to wrap the Compose rule, because that rule is what starts the activity.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class OrbinAppTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    /**
     * Granted before the activity starts, so the request `MainActivity` makes when it becomes
     * ready resolves without a dialog. A no-op below API 33, where the permission does not exist
     * and asking the platform to grant it would throw.
     */
    @get:Rule(order = 1)
    val graphResources = GraphResourcesRule()

    @get:Rule(order = 2)
    val notificationPermissionRule: TestRule =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            TestRule { base, _ -> base }
        }

    @get:Rule(order = 3)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var appServices: AppServices

    @Inject
    lateinit var graph: SharedGraph

    @Inject
    lateinit var downloads: DownloadRepository

    @Inject
    lateinit var bookmarkStatuses: BookmarkStatusRefresher

    @Test
    fun theAppLaunchesAndShowsFirstRunSetup() {
        awaitText("Your Home is empty")
        composeTestRule.onNodeWithText("Choose boards").assertExists()
        composeTestRule.onNodeWithText("Make it yours").assertExists()
    }

    /**
     * The redesigned first run offers theme and privacy once, then the board picker. Start stays
     * off until a follow is saved. The old drawer is not a way around that.
     */
    @Test
    fun firstRunFlowsThroughMultiStepSetup() {
        awaitText("Your Home is empty")
        composeTestRule.onNodeWithContentDescription("Menu").assertDoesNotExist()

        composeTestRule.onNodeWithText("Theme").performClick()
        awaitText("AMOLED")
        composeTestRule.onNodeWithTag("orbin-sheet-close").performClick()

        composeTestRule.onNodeWithText("Privacy").performClick()
        awaitText("Save browsing history")
        composeTestRule.onNodeWithTag("orbin-sheet-close").performClick()

        composeTestRule.onNodeWithText("Choose boards").performScrollTo().performClick()
        awaitText("Start")
        composeTestRule.onNodeWithText("Start").assertExists().assertIsNotEnabled()
        composeTestRule.onNodeWithContentDescription("Menu").assertDoesNotExist()
    }

    @Test
    fun aHomeShortcutCannotSkipMandatoryBoardSetup() {
        awaitText("Your Home is empty")
        val activity = composeTestRule.activity
        val launchIntent = Intent(activity.intent)

        try {
            composeTestRule.runOnUiThread {
                activity.startActivity(
                    Intent(activity, MainActivity::class.java)
                        .setAction("com.orbin.shortcut.FEED")
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                )
            }
            composeTestRule.waitUntil(timeoutMillis = READY_TIMEOUT_MS) {
                activity.intent.action == "com.orbin.shortcut.FEED"
            }
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithText("Your Home is empty").assertExists()
            composeTestRule.onNodeWithContentDescription("Menu").assertDoesNotExist()
        } finally {
            // MainActivity keeps incoming intents for recreation. ActivityScenario identifies
            // its Activity by the original launch intent and otherwise ignores teardown events.
            composeTestRule.runOnUiThread { activity.intent = launchIntent }
        }
    }

    /**
     * The redesigned screens read [AppServices], the old ones read the same objects one by one. A
     * second graph would mean a second database connection and HTTP client, so every store the
     * screens get must be the very instance the rest of the app holds.
     */
    @Test
    fun theRedesignedScreensShareTheAppsOneGraph() {
        hiltRule.inject()
        assertSame(graph, appServices.graph)
        assertSame(downloads, appServices.android.downloads)
        assertSame(bookmarkStatuses, appServices.android.bookmarkStatuses)

        val search = appServices.searchBindings()
        assertSame(graph.search, search.search)
        assertSame(graph.boards, search.boards)
        assertSame(graph.boardPreferencesRepository, search.preferences)
        assertSame(graph.settings, search.settings)
        assertSame(graph.providerRegistry, search.sites)

        val thread = appServices.threadHostBindings()
        assertSame(graph.providerRegistry, thread.sites)
        assertSame(graph.threads, thread.ports.threads)
        assertSame(graph.bookmarks, thread.ports.bookmarks)
        assertSame(graph.threadMemory, thread.ports.memory)
        assertSame(graph.history, thread.ports.history)
        assertSame(graph.savedThreads, thread.ports.savedThreads)

        val settings = appServices.settingsGraph(composeTestRule.activity)
        assertSame(graph.providerRegistry, settings.registry)
        assertSame(graph.settings, settings.stores.repository)
        assertSame(downloads, settings.stores.downloads)
        assertSame(graph.userSites, settings.stores.userSites)
        // AddSiteUseCase is the graph's one unscoped binding, by design: it holds no state, so each
        // read builds a fresh one over the same scoped registry, site store and detector. The
        // one-add-at-a-time rule lives in SiteListModel, so there is no instance to compare.
        assertSame(graph.updates, settings.stores.updates)
    }

    /**
     * MainActivity gates its content on an async readiness flag, so nothing is on screen for the
     * first frames. Waiting for the text rather than for idleness is what makes that deterministic.
     */
    private fun awaitText(text: String) {
        composeTestRule.waitUntil(READY_TIMEOUT_MS) {
            composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
