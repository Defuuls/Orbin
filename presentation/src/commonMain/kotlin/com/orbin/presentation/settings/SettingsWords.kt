package com.orbin.presentation.settings

import com.orbin.core.model.AppSettings
import com.orbin.core.model.FeedLayoutOptions
import com.orbin.core.model.SequentialSwipeSet
import com.orbin.core.model.SwipeAction
import com.orbin.core.model.SwipeSettings
import com.orbin.core.model.SwipeTarget
import com.orbin.domain.repository.SettingsRepository

internal fun Enum<*>.title(): String =
    name.lowercase().replace('_', ' ').replaceFirstChar { char ->
        if (char.isLowerCase()) char.titlecase() else char.toString()
    }

internal fun <T> List<T>.indexOfOrZero(item: T): Int = indexOf(item).coerceAtLeast(0)

internal suspend fun SettingsRepository.patchSwipe(
    settings: AppSettings,
    block: (SwipeSettings) -> SwipeSettings,
) {
    setSwipeSettings(block(settings.swipeSettings))
}

internal fun SwipeSettings.sequential(
    target: SwipeTarget,
    block: (SequentialSwipeSet) -> SequentialSwipeSet,
): SwipeSettings {
    val surface = surface(target)
    return withSurface(target, surface.copy(sequential = block(surface.sequential)))
}

internal fun SequentialSwipeSet.slot(index: Int): SwipeAction = actions.getOrElse(index) { SwipeAction.NONE }

/** Replaces one slot, then drops empty slots so the list never keeps a gap. */
internal fun SequentialSwipeSet.withSlot(
    index: Int,
    action: SwipeAction,
): SequentialSwipeSet {
    val padded =
        (
            actions +
                List(
                    SequentialSwipeSet.MAX_ACTIONS,
                ) { SwipeAction.NONE }
        ).take(SequentialSwipeSet.MAX_ACTIONS)
    val next = padded.toMutableList()
    next[index] = action
    return copy(actions = next.filter { it != SwipeAction.NONE })
}

internal fun AppSettings.layoutNow(): FeedLayoutOptions = androidReader.layoutFor(syncViewMode)
