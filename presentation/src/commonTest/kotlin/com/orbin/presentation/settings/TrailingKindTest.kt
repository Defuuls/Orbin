package com.orbin.presentation.settings

import kotlin.test.Test
import kotlin.test.assertEquals

class TrailingKindTest {
    @Test
    fun trailingKindDefaultsToWord() {
        assertEquals(TrailingKind.WORD, SettingValue.Choice(selected = 0, options = listOf("Cards")).trailing)
        assertEquals(TrailingKind.WORD, SettingValue.Action("Cards").trailing)
        assertEquals(TrailingKind.WORD, SettingValue.Info("Cards").trailing)
        assertEquals(
            TrailingKind.WORD,
            ChoiceSpec(
                id = "themeMode",
                section = SettingsSection.APPEARANCE,
                label = SettingsCopy.THEME,
                field = "themeMode",
                options = { emptyList() },
                selected = { 0 },
                write = { _, _, _ -> },
            ).trailing,
        )
        assertEquals(
            TrailingKind.WORD,
            ActionSpec(
                id = "shareTheme",
                section = SettingsSection.APPEARANCE,
                label = SettingsCopy.SHARE_THEME,
            ).trailing,
        )
    }
}
