package com.orbin.uisync

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.orbin.uisync.components.SyncDestination
import com.orbin.uisync.components.SyncScaffold
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Scrolls a real list inside the scaffold and checks the bottom bar hides and comes back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class BarsOnScrollUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun showFeed(hideBarsOnScroll: Boolean) {
        composeRule.setContent {
            MaterialTheme {
                SyncScaffold(
                    title = "Posts",
                    selectedDestination = SyncDestination.POSTS,
                    onSelectDestination = {},
                    hideBarsOnScroll = hideBarsOnScroll,
                ) { padding ->
                    LazyColumn(Modifier.testTag(LIST).fillMaxSize(), contentPadding = padding) {
                        items(ROWS) { Text("Row $it", Modifier.height(56.dp)) }
                    }
                }
            }
        }
    }

    private fun scroll(down: Boolean) {
        // Kept clear of the bars themselves, which sit over the list's ends.
        composeRule.onNodeWithTag(LIST).performTouchInput {
            if (down) {
                swipeUp(startY = height * 0.7f, endY = height * 0.3f)
            } else {
                swipeDown(startY = height * 0.3f, endY = height * 0.5f)
            }
        }
        composeRule.mainClock.advanceTimeBy(SETTLE_MS)
        composeRule.waitForIdle()
    }

    @Test
    fun theBottomBarHidesWhileScrollingDownAndReturnsOnScrollUp() {
        showFeed(hideBarsOnScroll = true)
        composeRule.onNodeWithText(BAR_LABEL).assertIsDisplayed()
        scroll(down = true)
        composeRule.onNodeWithText(BAR_LABEL).assertDoesNotExist()
        scroll(down = false)
        composeRule.onNodeWithText(BAR_LABEL).assertIsDisplayed()
    }

    @Test
    fun withTheOptionOffTheBarsStayPut() {
        showFeed(hideBarsOnScroll = false)
        scroll(down = true)
        composeRule.onNodeWithText(BAR_LABEL).assertIsDisplayed()
    }

    private companion object {
        const val LIST = "list"
        const val ROWS = 100
        const val SETTLE_MS = 1_000L

        // Only the bottom bar has a Boards tab.
        const val BAR_LABEL = "Boards"
    }
}
