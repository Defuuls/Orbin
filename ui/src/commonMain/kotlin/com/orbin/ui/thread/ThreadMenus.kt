package com.orbin.ui.thread

import androidx.compose.runtime.Composable
import com.orbin.presentation.thread.ThreadContent
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadPane
import com.orbin.presentation.thread.ThreadReplyFilter
import com.orbin.ui.chrome.BarAction
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.thread_auto_collapse
import com.orbin.ui.resources.thread_auto_collapse_on
import com.orbin.ui.resources.thread_files
import com.orbin.ui.resources.thread_filter_all
import com.orbin.ui.resources.thread_filter_new
import com.orbin.ui.resources.thread_filter_op
import com.orbin.ui.resources.thread_focus_branch
import com.orbin.ui.resources.thread_posts
import com.orbin.ui.resources.thread_save_page
import com.orbin.ui.resources.thread_select
import com.orbin.ui.resources.thread_select_on
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ThreadOverflow(
    content: ThreadContent,
    onIntent: (ThreadIntent) -> Unit,
): List<BarAction> {
    val files = content.pane == ThreadPane.Files
    val select = stringResource(if (content.textSelect) Res.string.thread_select_on else Res.string.thread_select)
    val layout =
        BarAction(
            icon = OrbinIcons.Layout,
            label = stringResource(if (files) Res.string.thread_posts else Res.string.thread_files),
            tag = ThreadTags.LAYOUT,
            onClick = {
                onIntent(ThreadIntent.SetPane(if (files) ThreadPane.Posts else ThreadPane.Files))
            },
        )
    val selection =
        BarAction(
            icon = OrbinIcons.Copy,
            label = select,
            tag = ThreadTags.SELECT,
            onClick = { onIntent(ThreadIntent.ToggleTextSelect) },
        )
    return buildList {
        add(layout)
        add(selection)
        add(ReplyFilterAction(content, ThreadReplyFilter.All, stringResource(Res.string.thread_filter_all), onIntent))
        add(
            ReplyFilterAction(
                content,
                ThreadReplyFilter.OriginalPoster,
                stringResource(Res.string.thread_filter_op),
                onIntent,
            ),
        )
        add(ReplyFilterAction(content, ThreadReplyFilter.Fresh, stringResource(Res.string.thread_filter_new), onIntent))
        if (content.canSavePage && files) {
            add(
                BarAction(
                    icon = OrbinIcons.Save,
                    label = stringResource(Res.string.thread_save_page),
                    tag = ThreadTags.SAVE_PAGE,
                    onClick = { onIntent(ThreadIntent.SavePage) },
                ),
            )
        }
        if (content.canAutoCollapse) {
            val on = content.autoCollapse
            add(
                BarAction(
                    icon = OrbinIcons.Collapse,
                    label =
                        stringResource(
                            if (on) Res.string.thread_auto_collapse_on else Res.string.thread_auto_collapse,
                        ),
                    tag = ThreadTags.AUTO_COLLAPSE,
                    onClick = { onIntent(ThreadIntent.SetAutoCollapse(!on)) },
                ),
            )
        }
        val focus = content.highlightId ?: content.posts.firstOrNull()?.id
        if (focus != null && !files) {
            add(
                BarAction(
                    icon = OrbinIcons.Collapse,
                    label = stringResource(Res.string.thread_focus_branch),
                    tag = ThreadTags.FOCUS_BRANCH,
                    onClick = { onIntent(ThreadIntent.AnchorBranch(focus)) },
                ),
            )
        }
    }
}

@Composable
private fun ReplyFilterAction(
    content: ThreadContent,
    filter: ThreadReplyFilter,
    label: String,
    onIntent: (ThreadIntent) -> Unit,
): BarAction =
    BarAction(
        icon = OrbinIcons.Sort,
        label = label,
        secondary = content.replyFilter != filter,
        tag = ThreadTags.replyFilter(filter.name),
        onClick = { onIntent(ThreadIntent.SetReplyFilter(filter)) },
    )
