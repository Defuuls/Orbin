package com.orbin.presentation.settings

import com.orbin.core.model.POST_FILTER_PATTERN_MAX_LENGTH
import com.orbin.core.model.PostFilterAction
import com.orbin.core.model.PostFilterField
import com.orbin.core.model.PostFilterKind
import com.orbin.core.model.PostFilterPatternRejection
import com.orbin.core.model.PostFilterRule
import com.orbin.core.model.PostFilterTarget
import com.orbin.presentation.runOnMain
import com.orbin.presentation.state.ScreenState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PostFilterEditorTest {
    @Test
    fun eachRejectionReasonIsExposedWithoutEngineText() {
        assertEquals(
            PostFilterPatternRejection.TOO_LONG,
            rejectedReason("a".repeat(POST_FILTER_PATTERN_MAX_LENGTH + 1), regex = false),
        )
        assertEquals(PostFilterPatternRejection.RUNAWAY, rejectedReason("(a+)+", regex = true))
        assertEquals(PostFilterPatternRejection.INVALID_REGEX, rejectedReason("(", regex = true))
        assertEquals(PostFilterPatternRejection.entries.toSet().size, 3)
        assertIs<PostFilterPatternState.Accepted>(assessPostFilterPattern("(cat|dog)?", regex = true))
        assertIs<PostFilterPatternState.Accepted>(assessPostFilterPattern("(cat|dog){0,1}", regex = true))
        assertIs<PostFilterPatternState.Accepted>(assessPostFilterPattern("(a+)+", regex = false))
        assertIs<PostFilterPatternState.Accepted>(assessPostFilterPattern("(ab)+", regex = true))
        assertIs<PostFilterPatternState.Accepted>(assessPostFilterPattern("a+b+", regex = true))
        assertEquals(PostFilterPatternRejection.RUNAWAY, rejectedReason("(a|aa)*", regex = true))
        assertIs<PostFilterPatternState.Accepted>(
            assessPostFilterPattern("a".repeat(POST_FILTER_PATTERN_MAX_LENGTH), regex = true),
        )
        assertEquals(
            PostFilterPatternRejection.TOO_LONG,
            rejectedReason("a".repeat(POST_FILTER_PATTERN_MAX_LENGTH + 1), regex = true),
        )
    }

    @Test
    fun anInvalidPatternBecomesRejectedWithoutEngineText() {
        val failure = runCatching { Regex("(") }.exceptionOrNull()
        assertNotNull(failure)
        val raw = listOfNotNull(failure.message, failure.toString()).filter { it.isNotBlank() }
        assertTrue(raw.isNotEmpty())
        val page = postFilterEditorPage(emptyList(), PostFilterEditorDraft(text = "(", regex = true))
        val state = page.draftState
        assertIs<PostFilterPatternState.Rejected>(state)
        assertEquals(PostFilterPatternRejection.INVALID_REGEX, state.reason)
        val visible = page.visibleText()
        raw.forEach { engine ->
            visible.forEach { sentence -> assertFalse(sentence.contains(engine), sentence) }
        }
        assertFalse(visible.any { "Exception" in it })
    }

    @Test
    fun aPaddedDraftIsValidatedAndSavedAsTheTrimmedPattern() {
        val runaway = PostFilterEditorDraft(text = "  (a+)+  ", regex = true)
        val state = postFilterEditorPage(emptyList(), runaway).draftState
        assertIs<PostFilterPatternState.Rejected>(state)
        assertEquals(PostFilterPatternRejection.RUNAWAY, state.reason)
        assertEquals("(a+)+", postFilterRulesAfterSave(emptyList(), runaway)?.single()?.pattern)
        val padded = " " + "a".repeat(POST_FILTER_PATTERN_MAX_LENGTH) + " "
        val longDraft = PostFilterEditorDraft(text = padded, regex = true)
        assertIs<PostFilterPatternState.Accepted>(postFilterEditorPage(emptyList(), longDraft).draftState)
        val saved = postFilterRulesAfterSave(emptyList(), longDraft)?.single()
        assertEquals(POST_FILTER_PATTERN_MAX_LENGTH, saved?.pattern?.length)
        assertIs<PostFilterPatternState.Accepted>(assessPostFilterPattern(saved!!.pattern, regex = true))
    }

    @Test
    fun savingARejectedPatternKeepsEveryOtherFilter() {
        val kept = richRule()
        val also = PostFilterRule(PostFilterKind.TEXT, "garden")
        val existing = listOf(kept, also)
        val saved =
            postFilterRulesAfterSave(
                existing,
                PostFilterEditorDraft(text = " (", regex = true, action = PostFilterAction.HIGHLIGHT),
            )
        assertNotNull(saved)
        assertEquals(3, saved.size)
        assertSame(kept, saved[0])
        assertSame(also, saved[1])
        assertEquals(kept, saved[0])
        assertEquals(also, saved[1])
        val page = postFilterEditorPage(saved, PostFilterEditorDraft())
        val stored = page.rules[2]
        assertEquals("(", stored.rule.pattern)
        assertTrue(stored.rule.regex)
        assertEquals(PostFilterAction.HIGHLIGHT, stored.rule.action)
        val state = stored.state
        assertIs<PostFilterPatternState.Rejected>(state)
        assertEquals(PostFilterPatternRejection.INVALID_REGEX, state.reason)
        assertSame(kept, page.rules[0].rule)
        assertSame(also, page.rules[1].rule)
    }

    @Test
    fun aStoredRejectedPatternSurvivesLoadAndSave() =
        runOnMain {
            val kept = richRule()
            val rejected = PostFilterRule(PostFilterKind.TEXT, "(a+)+", regex = true)
            val settings = MemorySettings()
            settings.setPostFilterRules(listOf(kept, rejected))
            val loaded = settings.state.value.postFilterRules
            val opened = postFilterEditorPage(loaded, PostFilterEditorDraft())
            val flagged = opened.rules[1].state
            assertIs<PostFilterPatternState.Rejected>(flagged)
            assertEquals(PostFilterPatternRejection.RUNAWAY, flagged.reason)
            assertSame(kept, opened.rules[0].rule)
            assertSame(rejected, opened.rules[1].rule)
            val saved = postFilterRulesAfterSave(loaded, PostFilterEditorDraft(text = "garden"))
            assertNotNull(saved)
            settings.setPostFilterRules(saved)
            val again = settings.state.value.postFilterRules
            assertSame(loaded[0], again[0])
            assertSame(loaded[1], again[1])
            assertEquals("(a+)+", again[1].pattern)
            assertTrue(again[1].regex)
            val reloaded = postFilterEditorPage(again, PostFilterEditorDraft())
            assertIs<PostFilterPatternState.Rejected>(reloaded.rules[1].state)
            assertIs<PostFilterPatternState.Accepted>(reloaded.rules[2].state)
            assertEquals(kept, again[0])
        }

    @Test
    fun editingTheDraftBackToAValidPatternClearsTheMessage() {
        var draft = PostFilterEditorDraft(text = "(", regex = true)
        assertIs<PostFilterPatternState.Rejected>(postFilterEditorPage(emptyList(), draft).draftState)
        draft = reducePostFilterDraft(draft, PostFilterEditorIntent.Draft("garden"))
        assertIs<PostFilterPatternState.Accepted>(postFilterEditorPage(emptyList(), draft).draftState)
    }

    @Test
    fun aBlankDraftIsNotStored() {
        val kept = richRule()
        assertNull(postFilterRulesAfterSave(listOf(kept), PostFilterEditorDraft(text = "  ")))
    }

    @Test
    fun theEditorOpensWithoutRewritingStoredRules() =
        runOnMain {
            val harness = harness()
            val kept = richRule()
            val rejected = PostFilterRule(PostFilterKind.TEXT, "(", regex = true)
            harness.settings.setPostFilterRules(listOf(kept, rejected))
            advanceUntilIdle()
            harness.model.onIntent(SettingsIntent.EditText("postFilterRules", "rewritten"))
            advanceUntilIdle()
            val stored = harness.settings.state.value.postFilterRules
            assertEquals(listOf(kept, rejected), stored)
            assertSame(kept, stored[0])
            assertSame(rejected, stored[1])
            val editor = harness.editorPage()
            val state = editor.rules[1].state
            assertIs<PostFilterPatternState.Rejected>(state)
            assertEquals(PostFilterPatternRejection.INVALID_REGEX, state.reason)
            assertFalse(editor.visibleText().any { "rewritten" in it })
        }

    @Test
    fun savingFromTheEditorStoresTheRejectionAndKeepsTheRest() =
        runOnMain {
            val harness = harness()
            val kept = richRule()
            val other = PostFilterRule(PostFilterKind.NAME, "kept", action = PostFilterAction.HIGHLIGHT)
            harness.settings.setPostFilterRules(listOf(kept, other))
            advanceUntilIdle()
            harness.model.onIntent(SettingsIntent.OpenPostFilters)
            harness.model.onIntent(SettingsIntent.PostFilter(PostFilterEditorIntent.Draft("(")))
            harness.model.onIntent(SettingsIntent.PostFilter(PostFilterEditorIntent.Regex(true)))
            advanceUntilIdle()
            assertIs<PostFilterPatternState.Rejected>(harness.editorPage().draftState)
            harness.model.onIntent(SettingsIntent.PostFilter(PostFilterEditorIntent.Save))
            advanceUntilIdle()
            val stored = harness.settings.state.value.postFilterRules
            assertEquals(3, stored.size)
            assertSame(kept, stored[0])
            assertSame(other, stored[1])
            assertEquals(kept, stored[0])
            assertEquals(other, stored[1])
            assertEquals("(", stored[2].pattern)
            assertTrue(stored[2].regex)
            val page = harness.editorPage()
            val saved = page.rules[2].state
            assertIs<PostFilterPatternState.Rejected>(saved)
            assertEquals("", page.draft)
            assertIs<PostFilterPatternState.Accepted>(page.draftState)
            harness.model.onIntent(SettingsIntent.PostFilter(PostFilterEditorIntent.Draft("garden")))
            harness.model.onIntent(SettingsIntent.PostFilter(PostFilterEditorIntent.Save))
            advanceUntilIdle()
            val after = harness.settings.state.value.postFilterRules
            assertSame(stored[0], after[0])
            assertSame(stored[1], after[1])
            assertSame(stored[2], after[2])
            assertEquals("garden", after[3].pattern)
            assertIs<PostFilterPatternState.Rejected>(harness.editorPage().rules[2].state)
        }
}

private fun rejectedReason(
    pattern: String,
    regex: Boolean,
): PostFilterPatternRejection {
    val state = assessPostFilterPattern(pattern, regex)
    assertIs<PostFilterPatternState.Rejected>(state)
    return state.reason
}

private fun PostFilterEditorPage.visibleText(): List<String> =
    buildList {
        add(draft)
        rules.forEach { row -> add(row.rule.pattern) }
    }

private fun Harness.editorPage(): PostFilterEditorPage {
    val state = model.state.value
    assertIs<ScreenState.Content<SettingsPage>>(state)
    return checkNotNull(state.data.postFilterEditor)
}

private fun richRule(): PostFilterRule =
    PostFilterRule(
        kind = PostFilterKind.NAME,
        pattern = "kept",
        regex = false,
        action = PostFilterAction.HIGHLIGHT,
        fields = setOf(PostFilterField.NAME, PostFilterField.TRIPCODE),
        boards = setOf("g", "v"),
        appliesTo = setOf(PostFilterTarget.REPLIES),
        matchCase = true,
        expiresAtMillis = 1_700_000_000_000,
        enabled = true,
    )
