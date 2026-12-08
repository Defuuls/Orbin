package com.orbin.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.orbin.presentation.settings.SettingsCopy
import com.orbin.presentation.settings.SettingsIntent
import com.orbin.presentation.settings.SettingsPage
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics

internal const val SETTINGS_ACTION_ADD = "settings-action-add"
internal const val SETTINGS_ACTION_CANCEL = "settings-action-cancel"
internal const val SETTINGS_ACTION_ENGINE = "settings-action-engine"
internal const val SETTINGS_ACTION_REMOVE = "settings-action-remove"
internal const val SETTINGS_ACTION_AGAIN = "settings-action-again"
internal const val SETTINGS_HOST = "settings-host"

@Composable
internal fun SettingsSites(
    page: SettingsPage,
    onIntent: (SettingsIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    Column(Modifier.fillMaxWidth().padding(bottom = OrbinMetrics.TIGHT.dp)) {
        DraftField(settingsText(SettingsCopy.SITE_ADDRESS), page.siteDraft) {
            onIntent(SettingsIntent.SiteDraft(it))
        }
        CenteredAction(
            text = settingsText(SettingsCopy.ADD_SITE),
            color = if (page.addingSite) scheme.muted else scheme.accentText,
            modifier = Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp),
            tag = SETTINGS_ACTION_ADD,
            enabled = !page.addingSite,
        ) { onIntent(SettingsIntent.AddSite) }
        page.engines.forEach { engine ->
            CenteredAction(
                text = settingsText(engine.label),
                color = scheme.text,
                modifier = Modifier.fillMaxWidth().padding(horizontal = OrbinMetrics.SCREEN.dp),
                tag = SETTINGS_ACTION_ENGINE + "-" + engine.id,
                align = Alignment.CenterStart,
            ) { onIntent(SettingsIntent.PickEngine(engine.id)) }
        }
        if (page.engines.isNotEmpty()) {
            CenteredAction(
                text = settingsText(SettingsCopy.CANCEL),
                color = scheme.muted,
                modifier = Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp),
                tag = SETTINGS_ACTION_CANCEL,
            ) { onIntent(SettingsIntent.CancelEngine) }
        }
        page.sites.forEach { site ->
            SiteLine(site.host, site.readable, settingsText(SettingsCopy.REMOVE_SITE), SETTINGS_ACTION_REMOVE) {
                onIntent(SettingsIntent.RemoveSite(site.id))
            }
        }
        page.removedHosts.forEach { host ->
            SiteLine(host, readable = true, action = settingsText(SettingsCopy.ADD_AGAIN), SETTINGS_ACTION_AGAIN) {
                onIntent(SettingsIntent.SiteDraft("https://$host"))
            }
        }
    }
}

@Composable
private fun SiteLine(
    host: String,
    readable: Boolean,
    action: String,
    tag: String,
    onAction: () -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val (inkShift, onInk) = rememberInkShift()
    val align = if (LocalLayoutDirection.current == LayoutDirection.Rtl) TextAlign.Right else TextAlign.Left
    Column(Modifier.fillMaxWidth().padding(horizontal = OrbinMetrics.SCREEN.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = host.isolateLtr(),
                modifier = Modifier.weight(1f).offset(y = inkShift).testTag(SETTINGS_HOST),
                style = roles.label.copy(color = scheme.text, textAlign = align),
                onTextLayout = onInk,
            )
            CenteredAction(
                text = action,
                color = scheme.accentText,
                tag = tag,
                description = "$action $host",
                align = Alignment.Center,
                onClick = onAction,
            )
        }
        if (!readable) {
            BasicText(settingsText(SettingsCopy.UNREADABLE), style = roles.meta.copy(color = scheme.muted))
        }
    }
}

/** The action text is centred in the platform touch target, in the same row as the label. */
@Composable
private fun CenteredAction(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    tag: String? = null,
    description: String? = null,
    enabled: Boolean = true,
    align: Alignment = Alignment.CenterStart,
    onClick: () -> Unit,
) {
    val roles = LocalTextRoles.current
    val (inkShift, onInk) = rememberInkShift()
    Box(
        modifier
            .touchTarget()
            .then(if (tag == null) Modifier else Modifier.testTag(tag))
            .then(
                if (description == null) {
                    Modifier
                } else {
                    Modifier.semantics { contentDescription = description }
                },
            ).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = align,
    ) {
        BasicText(
            text = text,
            modifier = Modifier.offset(y = inkShift),
            style = roles.label.copy(color = color),
            onTextLayout = onInk,
            softWrap = false,
            maxLines = 1,
        )
    }
}
