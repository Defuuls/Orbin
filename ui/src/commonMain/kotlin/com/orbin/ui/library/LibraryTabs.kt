package com.orbin.ui.library

import androidx.compose.runtime.Composable
import com.orbin.presentation.library.LibraryTab
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.library_downloads
import com.orbin.ui.resources.library_history
import com.orbin.ui.resources.library_saved
import com.orbin.ui.resources.library_watched
import org.jetbrains.compose.resources.stringResource

internal object LibraryTags {
    const val SCREEN = "library-screen"
    const val TITLE_COLUMN = "library-title-column"
    const val TIME = "library-time"
    const val CONFIRM = "library-confirm"
    const val DISMISS = "library-dismiss"

    fun thread(id: String): String = "library-thread-$id"

    fun retry(id: Long): String = "library-retry-$id"

    fun file(id: String): String = "library-file-$id"
}

@Composable
internal fun libraryTabLabel(tab: LibraryTab): String =
    when (tab) {
        LibraryTab.WATCHED -> stringResource(Res.string.library_watched)
        LibraryTab.SAVED -> stringResource(Res.string.library_saved)
        LibraryTab.HISTORY -> stringResource(Res.string.library_history)
        LibraryTab.DOWNLOADS -> stringResource(Res.string.library_downloads)
    }
