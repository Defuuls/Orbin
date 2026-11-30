package com.orbin.uinext.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * How [ThreadScreen] marks posts. The defaults draw the thread exactly as before, so a host that
 * provides nothing keeps today's look; the Android reader provides its reading settings here.
 */
@Immutable
data class ThreadReadingStyle(
    /** A dot in the header of every reply that is new since the last visit. */
    val newReplyDot: Boolean = false,
    /** Tint the background of new replies. */
    val newReplyBackground: Boolean = true,
    /** Show the OP badge on replies by the thread's original poster, not only the opening post. */
    val markOpReplies: Boolean = false,
    /** One indent line colour per reply depth (cycled); empty keeps the single quote-link colour. */
    val indentColors: List<Color> = emptyList(),
) {
    companion object {
        /** Distinct hues for depth 1, 2, 3… that read on light, dark and black backgrounds. */
        val ColorfulIndents: List<Color> =
            listOf(
                Color(0xFF3B82F6),
                Color(0xFF22A06B),
                Color(0xFFE5A50A),
                Color(0xFFE5484D),
                Color(0xFF8E4EC6),
                Color(0xFF12A5B0),
            )
    }
}

/** The colour of a reply's indent line at [depth] (1 for a direct reply), or [fallback]. */
fun ThreadReadingStyle.indentColor(
    depth: Int,
    fallback: Color,
): Color = if (indentColors.isEmpty() || depth <= 0) fallback else indentColors[(depth - 1) % indentColors.size]

/** Which replies the thread shows, picked from the comment navigation bar. */
enum class ThreadPostFilter(
    val label: String,
) {
    ALL("All replies"),
    OP_ONLY("OP only"),
    NEW_ONLY("New only"),
    ;

    /** Whether a post stays visible. The opening post always does, so the thread keeps its header. */
    fun keeps(
        isOpeningPost: Boolean,
        byOriginalPoster: Boolean,
        unseen: Boolean,
    ): Boolean =
        when (this) {
            ALL -> true
            OP_ONLY -> isOpeningPost || byOriginalPoster
            NEW_ONLY -> isOpeningPost || unseen
        }
}

/**
 * Whether [post] was written by the poster of [opening]. Boards with poster IDs compare the IDs;
 * otherwise a matching tripcode counts. Anonymous posts without either can't be attributed.
 */
fun postedByOriginalPoster(
    opening: Post?,
    post: Post,
): Boolean {
    if (opening == null || opening.id == post.id) return false
    val opId = opening.posterId
    val id = post.posterId
    val opTrip = opening.posterTripcode
    val trip = post.posterTripcode
    return when {
        !opId.isNullOrBlank() && !id.isNullOrBlank() -> opId == id
        !opTrip.isNullOrBlank() && !trip.isNullOrBlank() -> opTrip == trip
        else -> false
    }
}

/** The posts [filter] keeps, flattened to one level so filtered replies don't float at odd depths. */
fun List<Post>.filteredForReading(
    filter: ThreadPostFilter,
    opening: Post?,
): List<Post> =
    if (filter == ThreadPostFilter.ALL) {
        this
    } else {
        filter { post ->
            filter.keeps(
                isOpeningPost = post.id == opening?.id,
                byOriginalPoster = postedByOriginalPoster(opening, post),
                unseen = post.unseen,
            )
        }.map { it.copy(depth = 0) }
    }

/**
 * The index in [posts] to step to from the post at [current], or null when there is none.
 * Unfiltered threads step between top-level posts; filtered ones step post by post.
 */
fun readingStepTarget(
    posts: List<Post>,
    current: Int,
    direction: Int,
    topLevelOnly: Boolean,
): Int? {
    fun eligible(index: Int) = !topLevelOnly || posts[index].depth == 0
    return if (direction > 0) {
        ((current + 1)..posts.lastIndex).firstOrNull(::eligible)
    } else {
        (minOf(current, posts.size) - 1 downTo 0).firstOrNull(::eligible)
    }
}

/**
 * Shared state between a host and [ThreadScreen]: the active [filter], the quote previews being
 * shown (a stack, so a quote inside a preview opens another one), and a step function the screen
 * registers so the host's controls and the volume keys can move between posts.
 */
@Stable
class ThreadReadingController {
    var filter by mutableStateOf(ThreadPostFilter.ALL)
    var previewStack by mutableStateOf(emptyList<String>())
        private set
    internal var stepper: ((Int) -> Boolean)? = null

    fun preview(postId: String) {
        previewStack = previewStack + postId
    }

    fun closePreview() {
        previewStack = previewStack.dropLast(1)
    }

    fun clearPreviews() {
        previewStack = emptyList()
    }

    /** Steps to the next ([direction] > 0) or previous post; false when the screen can't. */
    fun step(direction: Int): Boolean = stepper?.invoke(direction) ?: false
}

/** Wraps each post row, for example in a swipe gesture. Hosts that provide none get plain rows. */
fun interface ThreadRowDecorator {
    @Composable
    fun Decorate(
        post: Post,
        content: @Composable () -> Unit,
    )
}

val LocalThreadReadingStyle = staticCompositionLocalOf { ThreadReadingStyle() }
val LocalThreadReadingController = staticCompositionLocalOf<ThreadReadingController?> { null }
val LocalThreadRowDecorator = staticCompositionLocalOf<ThreadRowDecorator?> { null }

/**
 * Called with a post number when a quote or backlink is tapped. Returns true when it handled the
 * tap (for example by opening a preview), so the default jump is skipped.
 */
val LocalQuoteClickInterceptor = staticCompositionLocalOf<((String) -> Boolean)?> { null }
