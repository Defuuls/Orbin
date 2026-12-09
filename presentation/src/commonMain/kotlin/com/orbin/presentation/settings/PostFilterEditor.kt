package com.orbin.presentation.settings

import com.orbin.core.model.POST_FILTER_PATTERN_MAX_LENGTH
import com.orbin.core.model.PostFilterAction
import com.orbin.core.model.PostFilterKind
import com.orbin.core.model.PostFilterPatternRejection
import com.orbin.core.model.PostFilterPatternValidation
import com.orbin.core.model.PostFilterRule
import com.orbin.core.model.validatePostFilterPattern

/**
 * Plain words for one rejection. The editor shows [postFilterRejectionMessage] and never the
 * regular-expression engine's own text.
 */
fun postFilterRejectionMessage(reason: PostFilterPatternRejection): String =
    when (reason) {
        PostFilterPatternRejection.TOO_LONG ->
            "This pattern is longer than $POST_FILTER_PATTERN_MAX_LENGTH characters, so it does not match."
        PostFilterPatternRejection.RUNAWAY ->
            "This pattern repeats a group that already repeats or contains a choice, so it does not match."
        PostFilterPatternRejection.INVALID_REGEX ->
            "This is not a valid regular expression, so it does not match."
    }

/** What the editor shows for one pattern. [Rejected.message] is the only sentence the screen draws. */
sealed interface PostFilterPatternState {
    data object Accepted : PostFilterPatternState

    data class Rejected(
        val reason: PostFilterPatternRejection,
        val message: String,
    ) : PostFilterPatternState
}

/** Assess [pattern] with the shared validator. A blank pattern is accepted and shows no message. */
fun assessPostFilterPattern(
    pattern: String,
    regex: Boolean,
): PostFilterPatternState {
    val validation = validatePostFilterPattern(pattern, regex)
    return when (validation) {
        PostFilterPatternValidation.Accepted -> PostFilterPatternState.Accepted
        is PostFilterPatternValidation.Rejected ->
            PostFilterPatternState.Rejected(
                reason = validation.reason,
                message = postFilterRejectionMessage(validation.reason),
            )
    }
}

/** The pattern being typed, plus the kind, action, and regular-expression switch. */
data class PostFilterEditorDraft(
    val text: String = "",
    val regex: Boolean = false,
    val kind: PostFilterKind = PostFilterKind.TEXT,
    val action: PostFilterAction = PostFilterAction.HIDE,
)

/** One stored rule and whether matching will skip it. [rule] is the stored value, unchanged. */
data class PostFilterEditorRule(
    val rule: PostFilterRule,
    val state: PostFilterPatternState,
)

/** The editor screen. Stored rules stay in [rules] even when [PostFilterEditorRule.state] is rejected. */
data class PostFilterEditorPage(
    val rules: List<PostFilterEditorRule>,
    val draft: String,
    val regex: Boolean,
    val kind: PostFilterKind,
    val action: PostFilterAction,
    val draftState: PostFilterPatternState,
)

sealed interface PostFilterEditorIntent {
    data class Draft(
        val text: String,
    ) : PostFilterEditorIntent

    data class Regex(
        val enabled: Boolean,
    ) : PostFilterEditorIntent

    data class Kind(
        val kind: PostFilterKind,
    ) : PostFilterEditorIntent

    data class Action(
        val action: PostFilterAction,
    ) : PostFilterEditorIntent

    data object Save : PostFilterEditorIntent

    data class Remove(
        val index: Int,
    ) : PostFilterEditorIntent
}

/** Project stored rules and the current draft. Rejected rules stay in the list with their reason. */
fun postFilterEditorPage(
    rules: List<PostFilterRule>,
    draft: PostFilterEditorDraft,
): PostFilterEditorPage =
    PostFilterEditorPage(
        rules = rules.map { rule -> PostFilterEditorRule(rule, assessPostFilterPattern(rule.pattern, rule.regex)) },
        draft = draft.text,
        regex = draft.regex,
        kind = draft.kind,
        action = draft.action,
        draftState = assessPostFilterPattern(draft.text, draft.regex),
    )

/** Apply a field edit. Save and remove are applied to the stored list, not to the draft text. */
fun reducePostFilterDraft(
    draft: PostFilterEditorDraft,
    intent: PostFilterEditorIntent,
): PostFilterEditorDraft =
    when (intent) {
        is PostFilterEditorIntent.Draft -> draft.copy(text = intent.text)
        is PostFilterEditorIntent.Regex -> draft.copy(regex = intent.enabled)
        is PostFilterEditorIntent.Kind -> draft.copy(kind = intent.kind)
        is PostFilterEditorIntent.Action -> draft.copy(action = intent.action)
        PostFilterEditorIntent.Save,
        is PostFilterEditorIntent.Remove,
        -> draft
    }

/**
 * Append [draft] to [rules]. A blank draft saves nothing.
 * An existing rule is left as the same instance: rejection never rewrites or drops it.
 * Returns the same list when the trimmed draft is already stored.
 */
fun postFilterRulesAfterSave(
    rules: List<PostFilterRule>,
    draft: PostFilterEditorDraft,
): List<PostFilterRule>? {
    val pattern = draft.text.trim()
    if (pattern.isEmpty()) return null
    val added =
        PostFilterRule(
            kind = draft.kind,
            pattern = pattern,
            regex = draft.regex,
            action = draft.action,
        )
    if (rules.any { it == added }) return rules
    return rules + added
}
