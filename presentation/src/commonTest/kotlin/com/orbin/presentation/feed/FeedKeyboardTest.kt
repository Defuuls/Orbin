@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.feed

import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FeedKeyboardTest {
    @Test
    fun moveSelectionStopsAtTheFirstAndLastRow() =
        runFeed {
            val model =
                feed(
                    homeSite(
                        thread("alpha", "g", 1),
                        thread("alpha", "g", 2),
                        thread("alpha", "g", 3),
                    ),
                )
            advanceUntilIdle()
            val posts = model.shown().posts
            assertTrue(posts.size >= 2)
            model.onIntent(FeedIntent.MoveSelection(forward = true, openBeside = false))
            advanceUntilIdle()
            val firstToken = model.shown().focusToken
            assertEquals(posts.first().id, model.shown().focusId)
            model.onIntent(FeedIntent.MoveSelection(forward = false, openBeside = false))
            advanceUntilIdle()
            assertEquals(posts.first().id, model.shown().focusId)
            assertEquals(firstToken, model.shown().focusToken)
            repeat(posts.lastIndex) {
                model.onIntent(FeedIntent.MoveSelection(forward = true, openBeside = false))
            }
            advanceUntilIdle()
            val lastToken = model.shown().focusToken
            assertEquals(posts.last().id, model.shown().focusId)
            model.onIntent(FeedIntent.MoveSelection(forward = true, openBeside = false))
            advanceUntilIdle()
            assertEquals(posts.last().id, model.shown().focusId)
            assertEquals(lastToken, model.shown().focusToken)
        }
}
