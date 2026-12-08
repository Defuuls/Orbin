package com.orbin.ui.boards

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbin.presentation.boards.BoardRow
import com.orbin.presentation.boards.BoardSection
import com.orbin.presentation.boards.BoardSectionKind
import com.orbin.presentation.boards.BoardsIntent
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.boards_favorite
import com.orbin.ui.resources.boards_favorites
import com.orbin.ui.resources.boards_follow
import com.orbin.ui.resources.boards_followed
import com.orbin.ui.resources.boards_following
import com.orbin.ui.resources.boards_nsfw
import com.orbin.ui.resources.boards_open
import com.orbin.ui.resources.boards_unfavorite
import com.orbin.ui.text.isolateEmbeds
import com.orbin.ui.text.userText
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.TextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import com.orbin.ui.tokens.UiScheme
import org.jetbrains.compose.resources.stringResource

object BoardTags {
    const val SEARCH = "boards-search"
    const val REFRESH = "boards-refresh"
    const val RETRY = "boards-retry"

    fun row(
        provider: String,
        code: String,
    ) = "boards-row-$provider-$code"

    fun favorite(
        provider: String,
        code: String,
    ) = "boards-favorite-$provider-$code"

    fun follow(
        provider: String,
        code: String,
    ) = "boards-follow-$provider-$code"

    fun column(
        provider: String,
        code: String,
    ) = "boards-column-$provider-$code"

    const val SEARCH_BOX = "boards-search-box"
}

@Composable
fun BoardSectionHeader(section: BoardSection) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val label =
        when (section.kind) {
            BoardSectionKind.Favorites -> stringResource(Res.string.boards_favorites)
            BoardSectionKind.Followed -> stringResource(Res.string.boards_followed)
            BoardSectionKind.Site -> section.siteName.orEmpty()
        }
    BasicText(
        text = label.uppercase(),
        modifier =
            Modifier
                .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp)
                .semantics { heading() },
        style =
            roles.label.copy(
                color = scheme.muted,
                letterSpacing = OrbinMetrics.SECTION_TRACKING.sp,
            ),
    )
}

@Composable
fun BoardDirectoryRow(
    row: BoardRow,
    onIntent: (BoardsIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val open = stringResource(Res.string.boards_open)
    val code = row.board.id.value
    val description = "$open /$code/, ${row.board.title}, ${row.siteName}"
    Column(Modifier.fillMaxWidth().background(scheme.surface)) {
        if (LocalDensity.current.fontScale >= TITLE_WRAP_FROM) {
            StackedBoardRow(row, onIntent, scheme, roles, description, code)
        } else {
            CompactBoardRow(row, onIntent, scheme, roles, description, code)
        }
        Box(Modifier.fillMaxWidth().height(OrbinMetrics.DIVIDER.dp).background(scheme.hairline))
    }
}

@Composable
private fun CompactBoardRow(
    row: BoardRow,
    onIntent: (BoardsIntent) -> Unit,
    scheme: UiScheme,
    roles: TextRoles,
    description: String,
    code: String,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.ROW_GENERIC_MIN.dp)
            .padding(start = OrbinMetrics.EDGE.dp, end = OrbinMetrics.SCREEN.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = OrbinMetrics.ROW_GENERIC_MIN.dp)
                .touchTarget()
                .testTag(BoardTags.row(row.providerId.value, code))
                .semantics { contentDescription = description }
                .clickable(role = Role.Button) {
                    onIntent(BoardsIntent.Open(row.providerId, row.board.id, row.board.title))
                }.padding(horizontal = OrbinMetrics.INSET.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BoardCodeTile(code)
            Box(Modifier.width(OrbinMetrics.INSET.dp))
            Column(
                Modifier.weight(1f).testTag(BoardTags.column(row.providerId.value, code)),
                verticalArrangement = Arrangement.Center,
            ) {
                BasicText(
                    text = "/$code/",
                    style = roles.title.copy(color = scheme.text),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                BoardMeta(row)
            }
        }
        BoardAction(
            label = stringResource(if (row.favorite) Res.string.boards_unfavorite else Res.string.boards_favorite),
            mark = if (row.favorite) "★" else "☆",
            tag = BoardTags.favorite(row.providerId.value, code),
            tint = if (row.favorite) scheme.accentText else scheme.muted,
            onClick = { onIntent(BoardsIntent.ToggleFavorite(row.providerId, row.board.id)) },
        )
        FollowButton(
            followed = row.followed,
            tag = BoardTags.follow(row.providerId.value, code),
            onClick = { onIntent(BoardsIntent.ToggleFollow(row.providerId, row.board.id)) },
        )
    }
}

@Composable
private fun StackedBoardRow(
    row: BoardRow,
    onIntent: (BoardsIntent) -> Unit,
    scheme: UiScheme,
    roles: TextRoles,
    description: String,
    code: String,
) {
    val textStart = (OrbinMetrics.INSET + OrbinMetrics.LEADING_ICON + OrbinMetrics.INSET).dp
    Column(Modifier.fillMaxWidth().padding(start = OrbinMetrics.EDGE.dp, end = OrbinMetrics.SCREEN.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = OrbinMetrics.ROW_GENERIC_MIN.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .heightIn(min = OrbinMetrics.ROW_GENERIC_MIN.dp)
                    .touchTarget()
                    .testTag(BoardTags.row(row.providerId.value, code))
                    .semantics { contentDescription = description }
                    .clickable(role = Role.Button) {
                        onIntent(BoardsIntent.Open(row.providerId, row.board.id, row.board.title))
                    }.padding(horizontal = OrbinMetrics.INSET.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BoardCodeTile(code)
                Box(Modifier.width(OrbinMetrics.INSET.dp))
                Column(
                    Modifier.weight(1f).testTag(BoardTags.column(row.providerId.value, code)),
                    verticalArrangement = Arrangement.Center,
                ) {
                    BasicText(
                        text = "/$code/",
                        style = roles.title.copy(color = scheme.text),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    BoardMeta(row)
                }
            }
        }
        Row(
            Modifier.padding(start = textStart),
            horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BoardAction(
                label = stringResource(if (row.favorite) Res.string.boards_unfavorite else Res.string.boards_favorite),
                mark = if (row.favorite) "★" else "☆",
                tag = BoardTags.favorite(row.providerId.value, code),
                tint = if (row.favorite) scheme.accentText else scheme.muted,
                onClick = { onIntent(BoardsIntent.ToggleFavorite(row.providerId, row.board.id)) },
            )
            FollowButton(
                followed = row.followed,
                tag = BoardTags.follow(row.providerId.value, code),
                onClick = { onIntent(BoardsIntent.ToggleFollow(row.providerId, row.board.id)) },
            )
        }
    }
}

@Composable
private fun BoardMeta(row: BoardRow) {
    val roles = LocalTextRoles.current
    val scheme = LocalScheme.current
    if (row.board.isNsfw) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
            verticalAlignment = Alignment.Top,
        ) {
            BoardTitle(row, Modifier.weight(1f))
            BasicText(
                text = stringResource(Res.string.boards_nsfw),
                style = roles.meta.copy(color = scheme.muted),
                maxLines = 1,
            )
        }
    } else {
        BoardTitle(row, Modifier.fillMaxWidth())
    }
}

@Composable
private fun BoardTitle(
    row: BoardRow,
    modifier: Modifier,
) {
    val roles = LocalTextRoles.current
    val scheme = LocalScheme.current
    val fontScale = LocalDensity.current.fontScale
    BasicText(
        text = row.board.title.isolateEmbeds(),
        modifier = modifier,
        style = roles.meta.copy(color = scheme.muted).userText(),
        maxLines = if (fontScale >= TITLE_WRAP_FROM) 2 else 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun BoardCodeTile(code: String) {
    val scheme = LocalScheme.current
    Box(
        Modifier
            .size(OrbinMetrics.LEADING_ICON.dp)
            .clip(RoundedCornerShape(OrbinMetrics.THUMB_RADIUS.dp))
            .background(scheme.placeholder)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = code.take(AVATAR_LETTERS),
            maxLines = 1,
            softWrap = false,
            style =
                TextStyle(
                    color = scheme.accentText,
                    fontSize = with(LocalDensity.current) { AVATAR_DP.dp.toSp() },
                    textAlign = TextAlign.Center,
                ),
        )
    }
}

@Composable
private fun FollowButton(
    followed: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val scheme = LocalScheme.current
    val follow = stringResource(Res.string.boards_follow)
    val following = stringResource(Res.string.boards_following)
    val label = if (followed) following else follow
    val shape = RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp)
    val style =
        LocalTextRoles.current.label.copy(
            color = if (followed) scheme.accent.onFill else scheme.text,
        )
    Box(
        Modifier.touchTarget().testTag(tag).semantics { contentDescription = label }.clickable(
            role = Role.Button,
            onClick = onClick,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .height(OrbinMetrics.BUTTON_OUTLINED.dp)
                .clip(shape)
                .then(
                    if (followed) {
                        Modifier.background(scheme.accent.fill)
                    } else {
                        Modifier
                            .border(BorderStroke(OrbinMetrics.FOCUS_RING.dp, scheme.hairline), shape)
                            .background(Color.Transparent)
                    },
                ).padding(horizontal = OrbinMetrics.INSET.dp),
            contentAlignment = Alignment.Center,
        ) {
            FollowLabel(follow, shown = !followed, style = style)
            FollowLabel(following, shown = followed, style = style)
        }
    }
}

@Composable
private fun FollowLabel(
    text: String,
    shown: Boolean,
    style: TextStyle,
) {
    BasicText(
        text = text,
        modifier = if (shown) Modifier else Modifier.alpha(0f).clearAndSetSemantics {},
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        style = style,
    )
}

@Composable
private fun BoardAction(
    label: String,
    mark: String,
    tag: String,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    val roles = LocalTextRoles.current
    Box(
        Modifier
            .size(OrbinMetrics.ICON_BUTTON.dp)
            .touchTarget()
            .testTag(tag)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text = mark, style = roles.title.copy(color = tint))
    }
}

private const val AVATAR_LETTERS = 3
private const val AVATAR_DP = 10
private const val TITLE_WRAP_FROM = 1.3f
