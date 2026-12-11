package com.orbin.ui.settings

import androidx.compose.runtime.Composable
import com.orbin.presentation.settings.SettingsCopy
import com.orbin.presentation.settings.SettingsNotice
import com.orbin.ui.text.isolateLtr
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
        is SettingsNotice.SiteAdded ->
            settingsText(notice.copy, notice.host.isolateLtr(), settingsText(notice.engine))
        is SettingsNotice.ClearIncomplete -> settingsText(notice.copy, failedNames(notice.failed))
    }

@Composable
private fun failedNames(failed: List<SettingsCopy>): String {
    val names = StringBuilder()
    for (copy in failed) {
        if (names.isNotEmpty()) names.append(", ")
        names.append(settingsText(copy))
    }
    return names.toString()
}

@Composable
private fun detailText(notice: SettingsNotice.Detail): String {
    val sentence = settingsText(notice.copy)
    val detail = if (notice.copy == SettingsCopy.SITE_REDIRECTED) notice.detail.isolateLtr() else notice.detail
    return if (sentence.contains("%1\$s")) settingsText(notice.copy, detail) else "$sentence\n$detail"
}
