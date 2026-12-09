package com.orbin.presentation.settings

import com.orbin.core.model.AppSettings
import com.orbin.domain.repository.SettingsRepository

internal fun toggle(
    id: String,
    section: SettingsSection,
    label: SettingsCopy,
    field: String,
    platform: SettingPlatform = SettingPlatform.ALL,
    hint: (SettingsSnapshot) -> SettingsCopy? = { null },
    hintArg: (SettingsSnapshot) -> String? = { null },
    enabled: (SettingsSnapshot) -> Boolean = { true },
    read: (AppSettings) -> Boolean,
    write: suspend SettingsRepository.(Boolean) -> Unit,
): ToggleSpec =
    ToggleSpec(
        id = id,
        section = section,
        label = label,
        field = field,
        platform = platform,
        hint = hint,
        hintArg = hintArg,
        enabled = enabled,
        read = { read(it.settings) },
        write = { repo, _, on -> repo.write(on) },
    )

internal fun toggleWith(
    id: String,
    section: SettingsSection,
    label: SettingsCopy,
    field: String,
    platform: SettingPlatform = SettingPlatform.ALL,
    hint: (SettingsSnapshot) -> SettingsCopy? = { null },
    hintArg: (SettingsSnapshot) -> String? = { null },
    enabled: (SettingsSnapshot) -> Boolean = { true },
    read: (AppSettings) -> Boolean,
    write: suspend SettingsRepository.(AppSettings, Boolean) -> Unit,
): ToggleSpec =
    ToggleSpec(
        id = id,
        section = section,
        label = label,
        field = field,
        platform = platform,
        hint = hint,
        hintArg = hintArg,
        enabled = enabled,
        read = { read(it.settings) },
        write = { repo, snap, on -> repo.write(snap.settings, on) },
    )
