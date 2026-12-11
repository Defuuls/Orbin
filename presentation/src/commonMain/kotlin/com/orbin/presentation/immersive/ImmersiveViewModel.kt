package com.orbin.presentation.immersive

import androidx.lifecycle.ViewModel
import com.orbin.core.model.CardAutoplayMode
import com.orbin.presentation.feed.FeedPost
import com.orbin.presentation.state.ScreenState
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * Pager state for one feed. Posts come from the feed. This model does not load sites.
 * The immersive flag stays off, so the host does not put this on screen until that flag changes.
 */
class ImmersiveViewModel(
    posts: List<FeedPost>,
    autoplay: CardAutoplayMode = CardAutoplayMode.NEVER,
    metered: Boolean = true,
    dataSaver: Boolean = true,
    reduceMotion: Boolean = false,
    startId: String? = null,
) : ViewModel() {
    private val session =
        MutableStateFlow(
            ImmersiveSession(
                posts = posts,
                index = posts.indexOfFirst { it.id == startId }.let { if (it < 0) 0 else it },
                autoplay = autoplay,
                metered = metered,
                dataSaver = dataSaver,
                reduceMotion = reduceMotion,
            ),
        )
    private val states = MutableStateFlow(session.value.publish())
    private val effectChannel = Channel<ImmersiveEffect>(capacity = EFFECT_BUFFER)

    val state: StateFlow<ScreenState<ImmersiveContent>> = states.asStateFlow()

    /** Each effect is received once. */
    val effects: Flow<ImmersiveEffect> = effectChannel.receiveAsFlow()

    fun onIntent(intent: ImmersiveIntent) {
        val step = session.value.apply(intent)
        session.value = step.session
        states.value = step.session.publish()
        step.effects.forEach { effectChannel.trySend(it) }
    }

    private companion object {
        const val EFFECT_BUFFER = 16
    }
}
