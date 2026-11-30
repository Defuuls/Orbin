package com.orbin.core.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlin.math.abs

/**
 * What a swipe or long-press acts on. Feed cards and the opening post of a thread are [POST];
 * every other post inside a thread is a [REPLY].
 */
@Serializable
enum class SwipeTarget { POST, REPLY }

/**
 * The edge a row is dragged away from. [LEADING] is a drag towards the trailing edge (rightwards
 * in left-to-right layouts); platforms flip the sign of the drag offset for right-to-left layouts.
 */
@Serializable
enum class SwipeEdge { LEADING, TRAILING }

/** How far a row was dragged: past the short threshold only, or past the long one too. */
@Serializable
enum class SwipeDistance { SHORT, LONG }

/**
 * Platform-neutral colour roles for a swipe background. Each UI maps a token onto its own theme
 * (Material colour scheme on Android, SwiftUI colours on iOS); the model never names a resource.
 */
enum class SwipeColorToken { NEUTRAL, INFO, POSITIVE, WARNING, DESTRUCTIVE, ACCENT }

/**
 * Every action a swipe slot or a long-press menu can run. Orbin is a read-only imageboard reader,
 * so there is deliberately no voting, replying or account action here.
 *
 * [iconKey] is a stable, platform-neutral icon name; each UI maps it to an SF Symbol or a Material
 * icon. [targets] lists where the action makes sense; a slot holding an action outside its target
 * resolves to [NONE].
 *
 * Unknown names (for example written by a newer build) decode to [NONE] instead of failing, so a
 * downgrade never wipes the rest of the user's swipe settings.
 */
@Serializable(with = SwipeActionSerializer::class)
enum class SwipeAction(
    val label: String,
    val iconKey: String,
    val colorToken: SwipeColorToken,
    val targets: Set<SwipeTarget>,
) {
    NONE("None", "none", SwipeColorToken.NEUTRAL, setOf(SwipeTarget.POST, SwipeTarget.REPLY)),
    WATCH("Watch", "watch", SwipeColorToken.INFO, setOf(SwipeTarget.POST, SwipeTarget.REPLY)),
    SAVE("Save", "save", SwipeColorToken.POSITIVE, setOf(SwipeTarget.POST, SwipeTarget.REPLY)),
    HIDE("Hide", "hide", SwipeColorToken.DESTRUCTIVE, setOf(SwipeTarget.POST, SwipeTarget.REPLY)),
    COLLAPSE("Collapse", "collapse", SwipeColorToken.NEUTRAL, setOf(SwipeTarget.REPLY)),
    SHARE("Share", "share", SwipeColorToken.ACCENT, setOf(SwipeTarget.POST, SwipeTarget.REPLY)),
    OPEN_MEDIA("Open media", "media", SwipeColorToken.ACCENT, setOf(SwipeTarget.POST, SwipeTarget.REPLY)),
    COPY_LINK("Copy link", "link", SwipeColorToken.NEUTRAL, setOf(SwipeTarget.POST, SwipeTarget.REPLY)),
    COPY_TEXT("Copy text", "text", SwipeColorToken.NEUTRAL, setOf(SwipeTarget.POST, SwipeTarget.REPLY)),
    MARK_READ("Mark read", "mark_read", SwipeColorToken.INFO, setOf(SwipeTarget.POST)),
    FILTER_POSTER_ID("Filter poster ID", "filter", SwipeColorToken.WARNING, setOf(SwipeTarget.POST, SwipeTarget.REPLY)),
    OPEN_IN_BROWSER("Open in browser", "browser", SwipeColorToken.NEUTRAL, setOf(SwipeTarget.POST, SwipeTarget.REPLY)),
    OPEN_BOARD("Open board", "board", SwipeColorToken.ACCENT, setOf(SwipeTarget.POST)),
    ;

    fun appliesTo(target: SwipeTarget): Boolean = target in targets

    companion object {
        /** Actions that can be put in a slot for [target], [NONE] first, for settings pickers. */
        fun choicesFor(target: SwipeTarget): List<SwipeAction> = entries.filter { it.appliesTo(target) }

        /** Decodes a persisted name, mapping unknown or missing names to [NONE]. */
        fun fromName(name: String?): SwipeAction = entries.firstOrNull { it.name == name } ?: NONE
    }
}

internal object SwipeActionSerializer : KSerializer<SwipeAction> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("com.orbin.core.model.SwipeAction", PrimitiveKind.STRING)

    override fun serialize(
        encoder: Encoder,
        value: SwipeAction,
    ) = encoder.encodeString(value.name)

    override fun deserialize(decoder: Decoder): SwipeAction = SwipeAction.fromName(decoder.decodeString())
}

/**
 * Drag distances, in platform-independent points (pt on iOS, dp on Android). [short] and [long] are
 * the two stops of an [EdgeSwipeSet]; a [SequentialSwipeSet] reaches its first action at [short]
 * and each following action [sequenceStep] further on.
 */
@Serializable
data class SwipeThresholds(
    val short: Float = DEFAULT_SHORT,
    val long: Float = DEFAULT_LONG,
    val sequenceStep: Float = DEFAULT_SEQUENCE_STEP,
) {
    companion object {
        const val DEFAULT_SHORT = 64f
        const val DEFAULT_LONG = 140f
        const val DEFAULT_SEQUENCE_STEP = 80f
        val Default = SwipeThresholds()
    }
}

/** The two ways a UI can lay swipe actions out on a row. Both draw from the same [SwipeAction]s. */
@Serializable
enum class SwipeLayout {
    /** A short and a long stop on each edge ([EdgeSwipeSet]); the iOS layout. */
    EDGE,

    /** One drag that steps through up to three actions in order ([SequentialSwipeSet]); the Android layout. */
    SEQUENTIAL,
}

/**
 * Edge layout: four slots for one [SwipeTarget], a short and a long stop on each edge.
 *
 * A long slot left at [SwipeAction.NONE] falls back to the short slot on the same edge, so a user
 * who only configures short swipes still gets that action when they drag further.
 */
@Serializable
data class EdgeSwipeSet(
    val leadingShort: SwipeAction = SwipeAction.NONE,
    val leadingLong: SwipeAction = SwipeAction.NONE,
    val trailingShort: SwipeAction = SwipeAction.NONE,
    val trailingLong: SwipeAction = SwipeAction.NONE,
) {
    /** The raw slot value, without fallback or target checks. */
    fun slot(
        edge: SwipeEdge,
        distance: SwipeDistance,
    ): SwipeAction =
        when (edge) {
            SwipeEdge.LEADING -> if (distance == SwipeDistance.SHORT) leadingShort else leadingLong
            SwipeEdge.TRAILING -> if (distance == SwipeDistance.SHORT) trailingShort else trailingLong
        }

    /** Returns a copy with one slot replaced. */
    fun with(
        edge: SwipeEdge,
        distance: SwipeDistance,
        action: SwipeAction,
    ): EdgeSwipeSet =
        when (edge) {
            SwipeEdge.LEADING ->
                if (distance == SwipeDistance.SHORT) copy(leadingShort = action) else copy(leadingLong = action)
            SwipeEdge.TRAILING ->
                if (distance == SwipeDistance.SHORT) copy(trailingShort = action) else copy(trailingLong = action)
        }

    /** Replaces any action that does not apply to [target] with [SwipeAction.NONE]. */
    fun sanitizedFor(target: SwipeTarget): EdgeSwipeSet =
        EdgeSwipeSet(
            leadingShort = leadingShort.orNoneFor(target),
            leadingLong = leadingLong.orNoneFor(target),
            trailingShort = trailingShort.orNoneFor(target),
            trailingLong = trailingLong.orNoneFor(target),
        )

    /** The configured actions in slot order, without duplicates or [SwipeAction.NONE]. */
    fun configuredActions(): List<SwipeAction> =
        listOf(leadingShort, leadingLong, trailingShort, trailingLong).filter { it != SwipeAction.NONE }.distinct()

    /** Whether no slot can act, so UIs can skip installing a drag gesture at all. */
    val isEmpty: Boolean get() = configuredActions().isEmpty()

    companion object {
        /** Today's iOS feed swipes (the old feed "Collapse" already hid the card, so it is Hide here). */
        val PostDefault =
            EdgeSwipeSet(
                leadingShort = SwipeAction.WATCH,
                leadingLong = SwipeAction.SAVE,
                trailingShort = SwipeAction.HIDE,
                trailingLong = SwipeAction.SHARE,
            )

        /** Today's iOS thread swipes, which were fixed: watch, save, collapse, select text. */
        val ReplyDefault =
            EdgeSwipeSet(
                leadingShort = SwipeAction.WATCH,
                leadingLong = SwipeAction.SAVE,
                trailingShort = SwipeAction.COLLAPSE,
                trailingLong = SwipeAction.COPY_TEXT,
            )
    }
}

/**
 * Sequential layout: an on/off switch, an ordered list of up to [MAX_ACTIONS] actions (first,
 * second and third swipe action) that one drag steps through, and whether to vibrate each time
 * the selection changes.
 */
@Serializable
data class SequentialSwipeSet(
    val enabled: Boolean = false,
    val actions: List<SwipeAction> = emptyList(),
    val vibrate: Boolean = false,
) {
    /**
     * The actions a UI should offer for [target], in order: [SwipeAction.NONE], duplicates and
     * actions that don't apply are dropped, and at most [MAX_ACTIONS] are kept. Empty when off.
     */
    fun activeActions(target: SwipeTarget): List<SwipeAction> =
        if (enabled) {
            actions.filter { it != SwipeAction.NONE && it.appliesTo(target) }.distinct().take(MAX_ACTIONS)
        } else {
            emptyList()
        }

    /** A copy with [actions] cleaned the same way as [activeActions], keeping the switch states. */
    fun sanitizedFor(target: SwipeTarget): SequentialSwipeSet =
        copy(actions = copy(enabled = true).activeActions(target))

    companion object {
        const val MAX_ACTIONS = 3

        /** Off by default: today Android posts only have the separate swipe-to-hide. */
        val PostDefault = SequentialSwipeSet(actions = listOf(SwipeAction.WATCH, SwipeAction.SAVE, SwipeAction.SHARE))

        /** Off by default: Android replies have no swipe today. */
        val ReplyDefault =
            SequentialSwipeSet(actions = listOf(SwipeAction.COLLAPSE, SwipeAction.COPY_TEXT, SwipeAction.SHARE))
    }
}

/** Both swipe layouts for one surface (posts or replies). Each platform reads the layout it uses. */
@Serializable
data class SurfaceSwipeSettings(
    val edge: EdgeSwipeSet = EdgeSwipeSet(),
    val sequential: SequentialSwipeSet = SequentialSwipeSet(),
)

/**
 * The user's swipe configuration: separate [posts] and [replies] surfaces, each holding both
 * layouts, plus the stand-alone swipe-to-hide switch for posts and the drag thresholds.
 */
@Serializable
data class SwipeSettings(
    val posts: SurfaceSwipeSettings =
        SurfaceSwipeSettings(edge = EdgeSwipeSet.PostDefault, sequential = SequentialSwipeSet.PostDefault),
    val replies: SurfaceSwipeSettings =
        SurfaceSwipeSettings(edge = EdgeSwipeSet.ReplyDefault, sequential = SequentialSwipeSet.ReplyDefault),
    /** Swipe a post away to hide it, separate from the sequential actions. On today on Android. */
    val swipeToHidePosts: Boolean = true,
    val thresholds: SwipeThresholds = SwipeThresholds.Default,
) {
    fun surface(target: SwipeTarget): SurfaceSwipeSettings =
        when (target) {
            SwipeTarget.POST -> posts
            SwipeTarget.REPLY -> replies
        }

    /** Returns a copy with [target]'s surface replaced. */
    fun withSurface(
        target: SwipeTarget,
        surface: SurfaceSwipeSettings,
    ): SwipeSettings =
        when (target) {
            SwipeTarget.POST -> copy(posts = surface)
            SwipeTarget.REPLY -> copy(replies = surface)
        }

    /** The edge set for [target], with actions that don't apply to it cleared. */
    fun edgeSet(target: SwipeTarget): EdgeSwipeSet = surface(target).edge.sanitizedFor(target)

    /** The sequential set for [target], with its action list cleaned. */
    fun sequentialSet(target: SwipeTarget): SequentialSwipeSet = surface(target).sequential.sanitizedFor(target)

    /** See [resolveSwipe]; edge layout. */
    fun resolveEdge(
        target: SwipeTarget,
        edge: SwipeEdge,
        distance: SwipeDistance,
    ): SwipeAction = resolveSwipe(edgeSet(target), edge, distance)

    /** See [resolveSwipeOffset]; edge layout. */
    fun resolveEdgeOffset(
        target: SwipeTarget,
        offset: Float,
    ): SwipeAction = resolveSwipeOffset(edgeSet(target), offset, thresholds)

    /** See [resolveSequentialSwipe]; sequential layout. */
    fun resolveSequential(
        target: SwipeTarget,
        stage: Int,
    ): SwipeAction = resolveSequentialSwipe(surface(target).sequential, target, stage)

    /** See [resolveSequentialOffset]; sequential layout. */
    fun resolveSequentialOffset(
        target: SwipeTarget,
        offset: Float,
    ): SwipeAction = resolveSequentialOffset(surface(target).sequential, target, offset, thresholds)

    /** The long-press menu for [target], led by the actions configured in [layout]. */
    fun longPressMenu(
        target: SwipeTarget,
        layout: SwipeLayout,
    ): List<SwipeAction> =
        longPressMenuActions(
            target,
            when (layout) {
                SwipeLayout.EDGE -> edgeSet(target).configuredActions()
                SwipeLayout.SEQUENTIAL -> surface(target).sequential.copy(enabled = true).activeActions(target)
            },
        )

    companion object {
        val Default = SwipeSettings()
    }
}

/**
 * The action for a finished swipe. A long swipe whose long slot is empty falls back to the short
 * slot on that edge; a short swipe never escalates to the long slot.
 */
fun resolveSwipe(
    set: EdgeSwipeSet,
    edge: SwipeEdge,
    distance: SwipeDistance,
): SwipeAction {
    val exact = set.slot(edge, distance)
    return if (exact == SwipeAction.NONE && distance == SwipeDistance.LONG) {
        set.slot(edge, SwipeDistance.SHORT)
    } else {
        exact
    }
}

/**
 * Which stop a drag of [offset] points reached, or null when it stayed under the short threshold.
 * Positive offsets drag the leading edge (see [SwipeEdge]).
 */
fun swipeStop(
    offset: Float,
    thresholds: SwipeThresholds = SwipeThresholds.Default,
): Pair<SwipeEdge, SwipeDistance>? {
    val magnitude = abs(offset)
    val distance =
        when {
            magnitude >= thresholds.long -> SwipeDistance.LONG
            magnitude >= thresholds.short -> SwipeDistance.SHORT
            else -> return null
        }
    return (if (offset > 0f) SwipeEdge.LEADING else SwipeEdge.TRAILING) to distance
}

/** The action for a drag released at [offset] points, or [SwipeAction.NONE] below the short stop. */
fun resolveSwipeOffset(
    set: EdgeSwipeSet,
    offset: Float,
    thresholds: SwipeThresholds = SwipeThresholds.Default,
): SwipeAction =
    swipeStop(offset, thresholds)?.let { (edge, distance) -> resolveSwipe(set, edge, distance) } ?: SwipeAction.NONE

/**
 * Which step of a sequential swipe a drag of [offset] points reached: 0 below [SwipeThresholds.short],
 * then 1, 2, 3… every [SwipeThresholds.sequenceStep] further, in either direction.
 */
fun sequentialStage(
    offset: Float,
    thresholds: SwipeThresholds = SwipeThresholds.Default,
): Int {
    val magnitude = abs(offset)
    if (magnitude < thresholds.short) return 0
    return 1 + ((magnitude - thresholds.short) / thresholds.sequenceStep).toInt()
}

/**
 * The action at [stage] (1-based) of a sequential swipe for [target]. Dragging past the last
 * action keeps the last one; stage 0, a switched-off set or an empty list give [SwipeAction.NONE].
 */
fun resolveSequentialSwipe(
    set: SequentialSwipeSet,
    target: SwipeTarget,
    stage: Int,
): SwipeAction {
    val actions = set.activeActions(target)
    if (stage <= 0 || actions.isEmpty()) return SwipeAction.NONE
    return actions[minOf(stage, actions.size) - 1]
}

/** The sequential action for a drag released at [offset] points. */
fun resolveSequentialOffset(
    set: SequentialSwipeSet,
    target: SwipeTarget,
    offset: Float,
    thresholds: SwipeThresholds = SwipeThresholds.Default,
): SwipeAction = resolveSequentialSwipe(set, target, sequentialStage(offset, thresholds))

/**
 * The long-press menu for [target]: the [configured] actions first (in order), then every other
 * action that applies to [target] in enum order. [SwipeAction.NONE] and duplicates never appear.
 */
fun longPressMenuActions(
    target: SwipeTarget,
    configured: List<SwipeAction> = emptyList(),
): List<SwipeAction> {
    val first = configured.filter { it != SwipeAction.NONE && it.appliesTo(target) }.distinct()
    val rest = SwipeAction.choicesFor(target).filter { it != SwipeAction.NONE && it !in first }
    return first + rest
}

/**
 * Maps the original four-slot post swipe configuration onto the edge layout, keeping what each
 * slot did: right swipes are the leading edge, left swipes the trailing edge, and the old feed
 * "Collapse" (which hid the card) becomes [SwipeAction.HIDE].
 */
fun ApolloSwipeConfig.toEdgeSwipeSet(): EdgeSwipeSet =
    EdgeSwipeSet(
        leadingShort = shortRight.toSwipeAction(),
        leadingLong = longRight.toSwipeAction(),
        trailingShort = shortLeft.toSwipeAction(),
        trailingLong = longLeft.toSwipeAction(),
    )

/**
 * Projects a post [EdgeSwipeSet] back onto the original four-slot configuration, so screens that still
 * read it keep showing the user's choice. Actions it can't express become NONE.
 */
fun EdgeSwipeSet.toLegacySwipeConfig(): ApolloSwipeConfig =
    ApolloSwipeConfig(
        shortRight = leadingShort.toLegacyAction(),
        longRight = leadingLong.toLegacyAction(),
        shortLeft = trailingShort.toLegacyAction(),
        longLeft = trailingLong.toLegacyAction(),
    )

/**
 * The swipe settings to use when none have been saved in the shared format yet: migrated from the
 * original four-slot post configuration when the user saved one, otherwise the defaults.
 */
fun migrateSwipeSettings(legacy: ApolloSwipeConfig?): SwipeSettings =
    legacy?.let { SwipeSettings.Default.withPostEdges(it.toEdgeSwipeSet()) } ?: SwipeSettings.Default

/** Returns a copy with the post edge set replaced, keeping everything else. */
fun SwipeSettings.withPostEdges(set: EdgeSwipeSet): SwipeSettings = copy(posts = posts.copy(edge = set))

private fun ApolloSwipeAction.toSwipeAction(): SwipeAction =
    when (this) {
        ApolloSwipeAction.WATCH -> SwipeAction.WATCH
        ApolloSwipeAction.SAVE -> SwipeAction.SAVE
        ApolloSwipeAction.HIDE, ApolloSwipeAction.COLLAPSE -> SwipeAction.HIDE
        ApolloSwipeAction.SHARE -> SwipeAction.SHARE
        ApolloSwipeAction.OPEN_BOARD -> SwipeAction.OPEN_BOARD
        ApolloSwipeAction.NONE -> SwipeAction.NONE
    }

private fun SwipeAction.toLegacyAction(): ApolloSwipeAction =
    when (this) {
        SwipeAction.WATCH -> ApolloSwipeAction.WATCH
        SwipeAction.SAVE -> ApolloSwipeAction.SAVE
        SwipeAction.HIDE -> ApolloSwipeAction.HIDE
        SwipeAction.COLLAPSE -> ApolloSwipeAction.COLLAPSE
        SwipeAction.SHARE -> ApolloSwipeAction.SHARE
        SwipeAction.OPEN_BOARD -> ApolloSwipeAction.OPEN_BOARD
        else -> ApolloSwipeAction.NONE
    }

private fun SwipeAction.orNoneFor(target: SwipeTarget) = if (appliesTo(target)) this else SwipeAction.NONE

/**
 * The actions the Android feed's sequential post swipe carries out, in the order its settings list
 * them. Its UI maps each by name (`ui-sync` SyncSwipeKind); a test in `feature:home` keeps the two
 * in step.
 */
val SEQUENTIAL_POST_SWIPE_ACTIONS: List<SwipeAction> =
    listOf(SwipeAction.WATCH, SwipeAction.SAVE, SwipeAction.HIDE, SwipeAction.SHARE, SwipeAction.OPEN_MEDIA)
