package com.orbin.ui.thread

object ThreadTags {
    const val BACK = "thread-back"
    const val REFRESH = "thread-refresh"
    const val JUMP_PREVIOUS = "thread-jump-previous"
    const val SEARCH = "thread-search"
    const val SELECT = "thread-select"
    const val MORE = "thread-more"
    const val LIST = "thread-list"
    const val FILES = "thread-files"
    const val FILE_FILTERS = "thread-file-filters"
    const val PREVIEW = "thread-quote-preview"
    const val PREVIEW_OPEN = "thread-preview-open"
    const val PREVIEW_CLOSE = "thread-preview-close"
    const val SAVE_PAGE = "thread-save-page"
    const val AUTO_COLLAPSE = "thread-auto-collapse"
    const val FOCUS_BRANCH = "thread-focus-branch"
    const val LAYOUT = "thread-layout"
    const val PLAYER = "thread-inline-player"
    const val NOTICE = "thread-notice"
    const val ERROR = "thread-refresh-error"
    const val RETRY = "thread-retry"

    fun post(id: Long): String = "thread-post-$id"

    fun rail(id: Long): String = "thread-rail-$id"

    fun fresh(id: Long): String = "thread-new-edge-$id"

    fun op(id: Long): String = "thread-op-$id"

    fun label(id: Long): String = "thread-new-$id"

    fun quote(
        id: Long,
        target: Long,
    ): String = "thread-quote-$id-$target"

    fun parent(id: Long): String = "thread-parent-$id"

    fun media(
        id: Long,
        index: Int,
    ): String = "thread-media-$id-$index"

    fun action(
        id: Long,
        name: String,
    ): String = "thread-action-$id-$name"

    fun file(index: Int): String = "thread-file-$index"

    fun filter(name: String): String = "thread-file-filter-$name"

    fun replyFilter(name: String): String = "thread-reply-filter-$name"

    fun backlink(
        post: Long,
        target: Long,
    ): String = "thread-backlink-$post-$target"

    fun play(id: String): String = "thread-inline-play-$id"

    fun fullscreen(id: String): String = "thread-inline-full-$id"
}
