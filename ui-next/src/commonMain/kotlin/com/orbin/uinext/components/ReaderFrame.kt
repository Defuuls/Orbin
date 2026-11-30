package com.orbin.uinext.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbin.uinext.resources.Res
import com.orbin.uinext.resources.reader_back
import com.orbin.uinext.resources.reader_more
import com.orbin.uinext.tokens.OrbinRadius
import com.orbin.uinext.tokens.OrbinType
import com.orbin.uinext.tokens.ReaderColors
import com.orbin.uinext.tokens.ReaderSize
import com.orbin.uinext.tokens.ReaderSpace
import com.orbin.uinext.tokens.readerColors
import org.jetbrains.compose.resources.stringResource

/** The reader design's colors for the brightness mode in scope. */
val reader: ReaderColors
    @Composable get() {
        val palette = next
        return remember(palette.dark, palette.amoled, palette.accentTheme, palette.customAccent) {
            readerColors(dark = palette.dark, amoled = palette.amoled, accentTheme = palette.accentTheme)
                .withCustomAccent(palette.customAccent)
        }
    }

/** What the leading control of an app bar does. */
enum class ReaderNavigation {
    /** Returns to the previous screen, or closes the thread pane. */
    BACK,

    /** No leading control. */
    NONE,
}

/**
 * An app bar action drawn as an icon. [label] is what a screen reader announces; [state], when set,
 * is read as the control's current value (for example the layout on screen now).
 */
@Immutable
class ReaderAction(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val state: String?,
) {
    constructor(icon: ImageVector, label: String, onClick: () -> Unit) : this(icon, label, onClick, null)
}

/** An entry in an app bar's overflow menu. A disabled entry is read out but does nothing. */
@Immutable
class ReaderMenuItem(
    val label: String,
    val enabled: Boolean = true,
    val icon: ImageVector? = null,
    val onClick: () -> Unit,
)

/** An app bar draws at most this many actions beside its More button. */
internal const val APP_BAR_MAX_ACTIONS = 2

/**
 * The actions an app bar draws itself, in their given order: at most [APP_BAR_MAX_ACTIONS] (or
 * [budget] when the bar is narrow), always keeping Search when there is one. The rest move into More.
 */
internal fun appBarVisibleActions(
    actions: List<ReaderAction>,
    budget: Int = APP_BAR_MAX_ACTIONS,
): List<ReaderAction> {
    val kept =
        actions
            .sortedByDescending { it.icon == ReaderIcons.Search }
            .take(minOf(budget, APP_BAR_MAX_ACTIONS))
            .toSet()
    return actions.filter { it in kept }
}

object ReaderAppBarTags {
    const val BAR = "reader-app-bar"
    const val TITLE = "reader-app-bar-title"
    const val OVERFLOW = "reader-app-bar-overflow"
    const val BOARD_PICKER = "reader-board-picker-button"
}

/**
 * The app bar of docs/design-system: `size.appBar` tall on `color.appBar`, extended under the
 * status bar. It never scrolls away.
 *
 * [onTitleClick] makes the title a button with a trailing arrow, as the catalog's board picker.
 * [overflow] entries appear behind a More button; with none, the button is not drawn.
 */
@Composable
fun ReaderAppBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    navigation: ReaderNavigation = ReaderNavigation.NONE,
    onNavigation: (() -> Unit)? = null,
    onTitleClick: (() -> Unit)? = null,
    titleClickLabel: String? = null,
    onTitleTap: (() -> Unit)? = null,
    titleTapLabel: String? = null,
    onTitleLongPress: (() -> Unit)? = null,
    actions: List<ReaderAction> = emptyList(),
    overflow: List<ReaderMenuItem> = emptyList(),
) {
    val colors = reader
    val leading = if (onNavigation != null) navigation else ReaderNavigation.NONE
    BoxWithConstraints(
        modifier =
            modifier
                .testTag(ReaderAppBarTags.BAR)
                .fillMaxWidth()
                .background(colors.statusBar)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ),
    ) {
        val titleStart = if (leading == ReaderNavigation.NONE) ZERO else TITLE_AFTER_NAVIGATION
        val navigationWidth =
            if (leading ==
                ReaderNavigation.NONE
            ) {
                ReaderSpace.gutter
            } else {
                12.dp + ReaderSize.appBarNavigation
            }
        val overflowWidth = maxOf(ReaderSize.appBarOverflow, ReaderSize.touchTarget)
        val actionSpace = (maxWidth - navigationWidth - titleStart - ReaderSize.touchTarget).coerceAtLeast(ZERO)
        val actionBudget =
            ((actionSpace - overflowWidth) / ReaderSize.appBarAction).toInt().coerceAtLeast(0)
        val allActionsWidth =
            ReaderSize.appBarAction * actions.size + if (overflow.isEmpty()) ZERO else overflowWidth
        val visibleActions =
            appBarVisibleActions(actions, if (allActionsWidth <= actionSpace) APP_BAR_MAX_ACTIONS else actionBudget)
        val menuItems =
            overflow +
                actions.filterNot { it in visibleActions }.map { action ->
                    ReaderMenuItem(action.label, icon = action.icon, onClick = action.onClick)
                }
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = ReaderSize.appBar)
                    .background(colors.appBar)
                    .padding(top = 7.dp, bottom = 7.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (leading) {
                ReaderNavigation.BACK ->
                    Box(Modifier.padding(start = 12.dp)) {
                        NextIconAction(
                            imageVector = ReaderIcons.Back,
                            contentDescription = stringResource(Res.string.reader_back),
                            onClick = { onNavigation?.invoke() },
                            tint = colors.accent,
                            modifier = Modifier.size(ReaderSize.appBarNavigation),
                        )
                    }
                ReaderNavigation.NONE -> Spacer(Modifier.width(ReaderSpace.gutter))
            }
            // With no leading control the spacer above already brings the title to the gutter.
            val titleAction =
                when {
                    onTitleClick != null ->
                        Modifier
                            .testTag(ReaderAppBarTags.BOARD_PICKER)
                            .widthIn(min = ReaderSize.touchTarget)
                            .heightIn(min = ReaderSize.touchTarget)
                            .nextClickable(role = Role.Button, onClickLabel = titleClickLabel, onClick = onTitleClick)
                    onTitleTap != null ->
                        Modifier
                            .widthIn(min = ReaderSize.touchTarget)
                            .heightIn(min = ReaderSize.touchTarget)
                            .semantics { titleTapLabel?.let { contentDescription = it } }
                            .nextClickable(
                                role = Role.Button,
                                onClickLabel = titleTapLabel,
                                onLongClick = onTitleLongPress,
                                onClick = onTitleTap,
                            )
                    else -> Modifier
                }
            Box(
                modifier = Modifier.weight(1f).padding(start = titleStart).then(titleAction),
                contentAlignment = Alignment.CenterStart,
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            style = OrbinType.appBarTitle.withReaderFont().copy(letterSpacing = (-0.6).sp),
                            color = colors.onAppBar,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier =
                                Modifier
                                    .testTag(ReaderAppBarTags.TITLE)
                                    .weight(1f, fill = false)
                                    .semantics { heading() },
                        )
                        if (onTitleClick != null) {
                            Icon(
                                imageVector = ReaderIcons.ChevronDown,
                                contentDescription = null,
                                tint = colors.onAppBar,
                                modifier = Modifier.padding(start = ReaderSpace.line).size(ReaderSize.icon),
                            )
                        }
                    }
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = OrbinType.appBarSubtitle.withReaderFont(),
                            color = colors.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            visibleActions.forEach { action ->
                NextIconAction(
                    imageVector = action.icon,
                    contentDescription = action.label,
                    onClick = action.onClick,
                    tint = colors.onAppBar,
                    modifier =
                        Modifier.size(ReaderSize.appBarAction).semantics {
                            action.state?.let { stateDescription = it }
                        },
                )
            }
            if (menuItems.isNotEmpty()) {
                var open by remember { mutableStateOf(false) }
                Box {
                    NextIconAction(
                        imageVector = ReaderIcons.MoreVertical,
                        contentDescription = stringResource(Res.string.reader_more),
                        onClick = { open = true },
                        tint = colors.onAppBar,
                        modifier =
                            Modifier
                                .testTag(
                                    ReaderAppBarTags.OVERFLOW,
                                ).size(overflowWidth, ReaderSize.touchTarget),
                    )
                    DropdownMenu(
                        expanded = open,
                        onDismissRequest = { open = false },
                        shape = RoundedCornerShape(OrbinRadius.card),
                        containerColor = colors.surfaceVariant,
                        border = BorderStroke(ReaderSize.hairline, colors.hairline),
                    ) {
                        menuItems.forEach { item ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = item.label,
                                        style = OrbinType.stateBody.withReaderFont(),
                                        color = if (item.enabled) colors.ink else colors.inkMuted,
                                    )
                                },
                                trailingIcon =
                                    item.icon?.let { icon ->
                                        {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = if (item.enabled) colors.inkSecondary else colors.inkMuted,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    },
                                enabled = item.enabled,
                                onClick = {
                                    open = false
                                    item.onClick()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A full-width divider `size.hairline` thick in `color.hairline`. */
@Composable
internal fun ReaderHairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().heightIn(min = ReaderSize.hairline).background(reader.hairline))
}

// A 48dp action at x=12 contains the 40dp visual; this gap brings the title to x=68.
private val TITLE_AFTER_NAVIGATION = 8.dp
private val ZERO = 0.dp
