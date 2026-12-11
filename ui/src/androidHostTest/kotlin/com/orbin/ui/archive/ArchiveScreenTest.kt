package com.orbin.ui.archive

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.orbin.core.common.result.DataError
import com.orbin.presentation.archive.ArchiveErrorKind
import com.orbin.presentation.archive.ArchiveFailure
import com.orbin.presentation.archive.ArchiveState
import com.orbin.presentation.archive.toArchiveFailure
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.UiError
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.thread.ThreadNotFoundWithArchive
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/** Archive failures use resource sentences. Exception text is not drawn. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w600dp-h640dp-mdpi")
class ArchiveScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun everyDataErrorMapsToAResourceAndExceptionTextIsNotShown() {
        val secret = "archive-secret-exception-text"
        val errors = everyDataError(secret)
        composeRule.setContent {
            OrbinTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    errors.forEach { error ->
                        ArchiveScreen(
                            state = ArchiveState.Failed(cover(error)),
                            onIntent = {},
                            onClose = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(secret, substring = true).assertCountEquals(0)
        errors.forEach { error ->
            if (secret !in error.message) {
                composeRule.onAllNodesWithText(error.message, substring = true).assertCountEquals(0)
            }
            val sentence = expected(cover(error))
            composeRule.onAllNodesWithText(sentence, substring = true).assertCountEquals(1)
        }
    }

    @Test
    fun aRateLimitMeasuredInHoursUsesTheHoursSentence() {
        composeRule.setContent {
            OrbinTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    ArchiveScreen(
                        state =
                            ArchiveState.Failed(
                                ArchiveFailure(ArchiveErrorKind.RateLimited, retryAfterSeconds = 60L * 60L),
                            ),
                        onIntent = {},
                        onClose = {},
                    )
                    ArchiveScreen(
                        state =
                            ArchiveState.Failed(
                                ArchiveFailure(ArchiveErrorKind.RateLimited, retryAfterSeconds = 90L * 60L),
                            ),
                        onIntent = {},
                        onClose = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("The archive asked for a wait of about 1 hour.").assertExists()
        composeRule.onNodeWithText("The archive asked for a wait of about 2 hours.").assertExists()
    }

    @Test
    fun pressingBackSendsClose() {
        val intents = mutableListOf<ThreadIntent>()
        composeRule.setContent {
            OrbinTheme {
                ThreadNotFoundWithArchive(
                    title = "Gone",
                    threadState =
                        ScreenState.Failed(
                            UiError(MessageKey.ERROR_NOT_FOUND_TITLE, MessageKey.ERROR_NOT_FOUND_DETAIL),
                        ),
                    archiveState = ArchiveState.Offer(hostName = "4plebs"),
                    onThread = { intents += it },
                    onArchive = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription("Back").performClick()
        assertEquals(ThreadIntent.Close, intents.single())
    }
}

private fun expected(failure: ArchiveFailure): String =
    when (failure.kind) {
        ArchiveErrorKind.Offline -> "The archive didn't answer."
        ArchiveErrorKind.Timeout -> "The archive took too long to answer."
        ArchiveErrorKind.NotFound -> "No archived copy was found."
        ArchiveErrorKind.RateLimited ->
            if (failure.retryAfterSeconds != null) {
                "The archive asked for a wait of about 1 minute."
            } else {
                "The archive asked for a wait before another request."
            }
        ArchiveErrorKind.Server ->
            if (failure.statusCode != null) {
                "The archive could not return the thread. Status ${failure.statusCode}."
            } else {
                "The archive could not return the thread."
            }
        ArchiveErrorKind.Parse -> "The archive response could not be read."
        ArchiveErrorKind.Unknown -> "The archived copy could not be loaded."
        ArchiveErrorKind.Disabled -> "Archived copies are turned off."
    }

private fun everyDataError(secret: String): List<DataError> =
    listOf(
        DataError.Offline(IllegalStateException(secret)),
        DataError.Timeout(IllegalStateException(secret)),
        DataError.NotFound(detail = secret, cause = IllegalStateException(secret)),
        DataError.RateLimited(retryAfterSeconds = 12),
        DataError.Server(code = 503, cause = IllegalStateException(secret)),
        DataError.Parse(IllegalStateException(secret)),
        DataError.Unknown(IllegalStateException(secret)),
        DataError.Disabled(),
    )

/** Exhaustive on purpose: a new [DataError] fails compilation here and in [com.orbin.presentation.archive.toArchiveFailure]. */
private fun cover(error: DataError): ArchiveFailure =
    when (error) {
        is DataError.Offline -> error.toArchiveFailure()
        is DataError.Timeout -> error.toArchiveFailure()
        is DataError.NotFound -> error.toArchiveFailure()
        is DataError.RateLimited -> error.toArchiveFailure()
        is DataError.Server -> error.toArchiveFailure()
        is DataError.Parse -> error.toArchiveFailure()
        is DataError.Unknown -> error.toArchiveFailure()
        is DataError.Disabled -> error.toArchiveFailure()
    }
