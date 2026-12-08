package com.orbin.ui.settings

import androidx.compose.runtime.Composable
import com.orbin.presentation.settings.SettingsCopy
import com.orbin.presentation.settings.SettingsNotice
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun settingsText(
    copy: SettingsCopy,
    vararg args: Any,
): String {
    val resource = SettingsCopyText.resource(copy)
    return if (args.isEmpty()) stringResource(resource) else stringResource(resource, *args)
}

@Composable
internal fun noticeText(notice: SettingsNotice): String =
    when (notice) {
        is SettingsNotice.Plain -> settingsText(notice.copy)
        is SettingsNotice.Detail -> detailText(notice)
        is SettingsNotice.Imported ->
            settingsText(notice.copy, notice.boards, notice.bookmarks, notice.searches)
        is SettingsNotice.SiteAdded -> settingsText(notice.copy, notice.host, settingsText(notice.engine))
    }

@Composable
private fun detailText(notice: SettingsNotice.Detail): String {
    val sentence = settingsText(notice.copy)
    return if (sentence.contains("%1\$s")) settingsText(notice.copy, notice.detail) else "$sentence\n${notice.detail}"
}
