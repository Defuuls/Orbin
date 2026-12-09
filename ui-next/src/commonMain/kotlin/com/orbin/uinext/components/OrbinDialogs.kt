package com.orbin.uinext.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.orbin.uinext.resources.Res
import com.orbin.uinext.resources.next_confirm_cancel
import com.orbin.uinext.resources.next_confirm_delete
import com.orbin.uinext.tokens.NextMaterials
import com.orbin.uinext.tokens.NextSpace
import com.orbin.uinext.tokens.OrbinRadius
import com.orbin.uinext.tokens.OrbinType
import org.jetbrains.compose.resources.stringResource

/**
 * Shared Orbin Coral dialog chrome: a softly elevated [OrbinCard] over the platform scrim.
 *
 * What's New, the update dialog, the local-data notice, and confirmations share this so dark-mode
 * cards use [reader.surfaceVariant] against the page ground and never disappear. [NextConfirmDialog]
 * and [NextActionSheet] delegate here.
 */
@Composable
fun OrbinDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val contentDensity = LocalDensity.current
    Dialog(
        onDismissRequest = onDismissRequest,
        properties =
            DialogProperties(
                dismissOnBackPress = dismissOnBackPress,
                dismissOnClickOutside = dismissOnClickOutside,
                // Wrap-content width (the platform default) plus a fillMaxWidth child
                // remeasures forever once the window is wider than Robolectric's 320dp
                // default: each pass grows the window, which grows the child. Compose
                // UI tests then throw AppNotIdleException. Size the window to the screen.
                usePlatformDefaultWidth = false,
            ),
    ) {
        // A platform dialog installs its own density. Keep the already resolved text scale,
        // including the iOS Dynamic Type correction, without multiplying it a second time.
        CompositionLocalProvider(LocalDensity provides contentDensity) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
                OrbinCard(
                    modifier = modifier.widthIn(max = 340.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    containerColor = reader.surfaceVariant,
                    border = BorderStroke(1.dp, reader.accent.copy(alpha = 0.18f)),
                ) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(start = 20.dp, top = 22.dp, end = 20.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        content = content,
                    )
                }
            }
        }
    }
}

/** A dialog heading in reader title type. Wraps at large font scale. */
@Composable
fun OrbinDialogTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style =
            OrbinType.appBarTitle.withReaderFont().copy(
                fontSize = 20.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.4).sp,
            ),
        color = reader.ink,
        modifier = modifier.semantics { heading() },
    )
}

/** Supporting copy under a dialog title. */
@Composable
fun OrbinDialogMessage(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = OrbinType.readerBody.withReaderFont().copy(fontSize = 14.5.sp, lineHeight = 20.3.sp),
        color = reader.inkMuted,
        modifier = modifier,
    )
}

/**
 * A filled action: the accent by default, [reader.error] with [reader.onError] text when [destructive].
 * The target is at least [MIN_TOUCH_TARGET] and grows with the label at 200% font. This is not a posting control.
 */
@Composable
fun OrbinFilledButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val fill =
        when {
            !enabled -> reader.inkMuted.copy(alpha = 0.14f)
            destructive -> reader.error
            else -> reader.accentFill
        }
    val ink =
        when {
            !enabled -> reader.inkMuted
            destructive -> reader.onError
            else -> reader.onAccent
        }
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier =
            modifier
                .widthIn(min = MIN_TOUCH_TARGET)
                .heightIn(min = MIN_TOUCH_TARGET)
                .clip(shape)
                .background(fill)
                .nextClickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style =
                OrbinType.label.withReaderFont().copy(
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                ),
            color = ink,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * A text-only Coral action with a 48dp target and no outline. Used for dismiss and secondary
 * choices next to [OrbinFilledButton].
 */
@Composable
fun OrbinTextButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier =
            modifier
                .widthIn(min = MIN_TOUCH_TARGET)
                .heightIn(min = MIN_TOUCH_TARGET)
                .clip(RoundedCornerShape(16.dp))
                .background(reader.inkMuted.copy(alpha = if (enabled) 0.14f else 0.08f))
                .nextClickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style =
                OrbinType.label.withReaderFont().copy(
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                ),
            color = if (enabled) reader.ink else reader.inkMuted,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Coral confirmation for an irreversible action, matching [NextConfirmDialog]'s contract so
 * existing callers keep their labels and destructive default.
 */
@Composable
fun OrbinConfirmDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmLabel: String = stringResource(Res.string.next_confirm_delete),
    dismissLabel: String = stringResource(Res.string.next_confirm_cancel),
    destructive: Boolean = true,
) {
    OrbinDialog(onDismissRequest = onDismiss) {
        OrbinDialogTitle(title)
        OrbinDialogMessage(message)
        if (LocalDensity.current.fontScale >= 1.3f) {
            Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OrbinFilledButton(confirmLabel, onConfirm, Modifier.fillMaxWidth(), destructive = destructive)
                OrbinTextButton(dismissLabel, onDismiss, Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OrbinTextButton(dismissLabel, onDismiss, Modifier.weight(1f))
                OrbinFilledButton(confirmLabel, onConfirm, Modifier.weight(1f), destructive = destructive)
            }
        }
    }
}

/**
 * A short list of things to do with what was long-pressed, in Coral chrome.
 *
 * The sheet fill is an [OrbinCard] colour (white on light, [reader.surfaceVariant] on dark) so it
 * lifts off the page without a hairline outline. Each row is a 48dp target and wraps at 200% font.
 * Every action closes the sheet after it runs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrbinActionSheet(
    title: String,
    actions: List<NextSheetAction>,
    onDismiss: () -> Unit,
) {
    val contentDensity = LocalDensity.current

    // CMP Material3 1.9.0 on iOS does not yet provide rememberBottomSheetState.
    @Suppress("DEPRECATION")
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ios = LocalNextPlatform.current == NextPlatform.IOS
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val fill = reader.surfaceVariant
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = fill,
        contentColor = reader.ink,
        tonalElevation = 0.dp,
        shape = shape,
        scrimColor = Color.Black.copy(alpha = NextMaterials.SCRIM),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = NextSpace.sheetHandleTop, bottom = 8.dp)
                    .width(if (ios) 36.dp else 32.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(OrbinRadius.pill))
                    .background(reader.inkMuted.copy(alpha = 0.45f)),
            )
        },
    ) {
        CompositionLocalProvider(LocalDensity provides contentDensity) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = OrbinType.meta.withReaderFont(),
                    color = reader.inkMuted,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
                OrbinCard(
                    modifier = Modifier.fillMaxWidth(),
                    elevated = false,
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        actions.forEachIndexed { index, action ->
                            val actionColor = if (action.destructive) nextDestructiveRed else reader.ink
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .widthIn(min = MIN_TOUCH_TARGET)
                                        .heightIn(min = MIN_TOUCH_TARGET)
                                        .nextClickable(
                                            role = Role.Button,
                                            onClick = {
                                                action.onClick()
                                                onDismiss()
                                            },
                                        ).padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                if (action.icon != null) {
                                    SettingsIconTile(
                                        action.icon,
                                        if (action.destructive) nextDestructiveRed else reader.accent,
                                    )
                                }
                                Text(
                                    text = action.label,
                                    style =
                                        OrbinType.readerBody.withReaderFont().copy(
                                            fontSize = 15.sp,
                                            lineHeight = 21.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                    color = actionColor,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (index < actions.lastIndex) {
                                ReaderHairline(
                                    Modifier.padding(
                                        start =
                                            if (action.icon !=
                                                null
                                            ) {
                                                58.dp
                                            } else {
                                                14.dp
                                            },
                                        end = 14.dp,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
