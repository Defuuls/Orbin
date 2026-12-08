package com.orbin.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.presentation.settings.SettingsCopy
import com.orbin.presentation.settings.SettingsIntent
import com.orbin.presentation.settings.SettingsPage
import com.orbin.ui.text.OrbinUserText
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics

@Composable
internal fun SettingsSites(
    page: SettingsPage,
    onIntent: (SettingsIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(Modifier.fillMaxWidth().padding(bottom = OrbinMetrics.TIGHT.dp)) {
        DraftField(settingsText(SettingsCopy.SITE_ADDRESS), page.siteDraft) {
            onIntent(SettingsIntent.SiteDraft(it))
        }
        BasicText(
            text = settingsText(SettingsCopy.ADD_SITE),
            modifier =
                Modifier
                    .touchTarget()
                    .clickable(enabled = !page.addingSite, role = Role.Button) { onIntent(SettingsIntent.AddSite) }
                    .padding(horizontal = OrbinMetrics.SCREEN.dp),
            style = roles.label.copy(color = if (page.addingSite) scheme.muted else scheme.accentText),
        )
        page.engines.forEach { engine ->
            BasicText(
                text = settingsText(engine.label),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = OrbinMetrics.TOUCH_ANDROID.dp)
                        .clickable(role = Role.Button) { onIntent(SettingsIntent.PickEngine(engine.id)) }
                        .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
                style = roles.label.copy(color = scheme.text),
            )
        }
        if (page.engines.isNotEmpty()) {
            BasicText(
                text = settingsText(SettingsCopy.CANCEL),
                modifier =
                    Modifier
                        .touchTarget()
                        .clickable(role = Role.Button) { onIntent(SettingsIntent.CancelEngine) }
                        .padding(horizontal = OrbinMetrics.SCREEN.dp),
                style = roles.label.copy(color = scheme.muted),
            )
        }
        page.sites.forEach { site ->
            SiteLine(site.host, site.readable, settingsText(SettingsCopy.REMOVE_SITE)) {
                onIntent(SettingsIntent.RemoveSite(site.id))
            }
        }
        page.removedHosts.forEach { host ->
            SiteLine(host, readable = true, action = settingsText(SettingsCopy.ADD_AGAIN)) {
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
    onAction: () -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(
                min = OrbinMetrics.ROW_SETTINGS_MIN.dp,
            ).padding(horizontal = OrbinMetrics.SCREEN.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            OrbinUserText(
                text = host.isolateLtr(),
                modifier = Modifier.fillMaxWidth(),
                style = roles.label,
                color = scheme.text,
            )
            if (!readable) {
                BasicText(settingsText(SettingsCopy.UNREADABLE), style = roles.meta.copy(color = scheme.muted))
            }
        }
        BasicText(
            text = action,
            modifier =
                Modifier
                    .touchTarget()
                    .semantics { contentDescription = "$action $host" }
                    .clickable(role = Role.Button, onClick = onAction),
            style = roles.label.copy(color = scheme.accentText),
        )
    }
}
