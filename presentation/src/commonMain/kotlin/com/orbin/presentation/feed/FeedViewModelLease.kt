package com.orbin.presentation.feed

/**
 * One feed ViewModel for the iOS posts tab. A new controller reuses it.
 * [dispose] cancels that scope.
 */
class FeedViewModelLease(
    private val factory: () -> FeedViewModel,
) {
    var created: Int = 0
        private set

    private var current: FeedViewModel? = null

    fun model(): FeedViewModel =
        current ?: factory().also {
            created += 1
            current = it
        }

    fun dispose() {
        current?.close()
        current = null
    }
}
